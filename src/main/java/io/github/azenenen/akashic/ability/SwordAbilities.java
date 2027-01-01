package io.github.azenenen.akashic.ability;

import io.github.azenenen.akashic.core.Platform;
import java.util.HashMap;
import java.util.LinkedHashSet;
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

/** The abilities of the swords. The numbers here only apply when weapons.yml leaves them out. */
final class SwordAbilities {

    /** How long the chains of Abyssal Verdict pull at most. */
    private static final int DRAG_TICKS = 16;

    private final Combat combat;
    private final Timeline timeline;
    private final Platform platform;
    private final SharedMoves moves;

    SwordAbilities(Combat combat, Timeline timeline, Platform platform, SharedMoves moves) {
        this.combat = combat;
        this.timeline = timeline;
        this.platform = platform;
        this.moves = moves;
    }

    Map<String, ActiveAbility> all() {
        return Map.ofEntries(
                Map.entry("echo_strike", this::echoStrike),
                Map.entry("void_collapse", this::voidCollapse),
                Map.entry("blood_pact", this::bloodPact),
                Map.entry("execution_mark", this::executionMark));
    }

    /** Several cries, each carried by a shadow of the saber. Everybody they touched resonates in the end. */
    private String echoStrike(Cast cast) {
        Player player = cast.player();
        Vector direction = player.getEyeLocation().getDirection();
        int waves = Math.clamp(cast.params().integer("waves", 3), 1, 8);
        int pause = Math.max(1, cast.ticks("wave-delay", 0.35));
        double range = cast.number("range", 14);
        Set<LivingEntity> marked = new LinkedHashSet<>();
        cast.effects().rune(cast.weapon(), player.getLocation(), 2.4, 7, 0);
        cry(cast, direction, range, 0, marked);
        for (int i = 1; i < waves; i++) {
            int number = i;
            timeline.later(player, i * pause, () -> cry(cast, player.getEyeLocation().getDirection(), range, number,
                    marked));
        }
        timeline.later(player, (waves - 1) * pause + (int) range + cast.ticks("echo-delay", 0.3), () ->
                resonate(cast, List.copyOf(marked)));
        return null;
    }

    private void cry(Cast cast, Vector direction, double range, int number, Set<LivingEntity> marked) {
        Player player = cast.player();
        Location mouth = player.getEyeLocation().subtract(0, 0.4, 0);
        Vector side = Effects.sideOf(direction);
        cast.useSound();
        // The rings of the sound get wider on their way.
        for (int i = 0; i < 4; i++) {
            Location ring = mouth.clone().add(direction.clone().multiply(1 + i * range / 4));
            double size = 0.9 + i * 0.6;
            timeline.later(player, 1 + (int) (i * range / 4), () -> {
                if (!platform.isSolid(ring)) {
                    cast.effects().sonic(cast.weapon(), ring, direction, size);
                }
            });
        }
        // Every cry has one saber more, side by side.
        ItemStack saber = moves.held(player);
        for (int i = 0; i <= number; i++) {
            double offset = (i - number / 2.0) * 1.5;
            cast.effects().props().thrown(saber, 2.4f, mouth.clone().add(side.clone().multiply(offset)),
                    direction, range, (float) (number * 0.9 + i), 1, (int) range);
        }
        moves.wave(cast, direction, range, cast.number("width", 4.5), 1.1, target -> {
            if (combat.hit(player, target, cast.number("damage", 4), true)) {
                marked.add(target);
                cast.effects().cross(cast.weapon(), Cast.middle(target), direction, 1.3);
                cast.burst(Cast.middle(target), 0.3);
            }
        });
    }

    /** The sound inside of the targets breaks out, and jumps from one to the next. */
    private void resonate(Cast cast, List<LivingEntity> marked) {
        Location last = null;
        for (LivingEntity target : marked) {
            if (!target.isValid() || target.getWorld() != cast.player().getWorld()) {
                continue;
            }
            Location middle = Cast.middle(target);
            if (combat.hit(cast.player(), target, cast.number("echo-damage", 6), true)) {
                cast.impactSound(middle);
                cast.burst(middle, 0.4);
                cast.effects().nova(cast.weapon(), middle, 2.4);
                cast.effects().shockwave(cast.weapon(), target.getLocation(), 3.2);
                cast.effects().pillar(cast.weapon(), target.getLocation(), 5);
                combat.slow(target, cast.ticks("slow", 1.5), cast.params().integer("slow-level", 2));
                if (last != null) {
                    cast.effects().bolt(cast.weapon(), last, middle, 0.4);
                }
                last = middle;
            }
        }
    }

