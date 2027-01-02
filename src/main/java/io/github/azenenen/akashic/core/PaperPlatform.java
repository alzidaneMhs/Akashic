package io.github.azenenen.akashic.core;

import io.github.azenenen.akashic.weapon.ParticleSpec;
import io.github.azenenen.akashic.weapon.Weapon;
import java.lang.invoke.MethodHandle;
import java.lang.invoke.MethodHandles;
import java.lang.invoke.MethodType;
import java.util.Collection;
import java.util.List;
import java.util.function.Predicate;
import net.kyori.adventure.text.Component;
import org.bukkit.FluidCollisionMode;
import org.bukkit.Location;
import org.bukkit.NamespacedKey;
import org.bukkit.Registry;
import org.bukkit.Tag;
import org.bukkit.World;
import org.bukkit.attribute.Attribute;
import org.bukkit.attribute.AttributeInstance;
import org.bukkit.attribute.AttributeModifier;
import org.bukkit.block.Block;
import org.bukkit.block.data.type.Leaves;
import org.bukkit.damage.DamageSource;
import org.bukkit.damage.DamageType;
import org.bukkit.entity.Arrow;
import org.bukkit.entity.LivingEntity;
import org.bukkit.entity.Player;
import org.bukkit.event.block.LeavesDecayEvent;
import org.bukkit.inventory.EquipmentSlotGroup;
import org.bukkit.inventory.ItemStack;
import org.bukkit.inventory.meta.ItemMeta;
import org.bukkit.util.RayTraceResult;
import org.bukkit.util.Vector;

/** The real server. */
public final class PaperPlatform implements Platform {

    private static final long MIDNIGHT = 18_000;
    private static final NamespacedKey STILL = new NamespacedKey(Weapon.NAMESPACE, "still");
    private static final NamespacedKey MINING_SPEED = new NamespacedKey(Weapon.NAMESPACE, "mining_speed");
    /** The game counts the way to the nearest log up to this number. */
    private static final int LOOSE_LEAF = 7;
    /** These exist since 1.21.2; the plugin is compiled against 1.21. */
    private static final MethodHandle SET_ITEM_MODEL = findSetter("setItemModel");
    private static final MethodHandle SET_TOOLTIP_STYLE = findSetter("setTooltipStyle");

    /** The names of attributes lost their prefix in 1.21.2, {@code generic.} for example. */
    public static Attribute attribute(String name, String oldPrefix) {
        Attribute attribute = Registry.ATTRIBUTE.get(NamespacedKey.minecraft(name));
        return attribute != null ? attribute : Registry.ATTRIBUTE.get(NamespacedKey.minecraft(oldPrefix + name));
    }

    private static MethodHandle findSetter(String name) {
        try {
            return MethodHandles.publicLookup().findVirtual(ItemMeta.class, name,
                    MethodType.methodType(void.class, NamespacedKey.class));
        } catch (NoSuchMethodException | IllegalAccessException exception) {
            return null;
        }
    }

    @Override
    public void discover(Player player, Collection<NamespacedKey> recipes) {
        player.discoverRecipes(recipes);
    }

    @Override
    public void hint(Player player, Component text) {
        player.sendActionBar(text);
    }

    @Override
    public void particle(ParticleSpec particle, List<Player> viewers, World world, double x, double y, double z,
                         int count, double spread) {
        world.spawnParticle(particle.particle(), viewers, null, x, y, z, count, spread, spread, spread,
                particle.speed(), particle.data(), true);
    }

    @Override
    public void lightning(Location location) {
        location.getWorld().strikeLightningEffect(location);
    }

    @Override
    public float attackStrength(Player player) {
        return player.getAttackCooldown();
    }

    @Override
    public boolean isUsingItem(Player player) {
        return player.isHandRaised();
    }

    @Override
    public LivingEntity targetEntity(Player player, double range, Predicate<LivingEntity> filter) {
        Location eye = player.getEyeLocation();
        RayTraceResult hit = eye.getWorld().rayTrace(eye, eye.getDirection(), range, FluidCollisionMode.NEVER, true,
                0.4, entity -> entity instanceof LivingEntity living && filter.test(living));
        return hit != null && hit.getHitEntity() instanceof LivingEntity living ? living : null;
    }

    @Override
    public Block targetBlock(Player player, double range) {
        Location eye = player.getEyeLocation();
        RayTraceResult hit = eye.getWorld().rayTraceBlocks(eye, eye.getDirection(), range, FluidCollisionMode.NEVER,
                true);
        return hit == null ? null : hit.getHitBlock();
    }

