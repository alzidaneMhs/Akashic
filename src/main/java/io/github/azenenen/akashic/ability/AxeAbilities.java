package io.github.azenenen.akashic.ability;

import io.github.azenenen.akashic.core.Platform;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.HashMap;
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
import org.bukkit.inventory.ItemStack;
import org.bukkit.util.Vector;

/** The abilities of the great axes and axes. The numbers here only apply when weapons.yml leaves them out. */
final class AxeAbilities {

    private final Combat combat;
    private final Timeline timeline;
    private final Platform platform;
    private final SharedMoves moves;

    /** From the end of the crack until the ground erupts. */
    private static final int ERUPTION_TICKS = 5;
    /** So long the axe of the blood hunt turns around somebody before it strikes them again. */
    private static final int TURN_TICKS = 7;

    AxeAbilities(Combat combat, Timeline timeline, Platform platform, SharedMoves moves) {
        this.combat = combat;
        this.timeline = timeline;
        this.platform = platform;
        this.moves = moves;
    }

    Map<String, ActiveAbility> all() {
        return Map.of("world_rend", this::worldRend, "twin_wyrms", this::twinWyrms, "rain_of_axes", this::rainOfAxes,
                "ancient_treefall", this::ancientTreefall, "blood_hunt", this::bloodHunt);
    }

    /** The ground tears open in front of the player. It erupts at the end, and under everybody it has thrown up. */
    private String worldRend(Cast cast) {
        Player player = cast.player();
        Vector direction = SharedMoves.flatDirection(player);
        Vector side = Effects.sideOf(direction);
        int length = Math.max(1, (int) cast.number("range", 14));
        Location[] crack = {combat.ground(player.getLocation())};
        Set<UUID> reached = new HashSet<>();
        List<LivingEntity> thrown = new ArrayList<>();
        cast.useSound();
        cast.effects().shockwave(cast.weapon(), player.getLocation(), 3);
        timeline.repeat(player, 0, 1, length, step -> {
            Location next = crack[0].clone().add(direction);
            if (platform.isSolid(next)) {
                next.add(0, 1, 0);
            }
            if (platform.isSolid(next)) {
                return false;
            }
            crack[0] = combat.ground(next);
            Location here = crack[0].clone();
            // Slabs of rock tilt away from the crack on both sides, higher and higher.
            for (int i = -1; i <= 1; i += 2) {
                Vector out = side.clone().multiply(i);
                cast.effects().props().spike(here.clone().add(out.clone().multiply(0.45)).subtract(0, 0.2, 0),
                        step % 3 == 0 ? Material.MAGMA_BLOCK : step % 3 == 1 ? Material.BLACKSTONE : Material.BASALT,
                        0.55f, 0.9f + 1.1f * step / length, Effects.yawOf(out), 0.55f, 34);
            }
            cast.visuals().draw(cast.weapon(), here.clone().add(0, 0.2, 0),
                    Shapes.line(new Vector(), direction, 0.2), 1.9, 2);
            cast.visuals().draw(cast.weapon(), here, Shapes.helix(0.3, 1.8, 1, 2, 10, step), 1.4, 4);
            for (LivingEntity target : combat.around(player, here.clone().add(0, 0.5, 0), cast.number("width", 3) / 2)) {
                if (reached.add(target.getUniqueId()) && combat.hit(player, target, cast.number("damage", 16))) {
                    thrown.add(target);
                    combat.tether(target, length - step + ERUPTION_TICKS + 1);
                    combat.launch(target, here, cast.number("launch", 0.7));
                    combat.ignite(target, cast.ticks("burn", 4));
                    cast.impactSound(here);
                    cast.burst(Cast.middle(target), 0.5);
                }
            }
            return true;
        }, () -> timeline.later(player, ERUPTION_TICKS, () -> erupt(cast, crack[0], thrown)));
        return null;
    }

