package io.github.azenenen.akashic.ability;

import io.github.azenenen.akashic.core.Platform;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.UUID;
import java.util.function.Consumer;
import org.bukkit.Location;
import org.bukkit.Material;
import org.bukkit.entity.LivingEntity;
import org.bukkit.entity.Player;
import org.bukkit.potion.PotionEffect;
import org.bukkit.potion.PotionEffectType;
import org.bukkit.util.Vector;
import org.joml.Quaternionf;
import org.joml.Vector3f;

/**
 * The lightning of Stormcaller, the ice of Glacial Edge and the water of Tidecaller. The numbers here only apply when
 * weapons.yml leaves them out.
 */
final class ElementAbilities {

    /** Everybody is hurt, but only around this many something is shown, so that a crowd does not cost too much. */
    private static final int DECORATED = 6;
    /** Blocks per tick. */
    private static final double WAVE_SPEED = 0.8;

    private final Combat combat;
    private final Timeline timeline;
    private final Platform platform;
    private final SharedMoves moves;

    ElementAbilities(Combat combat, Timeline timeline, Platform platform, SharedMoves moves) {
        this.combat = combat;
        this.timeline = timeline;
        this.platform = platform;
        this.moves = moves;
    }

    Map<String, ActiveAbility> all() {
        return Map.of("thunderclap", this::thunderclap, "absolute_zero", this::absoluteZero,
                "tidal_wave", this::tidalWave);
    }

    /** A thundercloud that follows its enemies and strikes again and again. */
    private String thunderclap(Cast cast) {
        Player player = cast.player();
        Location[] center = {combat.aimedPoint(player, cast.number("range", 20))};
        double radius = cast.number("radius", 6);
        int strikes = Math.clamp(cast.params().integer("strikes", 7), 1, 20);
        int interval = Math.max(2, cast.ticks("interval", 0.5));
        int ticks = (strikes - 1) * interval + 1;
        LivingEntity[] chased = {null};
        Set<UUID> stunned = new HashSet<>();
        cast.useSound();
        cloud(cast, center, ticks + 8);
        player.addPotionEffect(new PotionEffect(PotionEffectType.SPEED, cast.ticks("speed", 4),
                Math.max(0, cast.params().integer("speed-level", 2) - 1)));
        timeline.repeat(player, 0, 1, ticks, step -> {
            if (step % interval == 0) {
                chased[0] = strike(cast, center[0], radius, step / interval == strikes - 1, stunned);
            }
            if (chased[0] != null && chased[0].isValid() && chased[0].getWorld() == center[0].getWorld()) {
                Vector way = chased[0].getLocation().toVector().subtract(center[0].toVector()).setY(0);
                double far = way.length();
                if (far > 0.3) {
                    double speed = Math.min(far, cast.number("follow", 0.25));
                    center[0] = combat.ground(center[0].clone().add(way.multiply(speed / far)).add(0, 1, 0));
                }
            }
            if (step % 4 == 0) {
                cast.effects().rune(cast.weapon(), center[0], radius, 4, step * 0.05);
            }
            return true;
        }, () -> { });
        return null;
    }

    /** @return the nearest target, which the cloud follows, or {@code null} */
    private LivingEntity strike(Cast cast, Location center, double radius, boolean last, Set<UUID> stunned) {
        Location sky = center.clone().add(0, 8, 0);
        LivingEntity nearest = null;
        int shown = 0;
        for (LivingEntity target : combat.around(cast.player(), center, radius,
                cast.params().integer("max-targets", 6))) {
            if (!combat.strike(cast.player(), target, last ? cast.number("final-damage", 12)
                    : cast.number("damage", 3.5))) {
                continue;
            }
            if (stunned.add(target.getUniqueId())) {
                combat.bind(cast.player(), target, cast.ticks("stun", 1.5));
            }
            Location ground = target.getLocation();
            if (nearest == null) {
                nearest = target;
                // One flash is enough, each of them lights up the whole sky.
                platform.lightning(ground);
            }
            if (shown++ < DECORATED) {
                cast.effects().bolt(cast.weapon(), sky, ground, last ? 1.2 : 0.8);
            }
            // Strikes that come down together would only be louder, not better to see.
            if (shown <= DECORATED / 2) {
                cast.effects().shockwave(cast.weapon(), ground, last ? 4 : 1.8);
                cast.impactSound(ground);
                if (last) {
                    cast.effects().pillar(cast.weapon(), ground, 8);
                    cast.effects().nova(cast.weapon(), Cast.middle(target), 2.5);
                }
            }
        }
        if (nearest == null) {
            platform.lightning(center);
            cast.effects().bolt(cast.weapon(), sky, center, 0.8);
        }
        if (last) {
            cast.burst(center.clone().add(0, 1, 0), radius / 3);
            cast.effects().shockwave(cast.weapon(), center, radius * 1.3);
        }
        return nearest;
    }

