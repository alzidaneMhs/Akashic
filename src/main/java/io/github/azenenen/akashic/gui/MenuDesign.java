package io.github.azenenen.akashic.gui;

import io.github.azenenen.akashic.weapon.Weapon;
import net.kyori.adventure.key.Key;
import net.kyori.adventure.text.Component;
import net.kyori.adventure.text.format.NamedTextColor;
import net.kyori.adventure.text.format.TextColor;
import net.kyori.adventure.text.serializer.plain.PlainTextComponentSerializer;

/**
 * Draws a menu into the title of its inventory, with letters of the resource pack that are pictures. The pack also
 * has the text {@link #SWITCH}, so players without it see the plain title. The pictures come from
 * {@code tools/menu.py}, which has to agree with the numbers here. Places are pixels of the interface, counted from the
 * upper left corner of the window.
 */
final class MenuDesign {

    /** Each has a letter for the upper part, and the next one for the lower part. */
    enum Background {
        CATALOG(0xE020),
        RECIPE(0xE022);

        private final int letter;

        Background(int letter) {
            this.letter = letter;
        }
    }

    /** What is behind the item in a slot. Each has one letter for every row. */
    enum Light {
        /** For everybody who can make it. */
        FREE,
        MINE,
        TAKEN,
        BUTTON,
        SELECTED
    }

    /** With the pack this text is only the first argument, without it only the second one. */
    static final String SWITCH = "akashic.menu";
    private static final String WITHOUT_PACK = "%2$s";
    private static final Key FONT = Key.key(Weapon.NAMESPACE, "menu");
    private static final TextColor GOLD = TextColor.color(0xFFDF8A);

    private static final int COLUMNS = 9;
    private static final int SLOT = 18;
    /** Where the game starts to write the title, and where the first slot is. */
    private static final int START = 8;
    private static final int FIRST_SLOT = 7;
    private static final int MIDDLE = 88;
    /** Longer titles start here. */
    private static final int LEFT = 6;
    private static final int BACKGROUND_LEFT = -17;
    /** The game leaves a gap of one pixel after each letter. */
    private static final int BACKGROUND_WIDTH = 211;
    private static final int LIGHT_WIDTH = SLOT + 1;

    /** Letters that move what follows by 1, 2, 4 pixels and so on. */
    private static final char RIGHT = 0xE000;
    private static final char BACK = 0xE010;
    private static final char LIGHTS = 0xE100;

    private static final String LETTERS =
            " ABCDEFGHIJKLMNOPQRSTUVWXYZ0123456789:.,'-!?()/&abcdefghijklmnopqrstuvwxyz";
    private static final String WIDTHS =
            "46666666646666666666666666664666666662232426334655555555245565555554546545";
    private static final int OTHER_WIDTH = 6;

    private final StringBuilder letters = new StringBuilder();
    private int place = START;

    MenuDesign(Background background) {
        for (int part = 0; part < 2; part++) {
            moveTo(BACKGROUND_LEFT);
            write((char) (background.letter + part), BACKGROUND_WIDTH);
        }
    }

    void light(int slot, Light light) {
        moveTo(FIRST_SLOT + slot % COLUMNS * SLOT);
        write((char) (LIGHTS + light.ordinal() * 16 + slot / COLUMNS), LIGHT_WIDTH);
    }

    /** The finished title of the inventory. */
    Component title(Component text) {
        moveTo(Math.max(LEFT, MIDDLE - width(PlainTextComponentSerializer.plainText().serialize(text)) / 2));
        Component drawn = Component.text(letters.toString(), NamedTextColor.WHITE).font(FONT)
                .append(text.colorIfAbsent(GOLD));
        return Component.translatable(SWITCH, WITHOUT_PACK, drawn, text);
    }

    private void write(char letter, int width) {
        letters.append(letter);
        place += width;
    }

    private void moveTo(int target) {
        int distance = Math.abs(target - place);
        char first = target < place ? BACK : RIGHT;
        for (int bit = 0; distance >> bit != 0; bit++) {
            if ((distance >> bit & 1) == 1) {
                letters.append((char) (first + bit));
            }
        }
        place = target;
    }

    private static int width(String text) {
        return text.chars().map(letter -> {
            int index = LETTERS.indexOf(letter);
            return index < 0 ? OTHER_WIDTH : WIDTHS.charAt(index) - '0';
        }).sum();
    }
}
