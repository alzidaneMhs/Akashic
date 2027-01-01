package io.github.azenenen.akashic.ability;

import io.github.azenenen.akashic.weapon.Weapon;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.UUID;
import org.bukkit.Location;
import org.bukkit.Material;
import org.bukkit.entity.LivingEntity;
import org.bukkit.entity.Player;
import org.bukkit.inventory.ItemStack;
import org.bukkit.util.Vector;

/** Abilities that need a blade in each hand. The numbers here only apply when weapons.yml leaves them out. */
final class PairAbilities {

    private static final float SIZE = 3.4f;
    /** In times of two ticks, as the blades are moved. */
    private static final int FLIGHT = 4;
    private static final double TURN = 0.5;
    private static final int THRUST_TICKS = 4;

    private final Combat combat;
    private final Timeline timeline;
    private final SharedMoves moves;

    PairAbilities(Combat combat, Timeline timeline, SharedMoves moves) {
        this.combat = combat;
        this.timeline = timeline;
        this.moves = moves;
    }

    Map<String, ActiveAbility> all() {
        return Map.of("binary_star", this::binaryStar);
    }

    /** Both blades fly away, circle everybody like two stars and cross in the middle. */
    private String binaryStar(Cast cast) {
        if (!cast.holdsPair()) {
            return "pair.needs-both";
        }
        Player player = cast.player();
        Location center = combat.aimedPoint(player, cast.number("range", 20));
        Location middle = center.clone().add(0, 0.8, 0);
        double radius = cast.number("radius", 6);
        int interval = Math.max(4, cast.ticks("interval", 0.5));
        int cuts = Math.clamp(cast.params().integer("cuts", 4), 1, 20);
        int end = cuts * interval;
        ItemStack right = moves.held(player);
        ItemStack left = player.getInventory().getItemInOffHand().clone();
        cast.useSound();
        circle(cast, right, false, center, radius, end);
        circle(cast, left, true, center, radius, end);
        cast.effects().animate(4, end / 4, step -> cast.effects().rune(cast.weapon(), center, radius, 6, step * 0.16));

        Set<UUID> caught = new HashSet<>();
        timeline.repeat(player, 0, interval, cuts + 1, step -> {
            boolean last = step == cuts;
            double damage = last ? cast.number("final-damage", 12)
                    : step == 0 ? cast.number("damage", 6) : cast.number("cut-damage", 2);
            for (LivingEntity target : combat.around(player, middle, radius, cast.params().integer("max-targets", 6))) {
                // Whether this hit goes through decides if the target may be held.
                if (!combat.strike(player, target, damage)) {
                    continue;
                }
                if (caught.add(target.getUniqueId())) {
                    combat.bind(player, target, end - step * interval + cast.ticks("stun", 0.5));
                }
                boolean ice = step % 2 == 1;
                if (ice || last) {
                    combat.slow(target, cast.ticks("slow", 2), cast.params().integer("slow-level", 2));
                }
                if (!ice || last) {
                    combat.ignite(target, cast.ticks("burn", 3));
                }
                if (step > 0 && !last) {
                    cast.effects().cross(cast.weapon().blade(ice), Cast.middle(target),
                            SharedMoves.flatDirection(player), 1.1);
                }
            }
            if (last) {
                burst(cast, center, radius);
                comeBack(cast, right, false, middle);
                comeBack(cast, left, true, middle);
            }
            return true;
        }, () -> { });
        // So that they meet in the middle when everything bursts.
        timeline.later(player, end - 2 * THRUST_TICKS, () -> {
            cross(cast, right, false, middle);
            cross(cast, left, true, middle);
        });
        return null;
    }

    private static Location hand(Player player, boolean left) {
        return player.getLocation().add(0, 1.1, 0)
                .add(Effects.sideOf(SharedMoves.flatDirection(player)).multiply(left ? -0.6 : 0.6));
    }

    private static Location between(Location from, Location to, double share, double height) {
        Vector way = to.toVector().subtract(from.toVector()).multiply(share);
        return from.clone().add(way).add(0, Math.sin(share * Math.PI) * height, 0);
    }

