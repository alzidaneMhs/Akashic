package io.github.azenenen.akashic.weapon;

import java.util.Collection;
import java.util.Collections;
import java.util.LinkedHashMap;
import java.util.Locale;
import java.util.Map;

/** All enabled weapons in the order of the file. */
public final class Catalog {

    private final Map<String, Weapon> weapons;

    public Catalog(Map<String, Weapon> weapons) {
        this.weapons = Collections.unmodifiableMap(new LinkedHashMap<>(weapons));
    }

    public Collection<Weapon> all() {
        return weapons.values();
    }

    /**
     * Finds a weapon by {@code echo_saber} or {@code akashic:echo_saber}.
     *
     * @return the weapon or {@code null}
     */
    public Weapon find(String id) {
        if (id == null) {
            return null;
        }
        String key = id.toLowerCase(Locale.ROOT);
        String prefix = Weapon.NAMESPACE + ":";
        return weapons.get(key.startsWith(prefix) ? key.substring(prefix.length()) : key);
    }
}
