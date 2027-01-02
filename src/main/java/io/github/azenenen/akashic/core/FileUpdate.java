package io.github.azenenen.akashic.core;

import java.io.File;
import java.io.IOException;
import java.io.InputStream;
import java.io.InputStreamReader;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Objects;
import java.util.Set;
import java.util.function.Predicate;
import net.kyori.adventure.text.minimessage.MiniMessage;
import org.bukkit.configuration.ConfigurationSection;
import org.bukkit.configuration.InvalidConfigurationException;
import org.bukkit.configuration.file.YamlConfiguration;
import org.bukkit.plugin.java.JavaPlugin;

/**
 * Brings files of an older version up to date. The previous file always stays in the folder, with
 * {@code -old} in its name.
 */
final class FileUpdate {

    /**
     * Version 3 brought the ownership of weapons, version 4 only announces spears as well, and version 5 sends fewer
     * particles.
     */
    private static final int CONFIG_VERSION = 5;
    private static final String PARTICLES = "particles.max-per-tick";
    /** What {@link #PARTICLES} was up to version 4. Most servers could not keep up with that. */
    private static final int FIRST_PARTICLES = 2500;
    /**
     * Version 2 changed almost every number, versions 3 and 4 the recipes, version 4 also the rarity. Version 5
     * added types of weapons and remade two abilities, version 6 added a sword and remade three. Version 7 added spears,
     * version 8 made the titles short, version 9 made three swords stronger, version 10 remade their
     * abilities, and versions 11 and 12 did both for six more. Version 13 added a pair of swords, and version 14 gave
     * every sword a strength of its own instead of letting all of them ignore armor. Since version 15 the other weapons
     * do not ignore it either, only Echo Saber does, and version 16 made those stronger by what is special about them.
     * Version 17 did that for the other scythes, the axes and the trident, and made the hold of Paradox a real one.
     * Version 18 remade the ability of Eclipse Twinblade.
     */
    private static final int WEAPONS_VERSION = 18;
    /** The files with what a version replaced, unless somebody had changed it. */
    private static final List<String> REPLACED =
            List.of("weapons-before-9.yml", "weapons-before-10.yml", "weapons-before-11.yml",
                    "weapons-before-12.yml", "weapons-before-14.yml", "weapons-before-15.yml",
                    "weapons-before-16.yml", "weapons-before-17.yml", "weapons-before-18.yml");
    private static final Set<String> TYPES_OF_VERSION_5 = Set.of("SCYTHE", "GREAT_AXE", "AXE", "TRIDENT");
    private static final Set<String> TYPES_OF_VERSION_7 = Set.of("SPEAR");
    private static final List<String> REMADE_IN_VERSION_5 = List.of("echo_saber", "tidecaller");
    private static final List<String> ADDED_IN_VERSION_6 = List.of("paradox");
    private static final List<String> ADDED_IN_VERSION_13 = List.of("gemini");
    private static final List<String> REMADE_IN_VERSION_6 = List.of("blood_oath", "void_reaver", "seraphim");
    private static final Set<String> TITLES_BEFORE_VERSION_8 = Set.of("Voice of Echoes", "Sunlord", "Warden of Thorns",
            "Tidelord", "Herald of the Void", "Frost Sovereign", "Bloodsworn", "Archangel", "Keeper of the Grove",
            "Stormborn", "Judge of the Abyss", "Devourer of Stars", "Master of Time", "Harvester of Souls",
            "Child of the Blood Moon", "Walker of the Dusk", "Last Breath of Autumn", "Twilight Sovereign",
            "Breaker of Worlds", "Dragonlord", "Harbinger of Ragnarok", "Voice of the Forest", "The Berserker",
            "Herald of the Sky", "Heir of the Phoenix", "Keeper of the Moon", "Archer of the Sun", "Phantom Archer",
            "Heart of the Wild", "Winter's Hunter", "Crimson Archer", "Eye of the Storm", "Sovereign of the Deep");
    /** The first version protected these, which nobody has to have wanted. */
    private static final List<String> FIRST_PROTECTED =
            List.of("VILLAGER", "WANDERING_TRADER", "IRON_GOLEM", "SNOW_GOLEM", "ALLAY");
    private static final String ANNOUNCED = "announcements.types";
    /** What versions 1 to 3 announced, unless somebody changed it. */
    private static final Set<List<String>> FIRST_ANNOUNCED = Set.of(List.of("SWORD", "BOW"),
            List.of("SWORD", "SCYTHE", "GREAT_AXE", "AXE", "BOW", "TRIDENT"));
    private static final String PROTECTED = "abilities.protected-entities";
    private static final String CRAFTED = "announcement.crafted-title";
    /** What {@link #CRAFTED} was as long as titles were long. A single word sounded odd in it. */
    private static final String FIRST_CRAFTED = "<gold>✦</gold> <white><player></white> <gray>has forged</gray> "
            + "<weapon> <gray>and is now known as</gray> <title><gray>!</gray>";

