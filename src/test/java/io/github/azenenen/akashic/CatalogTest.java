package io.github.azenenen.akashic;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertTrue;

import io.github.azenenen.akashic.ability.AbilityService;
import io.github.azenenen.akashic.api.AkashicApi;
import io.github.azenenen.akashic.item.WeaponItems;
import io.github.azenenen.akashic.weapon.Catalog;
import io.github.azenenen.akashic.weapon.CatalogLoader;
import io.github.azenenen.akashic.weapon.Rarity;
import io.github.azenenen.akashic.weapon.Weapon;
import io.github.azenenen.akashic.weapon.WeaponType;
import java.io.File;
import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.List;
import java.util.stream.Collectors;
import org.bukkit.GameMode;
import org.bukkit.Material;
import org.bukkit.configuration.file.YamlConfiguration;
import org.bukkit.event.inventory.ClickType;
import org.bukkit.event.inventory.InventoryAction;
import org.bukkit.event.inventory.InventoryClickEvent;
import org.bukkit.event.inventory.InventoryType;
import org.bukkit.inventory.Inventory;
import org.bukkit.inventory.ItemStack;
import org.bukkit.inventory.meta.ItemMeta;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.ValueSource;

/** The included weapons, items, commands and the resource pack. */
class CatalogTest extends PluginTestBase {

    private static final Path PACK = Path.of("resourcepack");

    private static Catalog included(CatalogLoader loader) {
        return loader.load(YamlConfiguration.loadConfiguration(new File("src/main/resources/weapons.yml")));
    }

    @Test
    void allIncludedWeaponsAreValid() {
        CatalogLoader loader = new CatalogLoader(AbilityService.types());
        Catalog catalog = included(loader);
        assertEquals(List.of(), loader.problems());
        assertEquals("{SWORD=14, SCYTHE=5, GREAT_AXE=3, AXE=2, BOW=6, TRIDENT=1, PICKAXE=6}", catalog.all().stream().collect(Collectors.groupingBy(
                Weapon::type, java.util.TreeMap::new, Collectors.counting())).toString());
        assertEquals(37, catalog.all().stream().map(Weapon::ability).distinct().count());
        assertEquals(37, catalog.all().stream().map(Weapon::recipe).distinct().count());
        for (Weapon weapon : catalog.all()) {
            assertFalse(weapon.sounds().isEmpty(), weapon.key());
            assertEquals(3, weapon.particles().size(), weapon.key());
            assertNotNull(server.getRecipe(weapon.id()), weapon.key());
            assertEquals(Rarity.MYTHICAL, weapon.rarity(), weapon.key());
        }
    }

    @Test
    void noRecipeNeedsAnItemMoreThanTwice() {
        for (Weapon weapon : included(new CatalogLoader(AbilityService.types())).all()) {
            java.util.Map<Material, Integer> counts = new java.util.EnumMap<>(Material.class);
            for (int cell = 0; cell < 9; cell++) {
                Material material = weapon.recipe().at(cell / 3, cell % 3);
                assertNotNull(material, weapon.key() + " leaves a cell empty");
                counts.merge(material, 1, Integer::sum);
            }
            assertTrue(counts.values().stream().allMatch(count -> count <= 2), weapon.key() + " " + counts);
        }
    }

    @Test
    void everyWeaponHasModelsAndTextures() throws IOException {
        for (Weapon weapon : included(new CatalogLoader(AbilityService.types())).all()) {
            assertTrue(Files.exists(PACK.resolve("assets/akashic/items/" + weapon.key() + ".json")), weapon.key());
            for (String suffix : weapon.type() == WeaponType.BOW
                    ? List.of("", "_pulling_0", "_pulling_1", "_pulling_2") : List.of("")) {
                String name = weapon.key() + suffix;
                assertTrue(Files.exists(PACK.resolve("assets/akashic/models/item/" + name + ".json")), name);
                Path texture = PACK.resolve("assets/akashic/textures/item/" + name + ".png");
                java.awt.image.BufferedImage frames = javax.imageio.ImageIO.read(texture.toFile());
                assertEquals(64, frames.getWidth(), name);
                assertEquals(64 * 24, frames.getHeight(), name + " has 24 frames");
                assertTrue(Files.readString(Path.of(texture + ".mcmeta")).contains("frametime"), name);
            }
            if (weapon.type() == WeaponType.TRIDENT) {
                continue; // Before 1.21.4 a trident in the hand cannot have a model of its own.
            }
            String vanilla = Files.readString(PACK.resolve("assets/minecraft/models/item/"
                    + weapon.type().material().getKey().getKey() + ".json")).replaceAll("\\s", "");
            assertTrue(vanilla.contains("{\"custom_model_data\":" + weapon.modelData()
                    + "},\"model\":\"akashic:item/" + weapon.key() + "\""), weapon.key());
        }
    }

