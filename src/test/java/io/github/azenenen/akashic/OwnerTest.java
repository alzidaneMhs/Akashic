package io.github.azenenen.akashic;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertTrue;

import io.github.azenenen.akashic.api.AkashicApi;
import io.github.azenenen.akashic.item.Owners;
import io.github.azenenen.akashic.item.WeaponItems;
import io.papermc.paper.chat.ChatRenderer;
import io.papermc.paper.event.player.AsyncChatEvent;
import java.io.IOException;
import java.lang.reflect.Proxy;
import java.nio.file.Files;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.HashSet;
import java.util.List;
import java.util.Objects;
import java.util.Set;
import java.util.stream.Collectors;
import net.kyori.adventure.text.Component;
import net.kyori.adventure.text.serializer.plain.PlainTextComponentSerializer;
import org.bukkit.GameMode;
import org.bukkit.Material;
import org.bukkit.NamespacedKey;
import org.bukkit.attribute.Attribute;
import org.bukkit.attribute.AttributeModifier;
import org.bukkit.enchantments.Enchantment;
import org.bukkit.entity.Item;
import org.bukkit.entity.Zombie;
import org.bukkit.event.EventHandler;
import org.bukkit.event.EventPriority;
import org.bukkit.event.Listener;
import org.bukkit.event.block.CrafterCraftEvent;
import org.bukkit.event.entity.EntityPickupItemEvent;
import org.bukkit.event.entity.PlayerDeathEvent;
import org.bukkit.event.inventory.ClickType;
import org.bukkit.event.inventory.CraftItemEvent;
import org.bukkit.event.inventory.InventoryAction;
import org.bukkit.event.inventory.InventoryClickEvent;
import org.bukkit.event.inventory.InventoryType;
import org.bukkit.event.inventory.PrepareItemCraftEvent;
import org.bukkit.event.player.PlayerItemDamageEvent;
import org.bukkit.inventory.CraftingInventory;
import org.bukkit.inventory.CraftingRecipe;
import org.bukkit.inventory.Inventory;
import org.bukkit.inventory.InventoryView;
import org.bukkit.inventory.ItemStack;
import org.bukkit.inventory.meta.Damageable;
import org.bukkit.inventory.meta.ItemMeta;
import org.bukkit.inventory.meta.SkullMeta;
import org.bukkit.scoreboard.Team;
import org.junit.jupiter.api.Test;
import org.mockbukkit.mockbukkit.command.ConsoleCommandSenderMock;
import org.mockbukkit.mockbukkit.entity.PlayerMock;

/** Who owns which weapon, titles and the announcement. */
class OwnerTest extends PluginTestBase {

    private static List<String> carried(PlayerMock who) {
        return Arrays.stream(who.getInventory().getContents()).map(WeaponItems::key).filter(Objects::nonNull)
                .sorted().toList();
    }

    private List<String> carried() {
        return carried(player);
    }

    private static NamespacedKey id(String key) {
        return new NamespacedKey("akashic", key);
    }

    private static String plain(Component text) {
        return PlainTextComponentSerializer.plainText().serialize(text);
    }

    private static String chat(PlayerMock who) {
        List<String> lines = new ArrayList<>();
        for (Component line = who.nextComponentMessage(); line != null; line = who.nextComponentMessage()) {
            lines.add(plain(line));
        }
        return String.join("\n", lines);
    }

    private String owner(String key) {
        return server.getServicesManager().load(AkashicApi.class).ownerOf(id(key))
                .map(owner -> server.getOfflinePlayer(owner).getName()).orElse(null);
    }

    private boolean pickUp(PlayerMock who, ItemStack stack) {
        Item item = who.getWorld().dropItem(who.getLocation(), stack);
        boolean allowed = new EntityPickupItemEvent(who, item, 0).callEvent();
        item.remove();
        return allowed;
    }

    private List<String> onTheGround() {
        return player.getWorld().getEntitiesByClass(Item.class).stream()
                .map(item -> WeaponItems.key(item.getItemStack())).toList();
    }

    private PlayerMock thief() {
        PlayerMock thief = addPlayer("Thief");
        thief.setLocation(player.getLocation());
        chat(thief);
        return thief;
    }

