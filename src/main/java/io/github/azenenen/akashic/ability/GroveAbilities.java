package io.github.azenenen.akashic.ability;

import java.util.ArrayList;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.UUID;
import java.util.function.DoubleFunction;
import org.bukkit.Location;
import org.bukkit.Material;
import org.bukkit.entity.LivingEntity;
import org.bukkit.entity.Player;
import org.bukkit.util.Vector;

/** What Thornfang and Verdant Fang let grow. The numbers here only apply when weapons.yml leaves them out. */
final class GroveAbilities {

    /** Everybody is hurt, but something grows only around this many, so that a crowd does not cost too much. */
    private static final int DECORATED = 5;
    /** Ticks until the roots of Verdant Fang have reached their whole area. */
    private static final int GROWTH = 5;

    private final Combat combat;
    private final Timeline timeline;
    private final SharedMoves moves;

    GroveAbilities(Combat combat, Timeline timeline, SharedMoves moves) {
        this.combat = combat;
        this.timeline = timeline;
        this.moves = moves;
    }

    Map<String, ActiveAbility> all() {
        return Map.of("thorn_prison", this::thornPrison, "natures_wrath", this::naturesWrath);
    }

    /** A cage of briars that nobody leaves. In the end a huge flower opens in it. */
    private String thornPrison(Cast cast) {
        Player player = cast.player();
        Location center = combat.aimedPoint(player, cast.number("range", 18));
        Location middle = center.clone().add(0, 0.5, 0);
        double radius = cast.number("radius", 6);
        int interval = Math.max(2, cast.ticks("interval", 0.5));
        int pulses = Math.max(1, cast.ticks("duration", 4) / interval);
        int end = pulses * interval;
        int root = cast.ticks("root", 4);
        Set<UUID> held = new HashSet<>();
        cast.useSound();
        cast.impactSound(center);
        cast.burst(middle, radius / 2);
        briar(cast, player.getLocation(), center, radius);
        cage(cast, center, radius, end);
        armor(cast);
        timeline.repeat(player, 0, interval, pulses, step -> {
            cast.effects().rune(cast.weapon(), center, radius, 5, step * 0.3);
            // The cage tightens with every stab.
            cast.visuals().draw(cast.weapon(), center.clone().add(0, 2, 0),
                    Shapes.circle(radius * (step % 2 == 0 ? 0.8 : 0.6), 36, step * 0.4), 1.5, 6);
            int shown = 0;
            // Whoever comes in later is caught as well.
            for (LivingEntity target : combat.around(player, middle, radius)) {
                if (!combat.pierce(player, target, cast.number("damage", 3))) {
                    continue;
                }
                int left = end - step * interval;
                if (held.add(target.getUniqueId())) {
                    combat.bind(player, target, Math.min(root, left));
                    if (held.size() <= DECORATED) {
                        cast.effects().jaws(target.getLocation(), 1.5 + target.getWidth() / 2, Material.MANGROVE_ROOTS,
                                4, 1, left);
                    }
                }
                if (shown++ < DECORATED) {
                    cast.effects().tendril(cast.weapon(), center, Cast.middle(target));
                    cast.visuals().draw(cast.weapon(), target.getLocation(), Shapes.helix(0.4 + target.getWidth() / 2,
                            target.getHeight(), 2, 2, 20, step * 0.8), 1.2, 5);
                }
            }
            if (step > 0) {
                cast.visuals().sound(center, "minecraft:entity.evoker_fangs.attack", 0.7f, 0.8f + step * 0.07f);
            }
            return true;
        }, () -> { });
        timeline.later(player, end, () -> blossom(cast, center, radius));
        return null;
    }

    /** Thorns that run over the ground from the player to the cage. */
    private void briar(Cast cast, Location from, Location to, double radius) {
        Vector way = to.toVector().subtract(from.toVector()).setY(0);
        double length = way.length() - radius;
        if (length < 1.5) {
            return;
        }
        way.normalize();
        Vector side = Effects.sideOf(way);
        float yaw = Effects.yawOf(way);
        int number = 0;
        for (double distance = 1.5; distance < length && number < 10; distance += 1.5) {
            Location place = combat.ground(from.clone().add(way.clone().multiply(distance))
                    .add(side.clone().multiply(Math.sin(number * 1.7) * 0.5)).add(0, 1, 0));
            timeline.later(cast.player(), 1 + number / 3, () -> {
                cast.effects().props().spike(place, Material.POINTED_DRIPSTONE, 1, 1.5f, yaw, 0.35f, 18);
                cast.visuals().draw(cast.weapon(), place, Shapes.circle(0.5, 8, 0), 1.3, 4);
            });
            number++;
        }
    }

