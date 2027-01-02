package io.github.azenenen.akashic.ability;

import io.github.azenenen.akashic.core.Platform;
import java.util.ArrayList;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.UUID;
import java.util.function.IntFunction;
import org.bukkit.Location;
import org.bukkit.Material;
import org.bukkit.entity.LivingEntity;
import org.bukkit.entity.Player;
import org.bukkit.inventory.ItemStack;
import org.bukkit.potion.PotionEffect;
import org.bukkit.potion.PotionEffectType;
import org.bukkit.util.Vector;
import org.joml.Quaternionf;
import org.joml.Vector3f;

/**
 * The ability of Eclipse Twinblade. Sun and moon dance with both blades, meet above the player and fall down together,
 * and their shadow stays in the blades. The numbers here only apply when weapons.yml leaves them out.
 */
final class EclipseAbility {

    /** How high above the player sun and moon meet, if there is room. */
    private static final double HEIGHT = 6;
    private static final double LOWEST = 3;
    /** So long everybody rises before they hang in the air. */
    private static final int LIFT_TICKS = 6;
    /** So long the black sun falls. */
    private static final int FALL_TICKS = 6;
    /** More targets than this are hurt in the same way, but not shown with a beam and a blade of their own. */
    private static final int SHOWN = 5;
    /** Blocks that a crescent flies in one tick. */
    private static final double CRESCENT_SPEED = 1.5;

    private final Combat combat;
    private final Timeline timeline;
    private final Platform platform;
    private final SharedMoves moves;
    private final BasicAttacks basic;
    private boolean mirrored;

    EclipseAbility(Combat combat, Timeline timeline, Platform platform, SharedMoves moves, BasicAttacks basic) {
        this.combat = combat;
        this.timeline = timeline;
        this.platform = platform;
        this.moves = moves;
        this.basic = basic;
    }

    Map<String, ActiveAbility> all() {
        return Map.of("eclipse_waltz", this::waltz);
    }

    /** Sun and moon rise around the player and draw everybody in, while both blades cut them by turns. */
    private String waltz(Cast cast) {
        Player player = cast.player();
        double radius = cast.number("radius", 6);
        int duration = Math.max(10, cast.ticks("duration", 2));
        int interval = Math.max(2, cast.ticks("interval", 0.25));
        int totality = Math.clamp(cast.ticks("totality", 1.5), LIFT_TICKS + FALL_TICKS + 2, 60);
        ItemStack blade = moves.held(player);
        cast.useSound();
        player.addPotionEffect(new PotionEffect(PotionEffectType.SPEED, duration + totality,
                Math.max(0, cast.params().integer("speed-level", 2) - 1)));
        cast.effects().darken(player.getLocation(), cast.number("sky-range", 48), duration + totality);
        dance(cast, blade, radius, duration);
        timeline.repeat(player, 0, 1, duration, step -> {
            double turn = step * 0.275;
            for (int i = 0; i < 2; i++) {
                cast.visuals().draw(cast.weapon(), cast.body(),
                        Shapes.arc(radius * 0.95, turn + i * Math.PI - 1.1, turn + i * Math.PI, 12), 1.5, 4);
            }
            if (step % 5 == 0) {
                cast.effects().rune(cast.weapon(), player.getLocation(), radius, 8, step * 0.05);
            }
            if (step % interval == 0) {
                cut(cast, radius, interval, step / interval % 2 == 0);
            }
            return true;
        }, () -> totality(cast, blade, totality));
        return null;
    }

    /** @param sun whether it is the blade of the sun, which burns. That of the moon heals the player. */
    private void cut(Cast cast, double radius, int interval, boolean sun) {
        Player player = cast.player();
        boolean hurt = false;
        for (LivingEntity target : combat.around(player, cast.body(), radius)) {
            // The many cuts must not push anybody out of the dance.
            if (!combat.strike(player, target, cast.number("damage", 6))) {
                continue;
            }
            hurt = true;
            combat.tether(target, interval + 2);
            if (!Combat.isWithin(target, player.getLocation(), 2.5)) {
                combat.pull(target, player.getLocation(), cast.number("pull", 0.35));
            }
            if (sun) {
                combat.ignite(target, cast.ticks("burn", 3));
            }
            cast.impactSound(target.getLocation());
            cast.burst(Cast.middle(target), 0.3);
        }
        if (hurt && !sun) {
            Combat.heal(player, cast.number("heal", 1));
        }
    }