    @Test
    void oneOfEachCategoryFitsTogether() {
        player.getInventory().addItem(weapon("sunbreaker"), weapon("tempest_arc"), weapon("voidbreaker"),
                weapon("titans_relic"), weapon("leviathan"));
        seconds(2);
        assertEquals(5, carried().size());
        for (String close : List.of("thornfang", "soulreaper", "ragnarok", "bloodhowl")) {
            assertFalse(pickUp(player, weapon(close)), close);
        }
        assertTrue(actionBar().contains("You can only own 1 close weapon, and you have Sunbreaker."), actionBar());
        assertFalse(pickUp(player, weapon("bloodstring")), "second bow");
        assertTrue(pickUp(player, weapon("sunforged_pickaxe")));
        assertTrue(pickUp(player, weapon("leviathan")), "tridents do not count");
        assertEquals("Tester", owner("sunbreaker"));
        assertNull(owner("leviathan"));
        assertNull(owner("voidbreaker"));
    }

    @Test
    void surplusWithoutAnOwnerIsDropped() {
        player.getInventory().setItem(20, weapon("sunbreaker"));
        seconds(1);
        player.getInventory().setItem(3, weapon("echo_saber"));
        player.getInventory().setItem(4, weapon("bloodstring"));
        seconds(1);
        assertEquals(List.of("bloodstring", "sunbreaker"), carried());
        assertEquals(List.of("echo_saber"), onTheGround());
        assertTrue(chat().contains("Echo Saber fell to the ground"));
        assertNull(owner("echo_saber"));
    }

    @Test
    void creativePermissionAndSettingLiftTheLimit() throws IOException {
        player.setOp(true);
        // One close weapon, one bow, the trident and six pickaxes.
        assertTrue(run("ak give " + player.getName() + " all").contains("Gave 9 weapons"));
        seconds(1);
        assertEquals(9, carried().size());
        assertTrue(run("ak give " + player.getName() + " sunbreaker").contains("already owns enough"));
        assertTrue(run("ak give " + player.getName() + " echo_saber").contains("belongs to Tester"));
        change("config.yml", "ownership:\n  enabled: true", "ownership:\n  enabled: false");
        run("ak reload");
        assertTrue(run("ak give " + player.getName() + " echo_saber").contains("Gave"));
        seconds(1);
        assertEquals(10, carried().size());
        change("config.yml", "ownership:\n  enabled: false", "ownership:\n  enabled: true");
        run("ak reload");
        player.setGameMode(GameMode.CREATIVE);
        run("ak give " + player.getName() + " sunbreaker");
        seconds(1);
        assertEquals(11, carried().size());
        assertNull(owner("sunbreaker"), "copies from creative mode have no owner");
        player.addAttachment(plugin, "akashic.bypass.limit", true);
        player.setGameMode(GameMode.SURVIVAL);
        seconds(1);
        assertEquals(11, carried().size());
    }

    private static boolean takeOut(PlayerMock who, Inventory chest) {
        InventoryView view = who.openInventory(chest);
        InventoryClickEvent event = new InventoryClickEvent(view, InventoryType.SlotType.CONTAINER, 0,
                ClickType.LEFT, InventoryAction.PICKUP_ALL);
        return event.callEvent();
    }

    private Inventory chest(ItemStack item) {
        Inventory chest = server.createInventory(null, 9);
        chest.setItem(0, item);
        return chest;
    }

    private static CraftingInventory table(ItemStack[] matrix, ItemStack[] result) {
        return (CraftingInventory) Proxy.newProxyInstance(OwnerTest.class.getClassLoader(),
                new Class<?>[] {CraftingInventory.class}, (proxy, method, arguments) -> switch (method.getName()) {
                    case "getMatrix" -> matrix.clone();
                    case "getSize" -> 10;
                    case "getItem", "getResult" -> result[0];
                    case "setResult" -> {
                        result[0] = (ItemStack) arguments[0];
                        yield null;
                    }
                    default -> null;
                });
    }

    private static InventoryView view(PlayerMock who, CraftingInventory table) {
        return (InventoryView) Proxy.newProxyInstance(OwnerTest.class.getClassLoader(),
                new Class<?>[] {InventoryView.class}, (proxy, method, arguments) -> switch (method.getName()) {
                    case "getTopInventory", "getInventory" -> table;
                    case "getPlayer" -> who;
                    case "convertSlot" -> arguments[0];
                    default -> null;
                });
    }

