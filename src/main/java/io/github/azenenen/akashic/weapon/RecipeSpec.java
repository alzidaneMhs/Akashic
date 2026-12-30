package io.github.azenenen.akashic.weapon;

import java.util.List;
import java.util.Map;
import org.bukkit.Material;

/** A shaped crafting recipe. */
public record RecipeSpec(List<String> shape, Map<Character, Material> ingredients) {

    /** The ingredient in a cell of the crafting grid, or {@code null} if it stays empty. */
    public Material at(int row, int column) {
        return row < shape.size() && column < shape.get(row).length()
                ? ingredients.get(shape.get(row).charAt(column)) : null;
    }
}