    /** What can be seen of the dance: two blades outside, two inside, and sun and moon, which meet at the end. */
    private void dance(Cast cast, ItemStack blade, double radius, int duration) {
        Player player = cast.player();
        Props props = cast.effects().props();
        for (int i = 0; i < 4; i++) {
            boolean outside = i < 2;
            double offset = i * Math.PI;
            double far = radius * (outside ? 0.75 : 0.35);
            double speed = outside ? 0.55 : -0.7;
            props.whirl(blade, outside ? 3.2f : 2, Props.flat(i % 2 == 0 ? 0.2 : -0.2), outside ? 1.7f : -1.7f,
                    duration, step -> isGone(player) ? null : cast.body().add(orbit(far, offset + step * speed)));
        }
        double height = room(player.getLocation());
        int steps = duration / 2;
        for (int i = 0; i < 2; i++) {
            double offset = i * Math.PI;
            IntFunction<Location> place = step -> {
                double share = Math.min(1, (double) step / steps);
                double far = share < 0.5 ? 3.2 : 3.2 * (1 - share) * 2;
                return isGone(player) ? null : player.getLocation().add(orbit(far, offset + step * 0.3))
                        .add(0, 2.4 + (height - 2.4) * share * share, 0);
            };
            // They stay until the black sun has grown around them.
            props.orb(i == 0 ? List.of(Material.SHROOMLIGHT, Material.ORANGE_STAINED_GLASS)
                            : List.of(Material.CRYING_OBSIDIAN, Material.PURPLE_STAINED_GLASS),
                    1.2f, duration + 6, step -> 2, place);
        }
    }

    private static boolean isGone(Player player) {
        return !player.isOnline() || player.isDead();
    }

    private static Vector orbit(double radius, double angle) {
        return new Vector(Math.cos(angle) * radius, 0, Math.sin(angle) * radius);
    }

    /** How high the sun can be without being inside a ceiling. */
    private double room(Location ground) {
        double height = LOWEST;
        while (height < HEIGHT && !platform.isSolid(ground.clone().add(0, height + 2, 0))) {
            height += 0.5;
        }
        return height;
    }

    /** The moon covers the sun. Everybody below hangs in its light without being able to move, until it falls. */
    private void totality(Cast cast, ItemStack blade, int ticks) {
        Player player = cast.player();
        Location center = player.getLocation();
        double height = room(center);
        Location sun = center.clone().add(0, height, 0);
        List<LivingEntity> lifted = new ArrayList<>();
        for (LivingEntity target : combat.around(player, cast.body(), cast.number("eclipse-radius", 8))) {
            // Whether this hit goes through decides if the target may be held.
            if (combat.strike(player, target, cast.number("beam-damage", 10))) {
                lifted.add(target);
                combat.tether(target, ticks);
                combat.fling(target, center, 0, 0.5);
                // It takes a second until the darkness can be seen.
                target.addPotionEffect(new PotionEffect(PotionEffectType.DARKNESS, ticks + 20, 0, false, false));
                target.addPotionEffect(new PotionEffect(PotionEffectType.GLOWING, ticks, 0, false, false));
            }
        }
        cast.visuals().sound(sun, "minecraft:block.end_portal.spawn", 0.7f, 1.4f);
        cast.visuals().sound(sun, "minecraft:entity.warden.heartbeat", 2, 0.5f);
        blackSun(cast, center, height, ticks);
        timeline.later(player, LIFT_TICKS, () -> hang(cast, blade, sun, lifted, ticks - LIFT_TICKS));
        int beams = Math.max(1, cast.params().integer("beams", 3));
        int pause = Math.max(1, (ticks - FALL_TICKS) / beams);
        // The first one has lifted them.
        for (int beam = 1; beam < beams; beam++) {
            timeline.later(player, beam * pause, () -> burn(cast, center, lifted));
        }
        timeline.later(player, ticks, () -> collapse(cast, center));
    }

