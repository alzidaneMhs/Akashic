package io.github.azenenen.akashic.ability;

import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import org.bukkit.Location;
import org.bukkit.Material;
import org.bukkit.entity.LivingEntity;
import org.bukkit.entity.Player;
import org.bukkit.inventory.ItemStack;
import org.bukkit.util.Vector;

/** What Paradox does with time. The numbers here only apply when weapons.yml leaves them out. */
final class TimeAbilities {

    /** Ticks between two blades when time runs again. */
    private static final int BLADE_TICKS = 2;
    /** Everybody is hit, but only this many are surrounded by blades, so that a crowd does not cost too much. */
    private static final int SURROUNDED = 6;

    private final Combat combat;
    private final Timeline timeline;
    private final SharedMoves moves;

    TimeAbilities(Combat combat, Timeline timeline, SharedMoves moves) {
        this.combat = combat;
        this.timeline = timeline;
        this.moves = moves;
    }

    Map<String, ActiveAbility> all() {
        return Map.of("time_stop", this::timeStop);
    }

    /**
     * Time stands still for everybody but the player. Every blade set in the meantime strikes afterwards, and until the
     * last one has done so nobody gets away.
     */
    private String timeStop(Cast cast) {
        Player player = cast.player();
        Location center = combat.ground(player.getLocation());
        double radius = cast.number("radius", 6.5);
        int cuts = Math.clamp(cast.params().integer("cuts", 6), 1, 12);
        int duration = Math.clamp(cast.ticks("duration", 2), 10, 200);
        int over = duration + (cuts + 1) * BLADE_TICKS;
        double health = player.getHealth();
        cast.useSound();
        clock(cast, center, radius, duration, over);
        ItemStack blade = moves.held(player);
        List<LivingEntity> held = new ArrayList<>();
        for (LivingEntity target : combat.around(player, center.clone().add(0, 1, 0), radius)) {
            // Whether this hit goes through decides if the target may be held.
            if (combat.strike(player, target, cast.number("damage", 6))) {
                int ticks = combat.still(target, over, cast.ticks("elytra-shut", 2));
                combat.numb(target, over, cast.params().integer("numb-level", 4));
                if (held.size() < SURROUNDED) {
                    surround(cast, target, blade, duration, cuts, ticks >= duration);
                }
                held.add(target);
            }
        }
        timeline.later(player, duration, () -> {
            // What happened to the player in the meantime did not happen.
            Combat.heal(player, Math.min(health - player.getHealth(), cast.number("rewind-max", 8)));
            cast.effects().swirl(cast.weapon(), player.getLocation(), 1.1, 2.2, 12);
            cast.effects().shockwave(cast.weapon(), center, radius);
        });
        timeline.repeat(player, duration + BLADE_TICKS, BLADE_TICKS, cuts, step -> {
            boolean last = step == cuts - 1;
            double damage = last ? cast.number("final-damage", 32) : cast.number("damage", 6);
            for (int i = 0; i < held.size(); i++) {
                LivingEntity target = held.get(i);
                if (!reach(cast, center, target, damage) || i >= SURROUNDED) {
                    continue;
                }
                cast.effects().cross(cast.weapon(), Cast.middle(target), direction(step), last ? 1.8 : 1);
                if (last) {
                    cast.impactSound(Cast.middle(target));
                    cast.burst(Cast.middle(target), 0.4);
                    if (i < SURROUNDED / 2) {
                        cast.effects().nova(cast.weapon(), Cast.middle(target), 1.4);
                    }
                }
            }
            return true;
        }, () -> cast.effects().nova(cast.weapon(), center.clone().add(0, 1, 0), radius));
        return null;
    }

    /** The blades do not follow somebody who was brought away, for example by a command. */
    private boolean reach(Cast cast, Location center, LivingEntity target, double damage) {
        return target.getWorld() == center.getWorld()
                && target.getLocation().distance(center) <= 2 * cast.number("radius", 6.5)
                && combat.strike(cast.player(), target, damage);
    }

    private static Vector direction(int number) {
        double angle = number * 2.4;
        return new Vector(Math.cos(angle), 0, Math.sin(angle));
    }

    /** Blades that appear around a target one after another, and stay in the air until time runs again. */
    private void surround(Cast cast, LivingEntity target, ItemStack blade, int duration, int cuts, boolean still) {
        double far = 1.6 + target.getWidth() / 2;
        for (int i = 0; i < cuts; i++) {
            Vector way = direction(i).setY(i % 3 * 0.45 - 0.2).normalize();
            int number = i;
            int appears = 3 + i * (duration - 8) / cuts;
            // The display needs two ticks before it can move.
            int waits = duration + (i + 1) * BLADE_TICKS - appears - 3;
            timeline.later(cast.player(), appears, () -> {
                if (!target.isValid()) {
                    return;
                }
                Vector away = way.clone().multiply(far);
                cast.effects().props().poised(blade, 1.5f, () -> target.isValid() ? Cast.middle(target) : null, away,
                        number, waits, BLADE_TICKS, still);
                cast.visuals().draw(cast.weapon(), Cast.middle(target).add(away), Shapes.sphere(0.3, 6), 1, 0);
            });
        }
    }

    /** A clock on the ground whose hands stop, and run backwards at the end. */
    private void clock(Cast cast, Location center, double radius, int duration, int life) {
        Location face = center.clone().add(0, 0.12, 0);
        for (int hour = 0; hour < 12; hour++) {
            double angle = Math.PI * hour / 6;
            boolean large = hour % 3 == 0;
            cast.effects().props().spike(center.clone().add(Math.cos(angle) * radius, -0.05, Math.sin(angle) * radius),
                    large ? Material.GOLD_BLOCK : Material.QUARTZ_BLOCK, large ? 0.35f : 0.22f, large ? 1.5f : 0.9f,
                    (float) -angle, 0, life);
        }
        // In steps of two ticks. They slow down within the first ten ticks.
        int stopped = duration / 2;
        cast.effects().props().hand(face, Material.GOLD_BLOCK, (float) (radius * 0.85), 0.2f, life, step ->
                step < stopped ? turned(step) : turned(5) - (step - stopped) * 1.2);
        cast.effects().props().hand(face, Material.OXIDIZED_COPPER, (float) (radius * 0.55), 0.32f, life, step ->
                2 + (step < stopped ? turned(step) : turned(5) - (step - stopped) * 1.2) / 3);
        cast.effects().nova(cast.weapon(), center.clone().add(0, 1, 0), radius);
        timeline.repeat(cast.player(), 0, 5, Math.max(1, life / 5), step -> {
            cast.visuals().draw(cast.weapon(), face, Shapes.circle(radius, 56, 0), 1.6, 0);
            cast.visuals().draw(cast.weapon(), face, Shapes.dial(radius), 1.3, 0);
            // Dust that hangs in the air.
            cast.visuals().draw(cast.weapon(), center.clone().add(0, 1, 0), Shapes.sphere(radius * 0.75, 28), 0.8, 0);
            if (step * 5 < duration) {
                cast.visuals().sound(center, "minecraft:block.note_block.hat", 1.2f, step % 2 == 0 ? 1.7f : 1.3f);
            }
            return true;
        }, () -> { });
    }

    /** The angle of the long hand after so many steps, faster at first. */
    private static double turned(int step) {
        int moving = Math.min(step, 5);
        return moving * 1.5 - moving * moving * 0.15;
    }
}