    /** Crafts like a server: the ingredients are gone after the event, unless it had no effect. */
    private boolean craft(PlayerMock who, String key, boolean works) {
        ItemStack[] matrix = {new ItemStack(Material.NETHERITE_SWORD), new ItemStack(Material.NETHER_STAR)};
        CraftItemEvent event = new CraftItemEvent(server.getRecipe(id(key)),
                view(who, table(matrix, new ItemStack[] {weapon(key)})),
                InventoryType.SlotType.RESULT, 0, ClickType.LEFT, InventoryAction.PICKUP_ALL);
        boolean allowed = event.callEvent();
        if (allowed && works) {
            Arrays.fill(matrix, null);
            who.getInventory().addItem(weapon(key));
        }
        seconds(0.1);
        return allowed;
    }

    /** Whether the crafting table shows the weapon. */
    private boolean offers(PlayerMock who, String key) {
        ItemStack[] result = {weapon(key)};
        CraftingInventory table = table(new ItemStack[9], result);
        new PrepareItemCraftEvent(table, view(who, table), false).callEvent();
        return result[0] != null;
    }

    @Test
    void craftingIsAnnouncedToEverybody() {
        PlayerMock other = server.addPlayer();
        chat(other);
        assertTrue(craft(player, "sunbreaker", true));
        assertEquals("✦ Tester has forged Sunbreaker and earned the title Sun!", chat(other));
        assertTrue(chat().contains("Tester has forged Sunbreaker"));
        assertEquals("[Sun] ", aboveHead());
        assertFalse(craft(player, "worldsplitter", true), "already has a close weapon");
        String refusal = chat();
        assertTrue(refusal.contains("You can only own 1 close weapon"), refusal);
        assertFalse(refusal.contains("forged"));
        assertEquals(List.of("sunbreaker"), carried());
        assertEquals(List.of(), onTheGround(), "refused, not dropped");
        assertTrue(craft(player, "bloodstring", false));
        assertFalse(chat().contains("forged"), "the click did nothing");
        assertNull(owner("bloodstring"));
        assertTrue(craft(player, "voidbreaker", true));
        assertFalse(chat().contains("forged"), "pickaxes are not announced");
        assertTrue(craft(player, "leviathan", true));
        assertTrue(chat().contains("earned the title Deep!"));
    }

    @Test
    void aForgedWeaponIsUnavailableForEverybodyElse() {
        PlayerMock other = thief();
        assertTrue(offers(other, "echo_saber"));
        craft(player, "echo_saber", true);
        assertEquals("Tester", owner("echo_saber"));
        assertTrue(plain(Component.join(net.kyori.adventure.text.JoinConfiguration.newlines(),
                player.getInventory().getItem(0).lore())).endsWith("Belongs to Tester"));
        chat(other);
        assertFalse(offers(other, "echo_saber"));
        assertTrue(actionBar().contains("Echo Saber is unavailable. It belongs to Tester."), actionBar());
        assertFalse(craft(other, "echo_saber", true));
        assertTrue(chat(other).contains("is unavailable"));
        assertTrue(offers(other, "tidecaller"));
        assertFalse(offers(player, "echo_saber"), "not a second one either");
    }

    /** The same moment, before the weapon of the first player has arrived. */
    @Test
    void twoPlayersCannotForgeTheSameWeaponAtOnce() {
        PlayerMock other = thief();
        assertTrue(new CraftItemEvent(server.getRecipe(id("echo_saber")), view(player, table(new ItemStack[0],
                new ItemStack[] {weapon("echo_saber")})), InventoryType.SlotType.RESULT, 0, ClickType.LEFT,
                InventoryAction.PICKUP_ALL).callEvent());
        assertFalse(offers(other, "echo_saber"));
    }

    @Test
    void crafterBlocksCannotForge() {
        assertFalse(new CrafterCraftEvent(player.getLocation().getBlock(),
                (CraftingRecipe) server.getRecipe(id("echo_saber")), weapon("echo_saber")).callEvent());
        assertTrue(new CrafterCraftEvent(player.getLocation().getBlock(),
                (CraftingRecipe) server.getRecipe(id("voidbreaker")), weapon("voidbreaker")).callEvent());
    }

