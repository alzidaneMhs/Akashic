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
 * @param attack       effects of ordinary hits, or {@code null}
 * @param ability      ID of the ability implementation
 * @param modelData    custom model data, used by clients and servers before 1.21.2
 * @param attackDamage melee damage, or 0 to keep that of the vanilla item
 * @param enchantments what a new weapon already has
 * @param recipe       {@code null} if the weapon cannot be crafted
 */
public record Weapon(String key, Rarity rarity, WeaponType type, String name, String title,
                     List<String> description, List<Color> colors, int modelData, double attackDamage,
                     double attackSpeed, Map<Enchantment, Integer> enchantments, AttackSpec attack, String ability,
                     String abilityName, double cooldown, Params params, List<SoundSpec> sounds,
                     List<ParticleSpec> particles, RecipeSpec recipe) {

    public static final String NAMESPACE = "akashic";

    public NamespacedKey id() {
        return new NamespacedKey(NAMESPACE, key);
    }
}
