package io.github.azenenen.akashic.core;

import io.github.azenenen.akashic.weapon.Category;
import io.github.azenenen.akashic.weapon.WeaponType;
import java.util.EnumMap;
import java.util.EnumSet;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Set;
import org.bukkit.configuration.ConfigurationSection;
import org.bukkit.entity.EntityType;

/** Values from {@code config.yml}. */
public record Settings(Set<String> disabledWorlds, boolean allowInCreative, Set<EntityType> protectedEntities,
                       boolean protectPets, int maxTargets, Map<EntityType, Double> resistance,
                       double particleDensity, boolean displays, boolean crafting, Set<WeaponType> announced,
                       String announceSound, boolean titles, boolean titlesInChat, boolean titlesAboveHead,
                       boolean ownership, Map<Category, Integer> ownedPerCategory, boolean keepOnDeath,
                       int recallCooldown, boolean treeFelling, int maxLogs, boolean fellLeaves, int particleBudget,
                       Set<String> ignoredTriggers, boolean bonusFromEnchantments, String packUrl, String packSha1,
                       boolean packRequired) {

    /** @param problems receives a line for every value that had to be ignored */
    static Settings read(ConfigurationSection config, List<String> problems) {
        Set<EntityType> entities = EnumSet.noneOf(EntityType.class);
        for (String name : config.getStringList("abilities.protected-entities")) {
            EntityType type = entity(name, "abilities.protected-entities", problems);
            if (type != null) {
                entities.add(type);
            }
        }
        Map<EntityType, Double> resistance = new EnumMap<>(EntityType.class);
        ConfigurationSection section = config.getConfigurationSection("crowd-control-resistance");
        if (section != null) {
            for (String name : section.getKeys(false)) {
                EntityType type = entity(name, "crowd-control-resistance", problems);
                if (type != null) {
                    resistance.put(type, Math.clamp(section.getDouble(name), 0.0, 1.0));
                }
            }
        }
        Map<Category, Integer> owned = new EnumMap<>(Category.class);
        for (Category category : Category.values()) {
            if (category.owned()) {
                owned.put(category,
                        Math.max(0, config.getInt("ownership." + category.name().toLowerCase(Locale.ROOT), 1)));
            }
        }
        return new Settings(Set.copyOf(config.getStringList("abilities.disabled-worlds")),
                config.getBoolean("abilities.allow-in-creative", true), entities,
                config.getBoolean("abilities.protect-own-pets", true),
                Math.max(1, config.getInt("abilities.max-targets", 12)), resistance,
                Math.clamp(config.getDouble("particles.density", 1), 0.0, 1.0),
                config.getBoolean("particles.displays", true), config.getBoolean("crafting.enabled", true),
                config.getBoolean("announcements.enabled", true)
                        ? types(config, "announcements.types", problems) : Set.of(),
                config.getString("announcements.sound", "").trim(), config.getBoolean("titles.enabled", true),
                config.getBoolean("titles.chat", true), config.getBoolean("titles.above-head", true),
                config.getBoolean("ownership.enabled", true), owned,
                config.getBoolean("ownership.keep-on-death", true),
                Math.max(0, config.getInt("ownership.recall-cooldown", 60)),
                config.getBoolean("tree-felling.enabled", true),
                Math.clamp(config.getInt("tree-felling.max-logs", 160), 1, 1000),
                config.getBoolean("tree-felling.leaves", true),
                Math.max(100, config.getInt("particles.max-per-tick", 2500)),
                Set.copyOf(config.getStringList("burenchant.ignore-abilities")),
                config.getBoolean("burenchant.bonus-drops-from-enchantments"),
                config.getString("resource-pack.url", "").trim(),
                config.getString("resource-pack.sha1", "").trim(),
                config.getBoolean("resource-pack.required"));
    }

    private static Set<WeaponType> types(ConfigurationSection config, String path, List<String> problems) {
        Set<WeaponType> types = EnumSet.noneOf(WeaponType.class);
        for (String name : config.getStringList(path)) {
            try {
                types.add(WeaponType.valueOf(name.toUpperCase(Locale.ROOT)));
            } catch (IllegalArgumentException exception) {
                problems.add(path + ": must be one of " + List.of(WeaponType.values()) + ", not " + name);
            }
        }
        return types;
    }

    private static EntityType entity(String name, String path, List<String> problems) {
        try {
            return EntityType.valueOf(name.toUpperCase(Locale.ROOT));
        } catch (IllegalArgumentException exception) {
            problems.add(path + ": unknown entity type " + name);
            return null;
        }
    }
}
