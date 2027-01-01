package io.github.azenenen.akashic;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertTrue;

import com.google.gson.JsonElement;
import com.google.gson.JsonObject;
import com.google.gson.JsonParser;
import io.github.azenenen.akashic.api.AkashicApi;
import java.awt.image.BufferedImage;
import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.TreeMap;
import java.util.stream.IntStream;
import javax.imageio.ImageIO;
import net.kyori.adventure.key.Key;
import net.kyori.adventure.text.Component;
import net.kyori.adventure.text.TextComponent;
import net.kyori.adventure.text.TranslatableComponent;
import net.kyori.adventure.text.serializer.plain.PlainTextComponentSerializer;
import org.bukkit.NamespacedKey;
import org.bukkit.event.inventory.ClickType;
import org.bukkit.event.inventory.InventoryAction;
import org.bukkit.event.inventory.InventoryClickEvent;
import org.bukkit.event.inventory.InventoryType;
import org.bukkit.inventory.Inventory;
import org.bukkit.inventory.ItemStack;
import org.bukkit.persistence.PersistentDataType;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.mockbukkit.mockbukkit.entity.PlayerMock;
import org.mockbukkit.mockbukkit.inventory.InventoryMock;

/** Writes the titles of the menus with the font of the resource pack, as the game does. */
class MenuDesignTest extends PluginTestBase {

    private static final Path PACK = Path.of("resourcepack/assets/akashic");
    private static final int FREE = 0;
    private static final int MINE = 1;
    private static final int TAKEN = 2;
    private static final int BUTTON = 3;
    private static final int SELECTED = 4;

    /** A picture in the font. The top is a place in the window. */
    private record Letter(int width, int height, int top) {
    }

    private record Drawn(char letter, int left, Letter picture) {
        private boolean isLight() {
            return letter >= 0xE100;
        }

        private boolean isText() {
            return letter < 0xE000;
        }
    }

    private final Map<Character, Integer> moves = new HashMap<>();
    private final Map<Character, Letter> letters = new HashMap<>();

    private static JsonObject json(String file) throws IOException {
        return JsonParser.parseString(Files.readString(PACK.resolve(file))).getAsJsonObject();
    }

    @BeforeEach
    void readFont() throws IOException {
        for (JsonElement element : json("font/menu.json").getAsJsonArray("providers")) {
            JsonObject provider = element.getAsJsonObject();
            if (provider.get("type").getAsString().equals("space")) {
                provider.getAsJsonObject("advances").entrySet()
                        .forEach(entry -> moves.put(entry.getKey().charAt(0), entry.getValue().getAsInt()));
            } else if (provider.get("type").getAsString().equals("bitmap")) {
                String file = provider.get("file").getAsString().replace("akashic:", "textures/");
                BufferedImage image = ImageIO.read(PACK.resolve(file).toFile());
                int height = provider.get("height").getAsInt();
                int ascent = provider.get("ascent").getAsInt();
                assertTrue(ascent <= height, "the game refuses " + file);
                List<String> rows = new ArrayList<>();
                provider.getAsJsonArray("chars").forEach(row -> rows.add(row.getAsString()));
                int cellWidth = image.getWidth() / rows.getFirst().length();
                int cellHeight = image.getHeight() / rows.size();
                assertEquals(height, cellHeight, file + " must not be scaled");
                assertTrue(cellWidth <= 256 && cellHeight <= 256, "too large for the game: " + file);
                for (int row = 0; row < rows.size(); row++) {
                    assertEquals(rows.getFirst().length(), rows.get(row).length(), "the game refuses " + file);
                    for (int column = 0; column < rows.get(row).length(); column++) {
                        char letter = rows.get(row).charAt(column);
                        if (letter != 0) {
                            BufferedImage cell = image.getSubimage(column * cellWidth, row * cellHeight, cellWidth,
                                    cellHeight);
                            letters.put(letter, new Letter(usedWidth(cell), height, 13 - ascent));
                        }
                    }
                }
            }
        }
    }

