package io.github.azenenen.akashic.ability;

import io.github.azenenen.akashic.core.Platform;
import io.github.azenenen.akashic.item.WeaponItems;
import io.github.azenenen.akashic.weapon.AttackSpec;
import io.github.azenenen.akashic.weapon.Params;
import io.github.azenenen.akashic.weapon.Weapon;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import java.util.function.BiFunction;
import java.util.function.DoubleSupplier;
import org.bukkit.Location;
import org.bukkit.NamespacedKey;
import org.bukkit.entity.AbstractArrow;
import org.bukkit.entity.LivingEntity;
import org.bukkit.entity.Player;
import org.bukkit.event.EventHandler;
import org.bukkit.event.EventPriority;
import org.bukkit.event.Listener;
import org.bukkit.event.block.Action;
import org.bukkit.event.entity.EntityDamageByEntityEvent;
import org.bukkit.event.entity.EntityDamageEvent.DamageCause;
import org.bukkit.event.entity.EntityShootBowEvent;
import org.bukkit.event.player.PlayerInteractEvent;
import org.bukkit.inventory.ItemStack;
import org.bukkit.persistence.PersistentDataType;
import org.bukkit.potion.PotionEffect;
import org.bukkit.potion.PotionEffectType;
import org.bukkit.util.Vector;

/**
 * What ordinary hits, arrows and thrown tridents do besides their damage. Only charged swings and fully
 * drawn bows count, so that clicking quickly brings nothing.
 */
final class BasicAttacks implements Listener {

    /** Marks arrows that were shot without the ability. */
    private static final NamespacedKey PLAIN = new NamespacedKey(Weapon.NAMESPACE, "plain");
    private static final double CHARGED = 0.85;
    /** How long golden hearts stay after the last hit. */
    private static final int SHIELD_TICKS = 200;
    /** Between two hits of a combo there may be this much time. */
    private static final long COMBO_NANOS = 4_000_000_000L;

    /** Hits in a row on the same target. */
    private record Combo(UUID target, int hits, long nanos) {
    }

    private final Combat combat;
    private final Timeline timeline;
    private final Platform platform;
    private final BiFunction<Player, String, Cast> casts;
    private final DoubleSupplier random;
    private final Map<UUID, Combo> combos = new HashMap<>();
    private boolean mirrored;

    /** @param casts finds a weapon by its key if the player may use it now, or returns {@code null} */
    BasicAttacks(Combat combat, Timeline timeline, Platform platform, BiFunction<Player, String, Cast> casts,
                 DoubleSupplier random) {
        this.combat = combat;
        this.timeline = timeline;
        this.platform = platform;
        this.casts = casts;
        this.random = random;
    }

    void forget(Player player) {
        combos.remove(player.getUniqueId());
    }

    private Cast charged(Player player, ItemStack item) {
        if (platform.attackStrength(player) < CHARGED) {
            return null;
        }
        Cast cast = casts.apply(player, WeaponItems.key(item));
        return cast != null && cast.weapon().type().melee() ? cast : null;
    }

    private void slash(Cast cast) {
        mirrored = !mirrored;
        cast.effects().slash(cast.weapon(), cast.player(), mirrored);
    }

    /** A swing that hits nothing still looks like the weapon. */
    @EventHandler(priority = EventPriority.MONITOR)
    public void onSwing(PlayerInteractEvent event) {
        if (event.getAction() == Action.LEFT_CLICK_AIR) {
            Cast cast = charged(event.getPlayer(), event.getItem());
            if (cast != null) {
                slash(cast);
            }
        }
    }

    @EventHandler(priority = EventPriority.MONITOR, ignoreCancelled = true)
    public void onHit(EntityDamageByEntityEvent event) {
        if (!(event.getEntity() instanceof LivingEntity target) || combat.isAbilityRunning()
                || combat.isEnchantmentRunning()) {
            return;
        }
        Cast cast = null;
        if (event.getDamager() instanceof Player player && event.getCause() == DamageCause.ENTITY_ATTACK) {
            cast = charged(player, player.getInventory().getItemInMainHand());
            if (cast != null) {
                slash(cast);
            }
        } else if (event.getDamager() instanceof AbstractArrow arrow && arrow.getShooter() instanceof Player player) {
            cast = casts.apply(player, arrow.getPersistentDataContainer().get(PLAIN, PersistentDataType.STRING));
        }
        if (cast == null) {
            return;
        }
        Cast attack = cast;
        double dealt = event.getFinalDamage();
        // Later, so that this hit is finished first.
        timeline.later(cast.player(), 1, () -> affect(attack, target, dealt));
    }