    @Test
    void killingTheOwnerBringsNothing() {
        craft(player, "echo_saber", true);
        player.getInventory().addItem(new ItemStack(Material.DIAMOND, 3));
        List<ItemStack> kept = new ArrayList<>();
        List<ItemStack> drops = new ArrayList<>();
        server.getPluginManager().registerEvents(new Listener() {
            @EventHandler(priority = EventPriority.MONITOR)
            public void on(PlayerDeathEvent event) {
                kept.addAll(event.getItemsToKeep());
                drops.addAll(event.getDrops().stream().filter(Objects::nonNull).toList());
            }
        }, plugin);
        player.setHealth(0);
        assertEquals(List.of("echo_saber"), kept.stream().map(WeaponItems::key).toList());
        assertEquals(List.of(new ItemStack(Material.DIAMOND, 3)), drops);
    }

    @Test
    void nobodyElseCanTakeOrUseIt() {
        PlayerMock thief = thief();
        craft(player, "echo_saber", true);
        ItemStack saber = player.getInventory().getItem(0).clone();
        assertFalse(pickUp(thief, saber), "from the ground");
        assertFalse(takeOut(thief, chest(saber)), "from a chest");
        assertTrue(chat(thief).contains("belongs to Tester"));
        assertTrue(pickUp(player, saber));
        assertTrue(takeOut(player, chest(saber)));

        // However it got there, for example from an armor stand: it goes back.
        player.getInventory().clear();
        ItemStack better = saber.clone();
        better.addUnsafeEnchantment(Enchantment.SHARPNESS, 5);
        Zombie target = zombie(0.5, 3);
        thief.getInventory().setItemInMainHand(better);
        PlayerMock owner = player;
        player = thief;
        rightClick();
        seconds(0.4);
        player = owner;
        assertEquals(0, lost(target), "no ability for a thief");
        seconds(1);
        assertEquals(List.of(), carried(thief));
        assertEquals(List.of("echo_saber"), carried());
        assertEquals(5, player.getInventory().getItem(0).getEnchantmentLevel(Enchantment.SHARPNESS));
        assertTrue(chat().contains("Echo Saber has returned to you."));

        // The old item is worthless now, also for its owner.
        assertFalse(pickUp(player, saber));
        player.getInventory().setItem(5, saber);
        seconds(1);
        assertEquals(1, carried().size());
        assertNull(player.getInventory().getItem(5));
    }

    /** The question of the first tester: put it into a chest and make the next one. */
    @Test
    void hidingAWeaponDoesNotMakeRoom() {
        craft(player, "echo_saber", true);
        Inventory chest = chest(player.getInventory().getItem(0));
        player.getInventory().clear();
        seconds(1);
        assertFalse(offers(player, "tidecaller"));
        assertFalse(craft(player, "soulreaper", true));
        assertFalse(pickUp(player, weapon("sunbreaker")));
        assertTrue(craft(player, "bloodstring", true), "a bow is another category");

        run("ak recall");
        assertEquals(List.of("bloodstring", "echo_saber"), carried());
        assertFalse(takeOut(player, chest), "the one in the chest is worthless");
        assertNull(chest.getItem(0));
        assertTrue(run("ak recall").contains("all of your weapons"));
        player.getInventory().clear();
        assertTrue(run("ak recall").contains("again in"));
    }

    /** The grindstone pays experience for enchantments, so they must not come back. */
    @Test
    void recallingDoesNotBringRemovedEnchantmentsBack() {
        craft(player, "echo_saber", true);
        player.getInventory().getItem(0).addUnsafeEnchantment(Enchantment.SHARPNESS, 5);
        seconds(1);
        ItemStack clean = player.getInventory().getItem(0).clone();
        clean.removeEnchantment(Enchantment.SHARPNESS);
        Inventory grindstone = server.createInventory(null, InventoryType.GRINDSTONE);
        grindstone.setItem(0, clean);
        assertTrue(takeOut(player, grindstone));
        player.getInventory().clear();
        run("ak recall");
        assertEquals(0, player.getInventory().getItem(0).getEnchantmentLevel(Enchantment.SHARPNESS));
    }

