package io.github.azenenen.akashic.ability;

import io.github.azenenen.akashic.core.Platform;
import io.github.azenenen.akashic.core.Settings;
import io.github.azenenen.akashic.weapon.ParticleSpec;
import io.github.azenenen.akashic.weapon.SoundSpec;
import io.github.azenenen.akashic.weapon.Weapon;
import java.util.List;
import java.util.function.Supplier;
import org.bukkit.Color;
import org.bukkit.Location;
import org.bukkit.Particle;
import org.bukkit.SoundCategory;
import org.bukkit.util.Vector;

/** Plays the sounds and particles of a weapon. The server only sends them to players nearby. */
public final class Visuals {

    private final Platform platform;
    private final Supplier<Settings> settings;
    /** How many particle effects were shown in this tick. */
    private int shown;

    public Visuals(Platform platform, Supplier<Settings> settings) {
        this.platform = platform;
        this.settings = settings;
    }

    void nextTick() {
        shown = 0;
    }

    /** With many abilities at once every effect gets thinner, instead of the server and players lagging. */
    private boolean isOverBudget(int index) {
        shown++;
        int budget = settings.get().particleBudget();
        return shown > budget && index % (shown > budget * 2 ? 16 : 4) != 0;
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
        weapon.particles().forEach(particle -> spawn(particle, location, particle.count(), spread));
    }

    /** A few particles, as one point of a line. */
    public void dot(Weapon weapon, Location location) {
        for (ParticleSpec particle : weapon.particles()) {
            if (particle.trail() > 0) {
                spawn(particle, location, particle.trail(), 0.1);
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
        for (int i = 0; i < points.size(); i++) {
            // With half the density, every second point is left out.
            if ((int) ((i + 1) * density) == (int) (i * density) || isOverBudget(i)) {
                continue;
            }
            Location point = origin.clone().add(points.get(i));
            Color color = color(weapon.colors(), points.size() == 1 ? 0 : (double) i / (points.size() - 1));
            platform.particle(new ParticleSpec(Particle.DUST, 1, 1, 0, new Particle.DustOptions(color, (float) size)),
                    point, 1, 0);
            if (every > 0 && i % every == 0) {
                dot(weapon, point);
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

    private void spawn(ParticleSpec particle, Location location, int count, double spread) {
        double density = settings.get().particleDensity();
        shown++;
        int scaled = (int) Math.ceil(count * density / (shown > settings.get().particleBudget() ? 4 : 1));
        if (scaled > 0) {
            platform.particle(particle, location, scaled, spread);
        }
    }
}