    private void erupt(Cast cast, Location ground, List<LivingEntity> thrown) {
        double damage = cast.number("eruption-damage", 38);
        Set<UUID> hurt = new HashSet<>();
        double radius = cast.number("eruption-radius", 4);
        cast.effects().spikes(ground, radius * 0.8, Material.MAGMA_BLOCK, 0.6f, 2.8f, 30);
        cast.effects().geyser(cast.weapon(), ground, 7);
        cast.effects().shockwave(cast.weapon(), ground, radius * 1.4);
        cast.effects().nova(cast.weapon(), ground.clone().add(0, 0.8, 0), radius);
        moves.scatter(cast, ground, 10, radius, List.of(Material.MAGMA_BLOCK, Material.BLACKSTONE));
        moves.explode(cast, ground.clone().add(0, 0.5, 0), radius, damage, target -> {
            hurt.add(target.getUniqueId());
            combat.launch(target, ground, cast.number("launch", 0.7));
            combat.ignite(target, cast.ticks("burn", 4));
        });
        int shown = 0;
        for (LivingEntity target : thrown) {
            if (hurt.contains(target.getUniqueId()) || !Combat.isStillNear(target, ground)
                    || !combat.hit(cast.player(), target, damage)) {
                continue;
            }
            Location below = combat.ground(target.getLocation());
            combat.launch(target, below, cast.number("launch", 0.7) / 2);
            cast.burst(Cast.middle(target), 0.5);
            if (shown++ < 3) {
                cast.effects().geyser(cast.weapon(), below, 5);
                cast.effects().shockwave(cast.weapon(), below, 2.4);
                cast.impactSound(below);
            }
        }
    }

    /** Two dragons of light wind around each other. They burst around the first one that both have bitten. */
    private String twinWyrms(Cast cast) {
        Player player = cast.player();
        Vector direction = player.getEyeLocation().getDirection();
        Vector side = Effects.sideOf(direction);
        Vector up = side.clone().crossProduct(direction).normalize();
        Location start = player.getEyeLocation().subtract(0, 0.3, 0);
        double range = cast.number("range", 18);
        double speed = 0.9;
        double length = 6;
        double[] end = {range};
        List<DoubleFunction<Vector>> ways = new ArrayList<>();
        for (int i = 0; i < 2; i++) {
            double offset = i * Math.PI;
            // They leave the axe together, and move apart after that.
            ways.add(way -> direction.clone().multiply(way)
                    .add(side.clone().multiply(Math.cos(way * 0.55 + offset) * Math.min(1.7, way * 0.4)))
                    .add(up.clone().multiply(Math.sin(way * 0.55 + offset) * Math.min(1.1, way * 0.3))));
        }
        List<Set<UUID>> bitten = List.of(new HashSet<>(), new HashSet<>());
        // Where the first one was whom both have bitten.
        Location[] prey = {null};
        cast.useSound();
        cast.effects().sonic(cast.weapon(), start, direction, 2.2);
        timeline.repeat(player, 0, 1, (int) Math.ceil(range / speed), step -> {
            double head = Math.min(range, (step + 1) * speed);
            Location middle = start.clone().add(direction.clone().multiply(head));
            if (platform.isSolid(middle)) {
                end[0] = Math.max(0, head - speed);
                return false;
            }
            for (int i = 0; i < 2; i++) {
                cast.effects().serpent(cast.weapon(), start, ways.get(i), head, length, 0.42);
                Location mouth = start.clone().add(ways.get(i).apply(head));
                for (LivingEntity target : combat.around(player, mouth, cast.number("width", 3) / 2)) {
                    // The first bite must not push the target away from the second one.
                    if (!bitten.get(i).contains(target.getUniqueId())
                            && combat.strike(player, target, cast.number("damage", 12))) {
                        bitten.get(i).add(target.getUniqueId());
                        if (prey[0] == null && bitten.get(1 - i).contains(target.getUniqueId())) {
                            prey[0] = Cast.middle(target);
                        }
                        combat.tether(target, 12);
                        cast.impactSound(mouth);
                        cast.burst(Cast.middle(target), 0.4);
                        combat.ignite(target, cast.ticks("burn", 3));
                    }
                }
            }
            return prey[0] == null;
        }, () -> {
            double radius = cast.number("explosion-radius", 4.5);
            Location center = prey[0] != null ? prey[0] : start.clone().add(direction.clone().multiply(end[0]));
            cast.effects().nova(cast.weapon(), center, radius);
            cast.effects().sonic(cast.weapon(), center, direction, radius);
            cast.effects().shockwave(cast.weapon(), combat.ground(center), radius * 1.2);
            moves.scatter(cast, center, 8, radius, List.of(Material.AMETHYST_BLOCK, Material.CRYING_OBSIDIAN));
            moves.explode(cast, center, radius, cast.number("explosion-damage", 30),
                    target -> combat.launch(target, center, cast.number("launch", 0.6)));
        });
        return null;
    }

