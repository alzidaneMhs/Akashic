package io.github.azenenen.akashic.ability;

import io.github.azenenen.akashic.weapon.Weapon;
import java.util.HashMap;
import java.util.Map;
import java.util.UUID;
import java.util.function.LongSupplier;
import org.bukkit.NamespacedKey;
import org.bukkit.entity.Player;
import org.bukkit.persistence.PersistentDataContainer;
import org.bukkit.persistence.PersistentDataType;

/**
 * Cooldowns per player and weapon ID, no matter which item is used. They are also stored with the
 * player, so neither leaving the server nor a restart resets them.
 */
public final class Cooldowns {

    private static final NamespacedKey DATA = new NamespacedKey(Weapon.NAMESPACE, "cooldowns");

    private final LongSupplier clock;
    private final Map<UUID, Map<String, Long>> ends = new HashMap<>();

    /** @param clock current time in milliseconds, also valid after a restart */
    public Cooldowns(LongSupplier clock) {
        this.clock = clock;
    }

    /** Seconds until the weapon is ready, or 0. */
    public double remaining(Player player, String weapon) {
        long end = of(player).getOrDefault(weapon, 0L);
        return Math.max(0, end - clock.getAsLong()) / 1000.0;
    }

    public void start(Player player, String weapon, double seconds) {
        if (seconds > 0) {
            of(player).put(weapon, clock.getAsLong() + Math.round(seconds * 1000));
            save(player);
        }
    }

    public void reset(Player player) {
        of(player).clear();
        save(player);
    }

    /** Frees the memory. The stored copy stays. */
    void forget(Player player) {
        ends.remove(player.getUniqueId());
    }

    private Map<String, Long> of(Player player) {
        return ends.computeIfAbsent(player.getUniqueId(), id -> load(player));
    }

    private static Map<String, Long> load(Player player) {
        Map<String, Long> loaded = new HashMap<>();
        PersistentDataContainer data =
                player.getPersistentDataContainer().get(DATA, PersistentDataType.TAG_CONTAINER);
        if (data != null) {
            for (NamespacedKey key : data.getKeys()) {
                loaded.put(key.getKey(), data.getOrDefault(key, PersistentDataType.LONG, 0L));
            }
        }
        return loaded;
    }

    private void save(Player player) {
        PersistentDataContainer root = player.getPersistentDataContainer();
        PersistentDataContainer data = root.getAdapterContext().newPersistentDataContainer();
        long now = clock.getAsLong();
        of(player).values().removeIf(end -> end <= now);
        of(player).forEach((weapon, end) ->
                data.set(new NamespacedKey(Weapon.NAMESPACE, weapon), PersistentDataType.LONG, end));
        root.set(DATA, PersistentDataType.TAG_CONTAINER, data);
    }
}
