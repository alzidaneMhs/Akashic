package io.github.azenenen.akashic.weapon;

/** @param impact played when the ability takes effect instead of when it is used */
public record SoundSpec(String id, float volume, float pitch, boolean impact) {
}
