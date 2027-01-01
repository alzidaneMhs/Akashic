package io.github.azenenen.akashic.ability;

import java.util.Map;
import org.bukkit.Location;
import org.bukkit.Material;
import org.bukkit.entity.LivingEntity;
import org.bukkit.entity.Player;
import org.bukkit.potion.PotionEffect;
import org.bukkit.potion.PotionEffectType;
import org.bukkit.util.Vector;

/** The judgment of Seraphim. The numbers here only apply when weapons.yml leaves them out. */
final class LightAbilities {

    /** How high above the ground the halo appears. */
    private static final double HEAVEN = 9;

    private final Combat combat;
    private final Timeline timeline;
    private final SharedMoves moves;

    LightAbilities(Combat combat, Timeline timeline, SharedMoves moves) {
        this.combat = combat;
        this.timeline = timeline;
        this.moves = moves;
    }

    Map<String, ActiveAbility> all() {
        return Map.of("divine_judgment", this::divineJudgment);
    }

    /** Light holds everybody while blades come down around them, and the last one ends it. */
    private String divineJudgment(Cast cast) {
        Player player = cast.player();
        Location center = combat.aimedPoint(player, cast.number("range", 24));
        Location middle = center.clone().add(0, 0.5, 0);
        double radius = cast.number("radius", 6.5);
        int delay = Math.max(12, cast.ticks("delay", 1.4));
        int lances = Math.clamp(cast.params().integer("lances", 6), 0, 12);
        int interval = Math.max(1, cast.ticks("holy-interval", 0.5));
        int pulses = Math.max(0, cast.ticks("holy-duration", 5) / interval);
        int holy = pulses * interval;
        cast.useSound();
        double shield = cast.number("absorption", 3);
        Combat.shield(player, shield, shield, cast.ticks("absorption-time", 6));
        int guarded = cast.ticks("resistance", 5);
        if (guarded > 0) {
            player.addPotionEffect(new PotionEffect(PotionEffectType.RESISTANCE, guarded, 0));
        }
        wings(cast, delay);
        heaven(cast, center, radius, delay, holy);
        for (LivingEntity target : combat.around(player, middle, radius)) {
            // Whether this first touch goes through decides if the target may be held.
            if (combat.strike(player, target, cast.number("gather-damage", 1))) {
                combat.bind(player, target, delay + cast.ticks("root", 1));
                cast.visuals().draw(cast.weapon(), Cast.middle(target), Shapes.sphere(0.9, 18), 1.2, 5);
            }
        }
        for (int i = 0; i < lances; i++) {
            lance(cast, center, radius, 2 * Math.PI * i / lances, 4 + i * (delay - 9) / lances, delay + holy);
        }
        timeline.later(player, delay, () -> {
            cast.effects().pillar(cast.weapon(), center, 20);
            cast.effects().swirl(cast.weapon(), center, radius, 5, 20);
            cast.effects().shockwave(cast.weapon(), center, radius * 1.5);
            cast.effects().nova(cast.weapon(), middle, radius);
            moves.explode(cast, middle, radius, cast.number("damage", 15), target -> { });
            sanctify(cast, center, radius, interval, pulses);
        });
        return null;
    }

    /** A blade that comes down on the edge and stays there as long as the ground is holy. */
    private void lance(Cast cast, Location center, double radius, double angle, int falls, int end) {
        Player player = cast.player();
        Location place = combat.ground(center.clone().add(Math.cos(angle) * radius, 0.5, Math.sin(angle) * radius));
        int fall = 3;
        cast.effects().props().fallingSword(place, moves.held(player), 2.4f, falls, fall, end - falls - fall);
        timeline.later(player, falls + fall + 2, () -> {
            cast.visuals().sound(place, "minecraft:item.trident.hit_ground", 1, 1.5f);
            cast.visuals().draw(cast.weapon(), place, Shapes.line(new Vector(), new Vector(0, HEAVEN, 0), 0.35), 1.5, 8);
            // The light runs from the blade through everybody in the middle.
            cast.visuals().draw(cast.weapon(), place.clone().add(0, 0.6, 0), Shapes.line(new Vector(),
                    center.toVector().subtract(place.toVector()).multiply(2), 0.35), 1.2, 9);
            int shown = 0;
            for (LivingEntity target : combat.around(player, center.clone().add(0, 0.5, 0), radius)) {
                if (combat.strike(player, target, cast.number("lance-damage", 1)) && shown++ < 6) {
                    cast.effects().cross(cast.weapon(), Cast.middle(target), new Vector(Math.cos(angle), 0,
                            Math.sin(angle)), 0.9);
                }
            }
        });
    }

    /** Circles in the sky and on the ground. The halo between them comes down with the last blade and stays. */
    private void heaven(Cast cast, Location center, double radius, int delay, int holy) {
        int fall = 5;
        cast.effects().props().fallingSword(center, moves.held(cast.player()), 7.5f, delay - fall - 2, fall, 30);
        cast.effects().props().halo(Material.OCHRE_FROGLIGHT, radius, 14, delay + holy, delay / 2 + 2, step -> {
            double share = Math.min(1, step * 2.0 / delay);
            return center.clone().add(0, HEAVEN + (0.3 - HEAVEN) * share * share * share, 0);
        });
        Location sky = center.clone().add(0, HEAVEN, 0);
        cast.effects().animate(3, delay / 3, step -> {
            cast.effects().rune(cast.weapon(), center, radius, 6, step * 0.2);
            cast.visuals().draw(cast.weapon(), sky, Shapes.star(radius * 0.9, 8, 3, -step * 0.2, 7), 1.8, 0);
            cast.visuals().draw(cast.weapon(), sky, Shapes.circle(radius * 0.9, 40, step * 0.2), 1.8, 10);
        });
    }

    private void wings(Cast cast, int ticks) {
        Player player = cast.player();
        cast.effects().nova(cast.weapon(), cast.body(), 1.6);
        timeline.repeat(player, 0, 2, ticks / 2, step -> {
            Vector forward = SharedMoves.flatDirection(player);
            cast.visuals().draw(cast.weapon(), cast.body().add(0, 0.4, 0).subtract(forward.clone().multiply(0.3)),
                    Shapes.wings(forward, 2.4, 0.3 + Math.sin(step * 0.5) * 0.5, 56), 1.4, 9);
            return true;
        }, () -> { });
    }

    private void sanctify(Cast cast, Location center, double radius, int interval, int pulses) {
        if (pulses < 1) {
            return;
        }
        Player player = cast.player();
        timeline.repeat(player, interval, interval, pulses, step -> {
            cast.effects().rune(cast.weapon(), center, radius, 6, step * 0.12);
            cast.visuals().draw(cast.weapon(), center, Shapes.helix(radius * 0.95, 2.4, 0.25, 6, 42, step * 0.4), 1.3, 6);
            for (LivingEntity target : combat.around(player, center.clone().add(0, 0.5, 0), radius)) {
                if (combat.strike(player, target, cast.number("holy-damage", 0.5))) {
                    cast.visuals().draw(cast.weapon(), Cast.middle(target), Shapes.sphere(0.6, 10), 1.1, 5);
                }
            }
            if (player.getWorld() == center.getWorld() && player.getLocation().distance(center) <= radius + 0.5) {
                Combat.heal(player, cast.number("holy-heal", 0.25));
            }
            return true;
        }, () -> { });
    }
}
