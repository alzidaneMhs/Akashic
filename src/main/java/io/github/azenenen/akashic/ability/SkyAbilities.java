package io.github.azenenen.akashic.ability;

import io.github.azenenen.akashic.core.Platform;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.HashSet;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.UUID;
import java.util.function.IntFunction;
import org.bukkit.Location;
import org.bukkit.Material;
import org.bukkit.entity.LivingEntity;
import org.bukkit.entity.Player;
import org.bukkit.util.Vector;

/** The sun of Sunbreaker and the black hole of Astral Devourer. The numbers only apply when weapons.yml has none. */
final class SkyAbilities {

    /** Everybody is hurt, but only around this many something is shown, so that a crowd does not cost too much. */
    private static final int DECORATED = 4;
    /** Ticks the sun needs to fall. */
    private static final int SUN_FALL = 8;
    /** Ticks a star needs to fall. */
    private static final int STAR_FALL = 8;

    private final Combat combat;
    private final Timeline timeline;
    private final Platform platform;
    private final SharedMoves moves;

    SkyAbilities(Combat combat, Timeline timeline, Platform platform, SharedMoves moves) {
        this.combat = combat;
        this.timeline = timeline;
        this.platform = platform;
        this.moves = moves;
    }

    Map<String, ActiveAbility> all() {
        return Map.of("solar_burst", this::solarBurst, "event_horizon", this::eventHorizon);
    }

    /** What belongs to one sun. */
    private static final class Sun {
        /** Whom the player looked at last. */
        private LivingEntity aim;
        private Location place;
        private final Set<UUID> dazzled = new HashSet<>();
    }

    /** A sun rises above the player, goes along and burns enemies. In the end it falls on one of them. */
    private String solarBurst(Cast cast) {
        Player player = cast.player();
        double radius = cast.number("radius", 7);
        int interval = Math.max(2, cast.ticks("interval", 0.5));
        int ticks = Math.clamp(cast.params().integer("flares", 8), 1, 40) * interval + 1;
        Sun sun = new Sun();
        sun.place = cast.body();
        cast.useSound();
        cast.impactSound(cast.body());
        cast.burst(cast.body(), 1);
        cast.effects().shockwave(cast.weapon(), player.getLocation(), radius);
        cast.effects().nova(cast.weapon(), cast.body(), radius * 0.6);
        cast.effects().props().orb(List.of(Material.SHROOMLIGHT, Material.YELLOW_STAINED_GLASS,
                Material.ORANGE_STAINED_GLASS), 1.7f, ticks + SUN_FALL + 2, step ->
                player.isOnline() && !player.isDead() && sun.place != null ? sun.place.clone() : null);
        burn(cast, sun, cast.number("damage", 6));
        timeline.repeat(player, 1, 1, ticks, step -> {
            Location above = above(player);
            // A little behind, as if it floated, but not across half the world after a teleport.
            double share = sun.place.distanceSquared(above) > 100 ? 1 : 0.3;
            sun.place.add(above.toVector().subtract(sun.place.toVector()).multiply(share));
            if (step % 4 == 0) {
                corona(cast, sun.place, step);
                cast.effects().rune(cast.weapon(), player.getLocation(), radius, 8, step * 0.04);
            }
            if (step > 0 && step % interval == 0) {
                burn(cast, sun, cast.number("flare-damage", 2));
            }
            return true;
        }, () -> sunset(cast, sun));
        return null;
    }

    /** Where the sun hangs: lower when there is a ceiling. */
    private Location above(Player player) {
        Location place = player.getLocation().add(0, 2.4, 0);
        for (int i = 0; i < 4 && !platform.isSolid(place.clone().add(0, 1.2, 0)); i++) {
            place.add(0, 0.5, 0);
        }
        return place;
    }

