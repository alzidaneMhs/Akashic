package io.github.azenenen.akashic.ability;

import io.github.azenenen.akashic.core.Platform;
import io.github.azenenen.akashic.weapon.Weapon;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import java.util.function.DoubleFunction;
import java.util.function.DoubleSupplier;
import java.util.function.IntConsumer;
import java.util.function.Supplier;
import org.bukkit.Location;
import org.bukkit.Material;
import org.bukkit.World;
import org.bukkit.entity.LivingEntity;
import org.bukkit.entity.Player;
import org.bukkit.inventory.ItemStack;
import org.bukkit.plugin.Plugin;
import org.bukkit.scheduler.BukkitRunnable;
import org.bukkit.util.Vector;

/** Animated looks that abilities put together. Nothing here touches the game itself. */
public final class Effects {

    private static final Vector UP = new Vector(0, 1, 0);
    /** Between these times of the day it is dark anyway. */
    private static final long DUSK = 13_000;
    private static final long DAWN = 23_000;

    private final Plugin plugin;
    private final Platform platform;
    private final Visuals visuals;
    private final Props props;
    private final DoubleSupplier random;
    private final Workload workload;
    /** Who sees a dark sky, and for how many more ticks. */
    private final Map<UUID, Integer> darkened = new HashMap<>();

    Effects(Plugin plugin, Platform platform, Visuals visuals, Props props, DoubleSupplier random, Workload workload) {
        this.plugin = plugin;
        this.platform = platform;
        this.visuals = visuals;
        this.props = props;
        this.random = random;
        this.workload = workload;
    }

    /** Must be called in every tick. */
    void nextTick() {
        props.nextTick();
        if (!visuals.isEmpty()) {
            workload.measure("particles", visuals::nextTick);
        }
        if (!darkened.isEmpty()) {
            darkened.replaceAll((id, left) -> left - 1);
            List.copyOf(darkened.keySet()).stream().filter(id -> darkened.get(id) <= 0).forEach(this::brighten);
        }
    }

    /**
     * Lets the players around see the sky of midnight for a while. Only they do: for the world and its monsters it
     * stays day. The server tells them the time once in a second, so it may take so long until they see it.
     */
    void darken(Location center, double range, int ticks) {
        World world = center.getWorld();
        long time = world.getTime();
        if (range <= 0 || world.getEnvironment() != World.Environment.NORMAL || time > DUSK && time < DAWN) {
            return;
        }
        for (Player player : world.getPlayers()) {
            if (player.getLocation().distanceSquared(center) > range * range) {
                continue;
            }
            if (darkened.containsKey(player.getUniqueId())) {
                darkened.merge(player.getUniqueId(), ticks, Math::max);
            } else if (platform.darkSky(player, true)) {
                darkened.put(player.getUniqueId(), ticks);
            }
        }
    }

    private void brighten(UUID id) {
        Player player = plugin.getServer().getPlayer(id);
        if (player != null) {
            forget(player);
        } else {
            darkened.remove(id);
        }
    }

    /** Gives the player the sky back. */
    void forget(Player player) {
        if (darkened.remove(player.getUniqueId()) != null) {
            platform.darkSky(player, false);
        }
    }

    Props props() {
        return props;
    }

    /** Calls {@code step} with 0, 1, 2 and so on, starting now. */
    void animate(int period, int steps, IntConsumer step) {
        step.accept(0);
        if (steps <= 1) {
            return;
        }
        String part = workload.part();
        new BukkitRunnable() {
            private int count = 1;

            @Override
            public void run() {
                int now = count++;
                workload.measure(part, () -> step.accept(now));
                if (count >= steps) {
                    cancel();
                }
            }
        }.runTaskTimer(plugin, period, period);
    }

    /** A ring that runs over the ground. */
    void shockwave(Weapon weapon, Location center, double radius) {
        shockwave(weapon, center, radius, 7);
    }

    /** A lighter one for ordinary hits, which come several times as often as abilities. */
    void ripple(Weapon weapon, Location center, double radius) {
        shockwave(weapon, center, radius, 4);
    }

    private void shockwave(Weapon weapon, Location center, double radius, int steps) {
        animate(1, steps, step -> {
            double reached = radius * (step + 1) / steps;
            visuals.draw(weapon, center.clone().add(0, 0.2, 0), Shapes.circle(reached, points(reached), step * 0.2),
                    1.6, 4);
        });
    }

    private static int points(double radius) {
        return (int) Math.clamp(radius * 9, 12, 56);
    }