    /** Axes fall from the sky and pin down whom they hit, until the last one comes, which is as big as a house. */
    private String rainOfAxes(Cast cast) {
        Player player = cast.player();
        Location center = combat.aimedPoint(player, cast.number("range", 16));
        double radius = cast.number("radius", 5);
        int axes = Math.clamp(cast.params().integer("axes", 7), 0, 20);
        int pause = 4;
        int fall = 6;
        int warning = 8;
        int last = warning + axes * pause + 8;
        ItemStack axe = moves.held(player);
        // Nobody is hit by more than two of the small ones.
        Map<UUID, Integer> hits = new HashMap<>();
        cast.useSound();
        cast.effects().animate(4, (last + fall) / 4, step -> {
            cast.effects().rune(cast.weapon(), center, radius, 9, step * 0.12);
            cast.visuals().draw(cast.weapon(), center.clone().add(0, 13, 0),
                    Shapes.circle(radius * 0.8, 24, -step * 0.2), 3, 4);
        });
        for (int i = 0; i < axes; i++) {
            double distance = radius * 0.8 * Math.sqrt((i + 0.6) / axes);
            Location place = combat.ground(center.clone().add(Math.cos(i * 2.4) * distance, 1.5,
                    Math.sin(i * 2.4) * distance));
            int delay = warning + i * pause;
            cast.effects().props().fallingSword(place, axe, 2.6f, delay, fall, 30);
            timeline.later(player, delay + fall, () -> {
                cast.impactSound(place);
                cast.burst(place.clone().add(0, 0.4, 0), 0.5);
                cast.effects().shockwave(cast.weapon(), place, 2.4);
                for (LivingEntity target : combat.around(player, place.clone().add(0, 0.5, 0), 2.4)) {
                    if (hits.getOrDefault(target.getUniqueId(), 0) < 2
                            && combat.strike(player, target, cast.number("damage", 10))
                            && hits.merge(target.getUniqueId(), 1, Integer::sum) == 1) {
                        combat.bind(player, target, last - delay);
                    }
                }
            });
        }
        cast.effects().props().fallingSword(center, axe, 8f, last, fall, 40);
        timeline.later(player, last + fall, () -> {
            platform.lightning(center);
            for (int i = 0; i < 3; i++) {
                cast.effects().bolt(cast.weapon(), center.clone().add(0, 13, 0), center, 1);
            }
            cast.effects().shockwave(cast.weapon(), center, radius * 1.6);
            cast.effects().nova(cast.weapon(), center.clone().add(0, 0.5, 0), radius);
            cast.effects().spikes(center, radius * 0.7, Material.POLISHED_BLACKSTONE, 0.5f, 1.8f, 30);
            moves.explode(cast, center.clone().add(0, 0.5, 0), radius, cast.number("final-damage", 40),
                    target -> combat.launch(target, center, cast.number("launch", 0.8)));
        });
        return null;
    }

    /** An old tree grows in a moment. Its roots hold everybody in front of the player until it falls on them. */
    private String ancientTreefall(Cast cast) {
        Player player = cast.player();
        Vector direction = SharedMoves.flatDirection(player);
        double height = cast.number("range", 10);
        Location root = combat.ground(player.getLocation().add(direction.clone().multiply(1.5)));
        cast.useSound();
        cast.effects().rune(cast.weapon(), root, 2.2, 6, 0);
        cast.effects().swirl(cast.weapon(), root, 1.6, 6, 14);
        cast.effects().props().tree(root, direction, Material.OAK_LOG, Material.FLOWERING_AZALEA_LEAVES,
                (float) height);
        for (LivingEntity target : moves.along(cast, root.clone().add(0, 0.6, 0), direction, height + 1,
                cast.number("width", 5) / 2)) {
            // Whether this hit goes through decides if the target may be held.
            if (combat.strike(player, target, cast.number("root-damage", 4))) {
                combat.bind(player, target, Props.TREE_FALL + cast.ticks("root", 1));
                cast.effects().tendril(cast.weapon(), root, Cast.middle(target));
            }
        }
        // The shadow of the tree says who has to leave.
        cast.effects().animate(3, Props.TREE_FALL / 3, step -> cast.visuals().draw(cast.weapon(),
                root.clone().add(0, 0.15, 0), Shapes.line(new Vector(),
                        direction.clone().multiply(height), 0.5), 1.2, 6));
        timeline.later(player, Props.TREE_FALL, () -> {
            Location line = root.clone().add(0, 0.6, 0);
            cast.impactSound(line.clone().add(direction.clone().multiply(height * 0.7)));
            for (double way = 1; way <= height + 1; way += 3) {
                Location place = root.clone().add(direction.clone().multiply(way));
                cast.effects().shockwave(cast.weapon(), place, 3);
                cast.burst(place.clone().add(0, 0.5, 0), 1);
            }
            moves.scatter(cast, root.clone().add(direction.clone().multiply(height)), 10, 4,
                    List.of(Material.FLOWERING_AZALEA_LEAVES, Material.MOSS_BLOCK));
            for (LivingEntity target : moves.along(cast, line, direction, height + 1, cast.number("width", 5) / 2)) {
                if (combat.hit(player, target, cast.number("damage", 42))) {
                    combat.slow(target, cast.ticks("slow", 3), cast.params().integer("slow-level", 3));
                }
            }
        });
        return null;
    }