    @Test
    void theResourcePackRefersOnlyToFilesItHas() throws IOException {
        List<Path> files;
        try (java.util.stream.Stream<Path> all = Files.walk(PACK)) {
            files = all.filter(file -> file.toString().endsWith(".json")).toList();
        }
        java.util.regex.Pattern reference = java.util.regex.Pattern.compile("\"(\\w+)\": *\"akashic:([\\w/]+)\"");
        for (Path file : files) {
            java.util.regex.Matcher matcher = reference.matcher(Files.readString(file));
            while (matcher.find()) {
                String target = matcher.group(1).startsWith("layer") ? "textures/" + matcher.group(2) + ".png"
                        : "models/" + matcher.group(2) + ".json";
                assertTrue(Files.exists(PACK.resolve("assets/akashic/" + target)), file + " needs " + target);
            }
        }
    }

    @Test
    void renamedWeaponsAreStillRecognized() {
        ItemStack item = weapon("echo_saber");
        ItemMeta meta = item.getItemMeta();
        meta.setDisplayName("Stick");
        meta.lore(null);
        item.setItemMeta(meta);
        assertEquals("akashic:echo_saber", server.getServicesManager().load(AkashicApi.class).weaponOn(item)
                .orElseThrow().toString());
        assertNull(WeaponItems.key(new ItemStack(Material.NETHERITE_SWORD)));
    }

    @Test
    void mistakesOnlyDropTheAffectedWeapon() throws IOException {
        change("weapons.yml", "id: echo_strike", "id: solar_arrow");
        change("weapons.yml", "minecraft:sonic_boom", "minecraft:nothing");
        player.setOp(true);
        String answer = run("ak reload");
        assertTrue(answer.contains("36 weapons") && answer.contains("problems"), answer);
    }

    @Test
    void unreadableFilesChangeNothing() throws IOException {
        Files.writeString(file("weapons.yml"), "weapons: [");
        player.setOp(true);
        assertTrue(run("ak reload").contains("Reload failed"));
        severe.clear();
        assertEquals(37, server.getServicesManager().load(AkashicApi.class).weapons().size());
    }

    @Test
    void giveNeedsPermission() {
        assertTrue(run("ak give " + player.getName() + " echo_saber").contains("permission"));
        player.setOp(true);
        assertTrue(run("ak give " + player.getName() + " akashic:echo_saber").contains("Echo Saber"));
        assertEquals("echo_saber", WeaponItems.key(player.getInventory().getItem(0)));
        assertTrue(run("ak give " + player.getName() + " nothing").contains("Unknown weapon"));
        player.setGameMode(GameMode.CREATIVE);
        assertTrue(run("ak give " + player.getName() + " all").contains("37"));
    }

    @Test
    void menuShowsEverythingButGivesNothingWithoutPermission() {
        run("ak menu");
        Inventory menu = player.getOpenInventory().getTopInventory();
        assertEquals(24, shownWeapons(), "close weapons");
        assertEquals("soulreaper", WeaponItems.key(menu.getItem(18)), "each type starts a row");
        for (int[] tab : new int[][] {{46, 6}, {47, 1}, {48, 6}, {45, 24}}) {
            click(tab[0], ClickType.LEFT);
            assertEquals(tab[1], shownWeapons(), "tab " + tab[0]);
        }
        click(0, ClickType.RIGHT);
        assertTrue(player.getInventory().isEmpty());
        player.setOp(true);
        run("ak menu");
        click(0, ClickType.RIGHT);
        assertEquals("echo_saber", WeaponItems.key(player.getInventory().getItem(0)));
    }