    private static void cloud(Cast cast, Location[] center, int life) {
        Material[] shades = {Material.GRAY_WOOL, Material.LIGHT_GRAY_WOOL, Material.BLACK_WOOL};
        for (int i = 0; i < 9; i++) {
            double angle = i * 2.4;
            double far = 0.95 * Math.sqrt(i);
            float size = 3.2f - i * 0.16f;
            int number = i;
            cast.effects().props().drifting(shades[i % 3], new Vector3f(size, size * 0.45f, size),
                    new Quaternionf().rotateY(i * 0.7f), life, step -> center[0].clone().add(
                            Math.cos(angle + step * 0.04) * far, 8 + number % 3 * 0.5 + Math.sin(step * 0.3 + number) * 0.12,
                            Math.sin(angle + step * 0.04) * far));
        }
        cast.effects().animate(3, life / 3, step -> {
            Location sky = center[0].clone().add(0, 7.8, 0);
            cast.visuals().draw(cast.weapon(), sky, Shapes.circle(3.6, 30, step * 0.4), 2.4, 10);
            cast.visuals().draw(cast.weapon(), sky, Shapes.circle(2, 16, -step * 0.5), 2.8, 0);
        });
    }

    /** Everybody freezes into a block of ice, which shatters. */
    private String absoluteZero(Cast cast) {
        Player player = cast.player();
        Location center = combat.aimedPoint(player, cast.number("range", 18));
        Location middle = center.clone().add(0, 0.8, 0);
        double radius = cast.number("radius", 6.5);
        int interval = Math.max(2, cast.ticks("interval", 0.5));
        int pulses = Math.max(1, cast.ticks("freeze", 2.5) / interval);
        int end = pulses * interval;
        cast.useSound();
        glacier(cast, center, radius, end);
        List<LivingEntity> frozen = new ArrayList<>();
        for (LivingEntity target : combat.around(player, middle, radius)) {
            // Whether this hit goes through decides if the target may be held.
            if (!combat.strike(player, target, cast.number("damage", 8))) {
                continue;
            }
            combat.bind(player, target, end);
            combat.freeze(target, 140 + end);
            combat.numb(target, end, cast.params().integer("numb-level", 6));
            frozen.add(target);
            if (frozen.size() <= DECORATED) {
                cast.effects().props().spike(target.getLocation().subtract(0, 0.1, 0), Material.ICE,
                        (float) target.getWidth() + 0.6f, (float) target.getHeight() + 0.5f, frozen.size() * 0.5f, 0, end);
                cast.burst(Cast.middle(target), 0.4);
            }
        }
        timeline.repeat(player, interval, interval, pulses, step -> {
            boolean last = step == pulses - 1;
            for (int i = 0; i < frozen.size(); i++) {
                LivingEntity target = frozen.get(i);
                // Who was brought away, for example by another plugin, is free.
                if (target.getWorld() != center.getWorld() || target.getLocation().distance(center) > radius * 1.5
                        || !combat.strike(player, target, last ? cast.number("shatter-damage", 12)
                                : cast.number("frost-damage", 1.5))) {
                    continue;
                }
                if (last) {
                    shatter(cast, target, i < DECORATED);
                } else if (i < DECORATED) {
                    cast.visuals().draw(cast.weapon(), Cast.middle(target), Shapes.sphere(0.9, 14), 1, 5);
                }
            }
            if (last) {
                cast.effects().nova(cast.weapon(), middle, radius);
                cast.effects().shockwave(cast.weapon(), center, radius * 1.4);
                moves.scatter(cast, center, 12, radius, List.of(Material.ICE, Material.BLUE_ICE, Material.PACKED_ICE));
            }
            return true;
        }, () -> { });
        return null;
    }