    /** Marks an arrow that was shot without the ability, and lets it fly with a trail. */
    void follow(Cast cast, EntityShootBowEvent event) {
        if (event.getProjectile() instanceof AbstractArrow arrow && arrow.isCritical()) {
            follow(cast, arrow, 0.25);
        }
    }

    /** The same for a trident. */
    void follow(Cast cast, AbstractArrow arrow, double radius) {
        arrow.getPersistentDataContainer().set(PLAIN, PersistentDataType.STRING, cast.weapon().key());
        trail(cast, arrow, radius);
    }

    void trail(Cast cast, AbstractArrow arrow, double radius) {
        timeline.repeat(cast.player(), 1, 1, 60, step -> {
            Vector velocity = arrow.getVelocity();
            if (velocity.lengthSquared() > 0.01) {
                cast.effects().comet(cast.weapon(), arrow.getLocation(), velocity.normalize(), step, radius);
            }
            return arrow.isValid() && !arrow.isOnGround();
        }, () -> { });
    }

    private void affect(Cast cast, LivingEntity target, double dealt) {
        AttackSpec attack = cast.weapon().attack();
        if (attack == null) {
            return;
        }
        Params params = attack.params();
        Player player = cast.player();
        if (params.number("chance", 100) < 100 && random.getAsDouble() * 100 >= params.number("chance", 100)) {
            return;
        }
        Location middle = Cast.middle(target);
        cast.visuals().draw(cast.weapon(), middle, Shapes.sphere(0.5 + target.getWidth() / 2, 16), 1.2, 4);
        Combat.healOrShield(player, Math.min(params.number("max-heal", 2), params.number("heal", 0)
                + dealt * params.number("lifesteal-percent", 0) / 100), params.number("max-absorption", 0), SHIELD_TICKS);
        potion(player, PotionEffectType.REGENERATION, params.ticks("regeneration", 0), 1);
        if (combat.canTarget(player, target)) {
            condition(params, player, target);
            hurt(cast, params, target);
            combo(cast, params, target);
        }
        // These also work when the hit killed its target.
        splash(cast, params, target, middle);
        chain(cast, params, target, middle);
    }

    private void condition(Params params, Player player, LivingEntity target) {
        if (params.ticks("burn", 0) > 0) {
            combat.ignite(target, params.ticks("burn", 0));
        }
        combat.slow(target, params.ticks("slow", 0), params.integer("slow-level", 1));
        if (params.ticks("freeze", 0) > 0) {
            // Frost only shows and hurts from 140 ticks on.
            combat.freeze(target, 140 + params.ticks("freeze", 0));
        }
        potion(target, PotionEffectType.POISON, params.ticks("poison", 0), params.integer("poison-level", 1));
        potion(target, PotionEffectType.WITHER, params.ticks("wither", 0), params.integer("wither-level", 1));
        potion(target, PotionEffectType.WEAKNESS, params.ticks("weakness", 0), 1);
        potion(target, PotionEffectType.DARKNESS, params.ticks("darkness", 0), 1);
        potion(target, PotionEffectType.GLOWING, params.ticks("glow", 0), 1);
        if (params.number("knockback", 0) > 0) {
            Vector way = target.getLocation().toVector().subtract(player.getLocation().toVector()).setY(0);
            combat.push(target, way.lengthSquared() < 0.01 ? player.getLocation().getDirection() : way,
                    params.number("knockback", 0));
        }
        combat.pull(target, player.getLocation(), params.number("pull", 0));
    }

    private static void potion(LivingEntity target, PotionEffectType type, int ticks, int level) {
        if (ticks > 0 && level > 0) {
            target.addPotionEffect(new PotionEffect(type, ticks, level - 1));
        }
    }