    private long shownWeapons() {
        return java.util.Arrays.stream(player.getOpenInventory().getTopInventory().getContents())
                .filter(item -> WeaponItems.key(item) != null).count();
    }

    private void click(int slot, ClickType click) {
        InventoryClickEvent event = new InventoryClickEvent(player.getOpenInventory(),
                InventoryType.SlotType.CONTAINER, slot, click, InventoryAction.PICKUP_ALL);
        event.callEvent();
        assertTrue(event.isCancelled());
        seconds(0.05);
    }

    private Material shown(int slot) {
        ItemStack item = player.getOpenInventory().getTopInventory().getItem(slot);
        return item == null ? null : item.getType();
    }

    @Test
    void leftClickShowsTheRecipe() {
        run("ak menu");
        click(0, ClickType.LEFT);
        assertEquals("echo_saber", WeaponItems.key(player.getOpenInventory().getTopInventory().getItem(25)));
        assertEquals(List.of(Material.ECHO_SHARD, Material.MUSIC_DISC_5, Material.GOAT_HORN),
                List.of(shown(10), shown(11), shown(12)));
        assertEquals(Material.NETHERITE_SWORD, shown(20));
        assertEquals(Material.NETHER_STAR, shown(19));
        assertEquals(Material.NETHERITE_BLOCK, shown(29));
        assertNull(shown(44), "no button to take one");
        click(11, ClickType.LEFT);
        assertTrue(player.getInventory().isEmpty());
        click(36, ClickType.LEFT);
        assertEquals("echo_saber", WeaponItems.key(player.getOpenInventory().getTopInventory().getItem(0)));
        run("ak recipe tempest_arc");
        assertEquals("tempest_arc", WeaponItems.key(player.getOpenInventory().getTopInventory().getItem(25)));
        assertTrue(run("ak recipe nothing").contains("Unknown weapon"));
    }

    @Test
    void weaponsWithoutRecipeSaySo() throws IOException {
        change("config.yml", "crafting:\n  # Recipes are in weapons.yml.\n  enabled: true",
                "crafting:\n  enabled: false");
        player.setOp(true);
        run("ak reload");
        run("ak recipe echo_saber");
        assertEquals(Material.BARRIER, shown(23));
        assertNull(shown(20));
    }

    /** Everything a weapon needs for its title, colors and ordinary hits. */
    @Test
    void weaponsHaveATitleAndTheirOwnHits() {
        List<Weapon> weapons = included(new CatalogLoader(AbilityService.types())).all().stream()
                .filter(weapon -> weapon.type() != WeaponType.PICKAXE).toList();
        assertEquals(31, weapons.stream().map(Weapon::title).distinct().filter(java.util.Objects::nonNull).count());
        assertEquals(31, weapons.stream().map(weapon -> weapon.type() + weapon.attack().params().numbers().toString())
                .distinct().count());
        weapons.forEach(weapon -> assertTrue(net.kyori.adventure.text.minimessage.MiniMessage.miniMessage()
                .stripTags(weapon.title()).matches("[A-Z][a-z]{2,4}"), "in front of names, so short: " + weapon.title()));
        weapons.forEach(weapon -> assertTrue(weapon.colors().size() >= 2 || weapon.type() == WeaponType.PICKAXE));
    }

    @Test
    void unknownHitEffectsAreReported() throws IOException {
        change("weapons.yml", "undead-damage: 8", "undead-dmg: 8");
        player.setOp(true);
        assertTrue(run("ak reload").contains("1 problems"));
    }