    private static void corona(Cast cast, Location place, int step) {
        cast.visuals().draw(cast.weapon(), place, Shapes.sphere(1.5, 26), 1.3, 9);
        Vector tilt = new Vector(Math.cos(step * 0.05), 1.2, Math.sin(step * 0.05)).normalize();
        cast.visuals().draw(cast.weapon(), place, Shapes.ring(tilt, 2.3, 30, step * 0.1), 1.5, 10);
    }

    /** Hurts whom the player looks at and everybody near the player. */
    private void burn(Cast cast, Sun sun, double damage) {
        Player player = cast.player();
        LivingEntity looked = combat.lookedAt(player, cast.number("range", 20));
        if (looked != null) {
            sun.aim = looked;
        }
        Set<LivingEntity> targets = new LinkedHashSet<>();
        if (isInReach(cast, sun.aim)) {
            targets.add(sun.aim);
        }
        targets.addAll(combat.around(player, cast.body(), cast.number("radius", 7),
                cast.params().integer("max-targets", 6)));
        int shown = 0;
        for (LivingEntity target : targets) {
            // Whether this hit goes through decides if the target may be held and burned.
            if (!combat.strike(player, target, damage)) {
                continue;
            }
            combat.ignite(target, cast.ticks("burn", 4));
            if (sun.dazzled.add(target.getUniqueId())) {
                combat.bind(player, target, cast.ticks("stun", 1.5));
            }
            if (shown++ < DECORATED) {
                Location body = Cast.middle(target);
                cast.visuals().draw(cast.weapon(), sun.place, Shapes.line(new Vector(),
                        body.toVector().subtract(sun.place.toVector()), 0.3), 2, 6);
                cast.effects().nova(cast.weapon(), body, 1.1);
            }
        }
        if (shown > 0) {
            cast.visuals().sound(sun.place, "minecraft:entity.blaze.shoot", 0.7f, 1.4f);
        }
    }

    private boolean isInReach(Cast cast, LivingEntity target) {
        Player player = cast.player();
        return target != null && target.isValid() && target.getWorld() == player.getWorld()
                && target.getLocation().distance(player.getLocation()) <= cast.number("range", 20) + 2
                && combat.canTarget(player, target) && platform.isClear(cast.body(), target);
    }

    private void sunset(Cast cast, Sun sun) {
        Player player = cast.player();
        LivingEntity target = isInReach(cast, sun.aim) ? sun.aim
                : combat.around(player, cast.body(), cast.number("radius", 7), 1).stream().findFirst().orElse(null);
        Location from = sun.place.clone();
        Location[] ground = {target != null ? target.getLocation()
                : combat.aimedPoint(player, cast.number("range", 20))};
        cast.visuals().sound(from, "minecraft:entity.ender_dragon.flap", 1, 0.5f);
        timeline.repeat(player, 1, 1, SUN_FALL, step -> {
            if (target != null && Combat.isStillNear(target, ground[0])) {
                ground[0] = target.getLocation();
            }
            double share = (step + 1.0) / SUN_FALL;
            Vector way = ground[0].toVector().subtract(from.toVector());
            // First up, then down faster and faster.
            sun.place = from.clone().add(way.multiply(share * share)).add(0, Math.sin(share * Math.PI) * 2.5, 0);
            cast.visuals().draw(cast.weapon(), sun.place, Shapes.sphere(1.3, 22), 1.8, 5);
            return true;
        }, () -> {
            sun.place = null;
            supernova(cast, combat.ground(ground[0].add(0, 0.2, 0)));
        });
    }