    @SuppressWarnings("deprecation") // The replacement for getMaxHealth has a different name in every version.
    private void hurt(Cast cast, Params params, LivingEntity target) {
        Player player = cast.player();
        double extra = platform.isUndead(target)
                ? params.number("undead-damage", 0) : 0;
        if (target.getHealth() < target.getMaxHealth() * params.number("execute-percent", 0) / 100) {
            extra += params.number("execute-damage", 0);
            cast.effects().cross(cast.weapon(), Cast.middle(target), player.getLocation().getDirection(), 1.1);
        }
        if (extra > 0) {
            combat.hit(player, target, extra);
        }
        double bleeding = params.number("bleed-damage", 0);
        double piercing = params.number("bleed-piercing-damage", 0);
        if (bleeding > 0 || piercing > 0) {
            timeline.repeat(player, 10, 10, Math.max(1, params.integer("bleed-hits", 3)), step -> {
                boolean hurt = combat.hit(player, target, bleeding);
                hurt |= combat.pierce(player, target, piercing);
                if (!hurt) {
                    return false;
                }
                cast.visuals().draw(cast.weapon(), Cast.middle(target), Shapes.sphere(0.5, 8), 1, 4);
                return true;
            }, () -> { });
        }
        double delayed = params.number("delayed-damage", 0);
        if (delayed > 0) {
            timeline.later(player, params.ticks("delay", 0.4), () -> {
                // A weapon that pulls must not push the target away again.
                boolean pulls = params.number("pull", 0) > 0;
                if (pulls ? combat.pierce(player, target, delayed) : combat.hit(player, target, delayed, true)) {
                    cast.visuals().draw(cast.weapon(), Cast.middle(target),
                            Shapes.circle(0.9, 18, 0), 1.2, 4);
                }
            });
        }
    }

    /** Every so many hits in a row, all of them strike again. */
    private void combo(Cast cast, Params params, LivingEntity target) {
        double damage = params.number("combo-damage", 0);
        if (damage <= 0) {
            return;
        }
        UUID player = cast.player().getUniqueId();
        int needed = Math.max(1, params.integer("combo", 3));
        long now = System.nanoTime();
        Combo last = combos.get(player);
        int hits = last != null && last.target().equals(target.getUniqueId()) && now - last.nanos() < COMBO_NANOS
                ? last.hits() + 1 : 1;
        // A circle around the target fills up, as a hand goes around a clock.
        cast.visuals().draw(cast.weapon(), Cast.middle(target), Shapes.arc(0.7 + target.getWidth() / 2, 0,
                2 * Math.PI * Math.min(1, (double) hits / needed), 8 * Math.min(hits, needed)), 1.4, 0);
        if (hits < needed) {
            combos.put(player, new Combo(target.getUniqueId(), hits, now));
            return;
        }
        combos.remove(player);
        if (combat.pierce(cast.player(), target, damage)) {
            cast.effects().cross(cast.weapon(), Cast.middle(target), cast.player().getLocation().getDirection(), 1.4);
            cast.effects().nova(cast.weapon(), Cast.middle(target), 1.4);
        }
    }

    private void splash(Cast cast, Params params, LivingEntity target, Location center) {
        double damage = params.number("splash-damage", 0);
        double radius = params.number("splash-radius", 2);
        if (damage <= 0) {
            return;
        }
        cast.effects().shockwave(cast.weapon(), center.clone().subtract(0, target.getHeight() / 2, 0), radius);
        for (LivingEntity other : others(cast, target, center, radius)) {
            if (combat.hit(cast.player(), other, damage)) {
                if (params.ticks("burn", 0) > 0) {
                    combat.ignite(other, params.ticks("burn", 0));
                }
                combat.pull(other, center, params.number("pull", 0));
            }
        }
    }

    private void chain(Cast cast, Params params, LivingEntity target, Location from) {
        double damage = params.number("chain-damage", 0);
        if (damage <= 0) {
            return;
        }
        cast.effects().bolt(cast.weapon(), from.clone().add(0, 5, 0), from, 0.5);
        if (combat.canTarget(cast.player(), target)) {
            combat.hit(cast.player(), target, damage);
        }
        others(cast, target, from, params.number("chain-radius", 4)).stream()
                .limit(params.integer("chain-targets", 2)).forEach(other -> {
                    if (combat.hit(cast.player(), other, damage)) {
                        cast.effects().bolt(cast.weapon(), from, Cast.middle(other), 0.3);
                    }
                });
    }

    private List<LivingEntity> others(Cast cast, LivingEntity target, Location center, double radius) {
        return combat.around(cast.player(), center, radius).stream().filter(other -> !other.equals(target)).toList();
    }
}
