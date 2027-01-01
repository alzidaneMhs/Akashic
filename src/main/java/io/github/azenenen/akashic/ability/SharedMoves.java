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
import java.util.function.Consumer;
import org.bukkit.Location;
import org.bukkit.Material;
import org.bukkit.entity.LivingEntity;
import org.bukkit.entity.Player;
import org.bukkit.inventory.ItemStack;
import org.bukkit.util.Vector;

/** Moves that several weapons have in common. */
final class SharedMoves {

    private final Combat combat;
    private final Timeline timeline;
    private final Platform platform;

    SharedMoves(Combat combat, Timeline timeline, Platform platform) {
        this.combat = combat;
        this.timeline = timeline;
        this.platform = platform;
    }

    /** A wave that flies one block per tick until it reaches a wall. Every target is hit once. */
    void wave(Cast cast, Vector direction, double range, double width, double height, Consumer<LivingEntity> onReach) {
        Location start = cast.player().getLocation().add(0, 0.9, 0);
        Vector across = Effects.sideOf(direction);
        Set<UUID> reached = new HashSet<>();
        timeline.repeat(cast.player(), 0, 1, (int) Math.ceil(range), step -> {
            Location front = start.clone().add(direction.clone().multiply(Math.min(step + 1, range)));
            if (platform.isSolid(front)) {
                return false;
            }
            cast.effects().wavefront(cast.weapon(), front.clone().subtract(0, 0.6, 0), direction, across, width,
                    height);
            for (LivingEntity target : combat.around(cast.player(), front, width / 2 + 0.5)) {
                if (reached.add(target.getUniqueId())) {
                    onReach.accept(target);
                }
            }
            return true;
        }, () -> { });
    }

    /** Holds everybody in the area and hurts them again and again, while spikes of the material stand there. */
    void prison(Cast cast, Location center, Material spikes, float width) {
        double radius = cast.number("radius", 3.5);
        double damage = cast.number("damage", 2);
        double piercing = cast.number("piercing-damage", 0);
        double burst = cast.number("burst-damage", 0);
        int rootTicks = cast.ticks("root", 2);
        int interval = Math.max(1, cast.ticks("interval", 0.5));
        int duration = cast.ticks("duration", 3);
        int hits = Math.max(1, duration / interval);
        List<LivingEntity> trapped = new ArrayList<>(combat.around(cast.player(), center, radius));
        cast.impactSound(center);
        cast.burst(center.clone().add(0, 0.5, 0), radius / 2);
        cast.effects().shockwave(cast.weapon(), center, radius);
        cast.effects().spikes(center, radius, spikes, width, 1.9f, Math.max(12, duration));
        timeline.repeat(cast.player(), 0, interval, hits, step -> {
            cast.effects().rune(cast.weapon(), center, radius, 5, step * 0.3);
            for (LivingEntity target : List.copyOf(trapped)) {
                if (!combat.hit(cast.player(), target, damage)) {
                    trapped.remove(target);
                    continue;
                }
                combat.pierce(cast.player(), target, piercing);
                cast.effects().tendril(cast.weapon(), center, Cast.middle(target));
                if (step == 0) {
                    combat.root(cast.player(), target, rootTicks);
                }
            }
            return true;
        }, () -> {
            if (burst <= 0) {
                return;
            }
            cast.impactSound(center);
            cast.effects().shockwave(cast.weapon(), center, radius * 1.2);
            for (LivingEntity target : trapped) {
                if (combat.pierce(cast.player(), target, burst)) {
                    cast.effects().nova(cast.weapon(), Cast.middle(target), 1.6);
                    cast.burst(Cast.middle(target), 0.4);
                }
            }
        });
    }

