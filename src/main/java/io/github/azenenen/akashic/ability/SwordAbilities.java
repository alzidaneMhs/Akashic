package io.github.azenenen.akashic.ability;

import io.github.azenenen.akashic.core.Platform;
import java.util.ArrayList;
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
import org.bukkit.potion.PotionEffect;
import org.bukkit.potion.PotionEffectType;
import org.bukkit.util.Vector;
import org.joml.Quaternionf;
import org.joml.Vector3f;

/** The abilities of the swords. The numbers here only apply when weapons.yml leaves them out. */
final class SwordAbilities {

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
                Map.entry("solar_burst", this::solarBurst),
                Map.entry("thorn_prison", this::thornPrison),
                Map.entry("tidal_wave", this::tidalWave),
                Map.entry("void_collapse", this::voidCollapse),
                Map.entry("absolute_zero", this::absoluteZero),
                Map.entry("blood_pact", this::bloodPact),
                Map.entry("divine_judgment", this::divineJudgment),
                Map.entry("natures_wrath", this::naturesWrath),
                Map.entry("thunderclap", this::thunderclap),
                Map.entry("execution_mark", this::executionMark),
                Map.entry("event_horizon", this::eventHorizon));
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
        for (int i = 0; i <= number; i++) {
            double offset = (i - number / 2.0) * 1.5;
            cast.effects().props().thrown(moves.held(player), 2.4f, mouth.clone().add(side.clone().multiply(offset)),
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

    private String solarBurst(Cast cast) {
        double radius = cast.number("radius", 4.5);
        cast.useSound();
        moves.explode(cast, cast.body(), radius, cast.number("damage", 9),
                target -> combat.ignite(target, cast.ticks("burn", 3)));
        Location center = cast.player().getLocation();
        // A small sun rises above the player while its fire spreads.
        cast.effects().props().core(center.clone().add(0, 3.4, 0), Material.SHROOMLIGHT, 1.3f, 26);
        cast.effects().nova(cast.weapon(), cast.body(), radius);
        cast.effects().shockwave(cast.weapon(), center, radius * 1.2);
        cast.effects().swirl(cast.weapon(), center, radius * 0.7, 3.2, 24);
        timeline.later(cast.player(), 6, () -> cast.effects().shockwave(cast.weapon(), center, radius));
        return null;
    }

    private String thornPrison(Cast cast) {
        cast.useSound();
        moves.prison(cast, combat.aimedPoint(cast.player(), cast.number("range", 6)),
                Material.POINTED_DRIPSTONE, 1.1f);
        return null;
    }

    /** A wall of water that carries everybody along until it breaks. */
    private String tidalWave(Cast cast) {
        Player player = cast.player();
        Vector direction = SharedMoves.flatDirection(player);
        Vector side = Effects.sideOf(direction);
        double width = Math.clamp(cast.number("width", 8), 1, 16);
        double height = cast.number("height", 4);
        double speed = 0.6;
        int ticks = Math.max(1, (int) Math.ceil(cast.number("range", 14) / speed));
        Location[] front = {combat.ground(player.getLocation())};
        boolean[] rolling = {true};
        // Whether the first hit went through decides if the target may be moved.
        Map<UUID, Boolean> caught = new HashMap<>();
        cast.useSound();
        cast.effects().swirl(cast.weapon(), player.getLocation(), 2, 2.6, 12);
        wall(cast, direction, side, width, height, ticks, front, rolling);
        timeline.repeat(player, 0, 1, ticks, step -> {
            Location next = front[0].clone().add(direction.clone().multiply(speed));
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
            if (step % 8 == 7) {
                cast.useSound();
            }
            for (LivingEntity target : combat.around(player, front[0].clone().add(0, 1, 0), width / 2 + 0.5)) {
                double ahead = target.getLocation().toVector().subtract(front[0].toVector()).dot(direction);
                if (ahead < -1.5 || ahead > 2) {
                    continue;
                }
                if (caught.computeIfAbsent(target.getUniqueId(),
                        id -> combat.hit(player, target, cast.number("damage", 8)))) {
                    combat.carry(target, direction, cast.number("knockback", 1.1) * speed);
                    target.setFireTicks(0);
                }
            }
            return true;
        }, () -> {
            rolling[0] = false;
            crash(cast, front[0], side, width, height);
        });
        return null;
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

    private void crash(Cast cast, Location front, Vector side, double width, double height) {
        double radius = width / 2 + 1;
        for (double offset = -width / 3; offset <= width / 3 + 0.01; offset += width / 3) {
            Location place = front.clone().add(side.clone().multiply(offset));
            cast.effects().geyser(cast.weapon(), place, height * 1.5);
        }
        cast.effects().shockwave(cast.weapon(), front, radius * 1.4);
        cast.effects().nova(cast.weapon(), front.clone().add(0, 0.5, 0), radius * 0.8);
        moves.scatter(cast, front, 12, radius,
                List.of(Material.LIGHT_BLUE_STAINED_GLASS, Material.WHITE_STAINED_GLASS, Material.BLUE_STAINED_GLASS));
        moves.explode(cast, front.clone().add(0, 0.8, 0), radius, cast.number("break-damage", 8),
                target -> combat.launch(target, front, cast.number("launch", 0.8)));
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
        for (int i = 0; i < rifts; i++) {
            // One after another on opposite sides.
            double angle = 2 * Math.PI * (i / 2 + (i % 2 == 0 ? 0 : (rifts + 1) / 2)) / rifts;
            Location rift = center.clone().add(Math.cos(angle) * radius, 0.3 + i % 3, Math.sin(angle) * radius);
            Vector way = center.toVector().subtract(rift.toVector()).normalize();
            int number = i;
            timeline.later(player, 1 + i / 2, () -> cast.effects().props().rift(rift, way, 2.6f, end));
            timeline.later(player, opening + i * interval, () -> blade(cast, center, radius, rift, way, number));
        }
        // Whether the first small hit went through decides if the target may be pulled.
        Map<UUID, Boolean> caught = new HashMap<>();
        timeline.repeat(player, 0, 2, end / 2, step -> {
            for (LivingEntity target : combat.around(player, center, radius)) {
                if (caught.computeIfAbsent(target.getUniqueId(),
                        id -> combat.hit(player, target, cast.number("pull-damage", 1)))) {
                    combat.pull(target, center, cast.number("pull", 0.4));
                }
            }
            return true;
        }, () -> {
            cast.effects().nova(cast.weapon(), center, radius);
            cast.effects().shockwave(cast.weapon(), ground, radius * 1.4);
            cast.effects().pillar(cast.weapon(), ground, 9);
            moves.explode(cast, center, radius, cast.number("collapse-damage", 10), target ->
                    combat.pierce(player, target, cast.number("collapse-piercing-damage", 4)));
        });
        return null;
    }

    /** One blade that flies out of a rift and through the middle to the other side. */
    private void blade(Cast cast, Location center, double radius, Location rift, Vector way, int number) {
        cast.effects().props().thrown(moves.held(cast.player()), 2.6f, rift, way, radius * 2, number * 0.8f, 1, 5);
        cast.visuals().sound(rift, "minecraft:item.trident.throw", 1, 0.6f + number * 0.06f);
        cast.visuals().draw(cast.weapon(), rift, Shapes.ring(way, 0.9, 14, 0), 1.6, 5);
        timeline.later(cast.player(), 4, () -> {
            cast.visuals().draw(cast.weapon(), rift,
                    Shapes.line(way.clone().multiply(radius * 0.5), way.clone().multiply(radius * 1.8), 0.4), 1.4, 6);
            int shown = 0;
            for (LivingEntity target : combat.around(cast.player(), center, radius)) {
                // In a crowd the cuts on the nearest ones are enough to see.
                if (combat.pierce(cast.player(), target, cast.number("damage", 2)) && shown++ < 6) {
                    cast.effects().cross(cast.weapon(), Cast.middle(target), way, 0.8);
                }
            }
        });
    }

    private String eventHorizon(Cast cast) {
        cast.useSound();
        moves.singularity(cast, combat.aimedPoint(cast.player(), cast.number("range", 10)), Material.BLACK_CONCRETE);
        return null;
    }

    private String absoluteZero(Cast cast) {
        Location center = combat.aimedPoint(cast.player(), cast.number("range", 8));
        double radius = cast.number("radius", 4);
        cast.useSound();
        cast.effects().spikes(center, radius, Material.BLUE_ICE, 0.45f, 2.6f, 50);
        cast.effects().shockwave(cast.weapon(), center, radius * 1.2);
        cast.effects().nova(cast.weapon(), center.clone().add(0, 0.8, 0), radius * 0.8);
        cast.effects().swirl(cast.weapon(), center, radius, 3, 36);
        moves.explode(cast, center.clone().add(0, 0.8, 0), radius, cast.number("damage", 8), target -> {
            combat.slow(target, cast.ticks("slow", 4), cast.params().integer("slow-level", 3));
            combat.freeze(target, cast.ticks("slow", 4) + 140);
        });
        return null;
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
        double piercing = cast.number("piercing-damage", 6);
        double blood = dealt + (combat.pierce(player, target, piercing) ? piercing : 0);
        Combat.healOrShield(player, Math.min(cast.number("max-heal", 12), cast.number("heal", 4)
                + blood * cast.number("lifesteal-percent", 60) / 100), most, shieldTicks);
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
            if (!other.equals(target) && combat.pierce(player, other, cast.number("drain-damage", 4))) {
                moves.flyHome(cast, Cast.middle(other), () ->
                        Combat.healOrShield(player, cast.number("drain-heal", 1.5), most, shieldTicks));
            }
        }
    }

    private String divineJudgment(Cast cast) {
        Location center = combat.aimedPoint(cast.player(), cast.number("range", 12));
        double radius = cast.number("radius", 3.5);
        int steps = Math.max(1, cast.ticks("delay", 1) / 4);
        cast.useSound();
        // Whoever the first light touches does not get away so easily.
        for (LivingEntity target : combat.around(cast.player(), center.clone().add(0, 0.5, 0), radius)) {
            if (combat.pierce(cast.player(), target, cast.number("gather-damage", 0))) {
                combat.slow(target, cast.ticks("gather-slow", 1), cast.params().integer("gather-slow-level", 4));
                cast.visuals().draw(cast.weapon(), Cast.middle(target), Shapes.sphere(0.8, 14), 1.1, 5);
            }
        }
        // The blade lands together with the light.
        int fall = Math.min(5, steps * 4);
        cast.effects().props().fallingSword(center, cast.player().getInventory().getItemInMainHand().clone(), 5f,
                Math.max(0, steps * 4 - fall - 2), fall, 25);
        timeline.repeat(cast.player(), 0, 4, steps, step -> {
            cast.effects().rune(cast.weapon(), center, radius, 6, step * 0.25);
            return true;
        }, () -> timeline.later(cast.player(), 4, () -> {
            cast.effects().pillar(cast.weapon(), center, 12);
            cast.effects().shockwave(cast.weapon(), center, radius * 1.4);
            cast.effects().nova(cast.weapon(), center.clone().add(0, 0.5, 0), radius);
            moves.explode(cast, center.clone().add(0, 0.5, 0), radius, cast.number("damage", 12), target -> {
                combat.pierce(cast.player(), target, cast.number("piercing-damage", 8));
                combat.root(cast.player(), target, cast.ticks("root", 0.75));
            });
            sanctify(cast, center, radius);
        }));
        return null;
    }

    /** Smaller blades stand around the place, which stays holy for a while. */
    private void sanctify(Cast cast, Location center, double radius) {
        Player player = cast.player();
        int interval = Math.max(1, cast.ticks("holy-interval", 0.5));
        int pulses = cast.ticks("holy-duration", 4) / interval;
        if (pulses < 1) {
            return;
        }
        int blades = 6;
        for (int i = 0; i < blades; i++) {
            double angle = 2 * Math.PI * i / blades;
            Location place = combat.ground(center.clone().add(Math.cos(angle) * radius, 0.5, Math.sin(angle) * radius));
            cast.effects().props().fallingSword(place, moves.held(player), 1.8f, i, 4, pulses * interval - i);
        }
        timeline.repeat(player, interval, interval, pulses, step -> {
            cast.effects().rune(cast.weapon(), center, radius, 6, step * 0.12);
            cast.visuals().draw(cast.weapon(), center, Shapes.helix(radius * 0.95, 1.8, 0.2, 6, 30, step * 0.4), 1.2, 6);
            for (LivingEntity target : combat.around(player, center.clone().add(0, 0.5, 0), radius)) {
                if (combat.pierce(player, target, cast.number("holy-damage", 1))) {
                    cast.visuals().draw(cast.weapon(), Cast.middle(target), Shapes.sphere(0.6, 10), 1.1, 5);
                }
            }
            if (player.getWorld() == center.getWorld() && player.getLocation().distance(center) <= radius + 0.5) {
                Combat.heal(player, cast.number("holy-heal", 0.5));
            }
            return true;
        }, () -> { });
    }

    private String naturesWrath(Cast cast) {
        Player player = cast.player();
        cast.useSound();
        cast.effects().rune(cast.weapon(), player.getLocation(), 2, 5, 0);
        cast.effects().swirl(cast.weapon(), player.getLocation(), 1.8, 2.4, 24);
        cast.effects().shockwave(cast.weapon(), player.getLocation(), cast.number("radius", 5));
        boolean reached = false;
        for (LivingEntity target : combat.around(player, player.getLocation(), cast.number("radius", 5),
                cast.params().integer("max-targets", 5))) {
            if (combat.hit(player, target, cast.number("damage", 7))) {
                reached = true;
                combat.pierce(player, target, cast.number("piercing-damage", 0));
                cast.effects().tendril(cast.weapon(), player.getLocation().add(0, 0.2, 0), Cast.middle(target));
                cast.effects().spikes(target.getLocation(), 0.8, Material.MOSS_BLOCK, 0.22f, 1.5f, 30);
                cast.burst(Cast.middle(target), 0.4);
                cast.impactSound(target.getLocation());
                combat.slow(target, cast.ticks("slow", 2), cast.params().integer("slow-level", 2));
            }
        }
        if (reached) {
            Combat.heal(player, cast.number("heal", 0));
        }
        player.addPotionEffect(new PotionEffect(PotionEffectType.REGENERATION, cast.ticks("regeneration", 3),
                Math.max(0, cast.params().integer("regeneration-level", 2) - 1)));
        return null;
    }

    private String thunderclap(Cast cast) {
        Location center = combat.aimedPoint(cast.player(), cast.number("range", 10));
        List<LivingEntity> targets = new ArrayList<>(combat.around(cast.player(), center,
                cast.number("radius", 4), cast.params().integer("strikes", 3)));
        cast.useSound();
        // A storm gathers over the place, and every strike comes out of it.
        Location cloud = center.clone().add(0, 6, 0);
        cast.effects().animate(3, 7, step -> {
            cast.visuals().draw(cast.weapon(), cloud, Shapes.circle(2.6, 26, step * 0.4), 3, 4);
            cast.visuals().draw(cast.weapon(), cloud, Shapes.circle(1.3, 14, -step * 0.4), 3.5, 0);
        });
        cast.effects().shockwave(cast.weapon(), center, cast.number("radius", 4));
        if (targets.isEmpty()) {
            platform.lightning(center);
            cast.effects().bolt(cast.weapon(), cloud, center, 0.8);
            cast.burst(center, 0.5);
        }
        for (LivingEntity target : targets) {
            if (combat.hit(cast.player(), target, cast.number("damage", 9))) {
                platform.lightning(target.getLocation());
                cast.effects().bolt(cast.weapon(), cloud, target.getLocation(), 0.8);
                cast.effects().shockwave(cast.weapon(), target.getLocation(), 1.8);
                cast.impactSound(target.getLocation());
                cast.burst(target.getLocation().add(0, 1, 0), 0.4);
            }
        }
        return null;
    }

    private String executionMark(Cast cast) {
        Player player = cast.player();
        LivingEntity target = combat.lookedAt(player, cast.number("range", 8));
        if (target == null) {
            return "ability.no-target";
        }
        double seconds = cast.number("duration", 5);
        boolean[] marked = {true};
        cast.useSound();
        // The key allows one mark per player, so a new one replaces the old.
        combat.boostNextHit(player, "execution_mark", target, null, seconds, cast.number("damage", 12),
                (hit, dealt) -> {
                    marked[0] = false;
                    Location middle = Cast.middle(target);
                    cast.impactSound(middle);
                    cast.burst(middle, 0.5);
                    // The blade above the target comes down on it.
                    cast.effects().props().fallingSword(target.getLocation(),
                            player.getInventory().getItemInMainHand().clone(), 3.5f, 0, 3, 16);
                    cast.effects().cross(cast.weapon(), middle, SharedMoves.flatDirection(player), 2);
                    cast.effects().nova(cast.weapon(), middle, 2.4);
                    cast.effects().shockwave(cast.weapon(), target.getLocation(), 3.5);
                });
        cast.effects().hang(player.getInventory().getItemInMainHand().clone(), target, (int) (seconds * 20),
                () -> marked[0]);
        timeline.repeat(player, 0, 4, (int) (seconds * 5), step -> {
            if (!marked[0] || !target.isValid()) {
                return false;
            }
            cast.effects().rune(cast.weapon(), target.getLocation(), 0.8 + target.getWidth() / 2, 3, step * 0.35);
            return true;
        }, () -> { });
        return null;
    }
}
