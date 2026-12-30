package io.github.azenenen.akashic.core;

import io.github.azenenen.akashic.weapon.Weapon;
import java.util.IdentityHashMap;
import java.util.Map;
import java.util.function.Function;

/** Keeps what was made for each weapon until the configuration is loaded again. Only for the main thread. */
public final class Prepared<T> {

    private final Configuration configuration;
    private final Function<Weapon, T> maker;
    /** By identity, because somebody can still have a weapon from before the configuration was loaded again. */
    private final Map<Weapon, T> made = new IdentityHashMap<>();
    private Messages madeWith;

    public Prepared(Configuration configuration, Function<Weapon, T> maker) {
        this.configuration = configuration;
        this.maker = maker;
    }

    public T get(Weapon weapon) {
        if (madeWith != configuration.messages()) {
            made.clear();
            madeWith = configuration.messages();
        }
        return made.computeIfAbsent(weapon, maker);
    }
}