    private static int usedWidth(BufferedImage cell) {
        return IntStream.range(0, cell.getWidth()).filter(x -> IntStream.range(0, cell.getHeight())
                .anyMatch(y -> cell.getRGB(x, y) >>> 24 != 0)).max().orElse(-1) + 1;
    }

    private static Inventory menu(PlayerMock player) {
        return player.getOpenInventory().getTopInventory();
    }

    private static TranslatableComponent title(PlayerMock player) {
        return (TranslatableComponent) ((InventoryMock) menu(player)).getTitle();
    }

    /** What a player with the pack sees. The game starts the title 8 pixels from the left. */
    private List<Drawn> drawn(PlayerMock player) {
        Component design = title(player).arguments().getFirst().asComponent();
        assertEquals(Key.key("akashic:menu"), design.font());
        List<Drawn> drawn = new ArrayList<>();
        write(design, 8, drawn);
        return drawn;
    }

    private int write(Component component, int start, List<Drawn> drawn) {
        int place = start;
        for (char letter : ((TextComponent) component).content().toCharArray()) {
            if (moves.containsKey(letter)) {
                place += moves.get(letter);
            } else {
                Letter picture = letters.get(letter);
                assertNotNull(picture, "not in the font: " + (int) letter);
                drawn.add(new Drawn(letter, place, picture));
                place += picture.width() + 1;
            }
        }
        for (Component child : component.children()) {
            place = write(child, place, drawn);
        }
        return place;
    }

    /** The slots with a light behind them. */
    private Map<Integer, Integer> lights(PlayerMock player) {
        Map<Integer, Integer> lights = new TreeMap<>();
        for (Drawn part : drawn(player)) {
            if (part.isLight()) {
                assertEquals(0, Math.floorMod(part.left() - 7, 18), "between two slots");
                assertEquals(0, Math.floorMod(part.picture().top() - 17, 18), "between two slots");
                assertEquals(18, part.picture().width());
                int slot = (part.left() - 7) / 18 + (part.picture().top() - 17) / 18 * 9;
                assertEquals(null, lights.put(slot, part.letter() - 0xE100 >> 4), "twice at " + slot);
            }
        }
        return lights;
    }

    private void click(int slot) {
        new InventoryClickEvent(player.getOpenInventory(), InventoryType.SlotType.CONTAINER, slot, ClickType.LEFT,
                InventoryAction.PICKUP_ALL).callEvent();
        seconds(0.05);
    }

    private void checkBackground(int letter, int height) {
        List<Drawn> parts = drawn(player).stream().filter(part -> !part.isLight() && !part.isText()).toList();
        assertEquals(List.of((char) letter, (char) (letter + 1)), parts.stream().map(Drawn::letter).toList());
        for (Drawn part : parts) {
            assertEquals(-17, part.left());
            assertEquals(176 + 2 * 17, part.picture().width(), "as far to the right as to the left");
        }
        Letter upper = parts.getFirst().picture();
        Letter lower = parts.getLast().picture();
        assertEquals(-24, upper.top());
        assertEquals(upper.top() + upper.height(), lower.top(), "no gap between the parts");
        assertEquals(height + 17, lower.top() + lower.height());
        assertEquals(parts, drawn(player).subList(0, 2), "behind everything else");

        List<Drawn> text = drawn(player).stream().filter(Drawn::isText).toList();
        double middle = (text.getFirst().left() + text.getLast().left() + text.getLast().picture().width()) / 2.0;
        assertEquals(88, middle, 1, "the title is in the middle");
        assertTrue(text.getFirst().left() >= 6);
    }

