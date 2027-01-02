package io.github.azenenen.akashic;

import io.github.azenenen.akashic.core.Platform;
import io.github.azenenen.akashic.weapon.ParticleSpec;
import java.nio.ByteBuffer;
import java.util.ArrayList;
import java.util.Collection;
import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.UUID;
import java.util.function.Predicate;
import net.kyori.adventure.text.Component;
import net.kyori.adventure.text.serializer.plain.PlainTextComponentSerializer;
import org.bukkit.Location;
import org.bukkit.Material;
import org.bukkit.NamespacedKey;
import org.bukkit.World;
import org.bukkit.block.Block;
import org.bukkit.damage.DamageSource;
import org.bukkit.damage.DamageType;
import org.bukkit.entity.Arrow;
import org.bukkit.entity.LivingEntity;
import org.bukkit.entity.Player;
import org.bukkit.entity.Zombie;
import org.bukkit.event.entity.EntityDamageByEntityEvent;
import org.bukkit.event.entity.EntityDamageEvent.DamageCause;
import org.bukkit.inventory.ItemStack;
import org.bukkit.inventory.meta.ItemMeta;
import org.bukkit.persistence.PersistentDataType;
import org.bukkit.util.Vector;

/** Replaces what MockBukkit lacks. Tests choose what the player looks at. */
public final class FakePlatform implements Platform {

    private static final List<ItemStack> SAVED = new ArrayList<>();

    /** The leaves that nobody placed. */
    final Set<Block> leaves = new HashSet<>();
    LivingEntity lookedAt;
    Block targetBlock;
    boolean usingItem;
    /** Swings do nothing special unless a test charges them. */
    float attackStrength;
    final List<Arrow> arrows = new ArrayList<>();
    int particles;
    /** Each of them is sent on its own, however many particles it has. */
    int packets;
    List<Player> lastViewers = List.of();
    String hint = "";
    final List<Location> lightning = new ArrayList<>();
    final Map<UUID, Double> miningSpeed = new HashMap<>();
    final Set<UUID> still = new HashSet<>();
    /** Who sees the sky of midnight. */
    final Set<UUID> dark = new HashSet<>();
    final Set<UUID> ownTime = new HashSet<>();

    @Override
    public void discover(Player player, Collection<NamespacedKey> recipes) {
    }

    @Override
    public void hint(Player player, Component text) {
        hint = PlainTextComponentSerializer.plainText().serialize(text);
    }

    @Override
    public void particle(ParticleSpec particle, List<Player> viewers, World world, double x, double y, double z,
                         int count, double spread) {
        lastViewers = viewers;
        particles += count;
        packets++;
    }

    @Override
    public void lightning(Location location) {
        lightning.add(location);
    }

    @Override
    public float attackStrength(Player player) {
        return attackStrength;
    }

    @Override
    public boolean isUndead(LivingEntity entity) {
        return entity instanceof Zombie;
    }

    @Override
    public Component withTooltip(Component text, ItemStack item) {
        return text;
    }

    @Override
    public boolean isUsingItem(Player player) {
        return usingItem;
    }

    @Override
    public LivingEntity targetEntity(Player player, double range, Predicate<LivingEntity> filter) {
        return lookedAt != null && lookedAt.getWorld() == player.getWorld() && filter.test(lookedAt)
                && lookedAt.getLocation().distance(player.getLocation()) <= range ? lookedAt : null;
    }

    @Override
    public Block targetBlock(Player player, double range) {
        return targetBlock;
    }

    @Override
    public boolean isSolid(Location location) {
        return location.getBlock().getType().isSolid();
    }

    @Override
    public boolean isClear(Location from, LivingEntity target) {
        return true;
    }

    @Override
    public boolean canHarvest(Block block, ItemStack tool) {
        return true;
    }

    @Override
    @SuppressWarnings({"UnstableApiUsage", "removal", "deprecation"})
    public void damage(LivingEntity target, double amount, Player player, boolean magic) {
        if (target.getNoDamageTicks() > 0) {
            return;
        }
        EntityDamageByEntityEvent event = new EntityDamageByEntityEvent(player, target,
                magic ? DamageCause.MAGIC : DamageCause.ENTITY_ATTACK,
                DamageSource.builder(magic ? DamageType.INDIRECT_MAGIC : DamageType.PLAYER_ATTACK)
                        .withCausingEntity(player).withDirectEntity(player).build(), amount);
        if (event.callEvent()) {
            target.setHealth(Math.max(0, target.getHealth() - event.getFinalDamage()));
            target.setNoDamageTicks(20);
        }
    }

    @Override
    public Arrow shootArrow(Player player, Vector velocity) {
        Arrow arrow = new TestArrow(player);
        arrow.setVelocity(velocity);
        arrows.add(arrow);
        return arrow;
    }

    @Override
    public void miningSpeed(Player player, double bonus) {
        miningSpeed.put(player.getUniqueId(), bonus);
    }

    @Override
    public boolean darkSky(Player player, boolean now) {
        UUID id = player.getUniqueId();
        return now ? !ownTime.contains(id) && dark.add(id) : dark.remove(id);
    }

    @Override
    public void still(LivingEntity target, boolean now) {
        if (now) {
            still.add(target.getUniqueId());
        } else {
            still.remove(target.getUniqueId());
        }
    }

    @Override
    public boolean isNaturalLeaf(Block block) {
        return leaves.contains(block);
    }

    @Override
    public boolean isLooseLeaf(Block block) {
        return leaves.contains(block);
    }

    @Override
    public void decay(Block leaf) {
        leaves.remove(leaf);
        leaf.setType(Material.AIR);
    }

    /** MockBukkit cannot write items, so the data is only a number. */
    @Override
    public byte[] writeItem(ItemStack item) {
        SAVED.add(item.clone());
        return ByteBuffer.allocate(4).putInt(SAVED.size() - 1).array();
    }

    @Override
    public ItemStack readItem(byte[] data) {
        return SAVED.get(ByteBuffer.wrap(data).getInt()).clone();
    }

    /** The items of MockBukkit have no models, so the tests find them here. */
    static final NamespacedKey MODEL = new NamespacedKey("test", "model");

    @Override
    public void itemModel(ItemMeta meta, NamespacedKey model) {
        meta.getPersistentDataContainer().set(MODEL, PersistentDataType.STRING, model.toString());
    }

    @Override
    public void tooltipStyle(ItemMeta meta, NamespacedKey style) {
    }
}