    private FileUpdate() {
    }

    static void run(JavaPlugin plugin) throws IOException, InvalidConfigurationException {
        updateConfig(plugin);
        updateWeapons(plugin);
        updateMessages(plugin);
    }

    /** Keeps every value and adds what is new, with its comments. */
    private static void updateConfig(JavaPlugin plugin) throws IOException, InvalidConfigurationException {
        File file = new File(plugin.getDataFolder(), "config.yml");
        YamlConfiguration old = outdated(file, CONFIG_VERSION);
        if (old == null) {
            return;
        }
        YamlConfiguration updated = included(plugin, "config.yml");
        // Mobs that were removed from this list must not come back.
        updated.set("crowd-control-resistance", null);
        for (String key : old.getKeys(true)) {
            if (!(old.get(key) instanceof ConfigurationSection) && !key.startsWith("carry-limit")) {
                updated.set(key, old.get(key));
            }
        }
        if (old.getInt("version", 1) < 3) {
            // Weapons belong to somebody now, instead of only being limited while they are carried.
            updated.set("ownership.enabled", old.getBoolean("carry-limit.enabled", true));
            updated.set("ownership.close", old.getInt("carry-limit.mythical", 1));
            updated.set("ownership.range", old.getInt("carry-limit.mythical", 1));
            if (old.getStringList(PROTECTED).equals(FIRST_PROTECTED)) {
                updated.set(PROTECTED, List.of());
            }
        }
        if (FIRST_ANNOUNCED.contains(old.getStringList(ANNOUNCED))) {
            updated.set(ANNOUNCED, included(plugin, "config.yml").getStringList(ANNOUNCED));
        }
        if (old.getInt(PARTICLES) == FIRST_PARTICLES) {
            updated.set(PARTICLES, included(plugin, "config.yml").getInt(PARTICLES));
        }
        updated.set("version", CONFIG_VERSION);
        Path backup = backUp(file);
        updated.save(file);
        plugin.getLogger().info("Updated config.yml. The previous file is " + backup.getFileName() + ".");
    }

