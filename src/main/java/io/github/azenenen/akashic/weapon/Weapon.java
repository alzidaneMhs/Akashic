package io.github.azenenen.akashic.weapon;

import java.util.List;
import java.util.Map;
import org.bukkit.Color;
import org.bukkit.NamespacedKey;
import org.bukkit.enchantments.Enchantment;

/**
 * One weapon from {@code weapons.yml}.
 *
 * @param key          short ID, for example {@code echo_saber}
 * @param name         MiniMessage text
 * @param title        MiniMessage text of the title its owner gets, or {@code null}
 * @param colors       at least one, for the effects
 * @param pair         whether a second blade appears in the left hand
 * @param attack       effects of ordinary hits, or {@code null}
 * @param ability      ID of the ability implementation
 * @param modelData    custom model data, used by clients and servers before 1.21.2
 * @param attackDamage melee damage, or 0 to keep that of the vanilla item
 * @param enchantments what a new weapon already has
 * @param recipe       {@code null} if the weapon cannot be crafted
 */
public record Weapon(String key, Rarity rarity, WeaponType type, String name, String title,
                     List<String> description, List<Color> colors, int modelData, double attackDamage,
                     double attackSpeed, boolean pair, Map<Enchantment, Integer> enchantments, AttackSpec attack,
                     String ability, String abilityName, double cooldown, Params params, List<SoundSpec> sounds,
                     List<ParticleSpec> particles, RecipeSpec recipe) {

    public static final String NAMESPACE = "akashic";
    /** The number of the left blade is this much higher than that of the right one. */
    private static final int LEFT_MODEL = 500;

    public NamespacedKey id() {
        return new NamespacedKey(NAMESPACE, key);
    }

    /** The model of the left blade of a pair. */
    public NamespacedKey leftId() {
        return new NamespacedKey(NAMESPACE, key + "_left");
    }

    /**
     * For effects that belong to one blade of a pair. The first colors and particles are those of the right blade, and
     * the last ones those of the left blade.
     */
    public Weapon blade(boolean left) {
        return new Weapon(key, rarity, type, name, title, description, half(colors, left), modelData, attackDamage,
                attackSpeed, pair, enchantments, attack, ability, abilityName, cooldown, params, sounds,
                half(particles, left), recipe);
    }

    /** The one in the middle belongs to both. */
    private static <T> List<T> half(List<T> all, boolean last) {
        int size = (all.size() + 1) / 2;
        return last ? all.subList(all.size() - size, all.size()) : all.subList(0, size);
    }

    public int leftModelData() {
        return modelData > 0 ? modelData + LEFT_MODEL : 0;
    }
}