    private void supernova(Cast cast, Location ground) {
        Player player = cast.player();
        double radius = cast.number("final-radius", 6);
        Location middle = ground.clone().add(0, 0.8, 0);
        cast.impactSound(middle);
        cast.burst(middle, radius / 3);
        cast.effects().nova(cast.weapon(), middle, radius);
        cast.effects().shockwave(cast.weapon(), ground, radius * 1.5);
        cast.effects().pillar(cast.weapon(), ground, 14);
        cast.effects().spikes(ground, radius * 0.7, Material.MAGMA_BLOCK, 0.5f, 2.2f, 26);
        moves.scatter(cast, ground, 12, radius, List.of(Material.MAGMA_BLOCK, Material.SHROOMLIGHT,
                Material.ORANGE_STAINED_GLASS));
        for (int i = 0; i < 5; i++) {
            double angle = 2 * Math.PI * i / 5;
            cast.effects().geyser(cast.weapon(), ground.clone().add(Math.cos(angle) * radius * 0.6, 0,
                    Math.sin(angle) * radius * 0.6), 5);
        }
        for (LivingEntity target : combat.around(player, middle, radius)) {
            if (combat.strike(player, target, cast.number("final-damage", 12))) {
                combat.ignite(target, cast.ticks("burn", 4));
                combat.bind(player, target, cast.ticks("final-stun", 1));
            }
        }
    }

    /** A black hole takes life from everybody near it, collapses, and then stars fall on those who are left. */
    private String eventHorizon(Cast cast) {
        Player player = cast.player();
        Location ground = combat.aimedPoint(player, cast.number("range", 20));
        Location middle = ground.clone().add(0, 1.3, 0);
        double radius = cast.number("radius", 7);
        int interval = Math.max(2, cast.ticks("interval", 0.5));
        int pulses = Math.max(1, cast.ticks("duration", 2.5) / interval);
        int ticks = pulses * interval;
        cast.useSound();
        hole(cast, ground, radius, ticks);
        // Whether the first hit went through decides if the target may be pulled.
        Map<UUID, Boolean> caught = new HashMap<>();
        timeline.repeat(player, 0, 1, ticks, step -> {
            if (step % 2 == 0 || step % interval == 0) {
                devour(cast, middle, radius, step, step % interval == 0, ticks - step, caught);
            }
            return true;
        }, () -> collapse(cast, ground, middle, radius));
        return null;
    }

    private void devour(Cast cast, Location middle, double radius, int step, boolean bites, int left,
                        Map<UUID, Boolean> caught) {
        Player player = cast.player();
        LivingEntity eaten = null;
        int shown = 0;
        for (LivingEntity target : combat.around(player, middle, radius)) {
            boolean isNew = !caught.containsKey(target.getUniqueId());
            if (bites || isNew) {
                boolean hit = combat.strike(player, target, cast.number("pull-damage", 1.5));
                caught.put(target.getUniqueId(), hit);
                if (hit) {
                    combat.tether(target, left + 5);
                    eaten = eaten == null ? target : eaten;
                    if (shown++ < DECORATED) {
                        Vector way = Cast.middle(target).toVector().subtract(middle.toVector());
                        cast.visuals().draw(cast.weapon(), middle, Shapes.arch(new Vector(), way, 0.8, 0.3), 1.3, 6);
                    }
                }
            }
            if (caught.get(target.getUniqueId())) {
                combat.pull(target, middle, cast.number("pull", 0.5));
            }
        }
        if (eaten != null && step % Math.max(2, cast.ticks("interval", 0.5)) == 0) {
            moves.flyHome(cast, middle, () -> Combat.heal(player, cast.number("heal", 0.75)));
        }
    }

    /** The hole, the disk around it, and light that runs into it. */
    private static void hole(Cast cast, Location ground, double radius, int ticks) {
        Location center = ground.clone().add(0, 2.4, 0);
        cast.effects().props().orb(List.of(Material.BLACK_CONCRETE, Material.BLACK_STAINED_GLASS,
                Material.PURPLE_STAINED_GLASS), 2, ticks + 2, step -> center);
        cast.effects().props().halo(Material.PEARLESCENT_FROGLIGHT, 2.8, 14, ticks + 2, 0, step -> center);
        cast.effects().props().halo(Material.CRYING_OBSIDIAN, 3.8, 12, ticks + 2, 0, step -> center);
        Vector tilt = new Vector(0.5, 1, 0.2).normalize();
        cast.effects().animate(2, ticks / 2, step -> {
            cast.visuals().draw(cast.weapon(), center, Shapes.ring(tilt, 3.3, 34, step * 0.3), 1.7, 8);
            double shrinking = radius * (1 - step % 8 / 8.0);
            cast.visuals().draw(cast.weapon(), ground.clone().add(0, 0.2, 0),
                    Shapes.whirlpool(radius, 1.6, 4, 40, step * 0.35), 1.3, 6);
            cast.visuals().draw(cast.weapon(), center, Shapes.sphere(Math.max(1.4, shrinking), 20), 1, 5);
            if (step % 3 == 0) {
                cast.effects().rune(cast.weapon(), ground, radius, 7, -step * 0.06);
            }
        });
    }