    private static void updateWeapons(JavaPlugin plugin) throws IOException, InvalidConfigurationException {
        File file = new File(plugin.getDataFolder(), "weapons.yml");
        YamlConfiguration old = outdated(file, WEAPONS_VERSION);
        if (old == null) {
            return;
        }
        Path backup = backUp(file);
        int version = old.getInt("version", 1);
        if (version < 2) {
            plugin.saveResource("weapons.yml", true);
            plugin.getLogger().warning("weapons.yml was replaced by the one of this version. If you had changed "
                    + "something, copy it from " + backup.getFileName() + ".");
            return;
        }
        YamlConfiguration included = included(plugin, "weapons.yml");
        if (version < 4) {
            updateRecipes(old, included);
            updateRarity(old, included);
            plugin.getLogger().warning("The recipes in weapons.yml were replaced by the ones of this version, and "
                    + "all included weapons are mythical now. If you had changed a recipe, copy it from "
                    + backup.getFileName() + ".");
        }
        List<String> remade = new ArrayList<>();
        if (version < 5) {
            addTypes(old, included, TYPES_OF_VERSION_5);
            remake(old, included, REMADE_IN_VERSION_5, List.of("description", "ability", "sounds", "particles"));
            remade.addAll(REMADE_IN_VERSION_5);
        }
        if (version < 6) {
            add(old, included, ADDED_IN_VERSION_6::contains);
            remake(old, included, REMADE_IN_VERSION_6,
                    List.of("description", "attack", "ability", "sounds", "particles"));
            remade.addAll(REMADE_IN_VERSION_6);
        }
        addTypes(old, included, TYPES_OF_VERSION_7);
        add(old, included, ADDED_IN_VERSION_13::contains);
        shortenTitles(old, included);
        List<YamlConfiguration> replaced = new ArrayList<>();
        for (String name : REPLACED) {
            replaced.add(included(plugin, name));
        }
        List<String> kept = strengthen(old, included, replaced);
        old.options().setHeader(included.options().getHeader());
        old.set("version", WEAPONS_VERSION);
        old.save(file);
        plugin.getLogger().warning("weapons.yml has the values, weapons and short titles of this version now"
                + (remade.isEmpty() ? "" : ", and the abilities of " + String.join(", ", remade) + " were remade")
                + ". The previous file is " + backup.getFileName() + ".");
        if (!kept.isEmpty()) {
            plugin.getLogger().warning("These became stronger in this version, but your own values were kept: "
                    + String.join(", ", kept));
        }
    }

    /**
     * Replaces the hits and abilities that are still as an earlier version had them.
     *
     * @return what somebody had changed, which stays
     */
    private static List<String> strengthen(YamlConfiguration weapons, YamlConfiguration included,
                                           List<YamlConfiguration> before) {
        List<String> kept = new ArrayList<>();
        Set<String> keys = new LinkedHashSet<>();
        before.forEach(earlier -> keys.addAll(earlier.getConfigurationSection("weapons").getKeys(false)));
        for (String key : keys) {
            if (!weapons.isConfigurationSection("weapons." + key)) {
                continue;
            }
            for (String part : List.of("description", "attack", "ability", "attack-damage", "attack-speed")) {
                String path = "weapons." + key + "." + part;
                Object now = content(weapons, path);
                // Most swords had no speed of their own.
                boolean unchanged = now == null ? part.equals("attack-speed")
                        : before.stream().anyMatch(earlier -> now.equals(content(earlier, path)));
                if (unchanged) {
                    weapons.set(path, included.get(path));
                } else if (!Objects.equals(content(included, path), now)) {
                    kept.add(key + "." + part);
                }
            }
        }
        return kept;
    }

    /** Sections can only be compared by what is in them. */
    private static Object content(YamlConfiguration yaml, String path) {
        ConfigurationSection section = yaml.getConfigurationSection(path);
        return section == null ? yaml.get(path) : section.getValues(true);
    }

    private static void addTypes(YamlConfiguration weapons, YamlConfiguration included, Set<String> types) {
        add(weapons, included, key -> types.contains(included.getString("weapons." + key + ".type")));
    }

    private static void add(YamlConfiguration weapons, YamlConfiguration included, Predicate<String> isNew) {
        for (String key : included.getConfigurationSection("weapons").getKeys(false)) {
            String path = "weapons." + key;
            if (isNew.test(key) && !weapons.contains(path)) {
                weapons.set(path, included.get(path));
            }
        }
    }

    /** Replaces only the parts that belong together. Damage, name and recipe stay as the server has them. */
    private static void remake(YamlConfiguration weapons, YamlConfiguration included, List<String> keys,
                               List<String> parts) {
        for (String key : keys) {
            String path = "weapons." + key;
            if (weapons.isConfigurationSection(path)) {
                for (String part : parts) {
                    weapons.set(path + "." + part, included.get(path + "." + part));
                }
            }
        }
    }