    /** What a server has after running the first version. */
    @Test
    void filesOfTheFirstVersionAreUpdated() throws IOException {
        Files.writeString(file("config.yml"), """
                abilities:
                  max-targets: 5
                  protected-entities: [VILLAGER, WANDERING_TRADER, IRON_GOLEM, SNOW_GOLEM, ALLAY]
                crowd-control-resistance:
                  WARDEN: 0.5
                resource-pack:
                  url: "https://example.org/pack.zip"
                """);
        Files.writeString(file("weapons.yml"), "weapons: {}\n");
        player.setOp(true);
        assertTrue(run("ak reload").contains("37 weapons"));
        YamlConfiguration updated = YamlConfiguration.loadConfiguration(file("config.yml").toFile());
        assertEquals(5, updated.getInt("abilities.max-targets"));
        assertEquals("https://example.org/pack.zip", updated.getString("resource-pack.url"));
        assertEquals(List.of(), updated.getStringList("abilities.protected-entities"));
        assertEquals(java.util.Set.of("WARDEN"),
                updated.getConfigurationSection("crowd-control-resistance").getKeys(false));
        assertTrue(Files.readString(file("config.yml")).contains("# How many weapons of each category"));
        assertTrue(Files.readString(file("config-old.yml")).contains("IRON_GOLEM"));
        assertEquals("weapons: {}\n", Files.readString(file("weapons-old.yml")));
        change("config.yml", "max-targets: 5", "max-targets: 6");
        run("ak reload");
        assertFalse(Files.exists(file("config-old-2.yml")), "only once");
        assertTrue(Files.readString(file("config.yml")).contains("max-targets: 6"));
    }

    /** Everything except recipes and rarity belongs to the owner of the server. */
    @ParameterizedTest
    @ValueSource(ints = {2, 3})
    void recipesAndRarityOfLaterVersionsAreUpdated(int version) throws IOException {
        YamlConfiguration weapons = YamlConfiguration.loadConfiguration(file("weapons.yml").toFile());
        weapons.set("version", version);
        for (String legendary : List.of("thornfang", "tidecaller", "bloodstring", "titans_relic")) {
            weapons.set("weapons." + legendary + ".rarity", "LEGENDARY");
        }
        weapons.set("weapons.thornfang.attack-damage", 9);
        weapons.set("weapons.tidecaller.attack-damage", 15);
        weapons.set("weapons.echo_saber.attack-damage", 77);
        weapons.set("weapons.echo_saber.recipe.shape", List.of("AAA", "ASA", "AAA"));
        weapons.set("weapons.echo_saber.recipe.ingredients", java.util.Map.of("A", "DIRT", "S", "STICK"));
        weapons.set("weapons.sunbreaker.recipe", null);
        weapons.save(file("weapons.yml").toFile());
        player.setOp(true);
        String answer = run("ak reload");
        assertTrue(answer.contains("37 weapons"), answer);
        assertFalse(answer.contains("problems"), answer);
        YamlConfiguration updated = YamlConfiguration.loadConfiguration(file("weapons.yml").toFile());
        assertEquals(77, updated.getInt("weapons.echo_saber.attack-damage"));
        assertEquals(10, updated.getInt("weapons.thornfang.attack-damage"));
        assertEquals(15, updated.getInt("weapons.tidecaller.attack-damage"), "changed by the owner");
        assertFalse(updated.contains("weapons.bloodstring.attack-damage"));
        assertFalse(updated.contains("weapons.sunbreaker.recipe"), "still only from /ak give");
        assertTrue(Files.readString(file("weapons.yml")).contains("# All weapons."));
        assertTrue(Files.readString(file("weapons-old.yml")).contains("DIRT"));
        CatalogLoader loader = new CatalogLoader(AbilityService.types());
        Catalog included = included(loader);
        Catalog loaded = loader.load(updated);
        assertEquals(List.of(), loader.problems());
        for (Weapon weapon : loaded.all()) {
            assertEquals(Rarity.MYTHICAL, weapon.rarity(), weapon.key());
        }
        for (Weapon weapon : included.all()) {
            if (!weapon.key().equals("sunbreaker")) {
                assertEquals(weapon.recipe(), loaded.all().stream()
                        .filter(other -> other.key().equals(weapon.key())).findFirst().orElseThrow().recipe());
            }
        }
        run("ak reload");
        assertFalse(Files.exists(file("weapons-old-2.yml")), "only once");
    }