    private void collapse(Cast cast, Location ground, Location middle, double radius) {
        Player player = cast.player();
        cast.impactSound(middle);
        cast.burst(middle, radius / 3);
        cast.effects().nova(cast.weapon(), middle, radius);
        cast.effects().shockwave(cast.weapon(), ground, radius * 1.4);
        cast.effects().pillar(cast.weapon(), ground, 16);
        moves.scatter(cast, ground, 10, radius, List.of(Material.CRYING_OBSIDIAN, Material.PEARLESCENT_FROGLIGHT,
                Material.PURPLE_STAINED_GLASS));
        List<LivingEntity> left = new ArrayList<>();
        int stars = Math.clamp(cast.params().integer("stars", 6), 0, 20);
        int pause = 4;
        for (LivingEntity target : combat.around(player, middle, radius)) {
            if (combat.strike(player, target, cast.number("damage", 10))) {
                combat.bind(player, target, cast.ticks("stun", 1.5));
                left.add(target);
            }
        }
        for (int i = 0; i < stars; i++) {
            int number = i;
            timeline.later(player, 4 + i * pause, () -> star(cast, ground, radius, number, left));
        }
    }

    /** One star falls on one enemy. They take turns. */
    private void star(Cast cast, Location ground, double radius, int number, List<LivingEntity> left) {
        Player player = cast.player();
        left.removeIf(target -> !target.isValid() || target.getWorld() != ground.getWorld()
                || target.getLocation().distance(ground) > radius * 2);
        LivingEntity target = left.isEmpty() ? null : left.get(number % left.size());
        double angle = number * 2.4;
        Location spot = target != null ? target.getLocation() : combat.ground(ground.clone().add(
                Math.cos(angle) * radius * 0.5, 0.5, Math.sin(angle) * radius * 0.5));
        Vector sky = new Vector(Math.cos(angle) * 4, 11, Math.sin(angle) * 4);
        IntFunction<Location> way = tick ->
                spot.clone().add(sky.clone().multiply(1 - Math.min(1, tick / (double) STAR_FALL)));
        cast.effects().props().orb(List.of(Material.PEARLESCENT_FROGLIGHT, Material.MAGENTA_STAINED_GLASS), 0.8f,
                STAR_FALL + 2, step -> way.apply(step * 2));
        timeline.repeat(player, 1, 1, STAR_FALL, tick -> {
            cast.visuals().draw(cast.weapon(), way.apply(tick + 1),
                    Shapes.line(new Vector(), sky.clone().multiply(0.25), 0.3), 1.6, 4);
            return true;
        }, () -> {
            boolean hits = target != null && Combat.isStillNear(target, spot);
            Location impact = hits ? target.getLocation() : spot;
            cast.visuals().draw(cast.weapon(), impact.clone().add(0, 0.2, 0), Shapes.star(2, 5, 2, angle, 8), 1.7, 6);
            cast.effects().nova(cast.weapon(), impact.clone().add(0, 1, 0), 1.6);
            cast.visuals().sound(impact, "minecraft:block.amethyst_block.break", 1, 0.8f + number * 0.1f);
            if (hits) {
                combat.strike(player, target, cast.number("star-damage", 2));
            }
        });
    }
}