    private void circle(Cast cast, ItemStack blade, boolean left, Location center, double radius, int end) {
        Location start = hand(cast.player(), left);
        double side = left ? Math.PI : 0;
        int steps = end / 2;
        // They come closer and closer to each other.
        cast.effects().props().whirl(blade, SIZE, Props.flat(0.3), left ? -1.1f : 1.1f, end, step -> {
            double angle = side + step * TURN;
            double reach = reach(radius, step, steps);
            Location orbit = center.clone().add(Math.cos(angle) * reach, height(step, side), Math.sin(angle) * reach);
            return step < FLIGHT ? between(start, orbit, (double) step / FLIGHT, 1.5) : orbit;
        });
        Weapon colors = cast.weapon().blade(left);
        cast.effects().animate(2, steps, step -> {
            if (step < FLIGHT) {
                return;
            }
            double angle = side + step * TURN;
            Location height = center.clone().add(0, height(step, side), 0);
            cast.visuals().draw(colors, height, Shapes.arc(reach(radius, step, steps), angle - 1.3, angle, 16), 1.9, 4);
            cast.visuals().draw(colors, height, Shapes.arc(reach(radius, step, steps) * 0.82, angle - 0.9, angle, 9), 1.3, 0);
        });
    }

    private static double reach(double radius, int step, int steps) {
        return radius * (0.85 - 0.45 * step / Math.max(1, steps));
    }

    private static double height(int step, double side) {
        return 1.2 + Math.sin(step * 0.5 + side) * 0.5;
    }

    /** From above, one from each side, through the middle. */
    private static void cross(Cast cast, ItemStack blade, boolean left, Location middle) {
        Vector across = Effects.sideOf(SharedMoves.flatDirection(cast.player())).multiply(left ? -5 : 5);
        Location start = middle.clone().add(across).add(0, 5, 0);
        Vector way = middle.toVector().subtract(start.toVector());
        cast.effects().props().thrown(blade, SIZE * 1.3f, start, way.clone().normalize(), way.length(), 0,
                THRUST_TICKS - 2, THRUST_TICKS);
    }

    private void burst(Cast cast, Location center, double radius) {
        Location middle = center.clone().add(0, 0.8, 0);
        Weapon fire = cast.weapon().blade(false);
        Weapon ice = cast.weapon().blade(true);
        cast.impactSound(center);
        cast.burst(middle, radius / 4);
        cast.effects().cross(cast.weapon(), middle, SharedMoves.flatDirection(cast.player()), 3);
        cast.effects().nova(fire, middle, radius);
        cast.effects().nova(ice, middle, radius * 0.6);
        cast.effects().shockwave(fire, center, radius * 1.3);
        cast.effects().shockwave(ice, center, radius * 0.8);
        cast.effects().pillar(cast.weapon(), center, 7);
        int spikes = 10;
        for (int i = 0; i < spikes; i++) {
            double angle = 2 * Math.PI * i / spikes;
            cast.effects().props().spike(center.clone().add(Math.cos(angle) * radius * 0.6, -0.2,
                            Math.sin(angle) * radius * 0.6), i % 2 == 0 ? Material.MAGMA_BLOCK : Material.BLUE_ICE, 0.7f,
                    2.6f, (float) (Math.PI / 2 - angle), 0.5f, 16);
        }
        moves.scatter(cast, center, 10, radius,
                List.of(Material.MAGMA_BLOCK, Material.ICE, Material.SHROOMLIGHT, Material.PACKED_ICE));
    }

    private static void comeBack(Cast cast, ItemStack blade, boolean left, Location from) {
        int steps = 6;
        // Not through half the world, if the player was brought away in the meantime.
        cast.effects().props().whirl(blade, SIZE * 0.6f, Props.flat(0.3), left ? -1.1f : 1.1f, steps * 2, step ->
                Combat.isWithin(cast.player(), from, cast.number("range", 20) * 2)
                        ? between(from, hand(cast.player(), left), (double) step / steps, 2) : null);
    }
}