    /** In version 5 the sword with the best ability had no rival. */
    @Test
    void filesOfVersionFiveGetTheNewSwordAndTheStrongerAbilities() throws IOException {
        YamlConfiguration weapons = YamlConfiguration.loadConfiguration(file("weapons.yml").toFile());
        weapons.set("version", 5);
        weapons.set("weapons.paradox", null);
        weapons.set("weapons.void_reaver.ability.rifts", null);
        weapons.set("weapons.void_reaver.ability.duration", 1.25);
        weapons.set("weapons.void_reaver.attack-damage", 77);
        weapons.set("weapons.blood_oath.attack.max-absorption", null);
        weapons.set("weapons.blood_oath.recipe.ingredients.T", "DIRT");
        weapons.set("weapons.seraphim.name", "My sword");
        weapons.set("weapons.echo_saber.ability.damage", 3);
        weapons.set("weapons.soulreaper", null);
        weapons.save(file("weapons.yml").toFile());

        player.setOp(true);
        String answer = run("ak reload");
        assertTrue(answer.contains("36 weapons"), answer);
        assertFalse(answer.contains("problems"), answer);
        weapons = YamlConfiguration.loadConfiguration(file("weapons.yml").toFile());
        assertEquals(18, weapons.getInt("version"));
        assertEquals("time_stop", weapons.getString("weapons.paradox.ability.id"));
        assertEquals(8, weapons.getInt("weapons.void_reaver.ability.rifts"));
        assertFalse(weapons.contains("weapons.void_reaver.ability.duration"), "no longer has a meaning");
        assertEquals(6, weapons.getInt("weapons.blood_oath.attack.max-absorption"));
        assertTrue(weapons.contains("weapons.seraphim.ability.holy-damage"));
        assertEquals(77, weapons.getInt("weapons.void_reaver.attack-damage"), "changed by the owner");
        assertEquals("DIRT", weapons.getString("weapons.blood_oath.recipe.ingredients.T"), "changed by the owner");
        assertEquals("My sword", weapons.getString("weapons.seraphim.name"), "changed by the owner");
        assertEquals(3, weapons.getInt("weapons.echo_saber.ability.damage"), "changed by the owner");
        assertFalse(weapons.contains("weapons.soulreaper"), "removed by the owner");
        assertTrue(Files.readString(file("weapons.yml")).contains("max-absorption: healing"), "new header");
        run("ak reload");
        assertEquals(3, weapons.getInt("weapons.echo_saber.ability.damage"));
    }

    /** Version 4 had 24 weapons, a carry limit and two abilities that were too plain. */
    @Test
    void filesOfTheLastVersionAreUpdated() throws IOException {
        YamlConfiguration weapons = YamlConfiguration.loadConfiguration(file("weapons.yml").toFile());
        weapons.set("version", 4);
        List<String> types = List.of("SCYTHE", "GREAT_AXE", "AXE", "TRIDENT");
        for (String key : weapons.getConfigurationSection("weapons").getKeys(false)) {
            if (types.contains(weapons.getString("weapons." + key + ".type"))) {
                weapons.set("weapons." + key, null);
            }
        }
        weapons.set("weapons.echo_saber.ability.range", 9);
        weapons.set("weapons.echo_saber.ability.waves", null);
        weapons.set("weapons.echo_saber.attack-damage", 77);
        weapons.set("weapons.echo_saber.recipe.ingredients.T", "DIRT");
        weapons.set("weapons.sunbreaker.ability.damage", 5);
        weapons.save(file("weapons.yml").toFile());
        YamlConfiguration config = YamlConfiguration.loadConfiguration(file("config.yml").toFile());
        config.set("version", 2);
        config.set("ownership", null);
        config.set("tree-felling", null);
        config.set("carry-limit.enabled", true);
        config.set("carry-limit.mythical", 2);
        config.set("announcements.types", List.of("SWORD", "BOW"));
        config.set("titles.chat", false);
        config.save(file("config.yml").toFile());
        YamlConfiguration texts = YamlConfiguration.loadConfiguration(file("messages.yml").toFile());
        texts.set("limit.refused", "old");
        texts.set("ownership", null);
        texts.set("menu.title", "My weapons");
        texts.save(file("messages.yml").toFile());

        player.setOp(true);
        String answer = run("ak reload");
        assertTrue(answer.contains("37 weapons"), answer);
        assertFalse(answer.contains("problems"), answer);
        weapons = YamlConfiguration.loadConfiguration(file("weapons.yml").toFile());
        assertEquals(3, weapons.getInt("weapons.echo_saber.ability.waves"));
        assertEquals(14, weapons.getInt("weapons.echo_saber.ability.range"));
        assertEquals(77, weapons.getInt("weapons.echo_saber.attack-damage"), "changed by the owner");
        assertEquals("DIRT", weapons.getString("weapons.echo_saber.recipe.ingredients.T"), "changed by the owner");
        assertEquals(5, weapons.getInt("weapons.sunbreaker.ability.damage"), "changed by the owner");
        assertEquals("SCYTHE", weapons.getString("weapons.soulreaper.type"));
        assertTrue(Files.readString(file("weapons.yml")).contains("GREAT_AXE, AXE, SPEAR, BOW, TRIDENT"), "new header");
        config = YamlConfiguration.loadConfiguration(file("config.yml").toFile());
        assertFalse(config.contains("carry-limit"));
        assertEquals(2, config.getInt("ownership.close"));
        assertTrue(config.getStringList("announcements.types").contains("GREAT_AXE"));
        assertFalse(config.getBoolean("titles.chat"), "changed by the owner");
        texts = YamlConfiguration.loadConfiguration(file("messages.yml").toFile());
        assertFalse(texts.contains("limit"));
        assertTrue(texts.contains("ownership.taken"));
        assertEquals("My weapons", texts.getString("menu.title"), "changed by the owner");
        run("ak reload");
        for (String name : List.of("weapons", "config", "messages")) {
            assertTrue(Files.exists(file(name + "-old.yml")), name);
            assertFalse(Files.exists(file(name + "-old-2.yml")), name + " only once");
        }
    }