    @Test
    void theLightsAreExactlyBehindTheItems() {
        run("ak menu");
        for (int tab : new int[] {45, 46, 47, 48, 53}) {
            click(tab);
            checkBackground(0xE020, 222);
            Map<Integer, Integer> lights = lights(player);
            assertEquals(IntStream.range(0, 54).filter(slot -> menu(player).getItem(slot) != null).boxed().toList(),
                    List.copyOf(lights.keySet()));
            for (int button : new int[] {45, 46, 47, 48, 53}) {
                assertEquals(button == tab ? SELECTED : BUTTON, lights.get(button));
            }
        }
    }

    @Test
    void everyRecipeHasItsNameInTheMiddle() {
        server.getServicesManager().load(AkashicApi.class).weapons().forEach(weapon -> {
            run("ak recipe " + weapon.getKey());
            checkBackground(0xE022, 204);
            assertEquals(Map.of(23, BUTTON, 36, BUTTON), lights(player));
            assertEquals("akashic:large/" + weapon.getKey(), model(25));
        });
        player.setOp(true);
        run("ak recipe echo_saber");
        assertEquals(Map.of(23, BUTTON, 36, BUTTON, 44, BUTTON), lights(player));
    }

    @Test
    void theLightsShowWhoOwnsAWeapon() {
        PlayerMock other = addPlayer("Other");
        player.setOp(true);
        run("ak give Tester echo_saber");
        player.setOp(false);
        run("ak menu");
        other.performCommand("ak menu");
        assertEquals(MINE, lights(player).get(0));
        assertEquals(TAKEN, lights(other).get(0));
        assertEquals(FREE, lights(other).get(1));
        run("ak recipe echo_saber");
        other.performCommand("ak recipe echo_saber");
        assertEquals(MINE, lights(player).get(23));
        assertEquals(TAKEN, lights(other).get(23));
    }

    @Test
    void playersWithoutThePackSeeThePlainTitle() throws IOException {
        run("ak menu");
        assertEquals("%2$s", title(player).fallback());
        assertEquals("Akashic weapons", PlainTextComponentSerializer.plainText()
                .serialize(title(player).arguments().get(1).asComponent()));
        assertEquals("%1$s", json("lang/en_us.json").get(title(player).key()).getAsString());
    }

    private String model(int slot) {
        ItemStack item = menu(player).getItem(slot);
        return item == null ? null : item.getPersistentDataContainer().get(FakePlatform.MODEL, PersistentDataType.STRING);
    }

    @Test
    void thePackHasEveryPictureOfTheMenus() throws IOException {
        List<String> models = new ArrayList<>();
        player.setOp(true);
        run("ak menu");
        IntStream.range(0, 54).mapToObj(this::model).forEach(models::add);
        click(53);
        models.add(model(22));
        for (NamespacedKey weapon : server.getServicesManager().load(AkashicApi.class).weapons()) {
            run("ak recipe " + weapon.getKey());
            IntStream.range(0, 45).mapToObj(this::model).forEach(models::add);
        }
        run("ak give Tester echo_saber");
        run("ak recipe echo_saber");
        models.add(model(23));
        List<String> used = models.stream().filter(java.util.Objects::nonNull).distinct().toList();
        assertEquals(24 + 37 + 10, used.size(), used.toString());
        for (String model : used) {
            String name = model.substring("akashic:".length());
            assertTrue(Files.exists(PACK.resolve("models/item/" + name + ".json")), name);
            assertEquals(name.startsWith("large/"), json("items/" + name + ".json").has("oversized_in_gui"), name);
        }
        for (String part : List.of("background", "frame")) {
            String file = "textures/gui/sprites/tooltip/menu_" + part + ".png";
            BufferedImage image = ImageIO.read(PACK.resolve(file).toFile());
            JsonObject scaling = json(file + ".mcmeta").getAsJsonObject("gui").getAsJsonObject("scaling");
            assertEquals(image.getWidth(), scaling.get("width").getAsInt());
            assertEquals(image.getHeight(), scaling.get("height").getAsInt());
        }
    }
}