    private void shatter(Cast cast, LivingEntity target, boolean shown) {
        combat.slow(target, cast.ticks("slow", 2), cast.params().integer("slow-level", 3));
        if (shown) {
            Location body = Cast.middle(target);
            cast.impactSound(body);
            cast.burst(body, 0.5);
            cast.effects().cross(cast.weapon(), body, SharedMoves.flatDirection(cast.player()), 1.6);
            cast.effects().nova(cast.weapon(), body, 1.8);
            moves.scatter(cast, target.getLocation(), 4, 2, List.of(Material.ICE, Material.PACKED_ICE));
        }
    }

    /** Crystals that lean away from a huge one in the middle, and a snowstorm around them. */
    private void glacier(Cast cast, Location center, double radius, int life) {
        Location base = center.clone().subtract(0, 0.3, 0);
        cast.effects().props().spike(base, Material.BLUE_ICE, 1.5f, 6.5f, 0.4f, 0, life);
        for (int i = 0; i < 5; i++) {
            cast.effects().props().spike(base, Material.PACKED_ICE, 0.9f, 4.2f, i * 1.26f, 0.5f, life);
        }
        int teeth = 14;
        for (int i = 0; i < teeth; i++) {
            double angle = 2 * Math.PI * i / teeth;
            cast.effects().props().spike(base.clone().add(Math.cos(angle) * radius, 0, Math.sin(angle) * radius),
                    i % 2 == 0 ? Material.BLUE_ICE : Material.ICE, 0.7f, i % 2 == 0 ? 3.2f : 2,
                    (float) (Math.PI / 2 - angle), 0.35f, life);
        }
        cast.effects().shockwave(cast.weapon(), center, radius * 1.2);
        cast.effects().nova(cast.weapon(), center.clone().add(0, 0.8, 0), radius);
        cast.effects().animate(2, life / 2, step -> {
            cast.visuals().draw(cast.weapon(), center, Shapes.funnel(radius, 5, 4, 44, step * 0.45), 1.5, 7);
            if (step % 3 == 0) {
                cast.effects().rune(cast.weapon(), center, radius, 6, step * 0.06);
            }
        });
    }

    /** A wall of water that rolls away, breaks and comes back with everybody it caught. */
    private String tidalWave(Cast cast) {
        Player player = cast.player();
        cast.effects().swirl(cast.weapon(), player.getLocation(), 2, 2.6, 12);
        roll(cast, combat.ground(player.getLocation()), SharedMoves.flatDirection(player), cast.number("range", 18),
                cast.number("damage", 8), front -> {
                    crash(cast, front, cast.number("break-damage", 6),
                            target -> combat.launch(target, front, cast.number("launch", 0.5)));
                    // Until the targets have come down again.
                    timeline.later(player, 10, () -> ebb(cast, front));
                });
        return null;
    }

    private void ebb(Cast cast, Location front) {
        Player player = cast.player();
        Vector back = player.getLocation().toVector().subtract(front.toVector()).setY(0);
        // It ends in front of the player, but it does not run after somebody who teleported away.
        double length = Math.min(back.length() - 2.5, cast.number("range", 18) * 1.5);
        Consumer<Location> arrival = place -> crash(cast, place, cast.number("return-damage", 10),
                target -> combat.bind(player, target, cast.ticks("stun", 1.25)));
        if (length < 1) {
            arrival.accept(front);
            return;
        }
        back.normalize();
        double behind = 2;
        roll(cast, front.clone().subtract(back.clone().multiply(behind)), back, length + behind,
                cast.number("ebb-damage", 6), arrival);
    }

    /**
     * Lets a wall of water roll over the ground until it has come far enough or reaches a wall.
     *
     * @param end receives the place where it stopped
     */
    private void roll(Cast cast, Location start, Vector direction, double range, double damage, Consumer<Location> end) {
        Player player = cast.player();
        Vector side = Effects.sideOf(direction);
        double width = width(cast);
        double height = cast.number("height", 5);
        int ticks = Math.max(1, (int) Math.ceil(range / WAVE_SPEED));
        Location[] front = {start};
        boolean[] rolling = {true};
        // Whether the first hit went through decides if the target may be moved.
        Map<UUID, Boolean> caught = new HashMap<>();
        cast.useSound();
        wall(cast, direction, side, width, height, ticks, front, rolling);
        timeline.repeat(player, 0, 1, ticks, step -> {
            Location next = front[0].clone().add(direction.clone().multiply(WAVE_SPEED));
            // It rolls over steps, but not over walls.
            if (platform.isSolid(next)) {
                next.setY(Math.floor(next.getY()) + 1);
            }
            if (platform.isSolid(next)) {
                return false;
            }
            front[0] = combat.ground(next);
            if (step % 2 == 0) {
                cast.effects().wavefront(cast.weapon(), front[0], direction, side, width, height * 0.8);
            }
            for (LivingEntity target : combat.around(player, front[0].clone().add(0, 1, 0), width / 2 + 0.5)) {
                double ahead = target.getLocation().toVector().subtract(front[0].toVector()).dot(direction);
                if (ahead < -1.8 || ahead > 2) {
                    continue;
                }
                if (caught.computeIfAbsent(target.getUniqueId(), id -> combat.strike(player, target, damage))) {
                    combat.carry(target, direction, cast.number("knockback", 1.1) * WAVE_SPEED);
                    // Nobody teleports out of the water either.
                    combat.tether(target, 12);
                    target.setFireTicks(0);
                }
            }
            return true;
        }, () -> {
            rolling[0] = false;
            end.accept(front[0]);
        });
    }

