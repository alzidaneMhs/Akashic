package io.github.azenenen.akashic.weapon;

import org.bukkit.Particle;

/**
 * @param count particles in a burst
 * @param trail particles per point of a line or ring; 0 leaves the particle out there
 * @param data  what the particle type needs, or {@code null}
 */
public record ParticleSpec(Particle particle, int count, int trail, double speed, Object data) {
}
