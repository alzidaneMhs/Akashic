package io.github.azenenen.akashic.weapon;

import java.util.ArrayList;
import java.util.EnumMap;
import java.util.EnumSet;
import java.util.HashMap;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Set;
import java.util.TreeSet;
import java.util.regex.Pattern;
import org.bukkit.Color;
import org.bukkit.Material;
import org.bukkit.NamespacedKey;
import org.bukkit.Particle;
import org.bukkit.Registry;
import org.bukkit.configuration.ConfigurationSection;
import org.bukkit.enchantments.Enchantment;
import org.bukkit.inventory.ItemStack;

/**
 * Reads {@code weapons.yml}. A mistake drops only the affected part and is reported. Weapons this Minecraft version
 * has no item for are left out, which is no mistake.
 */
public final class CatalogLoader {

    private static final Pattern KEY = Pattern.compile("[a-z0-9_]+");
    private static final int MAX_PARTICLES = 150;
    private static final Set<String> ABILITY_TEXTS = Set.of("id", "name", "cooldown", "materials", "chances");

    private final Map<String, WeaponType> abilities;
    private final List<String> problems = new ArrayList<>();

    /** @param abilities the known abilities and the type of weapon each one works on */
    public CatalogLoader(Map<String, WeaponType> abilities) {
        this.abilities = abilities;
    }

    /** What was wrong in the last call of {@link #load}. */
    public List<String> problems() {
        return problems;
    }

    public Catalog load(ConfigurationSection root) {
        problems.clear();
        Map<String, Weapon> weapons = new LinkedHashMap<>();
        ConfigurationSection section = root.getConfigurationSection("weapons");
        if (section == null) {
            problems.add("weapons: missing");
            return new Catalog(weapons);
        }
        for (String key : section.getKeys(false)) {
            ConfigurationSection entry = section.getConfigurationSection(key);
            if (entry == null || !KEY.matcher(key).matches()) {
                problems.add("weapons." + key + ": not a weapon, or not a lowercase ID");
            } else if (entry.getBoolean("enabled", true)) {
                Weapon weapon = weapon(key, entry);
                if (weapon != null) {
                    weapons.put(key, weapon);
                }
            }
        }
        return new Catalog(weapons);
    }

    private Weapon weapon(String key, ConfigurationSection entry) {
        String path = "weapons." + key;
        WeaponType type = constant(WeaponType.class, entry.getString("type"), path + ".type");
        Rarity rarity = constant(Rarity.class, entry.getString("rarity"), path + ".rarity");
        ConfigurationSection ability = entry.getConfigurationSection("ability");
        String abilityId = ability == null ? null : ability.getString("id");
        if (type == null || rarity == null || !type.isAvailable()) {
            return null;
        }
        if (abilityId == null || abilities.get(abilityId) != type) {
            problems.add(path + ".ability.id: no ability for a " + type + " is called " + abilityId);
            return null;
        }
        boolean pair = entry.getBoolean("pair");
        if (pair && !type.canBePair()) {
            problems.add(path + ".pair: only works for swords, scythes and axes");
            pair = false;
        }
        return new Weapon(key, rarity, type, entry.getString("name", key), entry.getString("title"),
                entry.getStringList("description"), colors(entry, path), entry.getInt("model-data"),
                Math.max(0, entry.getDouble("attack-damage")), Math.max(0, entry.getDouble("attack-speed")), pair,
                enchantments(entry.getConfigurationSection("enchantments"), path + ".enchantments"),
                attack(entry.getConfigurationSection("attack"), path + ".attack"), abilityId,
                ability.getString("name", abilityId),
                Math.max(0, ability.getDouble("cooldown")), params(ability, path + ".ability"),
                sounds(entry, path), particles(entry, path),
                recipe(entry.getConfigurationSection("recipe"), path + ".recipe"));
    }

    private List<Color> colors(ConfigurationSection entry, String path) {
        List<Color> colors = entry.getStringList("colors").stream().map(value -> color(value, path + ".colors"))
                .toList();
        return colors.isEmpty() ? List.of(Color.WHITE) : colors;
    }

