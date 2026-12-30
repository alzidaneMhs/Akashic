package io.github.azenenen.akashic.ability;

/** An ability used by right-clicking. */
@FunctionalInterface
public interface ActiveAbility {

    /** @return a message key saying why nothing happened, or {@code null} on success; only then the cooldown starts */
    String use(Cast cast);
}
