package io.github.azenenen.akashic.item;

import io.github.azenenen.akashic.core.Platform;
import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.StandardCopyOption;
import java.util.Base64;
import java.util.Collections;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.TreeMap;
import java.util.TreeSet;
import java.util.UUID;
import java.util.logging.Level;
import java.util.logging.Logger;
import org.bukkit.configuration.ConfigurationSection;
import org.bukkit.configuration.InvalidConfigurationException;
import org.bukkit.configuration.file.YamlConfiguration;
import org.bukkit.inventory.ItemStack;

/**
 * Who owns which weapon, by the key of the weapon. Kept in {@code owners.yml}. Only one item with the
 * current serial number is real, so every older copy can be recognized.
 */
public final class Owners {

    /** The owner of one weapon and what is known about the item. */
    public static final class Owner {
        private final UUID player;
        private final long since;
        private String name;
        private UUID serial;
        /** Whether the item has its serial number already. A crafted one gets it a moment later. */
        private boolean marked;
        /** The item is gone from wherever it was and waits to be handed to its owner. */
        private boolean waiting;
        /** What it looked like last, with its enchantments and wear, or {@code null}. */
        private ItemStack item;
        /** The same as text for the file, or {@code null} if it has changed since then. */
        private String saved;

        private Owner(UUID player, String name, UUID serial, long since) {
            this.player = player;
            this.name = name;
            this.serial = serial;
            this.since = since;
        }

        public UUID player() {
            return player;
        }

        public String name() {
            return name;
        }

        /** Milliseconds since 1970. */
        public long since() {
            return since;
        }

        UUID serial() {
            return serial;
        }

        boolean marked() {
            return marked;
        }

        boolean waiting() {
            return waiting;
        }

        ItemStack item() {
            return item;
        }

        private void item(ItemStack latest) {
            item = latest.clone();
            saved = null;
        }
    }

    private static final String HEADER = "Written by the plugin while the server runs. Do not edit it then.\n"
            + "Use /ak owners to see it and /ak release <weapon> to free a weapon.";

    private final Path file;
    private final Platform platform;
    private final Logger logger;
    private final Map<String, Owner> owners = new TreeMap<>();
    /** Weapons that were given up. Items that still say they belong to somebody are worthless. */
    private final Set<String> released = new TreeSet<>();
    private boolean changed;

    public Owners(Path file, Platform platform, Logger logger) {
        this.file = file;
        this.platform = platform;
        this.logger = logger;
    }

    public Owner of(String weapon) {
        return owners.get(weapon);
    }

    public Map<String, Owner> all() {
        return Collections.unmodifiableMap(owners);
    }

    boolean isReleased(String weapon) {
        return released.contains(weapon);
    }

    /** Makes somebody the owner. The item still has to be marked. */
    Owner claim(String weapon, UUID player, String name) {
        Owner owner = new Owner(player, name, UUID.randomUUID(), System.currentTimeMillis());
        owners.put(weapon, owner);
        released.remove(weapon);
        save();
        return owner;
    }

    /** Takes over what an item says, after {@code owners.yml} was lost. */
    Owner restore(String weapon, UUID player, String name, UUID serial) {
        Owner owner = claim(weapon, player, name);
        owner.serial = serial;
        owner.marked = true;
        save();
        return owner;
    }

    /** As if the claim had never happened. */
    void undo(String weapon) {
        owners.remove(weapon);
        save();
    }

    void release(String weapon) {
        owners.remove(weapon);
        released.add(weapon);
        save();
    }

    /** The item is with its owner. */
    void seen(Owner owner, ItemStack item) {
        if (!owner.marked || !item.equals(owner.item)) {
            owner.marked = true;
            owner.item(item);
            changed = true;
        }
    }