    @SuppressWarnings("deprecation") // The replacement does not exist in 1.21.
    private Map<Enchantment, Integer> enchantments(ConfigurationSection section, String path) {
        Map<Enchantment, Integer> levels = new HashMap<>();
        if (section != null) {
            for (String name : section.getKeys(false)) {
                NamespacedKey key = key(name);
                Enchantment enchantment = key == null ? null : Registry.ENCHANTMENT.get(key);
                if (enchantment == null || section.getInt(name) < 1) {
                    problems.add(path + "." + name + ": needs a known enchantment and a level from 1 on");
                } else {
                    levels.put(enchantment, section.getInt(name));
                }
            }
        }
        return Map.copyOf(levels);
    }

    private AttackSpec attack(ConfigurationSection section, String path) {
        if (section == null) {
            return null;
        }
        Map<String, Double> numbers = new HashMap<>();
        for (String key : section.getKeys(false)) {
            if (key.equals("text")) {
                continue;
            }
            if (!AttackSpec.KEYS.contains(key)) {
                problems.add(path + "." + key + ": unknown, must be one of " + new TreeSet<>(AttackSpec.KEYS));
            } else if (section.get(key) instanceof Number number && number.doubleValue() >= 0) {
                numbers.put(key, number.doubleValue());
            } else {
                problems.add(path + "." + key + ": must be a number that is not negative");
            }
        }
        return new AttackSpec(section.getString("text", ""), new Params(Map.copyOf(numbers), Set.of(), Map.of()));
    }

    private Params params(ConfigurationSection ability, String path) {
        Map<String, Double> numbers = new HashMap<>();
        for (String key : ability.getKeys(false)) {
            if (ABILITY_TEXTS.contains(key)) {
                continue;
            }
            if (ability.get(key) instanceof Number number && number.doubleValue() >= 0) {
                numbers.put(key, number.doubleValue());
            } else {
                problems.add(path + "." + key + ": must be a number that is not negative");
            }
        }
        Set<Material> materials = EnumSet.noneOf(Material.class);
        for (String name : ability.getStringList("materials")) {
            materials.addAll(materials(name, path + ".materials"));
        }
        Map<Material, Double> chances = new EnumMap<>(Material.class);
        ConfigurationSection section = ability.getConfigurationSection("chances");
        if (section != null) {
            for (String name : section.getKeys(false)) {
                materials(name, path + ".chances").forEach(material -> chances.put(material, section.getDouble(name)));
            }
        }
        return new Params(Map.copyOf(numbers), materials, chances);
    }

    /** Accepts a name, or {@code *_ORE} for everything with that ending. */
    private List<Material> materials(String name, String path) {
        List<Material> found = new ArrayList<>();
        if (name.startsWith("*")) {
            String suffix = name.substring(1).toUpperCase(Locale.ROOT);
            for (Material material : Material.values()) {
                if (!material.name().startsWith("LEGACY_") && material.name().endsWith(suffix)) {
                    found.add(material);
                }
            }
        } else if (Material.matchMaterial(name) != null) {
            found.add(Material.matchMaterial(name));
        }
        if (found.isEmpty()) {
            problems.add(path + ": unknown material " + name);
        }
        return found;
    }

    private List<SoundSpec> sounds(ConfigurationSection entry, String path) {
        List<SoundSpec> sounds = new ArrayList<>();
        for (Map<?, ?> map : entry.getMapList("sounds")) {
            NamespacedKey key = key(map.get("id"));
            if (key == null || Registry.SOUNDS.get(key) == null) {
                problems.add(path + ".sounds: this Minecraft version has no sound " + map.get("id"));
                continue;
            }
            sounds.add(new SoundSpec(key.toString(), (float) number(map, "volume", 1), (float) number(map, "pitch", 1),
                    "impact".equals(map.get("phase"))));
        }
        return List.copyOf(sounds);
    }