    /** The axe jumps from one enemy to the next and back again if there are only a few, and brings their blood. */
    private String bloodHunt(Cast cast) {
        Player player = cast.player();
        LivingEntity first = combat.lookedAt(player, cast.number("range", 16));
        if (first == null) {
            return "ability.no-target";
        }
        int most = Math.max(1, cast.params().integer("max-targets", 6));
        int each = Math.max(1, cast.params().integer("strikes", 3));
        Location[] axe = {player.getEyeLocation().subtract(0, 0.4, 0)};
        LivingEntity[] prey = {first};
        Map<UUID, Integer> caught = new HashMap<>();
        // How many strikes there were, and for how long the axe still turns around the same target.
        int[] count = {0, 0};
        double[] healing = {cast.number("max-heal", 8)};
        cast.useSound();
        cast.effects().sonic(cast.weapon(), axe[0].clone(), player.getEyeLocation().getDirection(), 1.4);
        cast.effects().props().whirl(moves.held(player), 2.2f, Props.upright(player.getEyeLocation().getDirection()),
                -2.3f, 200, step -> axe[0] == null || !player.isValid() ? null : axe[0].clone());
        timeline.repeat(player, 0, 1, 200, step -> {
            boolean home = prey[0] == null;
            Location goal = home ? cast.body() : Cast.middle(prey[0]);
            if (goal.getWorld() != axe[0].getWorld()) {
                return false;
            }
            if (count[1] > 0) {
                double angle = 2 * Math.PI * count[1]-- / TURN_TICKS;
                axe[0] = goal.clone().add(Math.cos(angle) * 1.5, 0.3, Math.sin(angle) * 1.5);
                cast.visuals().draw(cast.weapon(), axe[0], Shapes.sphere(0.25, 6), 1.3, 3);
                return true;
            }
            Vector way = goal.toVector().subtract(axe[0].toVector());
            double speed = 1.3;
            if (way.length() > speed) {
                Vector part = way.normalize().multiply(speed);
                cast.visuals().draw(cast.weapon(), axe[0], Shapes.line(new Vector(), part, 0.2), 1.5, 3);
                cast.effects().comet(cast.weapon(), axe[0], part.clone().normalize(), step, 0.6);
                axe[0] = axe[0].clone().add(part);
                return true;
            }
            if (home) {
                return false;
            }
            axe[0] = goal.clone();
            LivingEntity struck = prey[0];
            strike(cast, struck, healing);
            caught.merge(struck.getUniqueId(), 1, Integer::sum);
            // First those it has struck least, and among them the nearest one.
            prey[0] = ++count[0] >= most ? null : combat.around(player, goal, cast.number("jump", 8)).stream()
                    .filter(target -> caught.getOrDefault(target.getUniqueId(), 0) < each)
                    .min(Comparator.comparingInt(target -> caught.getOrDefault(target.getUniqueId(), 0) * 2
                            + (target.equals(struck) ? 1 : 0))).orElse(null);
            count[1] = struck.equals(prey[0]) ? TURN_TICKS : 0;
            return true;
        }, () -> {
            axe[0] = null;
            cast.effects().nova(cast.weapon(), cast.body(), 1.4);
        });
        return null;
    }

    private void strike(Cast cast, LivingEntity target, double[] healing) {
        if (combat.strike(cast.player(), target, cast.number("damage", 16))) {
            combat.tether(target, 2 * TURN_TICKS);
            Location middle = Cast.middle(target);
            cast.impactSound(middle);
            cast.burst(middle, 0.5);
            cast.effects().cross(cast.weapon(), middle, SharedMoves.flatDirection(cast.player()), 1.5);
            cast.effects().tendril(cast.weapon(), middle, cast.body());
            double heal = Math.min(healing[0], cast.number("heal", 2));
            healing[0] -= heal;
            Combat.heal(cast.player(), heal);
        }
    }
}
