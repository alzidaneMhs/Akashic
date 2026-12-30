package io.github.azenenen.akashic.ability;

import io.github.azenenen.akashic.core.Platform;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.UUID;
import org.bukkit.Location;
import org.bukkit.Material;
import org.bukkit.entity.LivingEntity;
import org.bukkit.entity.Player;
import org.bukkit.event.EventHandler;
import org.bukkit.event.EventPriority;
import org.bukkit.event.Listener;
import org.bukkit.event.entity.EntityDamageEvent;
import org.bukkit.event.entity.EntityDamageEvent.DamageCause;
import org.bukkit.inventory.ItemStack;
import org.bukkit.util.Vector;

/** The abilities of the spears. The numbers here only apply when weapons.yml leaves them out. */
final class SpearAbilities implements Listener {

    /** Nobody falls longer than this. Below that there is only the void. */
    private static final int LONGEST_DIVE = 60;
    /** Until the client of somebody far away has answered, they do not seem to move. */
    private static final int LAG_TICKS = 8;
    private static final long SAFE_NANOS = 1_000_000_000L;

    /** A way up, with the speed at its start and the ticks until the highest point. */
    private record Jump(double speed, int ticks) {

        /** Gravity takes 0.08 blocks per tick from the speed, and the air another 2 percent. */
        static Jump to(double height) {
            for (double speed = 0.5; ; speed += 0.05) {
                double reached = 0;
                int ticks = 0;
                for (double now = speed; now > 0; now = (now - 0.08) * 0.98) {
                    reached += now;
                    ticks++;
                }
                if (reached >= height || speed >= 3.5) {
                    return new Jump(speed, ticks);
                }
            }
        }
    }

    private final Combat combat;
    private final Timeline timeline;
    private final Platform platform;
    private final SharedMoves moves;
    /** Players who must not be hurt by the end of their own jump, with the time until when. */
    private final Map<UUID, Long> safe = new HashMap<>();

    SpearAbilities(Combat combat, Timeline timeline, Platform platform, SharedMoves moves) {
        this.combat = combat;
        this.timeline = timeline;
        this.platform = platform;
        this.moves = moves;
    }

    Map<String, ActiveAbility> all() {
        return Map.of("sky_dive", this::skyDive, "phoenix_flight", this::phoenixFlight, "moonfall", this::moonfall);
    }

    void forget(Player player) {
        safe.remove(player.getUniqueId());
    }

    /** Must be called in every tick of a jump or flight. */
    private void protect(Player player) {
        player.setFallDistance(0);
        safe.put(player.getUniqueId(), System.nanoTime() + SAFE_NANOS);
    }

    @EventHandler(priority = EventPriority.LOW, ignoreCancelled = true)
    public void onFall(EntityDamageEvent event) {
        Long end = event.getCause() == DamageCause.FALL ? safe.get(event.getEntity().getUniqueId()) : null;
        if (end != null && end > System.nanoTime()) {
            event.setCancelled(true);
        }
    }

    /** Up into the sky, and down again with the tip first. */
    private String skyDive(Cast cast) {
        Player player = cast.player();
        if (player.isInsideVehicle() || platform.isSolid(player.getLocation().add(0, 2.5, 0))) {
            return "ability.no-room";
        }
        Jump jump = Jump.to(cast.number("height", 8));
        Location start = player.getLocation();
        cast.useSound();
        cast.effects().shockwave(cast.weapon(), start, 3);
        cast.effects().animate(2, 8, step -> cast.visuals().draw(cast.weapon(), start,
                Shapes.funnel(1.8 - step * 0.1, 2 + step * 0.9, 4, 44, step * 0.7), 1.6, 5));
        player.setVelocity(SharedMoves.flatDirection(player).multiply(0.2).setY(jump.speed()));
        double[] highest = {start.getY()};
        timeline.repeat(player, 1, 1, jump.ticks(), step -> {
            protect(player);
            Location here = player.getLocation();
            cast.visuals().draw(cast.weapon(), here, Shapes.helix(0.8, -1.4, 0.6, 3, 12, step * 0.6), 1.3, 4);
            // A roof ends the way up early.
            boolean rising = step < LAG_TICKS || here.getY() > highest[0] + 0.01;
            highest[0] = Math.max(highest[0], here.getY());
            return rising;
        }, () -> dive(cast));
        return null;
    }