    private List<ParticleSpec> particles(ConfigurationSection entry, String path) {
        List<ParticleSpec> particles = new ArrayList<>();
        for (Map<?, ?> map : entry.getMapList("particles")) {
            NamespacedKey key = key(map.get("id"));
            Particle particle = key == null ? null : Registry.PARTICLE_TYPE.get(key);
            Object data = null;
            if (particle == null && key != null && key.getKey().equals("item_snowball")) {
                // Newer versions replaced this particle with the general item particle.
                particle = Particle.ITEM;
                data = new ItemStack(Material.SNOWBALL);
            }
            if (particle == null) {
                problems.add(path + ".particles: this Minecraft version has no particle " + map.get("id"));
                continue;
            }
            Class<?> needed = particle.getDataType();
            if (data == null && needed != Void.class) {
                Color color = color(map.get("color"), path + ".particles");
                // Which particles need a color differs between Minecraft versions, "flash" for example.
                if (needed == Particle.DustOptions.class) {
                    data = new Particle.DustOptions(color, (float) number(map, "size", 1));
                } else if (needed == Color.class) {
                    data = color;
                } else if (needed == Float.class) {
                    data = 1f;
                } else {
                    problems.add(path + ".particles: " + key + " needs data that cannot be configured");
                    continue;
                }
            }
            int count = (int) Math.clamp(number(map, "count", 10), 1, MAX_PARTICLES);
            int trail = (int) Math.clamp(number(map, "trail", count >= 5 ? Math.max(1, count / 15) : 0), 0, 10);
            particles.add(new ParticleSpec(particle, count, trail, number(map, "speed", 0.05), data));
        }
        return List.copyOf(particles);
    }

    private RecipeSpec recipe(ConfigurationSection section, String path) {
        if (section == null) {
            return null;
        }
        List<String> shape = section.getStringList("shape");
        ConfigurationSection listed = section.getConfigurationSection("ingredients");
        Map<Character, Material> ingredients = new LinkedHashMap<>();
        if (listed != null) {
            for (String symbol : listed.getKeys(false)) {
                Material material = Material.matchMaterial(String.valueOf(listed.getString(symbol)));
                if (symbol.length() != 1 || material == null || !material.isItem()) {
                    problems.add(path + ".ingredients." + symbol + ": needs one character and a known item");
                    return null;
                }
                ingredients.put(symbol.charAt(0), material);
            }
        }
        boolean rectangular = !shape.isEmpty() && shape.size() <= 3 && !shape.getFirst().isEmpty()
                && shape.getFirst().length() <= 3
                && shape.stream().allMatch(row -> row.length() == shape.getFirst().length());
        boolean known = shape.stream().flatMapToInt(String::chars)
                .allMatch(symbol -> symbol == ' ' || ingredients.containsKey((char) symbol));
        if (!rectangular || !known || ingredients.isEmpty()) {
            problems.add(path + ".shape: needs up to three equally long rows of listed ingredients");
            return null;
        }
        // Bukkit refuses ingredients that the shape does not use.
        ingredients.keySet().removeIf(symbol -> shape.stream().noneMatch(row -> row.indexOf(symbol) >= 0));
        return new RecipeSpec(List.copyOf(shape), ingredients);
    }

    private <E extends Enum<E>> E constant(Class<E> type, String name, String path) {
        try {
            return Enum.valueOf(type, String.valueOf(name).toUpperCase(Locale.ROOT));
        } catch (IllegalArgumentException exception) {
            problems.add(path + ": must be one of " + List.of(type.getEnumConstants()));
            return null;
        }
    }

    private Color color(Object value, String path) {
        if (value == null) {
            return Color.WHITE;
        }
        try {
            return Color.fromRGB(Integer.parseInt(value.toString().replace("#", ""), 16));
        } catch (IllegalArgumentException exception) {
            problems.add(path + ": " + value + " is not a color such as \"#ff8800\"");
            return Color.WHITE;
        }
    }

    private static NamespacedKey key(Object value) {
        return value == null ? null : NamespacedKey.fromString(value.toString().toLowerCase(Locale.ROOT));
    }

    private static double number(Map<?, ?> map, String key, double fallback) {
        return map.get(key) instanceof Number number ? number.doubleValue() : fallback;
    }
}