    /** Rifts open all around a place, and a blade comes out of each. Then the void in the middle collapses. */
    private String voidCollapse(Cast cast) {
        Player player = cast.player();
        Location ground = combat.aimedPoint(player, cast.number("range", 14));
        Location center = ground.clone().add(0, 1.3, 0);
        double radius = cast.number("radius", 5);
        int rifts = Math.clamp(cast.params().integer("rifts", 8), 1, 16);
        int interval = Math.max(1, cast.ticks("interval", 0.15));
        int opening = 8;
        int end = opening + rifts * interval + 6;
        cast.useSound();
        cast.effects().props().core(center, Material.CRYING_OBSIDIAN, 1.2f, end);
        cast.effects().rune(cast.weapon(), ground, radius, 8, 0);
        cast.effects().swirl(cast.weapon(), ground, radius, 1.2, end);
        ItemStack sword = moves.held(player);
        for (int i = 0; i < rifts; i++) {
            // One after another on opposite sides.
            double angle = 2 * Math.PI * (i / 2 + (i % 2 == 0 ? 0 : (rifts + 1) / 2)) / rifts;
            Location rift = center.clone().add(Math.cos(angle) * radius, 0.3 + i % 3, Math.sin(angle) * radius);
            Vector way = center.toVector().subtract(rift.toVector()).normalize();
            int number = i;
            timeline.later(player, 1 + i / 2, () -> cast.effects().props().rift(rift, way, 2.6f, end));
            timeline.later(player, opening + i * interval, () -> blade(cast, sword, center, radius, rift, way, number));
        }
        // Whether the first small hit went through decides if the target may be pulled.
        Map<UUID, Boolean> caught = new HashMap<>();
        timeline.repeat(player, 0, 2, end / 2, step -> {
            for (LivingEntity target : combat.around(player, center, radius)) {
                Boolean before = caught.putIfAbsent(target.getUniqueId(), false);
                if (before == null && combat.hit(player, target, cast.number("pull-damage", 1))) {
                    caught.put(target.getUniqueId(), true);
                    combat.denyHealing(target, cast.ticks("no-heal", 6));
                }
                if (caught.get(target.getUniqueId())) {
                    combat.pull(target, center, cast.number("pull", 0.4));
                }
            }
            return true;
        }, () -> {
            cast.effects().nova(cast.weapon(), center, radius);
            cast.effects().shockwave(cast.weapon(), ground, radius * 1.4);
            cast.effects().pillar(cast.weapon(), ground, 9);
            moves.explode(cast, center, radius, cast.number("collapse-damage", 10), target -> { });
        });
        return null;
    }

    /** One blade that flies out of a rift and through the middle to the other side. */
    private void blade(Cast cast, ItemStack sword, Location center, double radius, Location rift, Vector way,
                       int number) {
        cast.effects().props().thrown(sword, 2.6f, rift, way, radius * 2, number * 0.8f, 1, 5);
        cast.visuals().sound(rift, "minecraft:item.trident.throw", 1, 0.6f + number * 0.06f);
        cast.visuals().draw(cast.weapon(), rift, Shapes.ring(way, 0.9, 14, 0), 1.6, 5);
        timeline.later(cast.player(), 4, () -> {
            cast.visuals().draw(cast.weapon(), rift,
                    Shapes.line(way.clone().multiply(radius * 0.5), way.clone().multiply(radius * 1.8), 0.4), 1.4, 6);
            int shown = 0;
            for (LivingEntity target : combat.around(cast.player(), center, radius)) {
                // In a crowd the cuts on the nearest ones are enough to see.
                if (combat.strike(cast.player(), target, cast.number("damage", 2)) && shown++ < 6) {
                    cast.effects().cross(cast.weapon(), Cast.middle(target), way, 0.8);
                }
            }
        });
    }