    /** A growing ball. */
    void nova(Weapon weapon, Location center, double radius) {
        animate(1, 5, step -> visuals.draw(weapon, center,
                Shapes.sphere(radius * (step + 1) / 5, 24 + step * 12), 1.8, 6));
    }

    /** Light that shoots up from the ground and winds around itself. */
    void pillar(Weapon weapon, Location ground, double height) {
        animate(2, 6, step -> {
            visuals.draw(weapon, ground, Shapes.helix(0.9 - step * 0.1, height, 2.5, 3, 42, step * 0.7), 1.7, 7);
            visuals.draw(weapon, ground, Shapes.line(new Vector(), new Vector(0, height, 0), 0.5), 2.2, 0);
        });
    }

    /** One picture of a magic circle: two rings that turn against each other around a star. */
    void rune(Weapon weapon, Location center, double radius, int corners, double turn) {
        Location ground = center.clone().add(0, 0.15, 0);
        visuals.draw(weapon, ground, Shapes.circle(radius, points(radius), turn), 1.3, 8);
        visuals.draw(weapon, ground, Shapes.circle(radius * 0.55, points(radius * 0.55), -turn), 1, 0);
        visuals.draw(weapon, ground, Shapes.star(radius, corners, corners > 4 ? 2 : 1, turn, 7), 1, 0);
    }

    /** Arms that turn around the center and rise a little. */
    void swirl(Weapon weapon, Location center, double radius, double height, int ticks) {
        animate(2, Math.max(1, ticks / 2), step -> visuals.draw(weapon, center,
                Shapes.helix(radius * (1 - 0.3 * step * 2 / Math.max(1, ticks)), height, 1, 3, 30, step * 0.55),
                1.2, 5));
    }

    /** The cut of one ordinary swing, drawn from one side to the other. */
    void slash(Weapon weapon, Player player, boolean mirrored) {
        Vector forward = player.getEyeLocation().getDirection();
        Location origin = player.getEyeLocation().subtract(0, 0.45, 0);
        switch (weapon.type()) {
            // Wide and almost level.
            case SCYTHE -> cut(weapon, origin, forward, mirrored ? 172 : 8, 3.3, 100, 4);
            // From above into the ground.
            case GREAT_AXE -> cut(weapon, origin, forward, mirrored ? 100 : 80, 3, 75, 4);
            case AXE -> cut(weapon, origin, forward, mirrored ? 130 : 50, 2.5, 70, 3);
            case TRIDENT -> stab(weapon, origin, forward);
            case SPEAR -> thrust(weapon, origin, forward);
            default -> cut(weapon, origin, forward, mirrored ? 155 : 25, 2.5, 70, 2);
        }
    }

    /** @param edges lines beside each other, which get shorter and thinner */
    private void cut(Weapon weapon, Location origin, Vector forward, double tilt, double radius, double halfAngle,
                     int edges) {
        Vector side = sideOf(forward);
        Vector up = side.clone().crossProduct(forward).normalize();
        Vector right = side.clone().multiply(Math.cos(Math.toRadians(tilt)))
                .add(up.multiply(Math.sin(Math.toRadians(tilt))));
        int points = (int) (radius * 9.6 / 3) * 3;
        int part = points / 3;
        List<List<Vector>> lines = new ArrayList<>();
        for (int edge = 0; edge < edges; edge++) {
            lines.add(Shapes.slash(forward, right, radius - edge * 0.35, Math.toRadians(halfAngle - edge * 11), points));
        }
        animate(1, 3, step -> {
            for (int edge = 0; edge < edges; edge++) {
                visuals.draw(weapon, origin, lines.get(edge).subList(step * part, step * part + part),
                        1.3 - edge * 0.25, edge == 0 ? 4 : 0);
            }
        });
    }

    /** Three points that shoot forward while they wind around each other. */
    private void stab(Weapon weapon, Location origin, Vector forward) {
        animate(1, 3, step -> {
            for (double way = 0.8 + step; way < 1.8 + step; way += 0.25) {
                visuals.draw(weapon, origin.clone().add(forward.clone().multiply(way)),
                        Shapes.ring(forward, 0.35 * (1 - way / 4.5), 3, way * 2), 1.1, 3);
            }
        });
    }

