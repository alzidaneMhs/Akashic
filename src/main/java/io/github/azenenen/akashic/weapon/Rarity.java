package io.github.azenenen.akashic.weapon;

import net.kyori.adventure.text.format.TextColor;

public enum Rarity {
    LEGENDARY(0xFFB02E),
    MYTHICAL(0xE05CFF);

    private final TextColor color;

    Rarity(int rgb) {
        this.color = TextColor.color(rgb);
    }

    public TextColor color() {
        return color;
    }
}
