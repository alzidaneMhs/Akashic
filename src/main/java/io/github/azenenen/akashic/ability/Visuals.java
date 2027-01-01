package io.github.azenenen.akashic.ability;

import io.github.azenenen.akashic.core.Platform;
import io.github.azenenen.akashic.core.Settings;
import io.github.azenenen.akashic.weapon.ParticleSpec;
import io.github.azenenen.akashic.weapon.SoundSpec;
import io.github.azenenen.akashic.weapon.Weapon;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.function.DoubleSupplier;
import java.util.function.Supplier;
import org.bukkit.Color;
import org.bukkit.Location;
import org.bukkit.Particle;
import org.bukkit.SoundCategory;
import org.bukkit.World;
import org.bukkit.entity.Player;
import org.bukkit.util.Vector;

/**
 * Plays the sounds and particles of a weapon.
 *
 * <p>The server sends every point of a picture on its own to every player who sees it, so these are by far the most
 * expensive part of an ability. Therefore they are collected and sent together once in a tick. If there are many, all
 * pictures get thinner by the same share. That is hardly visible, because a point stays for about a second, and most
 * pictures are drawn again long before.
 */
public final class Visuals {

    /** Up to this share of the most, nothing is left out. */
    private static final double COMPLETE = 0.3;
    /** How many of those above that are sent, until the most is reached. */
    private static final double ABOVE = 0.35;
    /** From more players who see it than this on, each of them gets fewer. */
    private static final int MANY_VIEWERS = 6;
    private static final double SEEN_FROM = 64;
    /** Who sees a point is found out for squares of 16 blocks. */
    private static final int SQUARE = 4;
    /** More than this cannot be told apart anyway. */
    private static final int MOST_WAITING = 10_000;
    /** What is left of a thinner picture gets larger, at most by this factor. */
    private static final double LARGEST = 1.4;
    /** Steps of this size are spread evenly, and never fall into step with a pattern in the pictures. */
    private static final double GOLDEN = 0.6180339887498949;

    /** @param particle {@code null} for a dot of colored dust */
    private record Dot(World world, double x, double y, double z, ParticleSpec particle, int count, double spread,
                       Color color, double size) {
    }

    private record Square(World world, int x, int z) {
    }

    /** Who sees which square in this tick. Points that follow each other are mostly in the same one. */
    private static final class Viewers {
        private final Map<Square, List<Player>> known = new HashMap<>();
        private Square last;
        private List<Player> found;

        private List<Player> of(Dot dot) {
            int x = (int) Math.floor(dot.x()) >> SQUARE;
            int z = (int) Math.floor(dot.z()) >> SQUARE;
            if (last == null || last.x() != x || last.z() != z || last.world() != dot.world()) {
                last = new Square(dot.world(), x, z);
                found = known.computeIfAbsent(last, Visuals::find);
            }
            return found;
        }
    }

    private final Platform platform;
    private final Supplier<Settings> settings;
    /** From 0 to 1, how much the server has time for. */
    private final DoubleSupplier share;
    private final List<Dot> waiting = new ArrayList<>();
    private double turn;

    Visuals(Platform platform, Supplier<Settings> settings, DoubleSupplier share) {
        this.platform = platform;
        this.settings = settings;
        this.share = share;
    }

    boolean isEmpty() {
        return waiting.isEmpty();
    }

    /** Sends what was drawn since the last time. Must be called in every tick in which there is something. */
    void nextTick() {
        Viewers viewers = new Viewers();
        int seen = 0;
        long packets = 0;
        for (Dot dot : waiting) {
            int players = viewers.of(dot).size();
            seen += players > 0 ? 1 : 0;
            packets += players;
        }
        if (seen > 0) {
            int most = most(seen, (double) packets / seen);
            double part = (double) most / seen;
            double larger = Math.min(LARGEST, Math.pow(part, -0.25));
            // Starts at another point every time, so that the gaps are not always in the same place.
            double position = turn;
            turn = (turn + Math.sqrt(2)) % 1;
            for (Dot dot : waiting) {
                position = (position + GOLDEN) % 1;
                if (position >= part) {
                    continue;
                }
                List<Player> players = viewers.of(dot);
                if (!players.isEmpty() && most-- > 0) {
                    send(dot, players, larger);
                }
            }
        }
        waiting.clear();
    }