    /** Version 6 had no spears, and its settings did not announce them. */
    @Test
    void filesOfVersionSixOnlyGetTheSpears() throws IOException {
        YamlConfiguration weapons = YamlConfiguration.loadConfiguration(file("weapons.yml").toFile());
        weapons.set("version", 6);
        weapons.set("weapons.skypiercer", null);
        weapons.set("weapons.phoenix_lance", null);
        weapons.set("weapons.lunaris", null);
        weapons.set("weapons.paradox", null);
        weapons.set("weapons.void_reaver.ability.rifts", 3);
        weapons.set("weapons.leviathan.recipe.ingredients.T", "DIRT");
        weapons.save(file("weapons.yml").toFile());
        YamlConfiguration config = YamlConfiguration.loadConfiguration(file("config.yml").toFile());
        config.set("version", 3);
        config.set("ownership.close", 3);
        config.set("ownership.enabled", false);
        config.set("announcements.types", List.of("SWORD", "SCYTHE", "GREAT_AXE", "AXE", "BOW", "TRIDENT"));
        config.save(file("config.yml").toFile());

        player.setOp(true);
        String answer = run("ak reload");
        assertTrue(answer.contains("36 weapons"), "this server is older than spears: " + answer);
        assertFalse(answer.contains("problems"), answer);
        weapons = YamlConfiguration.loadConfiguration(file("weapons.yml").toFile());
        assertEquals(18, weapons.getInt("version"));
        assertEquals("sky_dive", weapons.getString("weapons.skypiercer.ability.id"));
        assertEquals("phoenix_flight", weapons.getString("weapons.phoenix_lance.ability.id"));
        assertEquals("moonfall", weapons.getString("weapons.lunaris.ability.id"));
        assertFalse(weapons.contains("weapons.paradox"), "removed by the owner");
        assertEquals(3, weapons.getInt("weapons.void_reaver.ability.rifts"), "changed by the owner");
        assertEquals("DIRT", weapons.getString("weapons.leviathan.recipe.ingredients.T"), "changed by the owner");
        config = YamlConfiguration.loadConfiguration(file("config.yml").toFile());
        assertEquals(5, config.getInt("version"));
        assertEquals(3, config.getInt("ownership.close"), "changed by the owner");
        assertFalse(config.getBoolean("ownership.enabled"), "changed by the owner");
        assertTrue(config.getStringList("announcements.types").contains("SPEAR"));
        run("ak reload");
        assertFalse(Files.exists(file("weapons-old-2.yml")), "only once");
        assertFalse(Files.exists(file("config-old-2.yml")), "only once");
    }