    /** Briars that bend over the area from all sides, with flowers on their tips. */
    private void cage(Cast cast, Location center, double radius, int life) {
        int bars = 12;
        double lean = 0.55;
        double height = Math.clamp(radius * 0.8, 2, 6);
        for (int i = 0; i < bars; i++) {
            double angle = 2 * Math.PI * i / bars;
            Location base = center.clone().add(Math.cos(angle) * radius, -0.2, Math.sin(angle) * radius);
            cast.effects().props().spike(base, i % 2 == 0 ? Material.MANGROVE_ROOTS : Material.MOSS_BLOCK,
                    i % 2 == 0 ? 0.7f : 0.3f, (float) height, (float) (Math.PI / 2 - angle), (float) -lean, life);
            if (i % 2 == 0) {
                double inside = radius - Math.sin(lean) * height;
                cast.effects().props().core(center.clone().add(Math.cos(angle) * inside, Math.cos(lean) * height,
                        Math.sin(angle) * inside), Material.CHERRY_LEAVES, 1, life);
            }
        }
        cast.effects().spikes(center, radius * 0.85, Material.POINTED_DRIPSTONE, 1.1f, 1.9f, life);
        cast.effects().shockwave(cast.weapon(), center, radius * 1.2);
        cast.effects().swirl(cast.weapon(), center, radius, height, 24);
        // It opens together with the last stab.
        int opens = 10;
        cast.effects().props().bloom(center, Material.SPORE_BLOSSOM, (float) (radius * 0.9),
                Math.max(0, life - opens - 2), opens, 14);
    }

    private void blossom(Cast cast, Location center, double radius) {
        cast.impactSound(center);
        cast.burst(center.clone().add(0, 1, 0), radius / 3);
        cast.effects().shockwave(cast.weapon(), center, radius * 1.4);
        cast.effects().nova(cast.weapon(), center.clone().add(0, 1, 0), radius);
        cast.effects().geyser(cast.weapon(), center, 7);
        moves.scatter(cast, center, 12, radius,
                List.of(Material.CHERRY_LEAVES, Material.PINK_CONCRETE, Material.MOSS_BLOCK));
        int shown = 0;
        for (LivingEntity target : combat.around(cast.player(), center.clone().add(0, 0.5, 0), radius)) {
            if (combat.pierce(cast.player(), target, cast.number("burst-damage", 8)) && shown++ < DECORATED) {
                cast.effects().cross(cast.weapon(), Cast.middle(target), new Vector(1, 0, 0), 1.6);
                cast.burst(Cast.middle(target), 0.4);
            }
        }
    }

    /** Briars around the player. Whoever strikes them is stabbed. */
    private void armor(Cast cast) {
        Player player = cast.player();
        int ticks = cast.ticks("armor", 6);
        if (ticks <= 0 || cast.number("armor-damage", 3) <= 0) {
            return;
        }
        combat.retaliate(player, ticks, cast.number("armor-damage", 3), attacker -> {
            cast.effects().cross(cast.weapon(), Cast.middle(attacker), SharedMoves.flatDirection(player), 0.9);
            cast.effects().tendril(cast.weapon(), cast.body(), Cast.middle(attacker));
            cast.visuals().sound(attacker.getLocation(), "minecraft:enchant.thorns.hit", 1, 0.9f);
        });
        timeline.repeat(player, 0, 4, ticks / 4, step -> {
            cast.visuals().draw(cast.weapon(), player.getLocation(), Shapes.helix(0.9, 1.9, 1.5, 2, 16, step * 0.5),
                    1, 0);
            return true;
        }, () -> { });
    }

    /** Roots that run away from the player and seize everybody. A snake of venom closes its fangs around them. */
    private String naturesWrath(Cast cast) {
        Player player = cast.player();
        Location center = combat.ground(player.getLocation());
        Location middle = center.clone().add(0, 0.5, 0);
        double radius = cast.number("radius", 11);
        int limit = Math.max(1, cast.params().integer("max-targets", 6));
        int interval = Math.max(2, cast.ticks("interval", 0.5));
        int pulses = Math.max(1, cast.ticks("root", 3.5) / interval);
        int end = GROWTH + pulses * interval;
        Set<UUID> tried = new HashSet<>();
        List<LivingEntity> seized = new ArrayList<>();
        cast.useSound();
        overgrow(cast, center, radius, end);
        coil(cast, center, radius, end);
        timeline.repeat(player, 0, 1, GROWTH, step -> {
            for (LivingEntity target : combat.around(player, middle, radius * (step + 1) / GROWTH)) {
                if (seized.size() < limit && tried.add(target.getUniqueId())
                        && combat.hit(player, target, cast.number("damage", 8))) {
                    combat.pierce(player, target, cast.number("piercing-damage", 4));
                    combat.bind(player, target, end - step);
                    seized.add(target);
                    seize(cast, center, target, end - step, seized.size() <= DECORATED);
                }
            }
            return true;
        }, () -> { });
        double[] drunk = {0};
        timeline.repeat(player, GROWTH + interval, interval, pulses, step -> {
            boolean bite = step == pulses - 1;
            for (int i = 0; i < seized.size(); i++) {
                LivingEntity target = seized.get(i);
                // Who was brought away, for example by another plugin, is free.
                if (target.getWorld() != center.getWorld() || target.getLocation().distance(center) > radius * 1.5
                        || !combat.pierce(player, target, cast.number(bite ? "bite-damage" : "venom-damage",
                                bite ? 8 : 2))) {
                    continue;
                }
                double most = cast.number("max-heal", 2) - drunk[0];
                double gulp = Math.min(most, cast.number("drain-heal", 0.25));
                drunk[0] += gulp;
                if (i < DECORATED) {
                    drain(cast, target, bite, gulp);
                } else {
                    Combat.heal(player, gulp);
                }
            }
            return true;
        }, () -> cast.effects().shockwave(cast.weapon(), center, radius));
        return null;
    }