    @SuppressWarnings("deprecation") // The replacement for getMaxHealth has a different name in every version.
    private String bloodPact(Cast cast) {
        Player player = cast.player();
        double left = player.getHealth() - player.getMaxHealth() * cast.number("health-cost-percent", 10) / 100;
        // Never below one health point, whatever the configuration says.
        if (left < Math.max(1, cast.number("min-health", 4))) {
            return "ability.low-health";
        }
        player.setHealth(left);
        double shield = cast.number("absorption", 8);
        int shieldTicks = cast.ticks("absorption-time", 12);
        Combat.shield(player, shield, shield, shieldTicks);
        cast.useSound();
        cast.burst(cast.body(), 0.4);
        cast.effects().rune(cast.weapon(), player.getLocation(), 1.8, 5, 0);
        cast.effects().nova(cast.weapon(), cast.body(), 1.6);
        double seconds = cast.number("duration", 8);
        boolean[] waiting = {true};
        // The blood keeps circling until the pact is fulfilled.
        timeline.repeat(player, 2, 3, (int) (seconds * 20 / 3), step -> {
            if (waiting[0]) {
                cast.visuals().draw(cast.weapon(), player.getLocation(),
                        Shapes.helix(0.9, 2.1, 1, 2, 10, step * 0.7), 1.2, 0);
            }
            return waiting[0];
        }, () -> { });
        combat.boostNextHit(player, "blood_pact", null, cast.weapon().key(), seconds,
                cast.number("damage", 9), (target, dealt) -> {
                    waiting[0] = false;
                    // Later, so that the hit itself is finished first.
                    timeline.later(player, 1, () -> drink(cast, target, dealt, shieldTicks));
                });
        return null;
    }

    /** The blood of the target and of everybody around it goes to the player. */
    private void drink(Cast cast, LivingEntity target, double dealt, int shieldTicks) {
        Player player = cast.player();
        double most = cast.number("max-absorption", 12);
        Combat.healOrShield(player, Math.min(cast.number("max-heal", 12), cast.number("heal", 4)
                + dealt * cast.number("lifesteal-percent", 60) / 100), most, shieldTicks);
        Location middle = Cast.middle(target);
        cast.impactSound(middle);
        cast.burst(middle, 0.4);
        cast.effects().cross(cast.weapon(), middle, SharedMoves.flatDirection(player), 1.9);
        cast.effects().nova(cast.weapon(), middle, 1.8);
        cast.effects().spikes(target.getLocation(), 1.8, Material.REDSTONE_BLOCK, 0.24f, 1.7f, 24);
        cast.effects().tendril(cast.weapon(), middle, cast.body());
        double radius = cast.number("drain-radius", 5);
        cast.effects().shockwave(cast.weapon(), target.getLocation(), radius);
        for (LivingEntity other : combat.around(player, target.getLocation(), radius)) {
            if (!other.equals(target) && combat.strike(player, other, cast.number("drain-damage", 4))) {
                moves.flyHome(cast, Cast.middle(other), () ->
                        Combat.healOrShield(player, cast.number("drain-heal", 1.5), most, shieldTicks));
            }
        }
    }