    @Test
    void recalledWeaponsWaitForRoom() {
        craft(player, "echo_saber", true);
        for (int slot = 0; slot < player.getInventory().getSize(); slot++) {
            player.getInventory().setItem(slot, new ItemStack(Material.DIRT, 64));
        }
        run("ak recall");
        assertEquals(List.of(), carried());
        assertTrue(actionBar().contains("waits for a free slot"), actionBar());
        player.getInventory().setItem(7, null);
        seconds(1);
        assertEquals("echo_saber", WeaponItems.key(player.getInventory().getItem(7)));
    }

    @Test
    void copiesOfABoundWeaponFallApart() {
        craft(player, "echo_saber", true);
        player.getInventory().setItem(9, player.getInventory().getItem(0).clone());
        seconds(1);
        assertEquals(List.of("echo_saber"), carried());
        assertEquals(List.of(), onTheGround());
    }

    @Test
    void releasedWeaponsCanBeForgedAgain() {
        PlayerMock other = thief();
        craft(player, "echo_saber", true);
        chat(other);
        other.performCommand("ak release echo_saber confirm");
        assertTrue(chat(other).contains("belongs to Tester"));
        assertTrue(run("ak release echo_saber").contains("/ak release echo_saber confirm"));
        assertEquals("Tester", owner("echo_saber"));
        run("ak release echo_saber confirm");
        assertTrue(chat(other).contains("Echo Saber has lost its owner"));
        seconds(1);
        assertEquals(List.of(), carried(), "the old one falls apart");
        assertTrue(run("ak release echo_saber confirm").contains("does not belong to anybody"));
        assertTrue(craft(other, "echo_saber", true));
        assertEquals("Thief", owner("echo_saber"));
        player.setOp(true);
        run("ak release echo_saber confirm");
        assertNull(owner("echo_saber"));
    }

    @Test
    void ownersSurviveARestart() throws IOException {
        craft(player, "echo_saber", true);
        player.openInventory(server.createInventory(null, 9));
        plugin.onDisable();
        Owners read = new Owners(file("owners.yml"), platform, plugin.getLogger());
        read.load();
        assertEquals(player.getUniqueId(), read.of("echo_saber").player());
        assertEquals("Tester", read.of("echo_saber").name());
        assertEquals(1, read.all().size());

        Files.writeString(file("owners.yml"), "owners: [");
        Owners broken = new Owners(file("owners.yml"), platform, plugin.getLogger());
        broken.load();
        assertEquals(1, severe.size());
        severe.clear();
        assertTrue(broken.all().isEmpty());
        assertTrue(Files.exists(file("owners-broken.yml")), "nothing is lost");
    }

    /** The items know their owners, so a lost file does no harm. */
    @Test
    void itemsBringBackTheirOwner() {
        craft(player, "echo_saber", true);
        ItemStack saber = player.getInventory().getItem(0).clone();
        player.getInventory().clear();
        stopPlugin();
        startPlugin();
        PlayerMock thief = thief();
        assertNull(owner("echo_saber"));
        assertFalse(pickUp(thief, saber));
        assertTrue(actionBar().contains("belongs to Tester"), actionBar());
        assertFalse(offers(thief, "echo_saber"));
    }

    @Test
    void boundWeaponsNeverBreak() {
        craft(player, "echo_saber", true);
        ItemStack saber = player.getInventory().getItem(0);
        assertTrue(new PlayerItemDamageEvent(player, saber, 1).callEvent());
        Damageable meta = (Damageable) saber.getItemMeta();
        meta.setDamage(saber.getType().getMaxDurability() - 1);
        saber.setItemMeta(meta);
        assertFalse(new PlayerItemDamageEvent(player, saber, 1).callEvent());
        assertTrue(actionBar().contains("worn out"));
    }