    private static double width(Cast cast) {
        return Math.clamp(cast.number("width", 10), 1, 16);
    }

    /** The water itself, higher in the middle, with a crest that hangs over and foam on top. */
    private static void wall(Cast cast, Vector direction, Vector side, double width, double height, int ticks,
                             Location[] front, boolean[] rolling) {
        int columns = Math.max(1, (int) Math.round(width));
        Quaternionf leaning = new Quaternionf().rotateY(Effects.yawOf(direction)).rotateX(0.35f);
        Quaternionf falling = new Quaternionf().rotateY(Effects.yawOf(direction)).rotateX(1.1f);
        for (int i = 0; i < columns; i++) {
            double offset = (i + 0.5 - columns / 2.0) * width / columns;
            double share = Math.cos(offset / width * 2.2);
            float high = (float) (height * share);
            int phase = i;
            Vector across = side.clone().multiply(offset).subtract(direction.clone().multiply(1.2 * (1 - share)));
            carry(cast, Material.BLUE_STAINED_GLASS, new Vector3f(1.02f, high * 0.8f, 1), leaning, ticks, front, rolling,
                    phase, across.clone().setY(-0.3));
            carry(cast, Material.LIGHT_BLUE_STAINED_GLASS, new Vector3f(1.02f, high * 0.45f, 0.7f), falling, ticks, front,
                    rolling, phase, across.clone().add(direction.clone().multiply(high * 0.26)).setY(high * 0.72 - 0.3));
            carry(cast, Material.WHITE_STAINED_GLASS, new Vector3f(1.02f, 0.3f, 0.5f), falling, ticks, front, rolling,
                    phase, across.clone().add(direction.clone().multiply(high * 0.66)).setY(high * 0.92 - 0.3));
        }
    }

    private static void carry(Cast cast, Material material, Vector3f size, Quaternionf rotation, int ticks,
                              Location[] front, boolean[] rolling, int phase, Vector offset) {
        cast.effects().props().carried(material, size, rotation, ticks + 2, step -> rolling[0]
                ? front[0].clone().add(offset).add(0, Math.sin(step * 0.8 + phase) * 0.15, 0) : null);
    }

    private void crash(Cast cast, Location front, double damage, Consumer<LivingEntity> onHit) {
        double radius = width(cast) / 2 + 1;
        double height = cast.number("height", 5);
        cast.impactSound(front);
        cast.burst(front.clone().add(0, 0.8, 0), radius / 3);
        for (int i = 0; i < 5; i++) {
            double angle = 2 * Math.PI * i / 5;
            cast.effects().geyser(cast.weapon(), front.clone().add(Math.cos(angle) * radius * 0.6, 0,
                    Math.sin(angle) * radius * 0.6), height * 1.4);
        }
        cast.visuals().draw(cast.weapon(), front.clone().add(0, 0.2, 0), Shapes.whirlpool(radius, 0.8, 5, 50, 0), 1.7, 6);
        cast.effects().shockwave(cast.weapon(), front, radius * 1.4);
        cast.effects().nova(cast.weapon(), front.clone().add(0, 0.5, 0), radius * 0.8);
        moves.scatter(cast, front, 12, radius,
                List.of(Material.LIGHT_BLUE_STAINED_GLASS, Material.WHITE_STAINED_GLASS, Material.BLUE_STAINED_GLASS));
        for (LivingEntity target : combat.around(cast.player(), front.clone().add(0, 0.8, 0), radius)) {
            if (combat.strike(cast.player(), target, damage)) {
                onHit.accept(target);
            }
        }
    }
}