    /**
     * Makes every existing copy worthless, and lets the owner get a new one.
     *
     * @param item the latest state, or {@code null} to use the last one that was seen
     */
    void callBack(Owner owner, ItemStack item) {
        owner.serial = UUID.randomUUID();
        owner.marked = true;
        owner.waiting = true;
        if (item != null) {
            owner.item(item);
        }
        save();
    }

    void handedOver(Owner owner, ItemStack item) {
        owner.waiting = false;
        owner.item(item);
        save();
    }

    void rename(UUID player, String name) {
        for (Owner owner : owners.values()) {
            if (owner.player.equals(player) && !name.equals(owner.name)) {
                owner.name = name;
                changed = true;
            }
        }
    }

    public void load() {
        if (!Files.exists(file)) {
            return;
        }
        YamlConfiguration yaml = new YamlConfiguration();
        try {
            yaml.load(file.toFile());
        } catch (IOException | InvalidConfigurationException exception) {
            // The items know their owners as well, so little is lost by starting again.
            Path broken = file.resolveSibling("owners-broken.yml");
            logger.log(Level.SEVERE, "Could not read owners.yml. It is now called " + broken.getFileName()
                    + ". Weapons are assigned again as soon as their owners carry them.", exception);
            try {
                Files.move(file, broken, StandardCopyOption.REPLACE_EXISTING);
            } catch (IOException second) {
                logger.log(Level.SEVERE, "Could not rename owners.yml", second);
            }
            return;
        }
        released.addAll(yaml.getStringList("released"));
        ConfigurationSection section = yaml.getConfigurationSection("owners");
        if (section == null) {
            return;
        }
        for (String weapon : section.getKeys(false)) {
            ConfigurationSection entry = section.getConfigurationSection(weapon);
            try {
                Owner owner = new Owner(UUID.fromString(String.valueOf(entry.getString("player"))),
                        entry.getString("name", "?"), UUID.fromString(String.valueOf(entry.getString("serial"))),
                        entry.getLong("since"));
                owner.marked = entry.getBoolean("marked");
                owner.waiting = entry.getBoolean("waiting");
                owner.item = item(weapon, entry.getString("item"));
                owners.put(weapon, owner);
            } catch (IllegalArgumentException | NullPointerException exception) {
                logger.warning("owners.yml, " + weapon + ": not readable, so it has no owner now");
            }
        }
    }

    private ItemStack item(String weapon, String saved) {
        try {
            return saved == null ? null : platform.readItem(Base64.getDecoder().decode(saved));
        } catch (RuntimeException exception) {
            logger.warning("owners.yml, " + weapon + ": the item is not readable. A recalled one will be like new.");
            return null;
        }
    }

    public void saveIfChanged() {
        if (changed) {
            save();
        }
    }

    private void save() {
        YamlConfiguration yaml = new YamlConfiguration();
        yaml.options().setHeader(List.of(HEADER.split("\n"))).width(Integer.MAX_VALUE);
        yaml.set("released", List.copyOf(released));
        owners.forEach((weapon, owner) -> {
            String path = "owners." + weapon + ".";
            yaml.set(path + "player", owner.player.toString());
            yaml.set(path + "name", owner.name);
            yaml.set(path + "since", owner.since);
            yaml.set(path + "serial", owner.serial.toString());
            yaml.set(path + "marked", owner.marked);
            yaml.set(path + "waiting", owner.waiting);
            if (owner.item != null) {
                if (owner.saved == null) {
                    owner.saved = Base64.getEncoder().encodeToString(platform.writeItem(owner.item));
                }
                yaml.set(path + "item", owner.saved);
            }
        });
        Path next = file.resolveSibling("owners.yml.tmp");
        try {
            Files.createDirectories(file.getParent());
            // A crash while writing must not leave half a file.
            Files.writeString(next, yaml.saveToString(), StandardCharsets.UTF_8);
            Files.move(next, file, StandardCopyOption.REPLACE_EXISTING);
            changed = false;
        } catch (IOException exception) {
            logger.log(Level.SEVERE, "Could not write owners.yml", exception);
        }
    }
}