    private void dive(Cast cast) {
        Player player = cast.player();
        Vector look = player.getEyeLocation().getDirection();
        // Steep enough to end on the ground, wherever the player looks.
        Vector way = look.setY(Math.min(look.getY(), -0.8)).normalize();
        double speed = cast.number("dive-speed", 2.2);
        boolean[] landed = {false};
        cast.visuals().sound(player.getLocation(), "minecraft:item.trident.riptide_1", 1.2f, 1.3f);
        cast.effects().sonic(cast.weapon(), cast.body(), way, 2.4);
        cast.effects().nova(cast.weapon(), cast.body(), 1.6);
        timeline.repeat(player, 0, 1, LONGEST_DIVE, step -> {
            protect(player);
            if (step > 1 && hasLanded(player)) {
                landed[0] = true;
                return false;
            }
            player.setVelocity(way.clone().multiply(speed));
            Location tip = cast.body().add(way.clone().multiply(1.6));
            // The wind parts at the tip and closes behind the player.
            for (int ring = 0; ring < 4; ring++) {
                cast.visuals().draw(cast.weapon(), tip.clone().subtract(way.clone().multiply(ring * 0.8)),
                        Shapes.ring(way, 0.25 + ring * 0.35, 6 + ring * 3, step * 0.5 + ring), 1.8 - ring * 0.25,
                        ring == 3 ? 4 : 0);
            }
            return true;
        }, () -> {
            protect(player);
            if (landed[0]) {
                land(cast);
            }
        });
    }

    @SuppressWarnings("deprecation") // A player who lies about it only ends their own dive.
    private boolean hasLanded(Player player) {
        return player.isOnGround() || player.isInWater()
                || platform.isSolid(player.getLocation().subtract(0, 0.3, 0));
    }

    private void land(Cast cast) {
        Player player = cast.player();
        Location ground = combat.ground(player.getLocation());
        double radius = cast.number("radius", 5);
        cast.effects().props().fallingSword(ground, moves.held(player), 3.4f, 0, 2, 22);
        for (int i = 0; i < 3; i++) {
            double size = radius * (0.7 + i * 0.4);
            timeline.later(player, 1 + i * 2, () -> cast.effects().shockwave(cast.weapon(), ground, size));
        }
        cast.effects().nova(cast.weapon(), ground.clone().add(0, 0.6, 0), radius * 0.8);
        cast.effects().geyser(cast.weapon(), ground, 5);
        cast.effects().swirl(cast.weapon(), ground, radius, 1.4, 12);
        moves.scatter(cast, ground, 12, radius, List.of(Material.QUARTZ_BLOCK, Material.WHITE_STAINED_GLASS,
                Material.LIGHT_BLUE_STAINED_GLASS));
        moves.explode(cast, ground.clone().add(0, 0.5, 0), radius, cast.number("damage", 12), target -> {
            combat.pierce(player, target, cast.number("piercing-damage", 8));
            combat.fling(target, ground, cast.number("fling", 1.4), 0.6);
        });
    }