    /** Up to version 7 the titles were longer than most names. */
    @Test
    void longTitlesBecomeShort() throws IOException {
        YamlConfiguration weapons = YamlConfiguration.loadConfiguration(file("weapons.yml").toFile());
        weapons.set("version", 7);
        weapons.set("weapons.leviathan.title", "<gradient:#5fffe1:#0b4f8a>Sovereign of the Deep</gradient>");
        weapons.set("weapons.winters_grasp.title", "<gradient:#7fd8ff:#ffffff>Winter's Hunter</gradient>");
        weapons.set("weapons.skypiercer.title", "<gradient:#f2fcff:#4f9dff>Herald of the Sky</gradient>");
        weapons.set("weapons.sunbreaker.title", "<red>King of the Sun");
        weapons.set("weapons.tidecaller.title", null);
        weapons.set("weapons.leviathan.attack-damage", 77);
        weapons.save(file("weapons.yml").toFile());
        YamlConfiguration texts = YamlConfiguration.loadConfiguration(file("messages.yml").toFile());
        String crafted = texts.getString("announcement.crafted-title");
        texts.set("announcement.crafted-title", crafted.replace("and earned the title", "and is now known as"));
        texts.save(file("messages.yml").toFile());

        player.setOp(true);
        assertFalse(run("ak reload").contains("problems"));
        weapons = YamlConfiguration.loadConfiguration(file("weapons.yml").toFile());
        assertEquals(18, weapons.getInt("version"));
        assertTrue(weapons.getString("weapons.leviathan.title").contains(">Deep<"));
        assertTrue(weapons.getString("weapons.winters_grasp.title").contains(">Snow<"));
        assertTrue(weapons.getString("weapons.skypiercer.title").contains(">Sky<"));
        assertEquals("<red>King of the Sun", weapons.getString("weapons.sunbreaker.title"), "changed by the owner");
        assertFalse(weapons.contains("weapons.tidecaller.title"), "removed by the owner");
        assertEquals(77, weapons.getInt("weapons.leviathan.attack-damage"), "changed by the owner");
        texts = YamlConfiguration.loadConfiguration(file("messages.yml").toFile());
        assertEquals(crafted, texts.getString("announcement.crafted-title"));
        texts.set("announcement.crafted-title", "<title> it is");
        texts.save(file("messages.yml").toFile());
        run("ak reload");
        assertEquals("<title> it is", YamlConfiguration.loadConfiguration(file("messages.yml").toFile())
                .getString("announcement.crafted-title"), "changed by the owner");
        assertFalse(Files.exists(file("weapons-old-2.yml")), "only once");
        assertFalse(Files.exists(file("messages-old-2.yml")), "only once");
    }

    /** Versions 8 to 17 had weapons that could not keep up, and up to version 14 others than Echo Saber ignored armor. */
    @ParameterizedTest
    @ValueSource(ints = {8, 9, 10, 11, 12, 13, 14, 15, 16, 17})
    void weakWeaponsBecomeStrongerUnlessSomebodyChangedThem(int version) throws IOException {
        YamlConfiguration weapons = YamlConfiguration.loadConfiguration(file("weapons.yml").toFile());
        YamlConfiguration included = YamlConfiguration.loadConfiguration(file("weapons.yml").toFile());
        java.util.Set<String> changed = new java.util.TreeSet<>();
        // Version 13 only added a sword.
        for (int next : List.of(18, 17, 16, 15, 14, 12, 11, 10, 9).stream().filter(next -> next > version).toList()) {
            YamlConfiguration before = YamlConfiguration.loadConfiguration(new java.io.InputStreamReader(
                    plugin.getResource("weapons-before-" + next + ".yml"), java.nio.charset.StandardCharsets.UTF_8));
            for (String key : before.getConfigurationSection("weapons").getKeys(false)) {
                for (String part : before.getConfigurationSection("weapons." + key).getKeys(false)) {
                    weapons.set("weapons." + key + "." + part, before.get("weapons." + key + "." + part));
                    changed.add("weapons." + key + "." + part);
                }
            }
        }
        assertTrue(changed.size() >= 2, changed.toString());
        weapons.set("version", version);
        weapons.set("weapons.sunbreaker.ability.damage", 77);
        weapons.set("weapons.thornfang.attack-damage", 12);
        weapons.set("weapons.stormcaller.attack-speed", null);
        weapons.set("weapons.astral_devourer.attack", null);
        weapons.save(file("weapons.yml").toFile());
        player.setOp(true);
        assertFalse(run("ak reload").contains("problems"));
        weapons = YamlConfiguration.loadConfiguration(file("weapons.yml").toFile());
        assertEquals(77, weapons.getInt("weapons.sunbreaker.ability.damage"), "changed by the owner");
        assertFalse(weapons.contains("weapons.astral_devourer.attack"), "removed by the owner");
        assertEquals(12, weapons.getInt("weapons.thornfang.attack-damage"), "changed by the owner");
        assertEquals(2.3, weapons.getDouble("weapons.stormcaller.attack-speed"));
        changed.removeAll(List.of("weapons.sunbreaker.ability", "weapons.astral_devourer.attack",
                "weapons.thornfang.attack-damage"));
        for (String path : changed) {
            if (!included.isConfigurationSection(path)) {
                assertEquals(included.get(path), weapons.get(path), path);
            } else {
                assertEquals(included.getConfigurationSection(path).getValues(true),
                        weapons.getConfigurationSection(path).getValues(true), path);
            }
        }
        run("ak reload");
        assertFalse(Files.exists(file("weapons-old-2.yml")), "only once");
    }

