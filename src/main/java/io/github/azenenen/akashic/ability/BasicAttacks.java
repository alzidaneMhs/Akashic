package io.github.azenenen.akashic.ability;

import io.github.azenenen.akashic.core.Platform;
import io.github.azenenen.akashic.item.WeaponItems;
import io.github.azenenen.akashic.weapon.AttackSpec;
import io.github.azenenen.akashic.weapon.Params;
import io.github.azenenen.akashic.weapon.Weapon;
import io.github.azenenen.akashic.weapon.WeaponType;
import java.util.ArrayDeque;
import java.util.Deque;
import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;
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
import org.bukkit.event.entity.EntityDamageEvent.DamageModifier;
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
    /** The speed of a player is measured over so many ticks. */
    private static final int SPEED_TICKS = 3;
    /** Nobody moves so many blocks in one tick. Whoever does was teleported. */
    private static final double TELEPORTED = 8;

    /** Hits in a row on the same target. */
    private record Combo(UUID target, int hits, long nanos) {
    }

    /**
     * What can only be known at the moment of the hit.
     *
     * @param dealt     damage that reached the target
     * @param heldBack  damage that its armor kept away
     * @param speed     of the player, in blocks per second
     * @param direction where the player looked
     */
    private record Hit(double dealt, double heldBack, double speed, Vector direction) {
    }

    /** One stab of a spear hits everybody in its way in the same tick. */
    private record Stab(int tick, Set<UUID> targets) {
    }

    private final Combat combat;
    private final Timeline timeline;
    private final Platform platform;
    private final BiFunction<Player, String, Cast> casts;
    private final DoubleSupplier random;
    private final Map<UUID, Combo> combos = new HashMap<>();
    /** Where players with a weapon were in the last ticks, the newest place first. */
    private final Map<UUID, Deque<Vector>> ways = new HashMap<>();
    private final Map<UUID, Stab> stabs = new HashMap<>();
    /** The targets of a spear, with the tick of the last hit that counted. */
    private final Map<UUID, Map<UUID, Integer>> stabbed = new HashMap<>();
    /** The tick in which a stab was last shown. */
    private final Map<UUID, Integer> shown = new HashMap<>();
    /** The marks a player left on targets, with the tick in which they end. */
    private final Map<UUID, Map<UUID, Integer>> marks = new HashMap<>();
    private int tick;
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
        UUID id = player.getUniqueId();
        List.of(combos, ways, stabs, stabbed, shown, marks).forEach(map -> map.remove(id));
    }

    /** Must be called in every tick. */
    void nextTick(Iterable<? extends Player> players) {
        tick++;
        for (Player player : players) {
            if (!WeaponType.isPossible(player.getInventory().getItemInMainHand().getType())) {
                ways.remove(player.getUniqueId());
                continue;
            }
            Deque<Vector> way = ways.computeIfAbsent(player.getUniqueId(), id -> new ArrayDeque<>());
            Vector here = player.getLocation().toVector();
            if (!way.isEmpty() && way.getFirst().distanceSquared(here) > TELEPORTED * TELEPORTED) {
                way.clear();
            }
            way.addFirst(here);
            if (way.size() > SPEED_TICKS + 1) {
                way.removeLast();
            }
        }
    }

    /** In blocks per second. The server itself only knows how a player was pushed, not how they walk. */
    private double speed(Player player) {
        Deque<Vector> way = ways.get(player.getUniqueId());
        return way == null || way.size() < 2 ? 0
                : way.getFirst().distance(way.getLast()) / (way.size() - 1) * 20;
    }

    private Cast charged(Player player, ItemStack item) {
        // The game only lets a spear stab when it is ready, and forgets that before the swing arrives here.
        boolean spear = item != null && item.getType() == WeaponType.SPEAR.material();
        if (!spear && platform.attackStrength(player) < CHARGED) {
            return null;
        }
        Cast cast = casts.apply(player, WeaponItems.key(item));
        return cast != null && cast.weapon().type().melee() ? cast : null;
    }

    private void slash(Cast cast) {
        if (cast.weapon().type() == WeaponType.SPEAR) {
            // Hitting several targets, and the swing after that, is still one stab.
            Integer last = shown.get(cast.player().getUniqueId());
            if (last != null && tick - last < pause(cast.weapon())) {
                return;
            }
            shown.put(cast.player().getUniqueId(), tick);
        }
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
        if (cast == null || cast.weapon().type() == WeaponType.SPEAR && !countsAsStab(cast, target)) {
            return;
        }
        Cast attack = cast;
        Hit hit = new Hit(event.getFinalDamage(), heldBack(event), speed(cast.player()),
                cast.player().getEyeLocation().getDirection());
        // Later, so that this hit is finished first.
        timeline.later(cast.player(), 1, () -> affect(attack, target, hit));
        lance(attack, target, hit.direction());
    }

    /**
     * The ticks between two stabs, a little less because of lag. Somebody who charges with a spear touches the same
     * target every half second, which is faster than most spears can stab.
     */
    private static int pause(Weapon weapon) {
        double speed = weapon.attackSpeed() > 0 ? weapon.attackSpeed() : 1.6;
        return Math.max(1, (int) (20 / speed) - 3);
    }

    private boolean countsAsStab(Cast cast, LivingEntity target) {
        int pause = pause(cast.weapon());
        Map<UUID, Integer> last = stabbed.computeIfAbsent(cast.player().getUniqueId(), id -> new HashMap<>());
        last.values().removeIf(hit -> tick - hit >= pause);
        return last.putIfAbsent(target.getUniqueId(), tick) == null;
    }

    @SuppressWarnings({"deprecation", "removal"}) // Nothing has replaced it in any version.
    private static double heldBack(EntityDamageByEntityEvent event) {
        return Math.max(0, -event.getDamage(DamageModifier.ARMOR));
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

    private void affect(Cast cast, LivingEntity target, Hit hit) {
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
                + hit.dealt() * params.number("lifesteal-percent", 0) / 100), params.number("max-absorption", 0), SHIELD_TICKS);
        potion(player, PotionEffectType.REGENERATION, params.ticks("regeneration", 0), 1);
        if (combat.canTarget(player, target)) {
            condition(params, player, target);
            hurt(cast, params, target, hit);
            combo(cast, params, target);
            mark(cast, params, target, hit);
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
    private void hurt(Cast cast, Params params, LivingEntity target, Hit hit) {
        Player player = cast.player();
        double extra = platform.isUndead(target)
                ? params.number("undead-damage", 0) : 0;
        if (target.getHealth() < target.getMaxHealth() * params.number("execute-percent", 0) / 100) {
            extra += params.number("execute-damage", 0);
            cast.effects().cross(cast.weapon(), Cast.middle(target), player.getLocation().getDirection(), 1.1);
        }
        double rush = Math.min(params.number("max-speed-damage", 6), params.number("speed-damage", 0) * hit.speed());
        if (combat.pierce(player, target, rush) && rush > 2) {
            cast.effects().sonic(cast.weapon(), Cast.middle(target), hit.direction(), 0.5 + rush / 4);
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

    /** The first hit leaves a mark. The next one on the same target also deals what the armor held back. */
    private void mark(Cast cast, Params params, LivingEntity target, Hit hit) {
        int ticks = params.ticks("mark", 0);
        if (ticks <= 0) {
            return;
        }
        Player player = cast.player();
        UUID id = target.getUniqueId();
        Map<UUID, Integer> marked = marks.computeIfAbsent(player.getUniqueId(), key -> new HashMap<>());
        marked.values().removeIf(end -> end < tick);
        if (marked.remove(id) == null) {
            Integer end = tick + ticks;
            marked.put(id, end);
            Vector way = hit.direction().clone().setY(0);
            Vector facing = way.lengthSquared() < 0.01 ? new Vector(0, 0, 1) : way.normalize();
            // Shown above the head until it is used.
            timeline.repeat(player, 0, 4, ticks / 4, step -> {
                if (!target.isValid() || !end.equals(marked.get(id))) {
                    return false;
                }
                cast.visuals().draw(cast.weapon(), target.getLocation().add(0, target.getHeight() + 0.7, 0),
                        Shapes.crescent(facing, 0.4, 14), 0.9, step % 3 == 0 ? 7 : 0);
                return true;
            }, () -> { });
            return;
        }
        if (combat.pierce(player, target, hit.heldBack() + params.number("mark-damage", 0))) {
            Location middle = Cast.middle(target);
            cast.effects().sonic(cast.weapon(), middle, hit.direction(), 1.6);
            cast.visuals().draw(cast.weapon(), middle.clone().subtract(hit.direction().clone().multiply(1.5)),
                    Shapes.line(new Vector(), hit.direction().clone().multiply(3.5), 0.15), 1.7, 4);
            cast.effects().nova(cast.weapon(), middle, 1);
        }
    }

    /** What a stab sends on behind its target. Nobody is hit twice by the same stab. */
    private void lance(Cast cast, LivingEntity target, Vector way) {
        AttackSpec attack = cast.weapon().attack();
        if (attack == null || attack.params().number("lance-damage", 0) <= 0) {
            return;
        }
        Player player = cast.player();
        Stab running = stabs.get(player.getUniqueId());
        if (running != null && running.tick() == tick) {
            running.targets().add(target.getUniqueId());
            return;
        }
        Stab stab = new Stab(tick, new HashSet<>(Set.of(target.getUniqueId())));
        stabs.put(player.getUniqueId(), stab);
        Location from = Cast.middle(target);
        timeline.later(player, 1, () -> {
            double length = attack.params().number("lance-length", 6);
            double reached = 0;
            while (reached < length && !platform.isSolid(from.clone().add(way.clone().multiply(reached + 1)))) {
                reached++;
                for (LivingEntity other : combat.around(player, from.clone().add(way.clone().multiply(reached)), 1)) {
                    if (stab.targets().add(other.getUniqueId())
                            && combat.hit(player, other, attack.params().number("lance-damage", 0))) {
                        combat.push(other, way.clone().setY(0).lengthSquared() < 0.01
                                ? SharedMoves.flatDirection(player) : way, 0.5);
                        cast.burst(Cast.middle(other), 0.3);
                    }
                }
            }
            cast.effects().gust(cast.weapon(), from, way, reached);
        });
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
