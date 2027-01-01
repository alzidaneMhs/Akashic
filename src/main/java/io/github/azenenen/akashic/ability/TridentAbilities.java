package io.github.azenenen.akashic.ability;

import io.github.azenenen.akashic.core.Platform;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import java.util.function.DoubleFunction;
import org.bukkit.Location;
import org.bukkit.Material;
import org.bukkit.entity.LivingEntity;
import org.bukkit.util.Vector;

/** The ability of the trident. The numbers here only apply when weapons.yml leaves them out. */
final class TridentAbilities {

    private final Combat combat;
    private final Timeline timeline;
    private final Platform platform;
    private final SharedMoves moves;

    TridentAbilities(Combat combat, Timeline timeline, Platform platform, SharedMoves moves) {
        this.combat = combat;
        this.timeline = timeline;
        this.platform = platform;
        this.moves = moves;
    }

    Map<String, ActiveAbility> all() {
        return Map.of("maelstrom", this::maelstrom);
    }

    /** A whirlpool holds and grinds everybody until the leviathan below it closes its jaws and rises. */
    private String maelstrom(Cast cast) {
        Location center = combat.aimedPoint(cast.player(), cast.number("range", 18));
        double radius = cast.number("radius", 5.5);
        int duration = Math.max(8, cast.ticks("duration", 2));
        int interval = Math.max(1, cast.ticks("interval", 0.5) / 2);
        // Whether the first small hit went through decides if the target may be pulled.
        Map<UUID, Boolean> caught = new HashMap<>();
        cast.useSound();
        cast.effects().shockwave(cast.weapon(), center, radius);
        cast.effects().props().thrown(moves.held(cast.player()), 2.2f, center.clone().add(0, 12, 0),
                new Vector(0, -1, 0), 11, 0, 1, 6);
        cast.effects().jaws(center, radius, Material.PRISMARINE_BRICKS, 12, duration, duration + 24);
        cast.effects().jaws(center, radius * 0.6, Material.DARK_PRISMARINE, 8, duration, duration + 24);
        timeline.repeat(cast.player(), 0, 2, duration / 2, step -> {
            cast.visuals().draw(cast.weapon(), center.clone().add(0, 0.15, 0),
                    Shapes.whirlpool(radius, 1.4, 5, 60, step * 0.7), 1.7, 6);
            for (LivingEntity target : combat.around(cast.player(), center.clone().add(0, 0.5, 0), radius)) {
                if (step % interval == 0 || !caught.containsKey(target.getUniqueId())) {
                    caught.put(target.getUniqueId(),
                            combat.strike(cast.player(), target, cast.number("pull-damage", 6)));
                }
                if (caught.get(target.getUniqueId())) {
                    combat.tether(target, 4);
                    combat.pull(target, center, cast.number("pull", 0.35));
                }
            }
            return true;
        }, () -> rise(cast, center, radius));
        return null;
    }

    private void rise(Cast cast, Location center, double radius) {
        double height = 9;
        // Up in a spiral, and then down in a wide arch.
        DoubleFunction<Vector> way = distance -> {
            double share = distance / 24;
            double angle = distance * 0.62;
            double wide = 0.6 + 2.4 * share;
            return new Vector(Math.cos(angle) * wide, height * Math.sin(Math.min(1, share) * Math.PI),
                    Math.sin(angle) * wide);
        };
        cast.effects().animate(1, 24, step -> cast.effects().serpent(cast.weapon(), center, way, (step + 1) * 1.2,
                9, 0.6));
        cast.effects().geyser(cast.weapon(), center, 8);
        cast.effects().shockwave(cast.weapon(), center, radius * 1.5);
        cast.effects().nova(cast.weapon(), center.clone().add(0, 0.8, 0), radius * 0.8);
        moves.scatter(cast, center, 10, radius, List.of(Material.PRISMARINE, Material.SEA_LANTERN));
        platform.lightning(center);
        moves.explode(cast, center.clone().add(0, 0.5, 0), radius, cast.number("damage", 40),
                target -> {
                    combat.launch(target, center, cast.number("launch", 0.9));
                    cast.effects().bolt(cast.weapon(), center.clone().add(0, height, 0), Cast.middle(target), 0.6);
                });
    }
}
