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
import java.util.function.Consumer;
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
import org.bukkit.event.player.PlayerAnimationEvent;
import org.bukkit.event.player.PlayerAnimationType;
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
    /**
     * The left blade follows after this many ticks at least. Minecraft ignores a swing until the one before is half
     * over, and that is the case in the fifth tick after the hit.
     */
    private static final int LEFT_TICKS = 5;
    /** With Mining Fatigue or a bad connection it takes a little longer, so the arm tries it in so many ticks. */
    private static final int LEFT_TRIES = 3;
    /** So far it reaches, as the first one may have pushed the target away. */
    private static final double LEFT_REACH = 6;

    /** The cosine of the angle from which on the player is behind the target and not beside it. */
    private static final double BACK = -0.35;

    /** Hits in a row on the same target. */
    private record Combo(UUID target, int hits, long nanos) {

        private static int next(Combo last, LivingEntity target) {
            return last != null && last.target().equals(target.getUniqueId())
                    && System.nanoTime() - last.nanos() < COMBO_NANOS ? last.hits() + 1 : 1;
        }
    }

    /** What the hits of a player have left on a target, until the tick. */
    private record Wounds(int count, int end) {
    }

    /**
     * What an ability adds to every hit with the same weapon, until the tick.
     *
     * @param swing gets to know about every charged swing, with whom it has hit or {@code null}
     */
    private record Edge(String weapon, int end, double damage, Consumer<LivingEntity> swing) {
    }

    /**
     * What can only be known at the moment of the hit.
     *
     * @param behind    whether the player stood behind the target
     * @param dealt     damage that reached the target
     * @param heldBack  damage that its armor kept away
     * @param speed     of the player, in blocks per second
     * @param direction where the player looked
     */
    private record Hit(double dealt, double heldBack, double speed, Vector direction, boolean behind) {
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
    private final Map<UUID, Map<UUID, Wounds>> wounds = new HashMap<>();
    private final Map<UUID, Edge> edges = new HashMap<>();
    /** Swings of a pair that hit nothing, until it is known which arm it was. */
    private final Map<UUID, Cast> swings = new HashMap<>();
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
        List.of(combos, ways, stabs, stabbed, shown, marks, wounds, edges, swings).forEach(map -> map.remove(id));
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
        if (cast.weapon().pair()) {
            cast.effects().slash(cast.weapon().blade(false), cast.player(), false);
            return;
        }
        mirrored = !mirrored;
        cast.effects().slash(cast.weapon(), cast.player(), mirrored);
    }

    /** A swing that hits nothing still looks like the weapon. */
    @EventHandler(priority = EventPriority.MONITOR)
    public void onSwing(PlayerInteractEvent event) {
        if (event.getAction() == Action.LEFT_CLICK_AIR) {
            Cast cast = charged(event.getPlayer(), event.getItem());
            if (cast != null && cast.weapon().pair()) {
                swings.put(event.getPlayer().getUniqueId(), cast);
            } else if (cast != null) {
                slash(cast);
                swung(cast, null);
            }
        }
    }

    /**
     * Follows directly after {@link #onSwing}. When the plugin swings the left arm, the client reports that as a swing
     * of its own. It must not count: the next hit would have to charge from the beginning again.
     */
    @EventHandler(priority = EventPriority.HIGHEST, ignoreCancelled = true)
    public void onArm(PlayerAnimationEvent event) {
        Player player = event.getPlayer();
        Cast cast = swings.remove(player.getUniqueId());
        if (event.getAnimationType() == PlayerAnimationType.OFF_ARM_SWING) {
            if (WeaponItems.pairOf(player.getInventory().getItemInOffHand()) != null) {
                event.setCancelled(true);
            }
        } else if (cast != null) {
            slash(cast);
            strikeLeft(cast, null);
        }
    }

    /**
     * The left blade of a pair follows the right one by itself.
     *
     * @param target what the right one has hit, or {@code null}
     */
    private void strikeLeft(Cast cast, LivingEntity target) {
        if (!cast.weapon().pair() || !cast.holdsPair()) {
            return;
        }
        Player player = cast.player();
        AttackSpec attack = cast.weapon().attack();
        double damage = attack == null ? 0 : attack.params().number("left-damage", 0);
        int delay = Math.max(LEFT_TICKS, attack == null ? 0 : attack.params().ticks("left-delay", 0));
        if (target != null && !(target instanceof Player) && combat.canTarget(player, target)) {
            // No enderman teleports away between the two blades. The ender pearl of a player would be lost.
            combat.tether(target, delay + 1);
        }
        timeline.repeat(player, delay, 1, LEFT_TRIES, attempt -> {
            if (!cast.holdsPair()) {
                return false;
            }
            player.swingOffHand();
            if (attempt > 0) {
                return true;
            }
            Weapon left = cast.weapon().blade(true);
            cast.effects().slash(left, player, true);
            cast.visuals().sound(player.getLocation(), "minecraft:entity.player.attack.sweep", 0.5f, 1.6f);
            if (target != null && Combat.isWithin(target, player.getLocation(), LEFT_REACH)
                    && combat.strike(player, target, damage)) {
                cast.visuals().draw(left, Cast.middle(target), Shapes.sphere(0.5 + target.getWidth() / 2, 16), 1.3, 4);
            }
            return true;
        }, () -> { });
    }

    /** The weapon of a charged hit or a fully drawn arrow, or {@code null} for everything else. */
    private Cast attacking(EntityDamageByEntityEvent event) {
        if (!(event.getEntity() instanceof LivingEntity) || combat.isAbilityRunning()
                || combat.isEnchantmentRunning()) {
            return null;
        }
        if (event.getDamager() instanceof Player player && event.getCause() == DamageCause.ENTITY_ATTACK) {
            return charged(player, player.getInventory().getItemInMainHand());
        }
        return event.getDamager() instanceof AbstractArrow arrow && arrow.getShooter() instanceof Player player
                ? casts.apply(player, arrow.getPersistentDataContainer().get(PLAIN, PersistentDataType.STRING)) : null;
    }

    /**
     * Makes the hit itself stronger, so that armor only works once against all of it. Before BurEnchant, whose
     * enchantments then see the whole hit.
     */
    @EventHandler(priority = EventPriority.NORMAL, ignoreCancelled = true)
    public void onBlow(EntityDamageByEntityEvent event) {
        Cast cast = attacking(event);
        if (cast == null || cast.weapon().attack() == null) {
            return;
        }
        LivingEntity target = (LivingEntity) event.getEntity();
        if (!isSameStab(cast, target) && combat.canTarget(cast.player(), target)) {
            double more = strength(cast, cast.weapon().attack().params(), target);
            if (more > 0) {
                event.setDamage(event.getDamage() + more);
            }
        }
    }

    /** What the state of the target, of the player and of the fight adds to a hit. */
    private double strength(Cast cast, Params params, LivingEntity target) {
        Player player = cast.player();
        double more = edge(cast) + (platform.isUndead(target) ? params.number("undead-damage", 0) : 0);
        if (isWeak(params, target)) {
            more += params.number("execute-damage", 0);
        }
        if (target.getFireTicks() > 0) {
            more += params.number("burning-damage", 0);
        }
        if (target.getFreezeTicks() > 0) {
            more += params.number("frozen-damage", 0);
        }
        if (target.hasPotionEffect(PotionEffectType.POISON)) {
            more += params.number("poisoned-damage", 0);
        }
        more += params.number("low-health-damage", 0) * (1 - Combat.healthPercent(player) / 100);
        more += params.number("wound-damage", 0) * wounds(player, target);
        double crowd = params.number("crowd-damage", 0);
        if (crowd > 0) {
            double most = params.number("max-crowd-damage", 12);
            // The target itself is one of them.
            more += Math.min(most, crowd * Math.max(1, combat.around(player, Cast.middle(target),
                    params.number("splash-radius", 2), (int) Math.ceil(most / crowd)).size()));
        }
        if (Combo.next(combos.get(player.getUniqueId()), target) >= params.integer("combo", 3)) {
            more += params.number("combo-damage", 0);
        }
        if (marks.getOrDefault(player.getUniqueId(), Map.of()).getOrDefault(target.getUniqueId(), tick) > tick) {
            more += params.number("mark-damage", 0);
        }
        double behind = params.number("behind-damage", 0);
        if (behind > 0 && isBehind(player, target)) {
            more += behind;
        }
        return more + rush(params, speed(player));
    }

    /** Whether the target turns its back on the player. Looking up or down does not matter. */
    private static boolean isBehind(Player player, LivingEntity target) {
        Location place = target.getLocation();
        Vector way = player.getLocation().toVector().subtract(place.toVector()).setY(0);
        double yaw = Math.toRadians(place.getYaw());
        return way.lengthSquared() > 0.01
                && way.normalize().dot(new Vector(-Math.sin(yaw), 0, Math.cos(yaw))) < BACK;
    }

    /**
     * Makes every hit with this weapon stronger for a while, also those of its second blade.
     *
     * @param swing is called for every charged swing, with whom it has hit or {@code null}
     */
    void sharpen(Cast cast, int ticks, double damage, Consumer<LivingEntity> swing) {
        if (ticks <= 0) {
            return;
        }
        Player player = cast.player();
        Edge edge = new Edge(cast.weapon().key(), tick + ticks, damage, swing);
        edges.put(player.getUniqueId(), edge);
        timeline.repeat(player, 0, 6, Math.max(1, ticks / 6), step -> {
            if (edges.get(player.getUniqueId()) != edge) {
                return false;
            }
            if (cast.weapon().key().equals(WeaponItems.key(player.getInventory().getItemInMainHand()))) {
                // Two small moons that go around the player.
                cast.visuals().draw(cast.weapon(), cast.body(),
                        Shapes.arc(0.9, step * 0.9, step * 0.9 + 0.9, 5), 1.2, 0);
                cast.visuals().draw(cast.weapon(), cast.body(),
                        Shapes.arc(0.9, step * 0.9 + Math.PI, step * 0.9 + Math.PI + 0.9, 5), 1.2, 0);
            }
            return true;
        }, () -> { });
    }

    /** What makes the weapon stronger right now, or {@code null}. */
    private Edge sharpened(Cast cast) {
        Edge edge = edges.get(cast.player().getUniqueId());
        return edge != null && edge.end() > tick && edge.weapon().equals(cast.weapon().key()) ? edge : null;
    }

    boolean isSharp(Cast cast) {
        return sharpened(cast) != null;
    }

    private double edge(Cast cast) {
        Edge edge = sharpened(cast);
        return edge == null ? 0 : edge.damage();
    }

    private void swung(Cast cast, LivingEntity struck) {
        Edge edge = sharpened(cast);
        if (edge != null) {
            edge.swing().accept(struck);
        }
    }

    private static double rush(Params params, double speed) {
        return Math.min(params.number("max-speed-damage", 6), params.number("speed-damage", 0) * speed);
    }

    private static boolean isWeak(Params params, LivingEntity target) {
        return Combat.healthPercent(target) < params.number("execute-percent", 0);
    }

    @EventHandler(priority = EventPriority.MONITOR, ignoreCancelled = true)
    public void onHit(EntityDamageByEntityEvent event) {
        Cast cast = attacking(event);
        if (cast != null && event.getDamager() instanceof Player) {
            slash(cast);
            swung(cast, (LivingEntity) event.getEntity());
        }
        if (cast == null || !(event.getEntity() instanceof LivingEntity target) || cast.weapon().type() == WeaponType.SPEAR && !countsAsStab(cast, target)) {
            return;
        }
        Cast attack = cast;
        Hit hit = new Hit(event.getFinalDamage(), heldBack(event), speed(cast.player()),
                cast.player().getEyeLocation().getDirection(), isBehind(cast.player(), target));
        // Later, so that this hit is finished first.
        timeline.later(cast.player(), 1, () -> affect(attack, target, hit));
        if (event.getDamager() instanceof Player) {
            strikeLeft(attack, target);
        }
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

    /** Whether a spear only touches the target again. */
    private boolean isSameStab(Cast cast, LivingEntity target) {
        Integer last = cast.weapon().type() != WeaponType.SPEAR ? null
                : stabbed.getOrDefault(cast.player().getUniqueId(), Map.of()).get(target.getUniqueId());
        return last != null && tick - last < pause(cast.weapon());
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
            wound(cast, params, target);
            mark(cast, params, target, hit);
        }
        // These also work when the hit killed its target.
        splash(cast, params, target, middle);
        secondSweep(cast, params, target, middle);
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
        combat.numb(target, params.ticks("numb", 0), params.integer("numb-level", 1));
        combat.denyHealing(target, params.ticks("no-heal", 0));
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

    private void hurt(Cast cast, Params params, LivingEntity target, Hit hit) {
        Player player = cast.player();
        if (isWeak(params, target)) {
            cast.effects().cross(cast.weapon(), Cast.middle(target), player.getLocation().getDirection(), 1.1);
        }
        if (hit.behind() && params.number("behind-damage", 0) > 0) {
            cast.effects().cross(cast.weapon(), Cast.middle(target), hit.direction(), 1.4);
            cast.visuals().sound(target.getLocation(), "minecraft:entity.player.attack.crit", 1, 0.6f);
        }
        double rush = rush(params, hit.speed());
        if (rush > 2) {
            cast.effects().sonic(cast.weapon(), Cast.middle(target), hit.direction(), 0.5 + rush / 4);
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
        double second = params.number("delayed-damage", 0);
        follow(cast, params, target, second <= 0 ? 0 : second + edge(cast), false, () -> { });
        // The thicker the armor, the louder the echo.
        double louder = hit.heldBack() * params.number("echo-percent", 0) / 100;
        follow(cast, params, target, params.number("echo-damage", 0) + louder, true, () -> {
            if (louder > 1) {
                cast.effects().sonic(cast.weapon(), Cast.middle(target), hit.direction(),
                        Math.min(2.2, 0.7 + louder / 5));
            }
        });
    }

    /**
     * Something that follows the hit a moment later.
     *
     * @param magic   whether it ignores armor, as only an echo does
     * @param onHurt  what else can be seen then
     */
    private void follow(Cast cast, Params params, LivingEntity target, double damage, boolean magic, Runnable onHurt) {
        if (damage <= 0) {
            return;
        }
        Player player = cast.player();
        timeline.later(player, params.ticks("delay", 0.4), () -> {
            // A weapon that pulls must not push the target away again, and a second blade not out of reach.
            boolean steady = params.number("pull", 0) > 0 || cast.weapon().type() == WeaponType.SCYTHE;
            boolean hurt = !steady ? combat.hit(player, target, damage, magic)
                    : magic ? combat.pierce(player, target, damage) : combat.strike(player, target, damage);
            if (hurt) {
                cast.visuals().draw(cast.weapon(), Cast.middle(target), Shapes.circle(0.9, 18, 0), 1.2, 4);
                onHurt.run();
            }
        });
    }

    /** Counts the hits in a row. The last one was stronger, see {@link #strength}. */
    private void combo(Cast cast, Params params, LivingEntity target) {
        double damage = params.number("combo-damage", 0);
        if (damage <= 0) {
            return;
        }
        UUID player = cast.player().getUniqueId();
        int needed = Math.max(1, params.integer("combo", 3));
        int hits = Combo.next(combos.get(player), target);
        // A circle around the target fills up, as a hand goes around a clock.
        cast.visuals().draw(cast.weapon(), Cast.middle(target), Shapes.arc(0.7 + target.getWidth() / 2, 0,
                2 * Math.PI * Math.min(1, (double) hits / needed), 8 * Math.min(hits, needed)), 1.4, 0);
        if (hits < needed) {
            combos.put(player, new Combo(target.getUniqueId(), hits, System.nanoTime()));
            return;
        }
        combos.remove(player);
        Combat.heal(cast.player(), params.number("combo-heal", 0));
        cast.effects().cross(cast.weapon(), Cast.middle(target), cast.player().getLocation().getDirection(), 1.4);
        cast.effects().nova(cast.weapon(), Cast.middle(target), 1.4);
    }

    private int wounds(Player player, LivingEntity target) {
        Wounds left = wounds.getOrDefault(player.getUniqueId(), Map.of()).get(target.getUniqueId());
        return left == null || left.end() < tick ? 0 : left.count();
    }

    /** Every hit leaves a wound, which makes the next ones stronger. */
    private void wound(Cast cast, Params params, LivingEntity target) {
        int most = params.integer("wounds", 0);
        if (most <= 0) {
            return;
        }
        Player player = cast.player();
        int count = Math.min(most, wounds(player, target) + 1);
        Map<UUID, Wounds> left = wounds.computeIfAbsent(player.getUniqueId(), id -> new HashMap<>());
        left.values().removeIf(wound -> wound.end() < tick);
        left.put(target.getUniqueId(), new Wounds(count, tick + params.ticks("wound-time", 6)));
        // One thorn for every wound, all around the target.
        Location middle = Cast.middle(target);
        for (int i = 0; i < count; i++) {
            double angle = 2 * Math.PI * i / count;
            Vector way = new Vector(Math.cos(angle), 0.35, Math.sin(angle));
            cast.visuals().draw(cast.weapon(), middle.clone().add(way.clone().multiply(target.getWidth() / 2)),
                    Shapes.line(new Vector(), way.multiply(0.8), 0.16), 1.1, 0);
        }
    }

    /** The first hit leaves a mark. The next one on the same target was stronger, see {@link #strength}. */
    private void mark(Cast cast, Params params, LivingEntity target, Hit hit) {
        int ticks = params.ticks("mark", 0);
        if (ticks <= 0) {
            return;
        }
        Integer used = marks.getOrDefault(cast.player().getUniqueId(), Map.of()).get(target.getUniqueId());
        if (used == null || used < tick) {
            leaveMark(cast, target, ticks);
            return;
        }
        marks.get(cast.player().getUniqueId()).remove(target.getUniqueId());
        Location middle = Cast.middle(target);
        cast.effects().sonic(cast.weapon(), middle, hit.direction(), 1.6);
        cast.visuals().draw(cast.weapon(), middle.clone().subtract(hit.direction().clone().multiply(1.5)),
                Shapes.line(new Vector(), hit.direction().clone().multiply(3.5), 0.15), 1.7, 4);
        cast.effects().nova(cast.weapon(), middle, 1);
    }

    /** Also for abilities. The next hit of the player on this target is stronger, if the weapon has a use for it. */
    void leaveMark(Cast cast, LivingEntity target, int ticks) {
        if (ticks <= 0) {
            return;
        }
        Player player = cast.player();
        UUID id = target.getUniqueId();
        Map<UUID, Integer> marked = marks.computeIfAbsent(player.getUniqueId(), key -> new HashMap<>());
        marked.values().removeIf(end -> end < tick);
        Integer end = tick + ticks;
        marked.put(id, end);
        Vector facing = SharedMoves.flatDirection(player);
        // Shown above the head until it is used.
        timeline.repeat(player, 0, 4, Math.max(1, ticks / 4), step -> {
            if (!target.isValid() || !end.equals(marked.get(id))) {
                return false;
            }
            cast.visuals().draw(cast.weapon(), target.getLocation().add(0, target.getHeight() + 0.7, 0),
                    Shapes.crescent(facing, 0.4, 14), 0.9, step % 3 == 0 ? 7 : 0);
            return true;
        }, () -> { });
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
        cast.effects().ripple(cast.weapon(), center.clone().subtract(0, target.getHeight() / 2, 0), radius);
        for (LivingEntity other : others(cast, target, center, radius)) {
            if (combat.hit(cast.player(), other, damage)) {
                if (params.ticks("burn", 0) > 0) {
                    combat.ignite(other, params.ticks("burn", 0));
                }
                potion(other, PotionEffectType.POISON, params.ticks("poison", 0), params.integer("poison-level", 1));
                combat.pull(other, center, params.number("pull", 0));
            }
        }
    }

    /** The second blade of a double scythe goes around as well, also when the first one has killed its target. */
    private void secondSweep(Cast cast, Params params, LivingEntity target, Location center) {
        double damage = params.number("delayed-splash-damage", 0);
        if (damage <= 0) {
            return;
        }
        Player player = cast.player();
        timeline.later(player, params.ticks("delay", 0.4), () -> {
            mirrored = !mirrored;
            cast.effects().slash(cast.weapon(), player, mirrored);
            cast.visuals().sound(player.getLocation(), "minecraft:entity.player.attack.sweep", 0.5f, 0.7f);
            for (LivingEntity other : others(cast, target, center, params.number("splash-radius", 2))) {
                combat.strike(player, other, damage);
            }
        });
    }

    private void chain(Cast cast, Params params, LivingEntity target, Location from) {
        double damage = params.number("chain-damage", 0);
        if (damage <= 0) {
            return;
        }
        cast.effects().spark(cast.weapon(), from.clone().add(0, 4, 0), from, 0.5);
        if (combat.canTarget(cast.player(), target)) {
            combat.hit(cast.player(), target, damage);
        }
        others(cast, target, from, params.number("chain-radius", 4)).stream()
                .limit(params.integer("chain-targets", 2)).forEach(other -> {
                    if (combat.hit(cast.player(), other, damage)) {
                        cast.effects().spark(cast.weapon(), from, Cast.middle(other), 0.3);
                    }
                });
    }

    private List<LivingEntity> others(Cast cast, LivingEntity target, Location center, double radius) {
        return combat.around(cast.player(), center, radius).stream().filter(other -> !other.equals(target)).toList();
    }
}