    @Test
    void filesOfVersionTwelveOnlyGetThePair() throws IOException {
        YamlConfiguration before = YamlConfiguration.loadConfiguration(file("weapons.yml").toFile());
        YamlConfiguration weapons = YamlConfiguration.loadConfiguration(file("weapons.yml").toFile());
        weapons.set("version", 12);
        weapons.set("weapons.gemini", null);
        weapons.set("weapons.echo_saber.ability.damage", 77);
        weapons.set("weapons.sunbreaker", null);
        weapons.save(file("weapons.yml").toFile());
        player.setOp(true);
        String answer = run("ak reload");
        assertTrue(answer.contains("36 weapons") && !answer.contains("problems"), answer);
        weapons = YamlConfiguration.loadConfiguration(file("weapons.yml").toFile());
        assertEquals(before.getConfigurationSection("weapons.gemini").getValues(true).toString(),
                weapons.getConfigurationSection("weapons.gemini").getValues(true).toString());
        assertEquals(77, weapons.getInt("weapons.echo_saber.ability.damage"), "changed by the owner");
        assertFalse(weapons.contains("weapons.sunbreaker"), "removed by the owner");
        player.getInventory().setItemInMainHand(weapon("gemini"));
        seconds(0.1);
        assertEquals("gemini", WeaponItems.pairOf(player.getInventory().getItemInOffHand()));
        run("ak reload");
        assertFalse(Files.exists(file("weapons-old-2.yml")), "only once");
    }

    /** Before Minecraft 1.21.11 there is no item for them. */
    @Test
    void serversWithoutSpearsDoNotShowThem() throws IOException {
        assertTrue(Files.readString(file("weapons.yml")).contains("NETHERITE_SPEAR"));
        assertFalse(WeaponType.SPEAR.isAvailable());
        assertEquals(List.of(), severe);
        player.setOp(true);
        assertTrue(run("ak give " + player.getName() + " skypiercer").contains("Unknown weapon"));
        assertFalse(run("ak list").contains("Skypiercer"));
    }

    @ParameterizedTest
    @org.junit.jupiter.params.provider.CsvSource(delimiter = '|', value = {
        "13,5,3,2 | 0,18,27,36", // Every type in its own row.
        "13,5,3,2,3 | 0,18,27,31,36", // Six rows are too many, so both kinds of axes share one.
        "9,9,9,9,9 | 0,9,18,27,36",
        "9,9,9,9,8,1 | 0,9,18,27,36,44", // Nothing fits together, so there are no gaps.
        "2,2,2,2,2,2 | 0,3,9,18,27,36",
        "6 | 0"})
    void menuRowsKeepTypesTogether(String sizes, String starts) {
        assertEquals(numbers(starts), io.github.azenenen.akashic.gui.MenuRows.starts(numbers(sizes)));
    }

    private static List<Integer> numbers(String text) {
        return java.util.Arrays.stream(text.trim().split(",")).map(Integer::valueOf).toList();
    }

    @Test
    void resourcePackIsWrittenToTheFolder() {
        assertTrue(Files.exists(file("Akashic-ResourcePack.zip")));
    }
}