    /** The player becomes the bird and rushes through everybody. Where it was, the air keeps burning. */
    private String phoenixFlight(Cast cast) {
        Player player = cast.player();
        Vector look = player.getEyeLocation().getDirection();
        // Looking at the floor still means going forward.
        Vector way = Math.abs(look.getY()) > 0.95 ? SharedMoves.flatDirection(player)
                : look.setY(Math.clamp(look.getY(), -0.25, 0.4)).normalize();
        Location start = cast.body();
        if (player.isInsideVehicle() || platform.isSolid(start.clone().add(way))) {
            return "ability.no-room";
        }
        double range = cast.number("range", 13);
        double speed = cast.number("speed", 1.5);
        Set<UUID> reached = new HashSet<>();
        List<Location> trail = new ArrayList<>();
        cast.useSound();
        cast.effects().sonic(cast.weapon(), start, way, 2.6);
        cast.effects().nova(cast.weapon(), start, 1.8);
        cast.effects().props().thrown(moves.held(player), 2.6f, start.clone().add(way), way, range, 0, 1,
                (int) Math.ceil(range / speed) + 1);
        burn(cast, trail);
        timeline.repeat(player, 0, 1, (int) Math.ceil(range / speed), step -> {
            protect(player);
            Location here = cast.body();
            bird(cast, here.clone().add(way.clone().multiply(0.5)), way, step);
            if (trail.isEmpty() || trail.getLast().distanceSquared(here) > 1.4) {
                trail.add(here);
            }
            for (LivingEntity target : combat.around(player, here, cast.number("width", 4.4) / 2)) {
                if (reached.add(target.getUniqueId()) && combat.hit(player, target, cast.number("damage", 11))) {
                    combat.pierce(player, target, cast.number("piercing-damage", 6));
                    combat.ignite(target, cast.ticks("burn", 5));
                    combat.launch(target, here, 0.4);
                    cast.impactSound(target.getLocation());
                    cast.burst(Cast.middle(target), 0.6);
                }
            }
            player.setVelocity(way.clone().multiply(speed));
            return here.distance(start) < range;
        }, () -> {
            protect(player);
            player.setVelocity(way.clone().multiply(0.35));
            cast.effects().animate(2, 5, step -> cast.visuals().draw(cast.weapon(), cast.body(),
                    Shapes.wings(way, 2 + step * 0.7, 0.4 + step * 0.15, 56), 1.9 - step * 0.2, 5));
            cast.effects().shockwave(cast.weapon(), player.getLocation(), 3);
        });
        return null;
    }

    private static void bird(Cast cast, Location middle, Vector way, int step) {
        cast.visuals().draw(cast.weapon(), middle, Shapes.wings(way, 3, Math.sin(step * 1.1), 64), 2, 6);
        cast.visuals().draw(cast.weapon(), middle.clone().add(way.clone().multiply(1.3)),
                Shapes.sphere(0.35, 10), 1.6, 0);
        // Three long feathers behind it.
        Vector side = Effects.sideOf(way);
        for (int feather = -1; feather <= 1; feather++) {
            Vector end = way.clone().multiply(-2.6).add(side.clone().multiply(feather * 0.8))
                    .setY(way.getY() * -2.6 + 0.3 * Math.sin(step + feather));
            cast.visuals().draw(cast.weapon(), middle, Shapes.line(new Vector(), end, 0.3), 1.5, 4);
        }
    }

    /** @param trail may still grow */
    private void burn(Cast cast, List<Location> trail) {
        int pause = 10;
        timeline.repeat(cast.player(), 5, 5, Math.max(1, cast.ticks("trail-duration", 3) / 5), step -> {
            Set<LivingEntity> burning = new HashSet<>();
            for (int i = 0; i < trail.size(); i++) {
                Location flame = trail.get(i);
                cast.visuals().draw(cast.weapon(), flame.clone().subtract(0, 0.9, 0),
                        Shapes.helix(0.55, 1.5, 0.4, 3, 6, step * 0.8 + i), 1.6, 3);
                if (step * 5 % pause == 0) {
                    burning.addAll(combat.around(cast.player(), flame, 1.5));
                }
            }
            for (LivingEntity target : burning) {
                if (combat.pierce(cast.player(), target, cast.number("trail-damage", 1))) {
                    combat.ignite(target, cast.ticks("burn", 5));
                }
            }
            return true;
        }, () -> { });
    }