    /** How many of so many points are sent. */
    private int most(int points, double viewers) {
        double limit = settings.get().particleBudget() * share.getAsDouble();
        if (viewers > MANY_VIEWERS) {
            limit *= MANY_VIEWERS / viewers;
        }
        double complete = limit * COMPLETE;
        return (int) Math.ceil(points <= complete ? points : Math.min(limit, complete + (points - complete) * ABOVE));
    }

    private static List<Player> find(Square square) {
        double half = (1 << SQUARE) / 2.0;
        double x = (square.x() << SQUARE) + half;
        double z = (square.z() << SQUARE) + half;
        List<Player> near = new ArrayList<>();
        for (Player player : square.world().getPlayers()) {
            Location place = player.getLocation();
            if (Math.hypot(place.getX() - x, place.getZ() - z) <= SEEN_FROM) {
                near.add(player);
            }
        }
        return near;
    }

    private void send(Dot dot, List<Player> players, double larger) {
        ParticleSpec particle = dot.particle() != null ? dot.particle() : new ParticleSpec(Particle.DUST, 1, 1, 0,
                new Particle.DustOptions(dot.color(), (float) Math.min(4, dot.size() * larger)));
        platform.particle(particle, players, dot.world(), dot.x(), dot.y(), dot.z(), dot.count(), dot.spread());
    }

    /** Forgets what was not sent yet. */
    void clear() {
        waiting.clear();
    }

    private void add(Dot dot) {
        if (waiting.size() < MOST_WAITING) {
            waiting.add(dot);
        }
    }

    public void sounds(Weapon weapon, Location location, boolean impact) {
        for (SoundSpec sound : weapon.sounds()) {
            if (sound.impact() == impact) {
                sound(location, sound.id(), sound.volume(), sound.pitch());
            }
        }
    }

    public void sound(Location location, String id, float volume, float pitch) {
        location.getWorld().playSound(location, id, SoundCategory.PLAYERS, volume, pitch);
    }

    /** Many particles around a point. */
    public void burst(Weapon weapon, Location location, double spread) {
        weapon.particles().forEach(particle -> spawn(particle, location.getWorld(), location.getX(), location.getY(),
                location.getZ(), particle.count(), spread));
    }

    /** A few particles, as one point of a line. */
    public void dot(Weapon weapon, Location location) {
        dot(weapon, location.getWorld(), location.getX(), location.getY(), location.getZ());
    }

    private void dot(Weapon weapon, World world, double x, double y, double z) {
        for (ParticleSpec particle : weapon.particles()) {
            if (particle.trail() > 0) {
                spawn(particle, world, x, y, z, particle.trail(), 0.1);
            }
        }
    }

    /**
     * Draws points in the colors of the weapon, from the first color to the last.
     *
     * @param every puts the particles of the weapon on every so many points; 0 is on none
     */
    public void draw(Weapon weapon, Location origin, List<Vector> points, double size, int every) {
        double density = settings.get().particleDensity();
        World world = origin.getWorld();
        for (int i = 0; i < points.size(); i++) {
            // With half the density, every second point is left out.
            if ((int) ((i + 1) * density) == (int) (i * density)) {
                continue;
            }
            Vector point = points.get(i);
            double x = origin.getX() + point.getX();
            double y = origin.getY() + point.getY();
            double z = origin.getZ() + point.getZ();
            Color color = color(weapon.colors(), points.size() == 1 ? 0 : (double) i / (points.size() - 1));
            add(new Dot(world, x, y, z, null, 1, 0, color, size));
            if (every > 0 && i % every == 0) {
                dot(weapon, world, x, y, z);
            }
        }
    }

    private static Color color(List<Color> colors, double share) {
        double position = share * (colors.size() - 1);
        int first = (int) Math.min(colors.size() - 2, position);
        if (first < 0) {
            return colors.getFirst();
        }
        Color from = colors.get(first);
        Color to = colors.get(first + 1);
        double part = position - first;
        return Color.fromRGB(mix(from.getRed(), to.getRed(), part), mix(from.getGreen(), to.getGreen(), part),
                mix(from.getBlue(), to.getBlue(), part));
    }

    private static int mix(int from, int to, double share) {
        return (int) Math.round(from + (to - from) * share);
    }

    private void spawn(ParticleSpec particle, World world, double x, double y, double z, int count, double spread) {
        int scaled = (int) Math.ceil(count * settings.get().particleDensity());
        if (scaled > 0) {
            add(new Dot(world, x, y, z, particle, scaled, spread, null, 0));
        }
    }
}