    @Test
    void theMenuShowsWhoOwnsWhat() {
        PlayerMock other = thief();
        run("ak owners");
        assertEquals(Material.PAPER, player.getOpenInventory().getTopInventory().getItem(22).getType());
        craft(player, "echo_saber", true);
        craft(player, "bloodstring", true);
        craft(other, "ragnarok", true);
        run("ak owners");
        List<ItemStack> heads = Arrays.stream(player.getOpenInventory().getTopInventory().getContents()).limit(45)
                .filter(Objects::nonNull).toList();
        assertEquals(2, heads.size());
        ItemStack head = heads.stream().filter(item -> plain(item.getItemMeta().displayName()).equals("Tester"))
                .findFirst().orElseThrow();
        assertEquals("Tester", ((SkullMeta) head.getItemMeta()).getOwningPlayer().getName());
        String lore = head.lore().stream().map(OwnerTest::plain).collect(Collectors.joining("|"));
        assertTrue(lore.matches("Echo Saber \\(sword, since [\\d-]+\\)\\|Bloodstring \\(bow, since [\\d-]+\\)"), lore);
        run("ak menu");
        assertTrue(lore(0).contains("It belongs to you"), lore(0));
        assertTrue(lore(1).contains("Available"), lore(1));
        other.performCommand("ak menu");
        server.getScheduler().performOneTick();
        assertTrue(other.getOpenInventory().getTopInventory().getItem(0).lore().stream().map(OwnerTest::plain)
                .anyMatch("Unavailable: belongs to Tester"::equals));
    }

    private String lore(int slot) {
        return player.getOpenInventory().getTopInventory().getItem(slot).lore().stream().map(OwnerTest::plain)
                .collect(Collectors.joining("|"));
    }

    @Test
    void theConsoleGetsAListOfOwners() {
        craft(player, "echo_saber", true);
        ConsoleCommandSenderMock console = (ConsoleCommandSenderMock) server.getConsoleSender();
        while (console.nextComponentMessage() != null) {
            // Skip the announcement.
        }
        server.dispatchCommand(console, "ak owners");
        List<String> lines = new ArrayList<>();
        for (Component line = console.nextComponentMessage(); line != null; line = console.nextComponentMessage()) {
            lines.add(plain(line));
        }
        assertTrue(lines.contains("Echo Saber - Tester"), lines.toString());
        assertTrue(lines.contains("Tidecaller - available"), lines.toString());
        assertFalse(lines.toString().contains("Leviathan"));
    }

    private String aboveHead() {
        Team team = server.getScoreboardManager().getMainScoreboard().getEntryTeam(player.getName());
        return team == null ? null : plain(team.prefix());
    }

    private String say(String text) {
        AsyncChatEvent event = new AsyncChatEvent(false, player, new HashSet<>(Set.of(player)),
                ChatRenderer.defaultRenderer(), Component.text(text), Component.text(text), null);
        event.callEvent();
        return plain(event.renderer().render(player, player.displayName(), event.message(), player));
    }

    @Test
    void theTitleFollowsTheWeapon() {
        assertNull(aboveHead());
        assertEquals("<Tester> hi", say("hi"));
        player.getInventory().setItem(0, weapon("sunbreaker"));
        player.getInventory().setItem(1, weapon("tempest_arc"));
        player.getInventory().setHeldItemSlot(1);
        seconds(1);
        assertEquals("[Bolt] ", aboveHead());
        player.getInventory().setHeldItemSlot(5);
        seconds(1);
        assertEquals("[Bolt] ", aboveHead(), "kept while it is carried");
        assertEquals("[Bolt] <Tester> hi", say("hi"));
        player.getInventory().setItem(1, null);
        seconds(1);
        assertEquals("[Sun] ", aboveHead());
        player.getInventory().clear();
        seconds(1);
        assertNull(aboveHead());
        assertEquals("<Tester> hi", say("hi"));
        assertEquals(0, server.getScoreboardManager().getMainScoreboard().getTeams().size());
    }

    @Test
    void titlesChangeWithTheFiles() throws IOException {
        hold("sunbreaker");
        seconds(1);
        assertEquals("[Sun] ", aboveHead());
        assertFalse(server.getScoreboardManager().getMainScoreboard().getEntryTeam(player.getName())
                .canSeeFriendlyInvisibles(), "a title must not make anybody visible");
        player.setOp(true);
        change("weapons.yml", ">Sun<", ">Star<");
        change("messages.yml", "<dark_gray>[</dark_gray><title>", "<dark_gray>(</dark_gray><title>");
        run("ak reload");
        seconds(1);
        assertEquals("(Star] ", aboveHead());
        assertEquals("(Star] <Tester> hi", say("hi"));
    }