    private void hang(Cast cast, ItemStack blade, Location sun, List<LivingEntity> lifted, int ticks) {
        int shown = 0;
        for (LivingEntity target : lifted) {
            if (!Combat.isStillNear(target, sun)) {
                continue;
            }
            // One tick less, so that the sun may throw everybody away when it hits the ground.
            combat.still(target, ticks - 1, 20);
            if (shown++ >= SHOWN) {
                continue;
            }
            Location middle = Cast.middle(target);
            Vector way = middle.toVector().subtract(sun.toVector());
            if (way.lengthSquared() > 1) {
                cast.effects().props().ray(sun, way.clone().normalize(), Material.OCHRE_FROGLIGHT, 0.16f,
                        (float) way.length(), ticks - FALL_TICKS);
            }
            cast.effects().props().whirl(blade, 2.2f, Props.flat(shown % 2 == 0 ? 0.35 : -0.35), 1.7f, ticks - 2,
                    step -> target.isValid() ? Cast.middle(target) : null);
        }
    }

    private void burn(Cast cast, Location center, List<LivingEntity> lifted) {
        int shown = 0;
        for (LivingEntity target : lifted) {
            if (!Combat.isStillNear(target, center)
                    || !combat.strike(cast.player(), target, cast.number("beam-damage", 10)) || shown++ >= SHOWN) {
                continue;
            }
            cast.effects().cross(cast.weapon(), Cast.middle(target), new Vector(1, 0, 0), 1.2);
            cast.impactSound(target.getLocation());
        }
    }

    /** A black sun with a burning rim. Its rays go out shortly before it falls. */
    private static void blackSun(Cast cast, Location center, double height, int ticks) {
        Props props = cast.effects().props();
        Location sun = center.clone().add(0, height, 0);
        int still = ticks - FALL_TICKS;
        // Below a low ceiling everything is smaller.
        float size = (float) (height / HEIGHT);
        IntFunction<Location> place = step -> {
            double fallen = Math.clamp((step * 2.0 - still) / FALL_TICKS, 0, 1);
            return isGone(cast.player()) ? null : center.clone().add(0, height * (1 - fallen * fallen), 0);
        };
        // As long as it only turns, half as many steps are enough.
        props.orb(List.of(Material.BLACK_CONCRETE, Material.BLACK_STAINED_GLASS), 2.4f * size, ticks,
                step -> step * 2 < still - 2 ? 2 : 1, place);
        int parts = 12;
        double rim = 2.7 * size;
        float part = (float) (2 * rim * Math.sin(Math.PI / parts));
        for (int i = 0; i < parts; i++) {
            Vector from = orbit(rim, 2 * Math.PI * i / parts);
            Vector way = orbit(rim, 2 * Math.PI * (i + 1) / parts).subtract(from).normalize();
            props.ray(sun.clone().add(from), way, Material.SHROOMLIGHT, 0.2f, part, still);
        }
        int number = 0;
        for (Vector way : Shapes.sphere(1, 14)) {
            boolean large = number++ % 2 == 0;
            // The one that points straight down would be in front of the eyes of the player.
            if (way.getY() > -0.9) {
                props.ray(sun.clone().add(way.clone().multiply(1.5 * size)), way,
                        large ? Material.SHROOMLIGHT : Material.OCHRE_FROGLIGHT, large ? 0.18f : 0.12f,
                        (large ? 2.8f : 1.8f) * size, still);
            }
        }
        cast.effects().animate(3, Math.max(1, still / 3), step -> {
            cast.visuals().draw(cast.weapon(), sun, Shapes.circle(rim + step % 3 * 0.25, 26, step * 0.2), 1.9, 4);
            cast.visuals().draw(cast.weapon(), center.clone().add(0, 0.15, 0),
                    Shapes.circle(cast.number("eclipse-radius", 8), 44, -step * 0.15), 1.5, 0);
        });
    }