    /** Spears of light walk away from the player. The last one is as large as a tree. */
    private String moonfall(Cast cast) {
        Player player = cast.player();
        Vector way = SharedMoves.flatDirection(player);
        double range = cast.number("range", 14);
        Vector aimed = combat.aimedPoint(player, range).toVector().subtract(player.getLocation().toVector()).setY(0);
        int spears = Math.clamp(cast.params().integer("spears", 5), 1, 12);
        List<Location> places = line(player.getLocation(), way, Math.clamp(aimed.length(), Math.min(5, range), range),
                spears + 1);
        Location end = places.getLast();
        Location moon = end.clone().add(0, 11, 0);
        ItemStack spear = moves.held(player);
        int pause = 4;
        int fall = 4;
        int warning = 6;
        int last = warning + spears * pause + 6;
        // Nobody is hit by more than two of the small ones.
        Map<UUID, Integer> hits = new HashMap<>();
        cast.useSound();
        cast.effects().animate(3, (last + fall) / 3, step -> {
            double grown = Math.min(1, (step + 1) / 5.0);
            cast.visuals().draw(cast.weapon(), moon, Shapes.crescent(way, 2.6 * grown, 40), 2.2, 9);
            cast.effects().rune(cast.weapon(), end, cast.number("radius", 4.5) * grown, 6, step * 0.12);
        });
        for (int i = 0; i < spears; i++) {
            Location place = places.get(i);
            int delay = warning + i * pause;
            cast.effects().props().fallingSword(place, spear, 2.6f, delay, fall, 18);
            timeline.later(player, delay + fall, () -> {
                cast.impactSound(place);
                cast.burst(place.clone().add(0, 0.4, 0), 0.4);
                cast.effects().shockwave(cast.weapon(), place, 2);
                cast.visuals().draw(cast.weapon(), place, Shapes.line(new Vector(), new Vector(0, 5, 0), 0.3), 1.6, 5);
                for (LivingEntity target : combat.around(player, place.clone().add(0, 0.5, 0), 2)) {
                    if (hits.getOrDefault(target.getUniqueId(), 0) < 2
                            && combat.hit(player, target, cast.number("damage", 4))) {
                        hits.merge(target.getUniqueId(), 1, Integer::sum);
                        combat.slow(target, cast.ticks("slow", 1.5), 3);
                    }
                }
            });
        }
        cast.effects().props().fallingSword(end, spear, 9f, last, fall, 34);
        timeline.later(player, last + fall, () -> {
            double radius = cast.number("radius", 4.5);
            cast.effects().pillar(cast.weapon(), end, 11);
            cast.effects().shockwave(cast.weapon(), end, radius * 1.6);
            cast.effects().nova(cast.weapon(), end.clone().add(0, 0.5, 0), radius);
            cast.effects().spikes(end, radius * 0.7, Material.PEARLESCENT_FROGLIGHT, 0.3f, 1.6f, 24);
            moves.explode(cast, end.clone().add(0, 0.5, 0), radius, cast.number("final-damage", 10), target -> {
                combat.pierce(player, target, cast.number("final-piercing-damage", 7));
                combat.launch(target, end, 0.6);
            });
        });
        return null;
    }

    /** Evenly spread places on the ground, up to the first wall. The first one is not at the start. */
    private List<Location> line(Location start, Vector way, double length, int count) {
        List<Location> path = new ArrayList<>();
        Location here = combat.ground(start);
        path.add(here);
        for (double reached = 0.5; reached <= length; reached += 0.5) {
            Location next = here.clone().add(way.clone().multiply(0.5));
            if (platform.isSolid(next)) {
                next.add(0, 1, 0);
            }
            if (platform.isSolid(next)) {
                break;
            }
            here = combat.ground(next);
            path.add(here);
        }
        List<Location> places = new ArrayList<>(count);
        for (int i = 1; i <= count; i++) {
            places.add(path.get((int) Math.round((path.size() - 1.0) * i / count)));
        }
        return places;
    }
}