    /** One long line that gets thinner, with a ring around it. A spear reaches further than anything else. */
    private void thrust(Weapon weapon, Location origin, Vector forward) {
        animate(1, 4, step -> {
            Location start = origin.clone().add(forward.clone().multiply(0.9 + step));
            visuals.draw(weapon, start, Shapes.line(new Vector(), forward, 0.14), 1.6 - step * 0.25, 4);
            visuals.draw(weapon, start.clone().add(forward.clone().multiply(0.5)),
                    Shapes.ring(forward, 0.55 - step * 0.12, 9, step * 0.5), 0.9, 0);
        });
    }

    /** Wind that shoots along a line, in rings that get wider. */
    void gust(Weapon weapon, Location from, Vector way, double length) {
        int steps = (int) Math.ceil(length / 1.5);
        if (steps > 0) {
            animate(1, steps, step -> {
                Location here = from.clone().add(way.clone().multiply(step * 1.5));
                visuals.draw(weapon, here, Shapes.line(new Vector(), way.clone().multiply(1.5), 0.2), 1.3, 5);
                visuals.draw(weapon, here.clone().add(way), Shapes.ring(way, 0.35 + step * 0.12, 12, step * 0.4), 1.1, 6);
            });
        }
    }

    /** The way of a blade that goes once around, thinner towards the middle. */
    void reap(Weapon weapon, Location center, double radius, int steps, double start) {
        double part = 2 * Math.PI / steps;
        animate(1, steps, step -> {
            for (int ring = 0; ring < 4; ring++) {
                visuals.draw(weapon, center, Shapes.arc(radius * (1 - ring * 0.12), start + step * part,
                        start + (step + 1.4) * part, 12 - ring * 2), 1.9 - ring * 0.35, ring == 0 ? 3 : 0);
            }
        });
    }

    /** A ring that opens in the way of a direction, like the sound of an explosion. */
    void sonic(Weapon weapon, Location center, Vector direction, double radius) {
        Vector way = direction.clone().normalize();
        animate(1, 4, step -> visuals.draw(weapon, center, Shapes.ring(way, radius * (step + 1) / 4,
                (int) (10 + radius * (step + 1) * 2), step * 0.3), 1.4, 5));
    }

    /**
     * One picture of a long body that follows a path.
     *
     * @param path   where the body is after so many blocks, relative to the origin
     * @param head   how far the head has come
     * @param length how long the body is
     * @param girth  radius of the body behind the head
     */
    void serpent(Weapon weapon, Location origin, DoubleFunction<Vector> path, double head, double length,
                 double girth) {
        for (double back = 0; back <= length && back <= head; back += 0.45) {
            Vector here = path.apply(head - back);
            Vector way = path.apply(head - back + 0.2).subtract(here);
            if (way.lengthSquared() < 1.0e-6) {
                continue;
            }
            // The head is thicker, and the tail ends in a point.
            double radius = girth * (back < 0.9 ? 1.4 : 1 - back / length);
            visuals.draw(weapon, origin.clone().add(here), Shapes.ring(way.normalize(), radius,
                    back < 0.9 ? 8 : 5, (head - back) * 1.4), back < 0.9 ? 1.8 : 1.3, back < 0.9 ? 3 : 5);
        }
    }

    /** Water or fire that shoots up and falls back on all sides. */
    void geyser(Weapon weapon, Location ground, double height) {
        animate(1, 9, step -> {
            double top = height * Math.sin(Math.PI * (step + 1) / 11);
            visuals.draw(weapon, ground, Shapes.helix(0.45, top, 1.5, 3, 18, step * 0.8), 1.8, 4);
            visuals.draw(weapon, ground.clone().add(0, top, 0), Shapes.circle(0.4 + step * 0.16, 10, step * 0.5), 1.6, 5);
        });
    }

    /** Teeth on a ring that open and then snap shut. */
    void jaws(Location center, double radius, Material material, int teeth, int open, int life) {
        for (int i = 0; i < teeth; i++) {
            double angle = 2 * Math.PI * i / teeth;
            Location base = center.clone().add(Math.cos(angle) * radius, -0.1, Math.sin(angle) * radius);
            props.tooth(base, material, (float) (radius * 0.16), (float) (radius * 0.75),
                    (float) (Math.PI / 2 - angle), open, life);
        }
    }

    /** Turned by this much, something that leans forward leans in the direction. */
    static float yawOf(Vector direction) {
        return (float) (Math.PI / 2 - Math.atan2(direction.getZ(), direction.getX()));
    }

