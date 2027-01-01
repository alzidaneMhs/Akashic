package io.github.azenenen.akashic.weapon;

import java.util.Arrays;
import java.util.EnumSet;
import java.util.Locale;
import java.util.Objects;
import java.util.Set;
import java.util.stream.Collectors;
import org.bukkit.Material;

/** Kinds of weapons with the vanilla item they are based on. BurEnchant targets work through that item. */
public enum WeaponType {
    SWORD(Material.NETHERITE_SWORD, Category.CLOSE),
    /** A sword for the game, because a hoe would till the ground and could not sweep. */
    SCYTHE(Material.NETHERITE_SWORD, Category.CLOSE),
    GREAT_AXE(Material.NETHERITE_AXE, Category.CLOSE),
    AXE(Material.NETHERITE_AXE, Category.CLOSE),
    /** Minecraft has spears since 1.21.11. */
    SPEAR(Material.matchMaterial("NETHERITE_SPEAR"), Category.CLOSE),
    BOW(Material.BOW, Category.RANGE),
    TRIDENT(Material.TRIDENT, Category.TRIDENT),
    PICKAXE(Material.NETHERITE_PICKAXE, Category.PICKAXE);

    private static final Set<Material> MATERIALS = Arrays.stream(values()).map(WeaponType::material)
            .filter(Objects::nonNull).collect(Collectors.toCollection(() -> EnumSet.noneOf(Material.class)));

    private final Material material;
    private final Category category;

    WeaponType(Material material, Category category) {
        this.material = material;
        this.category = category;
    }

    /** Whether an item of this material can be a weapon. Much faster than reading the item. */
    public static boolean isPossible(Material material) {
        return MATERIALS.contains(material);
    }

    /** Whether this Minecraft version has the item. Weapons of other types are left out. */
    public boolean isAvailable() {
        return material != null;
    }

    /** {@code null} if the type is not available. */
    public Material material() {
        return material;
    }

    public Category category() {
        return category;
    }

    /** Whether it is made to hit with. */
    public boolean melee() {
        return this != BOW && this != PICKAXE;
    }

    /** Whether there can be a second one in the left hand. It must not do anything there when it is right-clicked. */
    public boolean canBePair() {
        return category == Category.CLOSE && this != SPEAR;
    }

    /** Whether right-clicking already does something else, so that the ability needs sneaking as well. */
    public boolean needsSneaking() {
        return this == TRIDENT || this == SPEAR;
    }

    /** Whether it brings down trees. */
    public boolean fells() {
        return this == GREAT_AXE || this == AXE;
    }

    /** As in the message keys, for example {@code great-axe}. */
    public String key() {
        return name().toLowerCase(Locale.ROOT).replace('_', '-');
    }
}