    /** The black sun hits the ground, and its shadow stays in both blades. */
    private void collapse(Cast cast, Location center) {
        double radius = cast.number("eclipse-radius", 8);
        Location middle = center.clone().add(0, 1, 0);
        moves.explode(cast, middle, radius, cast.number("eclipse-damage", 42),
                target -> combat.push(target, target.getLocation().toVector().subtract(center.toVector())
                        .add(new Vector(0.01, 0, 0)), cast.number("knockback", 0.7)));
        cast.visuals().sound(center, "minecraft:entity.warden.sonic_boom", 1.2f, 0.6f);
        cast.visuals().sound(center, "minecraft:entity.generic.explode", 1, 0.6f);
        cast.effects().nova(cast.weapon(), middle, radius);
        cast.effects().pillar(cast.weapon(), center, 9);
        cast.effects().shockwave(cast.weapon(), center, radius * 1.2);
        timeline.later(cast.player(), 5, () -> cast.effects().shockwave(cast.weapon(), center, radius * 1.5));
        int rays = 12;
        for (int i = 0; i < rays; i++) {
            Vector way = orbit(1, 2 * Math.PI * i / rays);
            cast.effects().props().ray(center.clone().add(way).add(0, 0.3, 0), way,
                    i % 2 == 0 ? Material.SHROOMLIGHT : Material.BLACK_CONCRETE, 0.35f, (float) radius - 1, 10);
        }
        moves.scatter(cast, center, 6, radius * 0.6,
                List.of(Material.BLACK_CONCRETE, Material.SHROOMLIGHT, Material.CRYING_OBSIDIAN));
        umbra(cast);
    }

    /** For a while both blades are stronger, and every swing sends out a crescent. */
    private void umbra(Cast cast) {
        Player player = cast.player();
        int ticks = cast.ticks("umbra", 10);
        basic.sharpen(cast, ticks, cast.number("umbra-damage", 8), struck -> crescent(cast, struck));
        for (int i = 0; i < 2; i++) {
            double offset = i * Math.PI;
            cast.effects().props().drifting(i == 0 ? Material.SHROOMLIGHT : Material.CRYING_OBSIDIAN,
                    new Vector3f(0.3f), new Quaternionf(), ticks, step -> isGone(player)
                            || !basic.isSharp(cast) ? null : cast.body().add(orbit(1.3, offset + step * 0.3)));
        }
    }

    /**
     * A crescent of light that flies on from a swing.
     *
     * @param struck whom the blade itself has hit, or {@code null}. The crescent flies past them.
     */
    private void crescent(Cast cast, LivingEntity struck) {
        double damage = cast.number("crescent-damage", 12);
        int steps = (int) Math.ceil(cast.number("crescent-range", 10) / CRESCENT_SPEED);
        if (damage <= 0 || steps <= 0) {
            return;
        }
        Player player = cast.player();
        Vector way = player.getEyeLocation().getDirection();
        Location start = player.getEyeLocation().subtract(0, 0.4, 0);
        mirrored = !mirrored;
        double tilt = mirrored ? 0.5 : -0.5;
        Vector side = Effects.sideOf(way);
        Vector across = side.clone().multiply(Math.cos(tilt))
                .add(side.clone().crossProduct(way).normalize().multiply(Math.sin(tilt)));
        List<Vector> edge = Shapes.slash(way, across, 1.9, 1.2, 15);
        List<Vector> back = Shapes.slash(way, across, 1.5, 0.9, 9);
        Set<UUID> reached = new HashSet<>();
        if (struck != null) {
            reached.add(struck.getUniqueId());
        }
        cast.visuals().sound(start, "minecraft:item.trident.riptide_1", 0.5f, 1.7f);
        timeline.repeat(player, 0, 1, steps, step -> {
            Location front = start.clone().add(way.clone().multiply(CRESCENT_SPEED * (step + 1)));
            if (platform.isSolid(front)) {
                return false;
            }
            Location origin = front.clone().subtract(way.clone().multiply(1.5));
            cast.visuals().draw(cast.weapon(), origin, edge, 1.6, 5);
            cast.visuals().draw(cast.weapon(), origin, back, 1.1, 0);
            for (LivingEntity target : combat.around(player, front, 1.7)) {
                if (reached.add(target.getUniqueId()) && combat.strike(player, target, damage)) {
                    cast.burst(Cast.middle(target), 0.3);
                }
            }
            return true;
        }, () -> { });
    }
}