    private void seize(Cast cast, Location center, LivingEntity target, int left, boolean fangs) {
        cast.impactSound(target.getLocation());
        cast.burst(Cast.middle(target), 0.4);
        if (fangs) {
            cast.effects().tendril(cast.weapon(), center.clone().add(0, 0.2, 0), Cast.middle(target));
            double wide = 1.9 + target.getWidth() / 2;
            // They stay open around the target until the bite.
            cast.effects().jaws(target.getLocation(), wide, Material.BONE_BLOCK, 6, Math.max(6, left - 5), left + 10);
            cast.effects().spikes(target.getLocation(), 0.8, Material.MANGROVE_ROOTS, 0.4f, 1.5f, left);
        }
    }

    private void drain(Cast cast, LivingEntity target, boolean bite, double gulp) {
        Location body = Cast.middle(target);
        if (bite) {
            cast.impactSound(body);
            cast.effects().cross(cast.weapon(), body, SharedMoves.flatDirection(cast.player()), 1.8);
            cast.effects().nova(cast.weapon(), body, 2);
            cast.effects().geyser(cast.weapon(), target.getLocation(), 4);
        } else {
            cast.visuals().draw(cast.weapon(), target.getLocation(), Shapes.helix(0.4 + target.getWidth() / 2,
                    target.getHeight(), 1.5, 3, 24, gulp), 1.3, 5);
        }
        if (gulp > 0) {
            moves.flyHome(cast, body, () -> Combat.heal(cast.player(), gulp));
        }
    }

    /** Rings of roots, one after another. The outermost one bends inwards and stays. */
    private void overgrow(Cast cast, Location center, double radius, int life) {
        int rings = 3;
        for (int ring = 1; ring <= rings; ring++) {
            boolean last = ring == rings;
            double far = radius * ring / rings;
            int roots = 4 + ring * 3;
            int number = ring;
            timeline.later(cast.player(), ring * 2 - 1, () -> {
                for (int i = 0; i < roots; i++) {
                    double angle = 2 * Math.PI * i / roots + number * 0.5;
                    Location base = center.clone().add(Math.cos(angle) * far, -0.2, Math.sin(angle) * far);
                    cast.effects().props().spike(base, i % 2 == 0 ? Material.MANGROVE_ROOTS : Material.MOSS_BLOCK,
                            i % 2 == 0 ? 0.7f : 0.35f, last ? 3.4f : 1.4f + number * 0.4f,
                            (float) (Math.PI / 2 - angle), last ? -0.5f : 0.5f, last ? life : 18);
                }
            });
        }
        cast.effects().rune(cast.weapon(), center, radius, 7, 0);
        cast.effects().shockwave(cast.weapon(), center, radius);
        cast.effects().swirl(cast.weapon(), center, 1.8, 2.8, 24);
    }

    /** The snake winds outwards from the player and then around everybody. */
    private void coil(Cast cast, Location center, double radius, int ticks) {
        double start = 1.4;
        double widening = 0.28;
        double widest = Math.max(start, radius * 0.75);
        double wide = (widest - start) / widening;
        DoubleFunction<Vector> way = distance -> {
            double out = start + widening * Math.min(distance, wide);
            double angle = Math.log(out / start) / widening + Math.max(0, distance - wide) / widest;
            return new Vector(Math.cos(angle) * out, 1 + Math.sin(distance * 0.5) * 0.5, Math.sin(angle) * out);
        };
        cast.effects().animate(2, ticks / 2, step ->
                cast.effects().serpent(cast.weapon(), center, way, (step + 1) * 1.7, 12, 0.5));
    }
}