    /** Chains drag the target to the player. Then a blade falls on it, sooner if the player strikes it. */
    private String executionMark(Cast cast) {
        Player player = cast.player();
        double range = cast.number("range", 22);
        LivingEntity looked = combat.lookedAt(player, range);
        // Otherwise whoever is closest to that place.
        LivingEntity target = looked != null ? looked : combat.around(player, combat.aimedPoint(player, range),
                cast.number("aim-radius", 4), 1).stream().findFirst().orElse(null);
        if (target == null) {
            return "ability.no-target";
        }
        cast.useSound();
        // Whether the chains go through decides if the target may be moved.
        if (!combat.strike(player, target, cast.number("chain-damage", 3))) {
            return null;
        }
        int ticks = Math.max(DRAG_TICKS + 5, cast.ticks("duration", 3));
        double seconds = ticks / 20.0;
        boolean[] marked = {true};
        Location[] last = {target.getLocation()};
        Runnable verdict = () -> {
            if (marked[0]) {
                marked[0] = false;
                // Who got away, for example with a command, is not followed there.
                if (!target.isValid() || Combat.isStillNear(target, last[0])) {
                    judge(cast, target);
                }
            }
        };
        // The key allows one mark per player, so a new one replaces the old. Later, so that the hit is finished first.
        combat.boostNextHit(player, "execution_mark", target, null, seconds, cast.number("damage", 8),
                (hit, dealt) -> timeline.later(player, 1, verdict));
        timeline.later(player, ticks, verdict);
        combat.tether(target, ticks);
        int[] dragged = {0};
        timeline.repeat(player, 0, 1, DRAG_TICKS, step -> {
            dragged[0] = step;
            if (!target.isValid() || target.getWorld() != player.getWorld()) {
                return false;
            }
            double far = target.getLocation().distance(player.getLocation());
            if (far > 3) {
                combat.pull(target, player.getLocation(), Math.min(1.3, far * 0.22));
            }
            if (step % 2 == 0) {
                chains(cast, target);
            }
            return far > 3;
        }, () -> {
            if (marked[0]) {
                combat.bind(player, target, cast.ticks("root", 2));
                // They close together with the fall of the blade.
                int left = ticks - dragged[0];
                cast.effects().jaws(target.getLocation(), 1.9 + target.getWidth() / 2, Material.SCULK, 6,
                        Math.max(6, left - 5), left + 8);
            }
        });
        cast.effects().hang(moves.held(player), target, ticks, () -> marked[0]);
        timeline.repeat(player, 0, 4, ticks / 4, step -> {
            if (marked[0] && !target.isValid()) {
                // At once, before a player who died is back.
                verdict.run();
            } else if (marked[0] && !Combat.isStillNear(target, last[0])) {
                marked[0] = false;
            }
            if (!marked[0]) {
                return false;
            }
            last[0] = target.getLocation();
            cast.effects().rune(cast.weapon(), target.getLocation(), 1.4 + target.getWidth() / 2, 3, step * 0.35);
            cast.visuals().draw(cast.weapon(), target.getLocation(), Shapes.helix(0.5 + target.getWidth() / 2,
                    target.getHeight() + 1.5, 2, 2, 22, -step * 0.6), 1.3, 6);
            return true;
        }, () -> { });
        return null;
    }

    private void chains(Cast cast, LivingEntity target) {
        Location body = cast.body();
        Vector way = Cast.middle(target).toVector().subtract(body.toVector());
        Vector side = Effects.sideOf(way.lengthSquared() < 0.01 ? new Vector(1, 0, 0) : way.clone().normalize());
        for (double offset : new double[] {-0.5, 0.5}) {
            cast.visuals().draw(cast.weapon(), body, Shapes.arch(side.clone().multiply(offset), way, offset, 0.3), 1.3, 9);
        }
    }

    /** The blade above the target comes down on it, and its shadow cuts everybody beside it. */
    private void judge(Cast cast, LivingEntity target) {
        Player player = cast.player();
        if (target.getWorld() != player.getWorld()) {
            return;
        }
        Location ground = target.getLocation();
        Location middle = Cast.middle(target);
        boolean weak = Combat.healthPercent(target) < cast.number("execute-percent", 50);
        combat.strike(player, target, cast.number("verdict-damage", 16) + (weak ? cast.number("execute-damage", 6) : 0));
        cast.impactSound(middle);
        cast.burst(middle, 0.5);
        cast.effects().props().fallingSword(ground, moves.held(player), 6, 0, 3, 18);
        cast.effects().cross(cast.weapon(), middle, SharedMoves.flatDirection(player), 2.4);
        cast.effects().nova(cast.weapon(), middle, weak ? 4 : 2.8);
        cast.effects().pillar(cast.weapon(), ground, 12);
        double radius = cast.number("radius", 5);
        cast.effects().shockwave(cast.weapon(), ground, radius);
        cast.effects().spikes(ground, radius * 0.6, Material.SCULK, 0.35f, 2, 22);
        for (LivingEntity other : combat.around(player, ground.clone().add(0, 0.5, 0), radius)) {
            if (!other.equals(target) && combat.strike(player, other, cast.number("shock-damage", 6))) {
                cast.effects().cross(cast.weapon(), Cast.middle(other), SharedMoves.flatDirection(player), 0.9);
            }
        }
    }
}
