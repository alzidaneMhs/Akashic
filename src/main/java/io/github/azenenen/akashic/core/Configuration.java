package io.github.azenenen.akashic.core;

import io.github.azenenen.akashic.weapon.Catalog;
import io.github.azenenen.akashic.weapon.CatalogLoader;
import java.io.File;
import java.io.IOException;
import java.io.InputStream;
import java.io.InputStreamReader;
import java.nio.charset.StandardCharsets;
import java.util.ArrayList;
import java.util.List;
import java.util.logging.Level;
import org.bukkit.configuration.InvalidConfigurationException;
import org.bukkit.configuration.file.YamlConfiguration;
import org.bukkit.plugin.java.JavaPlugin;

/** Loads the three configuration files. Everything is replaced together or not at all. */
public final class Configuration {

    private final JavaPlugin plugin;
    private final CatalogLoader loader;
    private Settings settings;
    private Messages messages;
    private Catalog catalog;

    public Configuration(JavaPlugin plugin, CatalogLoader loader) {
        this.plugin = plugin;
        this.loader = loader;
    }

    /**
     * Reads the files, creating missing ones, and logs all problems.
     *
     * @return the number of problems, or -1 if a file could not be read and nothing changed
     */
    public int load() {
        List<String> problems = new ArrayList<>();
        try {
            FileUpdate.run(plugin);
            Settings newSettings = Settings.read(read("config.yml"), problems);
            YamlConfiguration texts = read("messages.yml");
            YamlConfiguration weapons = read("weapons.yml");
            catalog = loader.load(weapons);
            loader.problems().forEach(problem -> problems.add("weapons.yml, " + problem));
            settings = newSettings;
            messages = new Messages(texts);
        } catch (IOException | InvalidConfigurationException exception) {
            plugin.getLogger().log(Level.SEVERE, "Could not read the configuration: " + exception.getMessage());
            return -1;
        }
        problems.forEach(problem -> plugin.getLogger().warning(problem));
        return problems.size();
    }

    private YamlConfiguration read(String name) throws IOException, InvalidConfigurationException {
        File file = new File(plugin.getDataFolder(), name);
        if (!file.exists()) {
            plugin.saveResource(name, false);
        }
        YamlConfiguration configuration = new YamlConfiguration();
        try {
            configuration.load(file);
        } catch (InvalidConfigurationException exception) {
            throw new InvalidConfigurationException(name + ": " + exception.getMessage(), exception);
        }
        // Weapons that an administrator removed must stay removed, so that file gets no defaults.
        if (!name.equals("weapons.yml")) {
            try (InputStream included = plugin.getResource(name)) {
                configuration.setDefaults(YamlConfiguration.loadConfiguration(
                        new InputStreamReader(included, StandardCharsets.UTF_8)));
            }
        }
        return configuration;
    }

    public Settings settings() {
        return settings;
    }

    public Messages messages() {
        return messages;
    }

    public Catalog catalog() {
        return catalog;
    }
}