    /** Titles that somebody else came up with stay. */
    private static void shortenTitles(YamlConfiguration weapons, YamlConfiguration included) {
        for (String key : included.getConfigurationSection("weapons").getKeys(false)) {
            String path = "weapons." + key + ".title";
            String title = weapons.getString(path);
            if (title != null && TITLES_BEFORE_VERSION_8.contains(MiniMessage.miniMessage().stripTags(title))) {
                weapons.set(path, included.getString(path));
            }
        }
    }

    /** Weapons that are not included or have no recipe stay as they are. */
    private static void updateRecipes(YamlConfiguration weapons, YamlConfiguration included) {
        for (String key : included.getConfigurationSection("weapons").getKeys(false)) {
            String path = "weapons." + key + ".recipe";
            ConfigurationSection recipe = included.getConfigurationSection(path);
            if (recipe != null && weapons.isConfigurationSection(path)) {
                weapons.set(path + ".shape", recipe.getStringList("shape"));
                // Without this, unused ingredients of the previous recipe would stay.
                weapons.set(path + ".ingredients", null);
                weapons.createSection(path + ".ingredients",
                        recipe.getConfigurationSection("ingredients").getValues(false));
            }
        }
    }

    /** Legendary swords did 9 damage, one less than the weakest mythical one. */
    private static void updateRarity(YamlConfiguration weapons, YamlConfiguration included) {
        for (String key : included.getConfigurationSection("weapons").getKeys(false)) {
            String path = "weapons." + key;
            if ("LEGENDARY".equalsIgnoreCase(weapons.getString(path + ".rarity"))) {
                weapons.set(path + ".rarity", included.getString(path + ".rarity"));
                if (weapons.getDouble(path + ".attack-damage") == 9) {
                    weapons.set(path + ".attack-damage", included.get(path + ".attack-damage"));
                }
            }
        }
    }

    /** Adds what is new. Texts that are there already stay, whoever wrote them. */
    private static void updateMessages(JavaPlugin plugin) throws IOException, InvalidConfigurationException {
        File file = new File(plugin.getDataFolder(), "messages.yml");
        if (!file.exists()) {
            return;
        }
        YamlConfiguration texts = load(file);
        YamlConfiguration included = included(plugin, "messages.yml");
        boolean changed = texts.contains("limit");
        // The carry limit became the ownership of weapons.
        texts.set("limit", null);
        if (FIRST_CRAFTED.equals(texts.getString(CRAFTED))) {
            texts.set(CRAFTED, included.getString(CRAFTED));
            changed = true;
        }
        for (String key : included.getKeys(true)) {
            if (!texts.contains(key) && !included.isConfigurationSection(key)) {
                texts.set(key, included.get(key));
                changed = true;
            }
        }
        if (changed) {
            Path backup = backUp(file);
            texts.save(file);
            plugin.getLogger().info("Updated messages.yml. The previous file is " + backup.getFileName() + ".");
        }
    }

    private static YamlConfiguration included(JavaPlugin plugin, String name) throws IOException {
        try (InputStream included = plugin.getResource(name)) {
            return YamlConfiguration.loadConfiguration(new InputStreamReader(included, StandardCharsets.UTF_8));
        }
    }

    private static YamlConfiguration outdated(File file, int version) throws IOException, InvalidConfigurationException {
        if (!file.exists()) {
            return null;
        }
        YamlConfiguration yaml = load(file);
        return yaml.getInt("version", 1) < version ? yaml : null;
    }

    private static YamlConfiguration load(File file) throws IOException, InvalidConfigurationException {
        YamlConfiguration yaml = new YamlConfiguration();
        yaml.options().width(1000); // Long texts stay on one line when the file is saved.
        try {
            yaml.load(file);
        } catch (InvalidConfigurationException exception) {
            throw new InvalidConfigurationException(file.getName() + ": " + exception.getMessage(), exception);
        }
        return yaml;
    }

    private static Path backUp(File file) throws IOException {
        String name = file.getName().replace(".yml", "-old");
        Path backup = file.toPath().resolveSibling(name + ".yml");
        for (int number = 2; Files.exists(backup); number++) {
            backup = file.toPath().resolveSibling(name + "-" + number + ".yml");
        }
        return Files.copy(file.toPath(), backup);
    }
}