    /** Two crossed cuts through a target. */
    void cross(Weapon weapon, Location middle, Vector direction, double size) {
        Vector side = sideOf(direction).multiply(size);
        for (int cut = 0; cut < 2; cut++) {
            Vector end = side.clone().multiply(cut == 0 ? 1 : -1).setY(size * 0.8);
            plugin.getServer().getScheduler().runTaskLater(plugin, () -> visuals.draw(weapon, middle,
                    Shapes.line(end.clone().multiply(-1), end, 0.15), 1.5, 5), cut * 3L);
        }
    }

    /** Lightning that jumps from one place to another. */
    void bolt(Weapon weapon, Location from, Location to, double jitter) {
        bolt(weapon, from, to, jitter, 3);
    }

    /** A shorter one for ordinary hits. */
    void spark(Weapon weapon, Location from, Location to, double jitter) {
        bolt(weapon, from, to, jitter, 2);
    }

    private void bolt(Weapon weapon, Location from, Location to, double jitter, int pictures) {
        animate(2, pictures, step -> visuals.draw(weapon, from,
                Shapes.bolt(new Vector(), to.toVector().subtract(from.toVector()), jitter, random), 1.1, 6));
    }

    /** Something that grows from one place to another in an arch. */
    void tendril(Weapon weapon, Location from, Location to) {
        List<Vector> path = Shapes.arch(new Vector(), to.toVector().subtract(from.toVector()), 1.2, 0.25);
        int steps = 5;
        animate(1, steps, step -> visuals.draw(weapon, from,
                path.subList(path.size() * step / steps, path.size() * (step + 1) / steps), 1.6, 3));
    }

    /** A front of a wave that is higher in the middle. */
    void wavefront(Weapon weapon, Location front, Vector direction, Vector across, double width, double height) {
        for (double level = 0; level <= height; level += 0.6) {
            List<Vector> points = Shapes.slash(direction, across, width / 2, Math.PI / 2, (int) (width * 3) + 4);
            double rise = level;
            // The upper part leans forward like a breaking wave.
            points.forEach(point -> point.multiply(1 - rise / height * 0.4)
                    .add(direction.clone().multiply(rise * 0.35 - width / 4)).add(new Vector(0, rise, 0)));
            visuals.draw(weapon, front, points, 1.7, level == 0 ? 3 : 6);
        }
    }

    /** Two strands that wind around the way of an arrow. */
    void comet(Weapon weapon, Location location, Vector direction, int step, double radius) {
        Vector side = sideOf(direction);
        Vector up = side.clone().crossProduct(direction).normalize();
        double angle = step * 0.9;
        Vector offset = side.multiply(Math.cos(angle) * radius).add(up.multiply(Math.sin(angle) * radius));
        visuals.draw(weapon, location, List.of(offset, offset.clone().multiply(-1), new Vector()), 1.1, 3);
    }

    /** Spikes that shoot up in the whole area, the outer ones leaning outwards. */
    void spikes(Location center, double radius, Material material, float width, float height, int life) {
        int count = (int) Math.clamp(radius * 4, 6, 20);
        for (int i = 0; i < count; i++) {
            double angle = i * 2.4;
            double distance = radius * Math.sqrt((i + 0.5) / count);
            Location base = center.clone().add(Math.cos(angle) * distance, -0.1, Math.sin(angle) * distance);
            float size = (float) (0.7 + random.getAsDouble() * 0.6);
            // Turned this way, leaning forward is leaning away from the center.
            float yaw = (float) (Math.PI / 2 - angle);
            props.spike(base, material, width * size, height * size, yaw, (float) (0.5 * distance / radius), life);
        }
    }

    /** Shows the weapon above a target. */
    void hang(ItemStack item, LivingEntity target, int ticks, Supplier<Boolean> active) {
        props.hangingSword(item, 1.6f, ticks, () -> target.isValid() && active.get()
                ? target.getLocation().add(0, target.getHeight() + 1.7, 0) : null);
    }

    /** For a player who just made a weapon. */
    public void celebrate(Weapon weapon, Player player) {
        Location ground = player.getLocation();
        animate(3, 8, step -> rune(weapon, ground, 2.2, 6, step * 0.2));
        pillar(weapon, ground, 6);
        nova(weapon, ground.clone().add(0, 1, 0), 3);
    }

    /** To the right of a direction, also when that points straight up. */
    static Vector sideOf(Vector direction) {
        Vector side = direction.clone().crossProduct(UP);
        return side.lengthSquared() < 0.01 ? new Vector(1, 0, 0) : side.normalize();
    }

    void clear() {
        List.copyOf(darkened.keySet()).forEach(this::brighten);
        visuals.clear();
        props.clear();
    }
}
