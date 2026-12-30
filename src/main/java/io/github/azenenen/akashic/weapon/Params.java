package io.github.azenenen.akashic.weapon;

import java.util.Map;
import java.util.Set;
import org.bukkit.Material;

/**
 * Settings of an ability.
 *
 * @param materials blocks the ability is limited to; empty means every block
 * @param chances   chances in percent that replace {@code chance} for single materials
 */
public record Params(Map<String, Double> numbers, Set<Material> materials, Map<Material, Double> chances) {

    public double number(String key, double fallback) {
        return numbers.getOrDefault(key, fallback);
    }

    public int integer(String key, int fallback) {
        return (int) Math.round(number(key, fallback));
    }

    /** Converts a duration in seconds to ticks. */
    public int ticks(String key, double fallbackSeconds) {
        return (int) Math.round(number(key, fallbackSeconds) * 20);
    }

    public boolean covers(Material material) {
        return materials.isEmpty() || materials.contains(material);
    }

    public double chance(Material material) {
        return chances.getOrDefault(material, number("chance", 0));
    }
}