    @Test
    void whoeverLeavesWhileForgingLeavesNoTitle() {
        craft(player, "sunbreaker", false);
        ItemStack[] matrix = {new ItemStack(Material.NETHERITE_SWORD)};
        new CraftItemEvent(server.getRecipe(id("sunbreaker")),
                view(player, table(matrix, new ItemStack[] {weapon("sunbreaker")})),
                InventoryType.SlotType.RESULT, 0, ClickType.LEFT, InventoryAction.PICKUP_ALL).callEvent();
        Arrays.fill(matrix, null);
        player.getInventory().addItem(weapon("sunbreaker"));
        player.disconnect();
        seconds(1);
        assertEquals(0, server.getScoreboardManager().getMainScoreboard().getTeams().size());
    }

    /** As somebody has it in a chest since an earlier version, with an enchantment of BurEnchant. */
    @Test
    void olderWeaponsGetTheTextAndValuesOfThisVersion() {
        ItemStack old = weapon("void_reaver");
        List<String> expected = lines(old);
        ItemMeta meta = old.getItemMeta();
        meta.getPersistentDataContainer().remove(new NamespacedKey("akashic", "look"));
        meta.displayName(Component.text("Mine"));
        meta.addEnchant(Enchantment.SHARPNESS, 5, true);
        ((Damageable) meta).setDamage(100);
        meta.lore(List.of(Component.text("Frostbite II").insertion("burenchant:lore"), Component.empty(),
                Component.text("An old ability"), Component.text("through armor"), Component.empty(),
                Component.text(expected.getLast()), Component.text("of another plugin")));
        AttributeModifier before = damage(meta);
        meta.removeAttributeModifier(Attribute.GENERIC_ATTACK_DAMAGE, before);
        meta.addAttributeModifier(Attribute.GENERIC_ATTACK_DAMAGE, new AttributeModifier(before.getKey(), 11,
                before.getOperation(), before.getSlotGroup()));
        old.setItemMeta(meta);

        player.getInventory().setItem(5, old);
        seconds(1.5);
        ItemStack now = player.getInventory().getItem(5);
        List<String> lines = new ArrayList<>(List.of("Frostbite II"));
        lines.addAll(expected);
        lines.add("of another plugin");
        assertEquals(lines, lines(now).subList(0, lines.size()));
        assertEquals(lines.size() + 1, lines(now).size(), "and the owner");
        assertEquals(15, damage(now.getItemMeta()).getAmount());
        assertEquals(1, now.getItemMeta().getAttributeModifiers(Attribute.GENERIC_ATTACK_DAMAGE).size());
        assertEquals("Mine", plain(now.getItemMeta().displayName()));
        assertEquals(5, now.getEnchantmentLevel(Enchantment.SHARPNESS));
        assertEquals(100, ((Damageable) now.getItemMeta()).getDamage());
        assertEquals("Tester", owner("void_reaver"));
        seconds(3);
        assertEquals(now, player.getInventory().getItem(5), "only once");
    }

    private static List<String> lines(ItemStack item) {
        return item.getItemMeta().lore().stream().map(OwnerTest::plain).toList();
    }

    private static AttributeModifier damage(ItemMeta meta) {
        return meta.getAttributeModifiers(Attribute.GENERIC_ATTACK_DAMAGE).iterator().next();
    }

    @Test
    void teamsOfOtherPluginsStay() {
        Team red = server.getScoreboardManager().getMainScoreboard().registerNewTeam("red");
        red.addEntry(player.getName());
        hold("sunbreaker");
        seconds(1);
        assertEquals(red, server.getScoreboardManager().getMainScoreboard().getEntryTeam(player.getName()));
        assertEquals("[Sun] <Tester> hi", say("hi"));
    }

    @Test
    void titlesLeaveNothingBehind() {
        hold("sunbreaker");
        seconds(1);
        player.openInventory(server.createInventory(null, 9));
        plugin.onDisable();
        assertEquals(0, server.getScoreboardManager().getMainScoreboard().getTeams().size());
    }
}