    @Override
    public boolean isSolid(Location location) {
        return !location.getBlock().isPassable();
    }

    @Override
    public boolean isClear(Location from, LivingEntity target) {
        Vector way = target.getEyeLocation().toVector().subtract(from.toVector());
        double distance = way.length();
        return distance < 0.5 || from.getWorld().rayTraceBlocks(from, way, distance, FluidCollisionMode.NEVER, true)
                == null;
    }

    @Override
    public boolean isUndead(LivingEntity entity) {
        return Tag.ENTITY_TYPES_SENSITIVE_TO_SMITE.isTagged(entity.getType());
    }

    @Override
    public Component withTooltip(Component text, ItemStack item) {
        return text.hoverEvent(item.asHoverEvent());
    }

    @Override
    public boolean canHarvest(Block block, ItemStack tool) {
        return block.isPreferredTool(tool);
    }

    @Override
    @SuppressWarnings("UnstableApiUsage")
    public void damage(LivingEntity target, double amount, Player player, boolean magic) {
        if (magic) {
            target.damage(amount, DamageSource.builder(DamageType.INDIRECT_MAGIC).withCausingEntity(player)
                    .withDirectEntity(player).build());
        } else {
            target.damage(amount, player);
        }
    }

    @Override
    public Arrow shootArrow(Player player, Vector velocity) {
        return player.launchProjectile(Arrow.class, velocity);
    }

    @Override
    public void miningSpeed(Player player, double bonus) {
        AttributeInstance speed = player.getAttribute(attribute("block_break_speed", "player."));
        if (speed == null) {
            return;
        }
        AttributeModifier present = speed.getModifier(MINING_SPEED);
        if (present != null && present.getAmount() == bonus) {
            return;
        }
        if (present != null) {
            speed.removeModifier(MINING_SPEED);
        }
        if (bonus > 0) {
            // Transient modifiers are not saved, so a crash cannot leave the bonus behind.
            speed.addTransientModifier(new AttributeModifier(MINING_SPEED, bonus,
                    AttributeModifier.Operation.ADD_SCALAR, EquipmentSlotGroup.ANY));
        }
    }

    @Override
    public boolean darkSky(Player player, boolean dark) {
        if (player.isPlayerTimeRelative() != dark || dark && player.getPlayerTimeOffset() != 0) {
            return false;
        }
        player.setPlayerTime(dark ? MIDNIGHT : 0, !dark);
        return true;
    }

    @Override
    public void still(LivingEntity target, boolean still) {
        for (String name : List.of("movement_speed", "flying_speed", "jump_strength", "gravity")) {
            Attribute attribute = attribute(name, "generic.");
            AttributeInstance present = attribute == null ? null : target.getAttribute(attribute);
            if (present == null) {
                continue;
            }
            present.removeModifier(STILL);
            if (still) {
                present.addTransientModifier(new AttributeModifier(STILL, -1,
                        AttributeModifier.Operation.MULTIPLY_SCALAR_1, EquipmentSlotGroup.ANY));
            }
        }
    }

    @Override
    public boolean isNaturalLeaf(Block block) {
        return Tag.LEAVES.isTagged(block.getType()) && block.getBlockData() instanceof Leaves leaves
                && !leaves.isPersistent();
    }

    @Override
    public boolean isLooseLeaf(Block block) {
        return Tag.LEAVES.isTagged(block.getType()) && block.getBlockData() instanceof Leaves leaves
                && !leaves.isPersistent() && leaves.getDistance() >= LOOSE_LEAF;
    }

    @Override
    public void decay(Block leaf) {
        if (new LeavesDecayEvent(leaf).callEvent()) {
            leaf.breakNaturally();
        }
    }

    @Override
    public byte[] writeItem(ItemStack item) {
        return item.serializeAsBytes();
    }

    @Override
    public ItemStack readItem(byte[] data) {
        return ItemStack.deserializeBytes(data);
    }

    @Override
    public void itemModel(ItemMeta meta, NamespacedKey model) {
        set(SET_ITEM_MODEL, meta, model);
    }

    @Override
    public void tooltipStyle(ItemMeta meta, NamespacedKey style) {
        set(SET_TOOLTIP_STYLE, meta, style);
    }

    private static void set(MethodHandle setter, ItemMeta meta, NamespacedKey value) {
        if (setter == null) {
            return;
        }
        try {
            setter.invoke(meta, value);
        } catch (Throwable error) {
            throw new IllegalStateException("Could not change how an item looks", error);
        }
    }
}