    /** Pulls everybody towards a point, which then explodes. */
    void singularity(Cast cast, Location ground, Material core) {
        double radius = cast.number("radius", 5);
        double strength = cast.number("pull", 0.35);
        double touch = cast.number("pull-damage", 1);
        int duration = cast.ticks("duration", 1);
        Location center = ground.clone().add(0, 1.3, 0);
        // Whether the first small hit went through decides if the target may be pulled.
        Map<UUID, Boolean> pulled = new HashMap<>();
        int steps = Math.max(1, duration / 2);
        cast.effects().props().core(center, core, (float) (radius * 0.35), duration + 2);
        cast.effects().swirl(cast.weapon(), center.clone().subtract(0, 0.3, 0), radius, 0.6, duration);
        timeline.repeat(cast.player(), 0, 2, steps, step -> {
            double shrinking = radius * (1 - (double) step / steps);
            // Everything that falls in runs along these lines.
            cast.visuals().draw(cast.weapon(), center, Shapes.circle(shrinking, 20, step * 0.6), 1.4, 5);
            cast.visuals().draw(cast.weapon(), center, Shapes.sphere(0.4 + radius * 0.2 * step / steps, 14), 1, 7);
            for (LivingEntity target : combat.around(cast.player(), center, radius)) {
                if (pulled.computeIfAbsent(target.getUniqueId(),
                        id -> combat.hit(cast.player(), target, touch))) {
                    combat.pull(target, center, strength);
                    if (step % 3 == 0) {
                        cast.effects().bolt(cast.weapon(), center, Cast.middle(target), 0.15);
                    }
                }
            }
            return true;
        }, () -> {
            explode(cast, center, radius, cast.number("damage", 10), target -> { });
            cast.effects().nova(cast.weapon(), center, radius);
            cast.effects().shockwave(cast.weapon(), ground, radius * 1.3);
            cast.effects().pillar(cast.weapon(), ground, 7);
        });
    }

    /** A picture of the weapon in the hand. */
    ItemStack held(Player player) {
        return player.getInventory().getItemInMainHand().clone();
    }

    /** Where the player looks, without up and down. Also works when looking straight down. */
    static Vector flatDirection(Player player) {
        double yaw = Math.toRadians(player.getLocation().getYaw());
        return new Vector(-Math.sin(yaw), 0, Math.cos(yaw));
    }

    /** Pieces that fly out of an explosion and fall down again. */
    void scatter(Cast cast, Location center, int count, double radius, List<Material> materials) {
        int life = 18;
        for (int i = 0; i < count; i++) {
            double angle = i * 2.4;
            double far = radius * (0.7 + 0.6 * (i % 3) / 2);
            double high = 2 + i % 4;
            cast.effects().props().debris(materials.get(i % materials.size()), 0.3f + 0.1f * (i % 3), life, step -> {
                double share = step * 2.0 / life;
                return center.clone().add(Math.cos(angle) * far * share,
                        0.4 + high * 4 * share * (1 - share), Math.sin(angle) * far * share);
            });
        }
    }

    /** Something small that flies from a place into the player. */
    void flyHome(Cast cast, Location from, Runnable arrival) {
        int steps = 12;
        timeline.repeat(cast.player(), 1, 1, steps, step -> {
            double share = (step + 1.0) / steps;
            Vector way = cast.body().toVector().subtract(from.toVector());
            Vector side = Effects.sideOf(way.lengthSquared() < 0.01 ? new Vector(1, 0, 0) : way.clone().normalize());
            Location here = from.clone().add(way.multiply(share))
                    .add(side.multiply(Math.sin(share * Math.PI) * 0.8)).add(0, Math.sin(share * Math.PI) * 1.4, 0);
            cast.visuals().draw(cast.weapon(), here, Shapes.sphere(0.22, 7), 1.2, 3);
            return true;
        }, arrival);
    }

    /** The targets near a line, each one once. */
    Set<LivingEntity> along(Cast cast, Location start, Vector direction, double length, double radius) {
        Set<LivingEntity> found = new LinkedHashSet<>();
        for (double way = 0; way <= length; way += radius) {
            found.addAll(combat.around(cast.player(), start.clone().add(direction.clone().multiply(way)), radius));
        }
        return found;
    }

    /** Hurts everybody around a point once. */
    void explode(Cast cast, Location center, double radius, double damage, Consumer<LivingEntity> onHit) {
        cast.impactSound(center);
        cast.burst(center, radius / 3);
        for (LivingEntity target : combat.around(cast.player(), center, radius)) {
            if (combat.hit(cast.player(), target, damage)) {
                onHit.accept(target);
            }
        }
    }
}
