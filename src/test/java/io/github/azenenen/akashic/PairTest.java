package io.github.azenenen.akashic;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertTrue;

import io.github.azenenen.akashic.api.AkashicApi;
import io.github.azenenen.akashic.item.WeaponItems;
import java.io.IOException;
import java.nio.file.Files;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.HashMap;
import java.util.List;
import org.bukkit.GameMode;
import org.bukkit.Location;
import org.bukkit.Material;
import org.bukkit.NamespacedKey;
import org.bukkit.entity.ArmorStand;
import org.bukkit.entity.Display;
import org.bukkit.entity.EntityType;
import org.bukkit.entity.Item;
import org.bukkit.entity.Zombie;
import org.bukkit.event.Event;
import org.bukkit.event.EventHandler;
import org.bukkit.event.EventPriority;
import org.bukkit.event.HandlerList;
import org.bukkit.event.Listener;
import org.bukkit.event.block.Action;
import org.bukkit.event.entity.EntityDamageByEntityEvent;
import org.bukkit.event.entity.EntityTeleportEvent;
import org.bukkit.event.entity.PlayerDeathEvent;
import org.bukkit.event.inventory.ClickType;
import org.bukkit.event.inventory.DragType;
import org.bukkit.event.inventory.InventoryAction;
import org.bukkit.event.inventory.InventoryClickEvent;
import org.bukkit.event.inventory.InventoryDragEvent;
import org.bukkit.event.inventory.InventoryType;
import org.bukkit.event.player.PlayerAnimationEvent;
import org.bukkit.event.player.PlayerAnimationType;
import org.bukkit.event.player.PlayerInteractEntityEvent;
import org.bukkit.event.player.PlayerInteractEvent;
import org.bukkit.event.player.PlayerItemHeldEvent;
import org.bukkit.event.player.PlayerSwapHandItemsEvent;
import org.bukkit.block.BlockFace;
import org.bukkit.inventory.EquipmentSlot;
import org.bukkit.inventory.Inventory;
import org.bukkit.inventory.InventoryView;
import org.bukkit.inventory.ItemStack;
import org.bukkit.potion.PotionEffectType;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.CsvSource;
import org.junit.jupiter.params.provider.EnumSource;
import org.mockbukkit.mockbukkit.entity.EntityMock;
import org.mockbukkit.mockbukkit.entity.PlayerMock;

/** Weapons with a blade for each hand. */
class PairTest extends PluginTestBase {

    private static final int LEFT_HAND = 40;

    private static String left(PlayerMock who) {
        return WeaponItems.pairOf(who.getInventory().getItemInOffHand());
    }

    /** Draws the pair and waits for the second blade. */
    private ItemStack draw() {
        hold("gemini");
        seconds(0.1);
        assertEquals("gemini", left(player));
        return player.getInventory().getItemInOffHand().clone();
    }

    private long blades(PlayerMock who) {
        return Arrays.stream(who.getInventory().getContents()).filter(item -> WeaponItems.pairOf(item) != null).count();
    }

    private String owner() {
        return server.getServicesManager().load(AkashicApi.class).ownerOf(new NamespacedKey("akashic", "gemini"))
                .map(owner -> server.getOfflinePlayer(owner).getName()).orElse(null);
    }

    @Test
    void theLeftBladeComesAndGoesWithTheRightOne() {
        ItemStack left = draw();
        assertNull(WeaponItems.key(left), "it is not a weapon of its own");
        assertEquals("akashic:gemini_left",
                left.getItemMeta().getPersistentDataContainer().get(FakePlatform.MODEL, org.bukkit.persistence.PersistentDataType.STRING));
        player.getInventory().setHeldItemSlot(4);
        seconds(0.1);
        assertTrue(player.getInventory().getItemInOffHand().isEmpty());
        player.getInventory().setHeldItemSlot(0);
        seconds(0.1);
        assertEquals("gemini", left(player));
        player.getInventory().setItemInMainHand(null);
        seconds(0.1);
        assertEquals(0, blades(player), "dropped or put away");
        hold("echo_saber");
        seconds(0.1);
        assertEquals(0, blades(player));
    }

    @Test
    void whatIsInTheLeftHandStaysThere() {
        ItemStack totem = new ItemStack(Material.TOTEM_OF_UNDYING);
        player.getInventory().setItemInOffHand(totem);
        player.getInventory().setItem(3, weapon("gemini"));
        new PlayerItemHeldEvent(player, 0, 3).callEvent();
        assertTrue(actionBar().contains("Empty your left hand"), actionBar());
        player.getInventory().setHeldItemSlot(3);
        seconds(1);
        assertEquals(totem, player.getInventory().getItemInOffHand());

        // Without the second blade it is an ordinary sword.
        Zombie target = zombie(0.5, 2.5);
        platform.attackStrength = 1;
        platform.lookedAt = target;
        swing(target, 10);
        seconds(1);
        assertEquals(10, lost(target));
        rightClickAgain();
        seconds(1);
        assertEquals(10, lost(target));
        assertTrue(actionBar().contains("needs both blades"), actionBar());

        player.getInventory().setItemInOffHand(null);
        seconds(0.3);
        assertEquals("gemini", left(player));
        rightClickAgain();
        assertEquals(20, lost(target), "no cooldown from the attempt before");
    }

    @ParameterizedTest
    @EnumSource(value = ClickType.class, names = {"LEFT", "RIGHT", "SHIFT_LEFT", "NUMBER_KEY", "DROP", "CONTROL_DROP",
            "SWAP_OFFHAND", "MIDDLE", "CREATIVE", "DOUBLE_CLICK"})
    void noClickTakesItOutOfTheHand(ClickType click) {
        ItemStack left = draw();
        InventoryView view = player.openInventory(player.getInventory());
        InventoryClickEvent event = new InventoryClickEvent(view, InventoryType.SlotType.QUICKBAR, LEFT_HAND, click,
                InventoryAction.PICKUP_ALL) {
            @Override
            public ItemStack getCurrentItem() {
                return left;
            }

            @Override
            public Inventory getClickedInventory() {
                return player.getInventory();
            }

            @Override
            public int getSlot() {
                return LEFT_HAND;
            }
        };
        assertFalse(event.callEvent());
        assertEquals("gemini", left(player), "it is still there");
        assertTrue(actionBar().contains("left blade stays"), actionBar());
    }

    @Test
    void noOtherWayTakesItOutOfTheHand() {
        ItemStack left = draw();
        ItemStack right = player.getInventory().getItemInMainHand();
        assertFalse(new PlayerSwapHandItemsEvent(player, left, right).callEvent(), "key for swapping hands");

        InventoryView chest = player.openInventory(server.createInventory(null, 9));
        InventoryClickEvent swap = new InventoryClickEvent(chest, InventoryType.SlotType.CONTAINER, 0,
                ClickType.SWAP_OFFHAND, InventoryAction.HOTBAR_SWAP);
        assertFalse(swap.callEvent(), "into a chest with the same key");
        assertFalse(new InventoryDragEvent(chest, null, left, false, new HashMap<>(java.util.Map.of(0, left))).callEvent());

        ArmorStand stand = (ArmorStand) player.getWorld().spawnEntity(player.getLocation(), EntityType.ARMOR_STAND);
        assertFalse(new PlayerInteractEntityEvent(player, stand, EquipmentSlot.OFF_HAND).callEvent());
        assertTrue(new PlayerInteractEntityEvent(player, stand, EquipmentSlot.HAND).callEvent());
        PlayerInteractEvent pot = new PlayerInteractEvent(player, Action.RIGHT_CLICK_BLOCK, left,
                player.getLocation().subtract(0, 1, 0).getBlock(), BlockFace.UP, EquipmentSlot.OFF_HAND);
        pot.callEvent();
        assertEquals(Event.Result.DENY, pot.useItemInHand());
        assertEquals(Event.Result.DENY, pot.useInteractedBlock());
        assertEquals("gemini", left(player));
    }

    @Test
    void otherItemsCanStillBeMoved() {
        draw();
        player.getInventory().setItem(9, new ItemStack(Material.DIAMOND));
        InventoryView chest = player.openInventory(server.createInventory(null, 9));
        for (ClickType click : List.of(ClickType.LEFT, ClickType.SHIFT_LEFT, ClickType.NUMBER_KEY)) {
            assertTrue(new InventoryClickEvent(chest, InventoryType.SlotType.CONTAINER, 0, click,
                    InventoryAction.PICKUP_ALL).callEvent(), click.name());
        }
        player.getInventory().setHeldItemSlot(4);
        seconds(0.1);
        assertTrue(new PlayerSwapHandItemsEvent(player, new ItemStack(Material.SHIELD), null).callEvent());
        assertTrue(new InventoryClickEvent(chest, InventoryType.SlotType.CONTAINER, 0, ClickType.SWAP_OFFHAND,
                InventoryAction.HOTBAR_SWAP).callEvent());
    }

    /** For example because of another plugin, or a creative player who copied it. */
    @Test
    void copiesFallApart() {
        ItemStack left = draw();
        player.getInventory().setItem(5, left.clone());
        player.getInventory().setItem(30, left.clone());
        player.setItemOnCursor(left.clone());
        player.getInventory().setItem(31, new ItemStack(Material.NETHERITE_SWORD));
        seconds(1);
        assertEquals(1, blades(player));
        assertEquals("gemini", left(player));
        assertNull(WeaponItems.pairOf(player.getItemOnCursor()));
        assertEquals(Material.NETHERITE_SWORD, player.getInventory().getItem(31).getType(), "an ordinary sword");

        PlayerMock other = addPlayer("Other");
        other.getInventory().setItemInOffHand(left.clone());
        seconds(0.1);
        assertEquals(0, blades(other), "without the right one");

        Inventory chest = server.createInventory(null, 9);
        chest.setItem(0, left.clone());
        InventoryView view = other.openInventory(chest);
        assertFalse(new InventoryClickEvent(view, InventoryType.SlotType.CONTAINER, 0, ClickType.LEFT,
                InventoryAction.PICKUP_ALL).callEvent());
        assertTrue(chest.getItem(0) == null || chest.getItem(0).isEmpty());

        player.getWorld().dropItem(player.getLocation(), left.clone());
        assertEquals(0, player.getWorld().getEntitiesByClass(Item.class).stream()
                .filter(item -> item.isValid() && WeaponItems.pairOf(item.getItemStack()) != null).count());
    }

    @Test
    void thePairCountsAsOneWeaponOfOnePlayer() {
        draw();
        seconds(1);
        assertEquals("Tester", owner());
        player.getInventory().setItem(7, weapon("sunbreaker"));
        seconds(1);
        assertNull(player.getInventory().getItem(7), "only one close weapon");

        PlayerMock thief = addPlayer("Thief");
        thief.getInventory().setItemInMainHand(player.getInventory().getItemInMainHand().clone());
        seconds(0.1);
        assertEquals(0, blades(thief), "the blades only obey their owner");
        seconds(1);
        assertNull(WeaponItems.key(thief.getInventory().getItemInMainHand()), "and go back");
        assertEquals("Tester", owner());
    }

    @Test
    void aLostPairComesBackWhole() {
        draw();
        seconds(1);
        player.getInventory().clear();
        seconds(1);
        assertEquals(0, blades(player));
        assertTrue(run("ak recall").contains("has returned to you"));
        player.getInventory().setHeldItemSlot(0);
        seconds(0.1);
        assertEquals("gemini", WeaponItems.key(player.getInventory().getItemInMainHand()));
        assertEquals("gemini", left(player));
    }

    @Test
    void deathLeavesNoLeftBladeBehind() {
        draw();
        seconds(1);
        List<ItemStack> drops = new ArrayList<>();
        List<ItemStack> kept = new ArrayList<>();
        server.getPluginManager().registerEvents(new Listener() {
            /** As a plugin for graves sees it. */
            @EventHandler(priority = EventPriority.LOW)
            public void on(PlayerDeathEvent event) {
                drops.addAll(event.getDrops());
                kept.addAll(event.getItemsToKeep());
                drops.add(event.getEntity().getInventory().getItemInOffHand());
            }
        }, plugin);
        player.setHealth(0);
        assertEquals(List.of(), drops.stream().map(WeaponItems::pairOf).filter(java.util.Objects::nonNull).toList());
        assertEquals(List.of("gemini"), kept.stream().map(WeaponItems::key).toList());
    }

    @Test
    void nothingIsSavedWithThePlayerOrLeftByThePlugin() {
        draw();
        player.disconnect();
        assertEquals(0, blades(player));
        player.reconnect();
        seconds(0.1);
        assertEquals("gemini", left(player));
        player.openInventory(server.createInventory(null, 9));
        plugin.onDisable();
        assertEquals(0, blades(player));
    }

    @Test
    void creativePlayersSeeItAndSpectatorsDoNot() {
        player.setGameMode(GameMode.CREATIVE);
        draw();
        player.setGameMode(GameMode.SPECTATOR);
        seconds(0.1);
        assertEquals(0, blades(player));
    }

    // ------------------------------------------------------------ fighting

    private void swingArm(Action action, PlayerAnimationType arm) {
        new PlayerInteractEvent(player, action, player.getInventory().getItemInMainHand(), null, BlockFace.SELF,
                EquipmentSlot.HAND).callEvent();
        new PlayerAnimationEvent(player, arm).callEvent();
    }

    @Test
    void theLeftBladeFollowsEveryHit() {
        draw();
        platform.attackStrength = 1;
        Zombie target = zombie(0.5, 2.5);
        Zombie beside = zombie(1.5, 2.5);
        swing(target, 10);
        seconds(0.1);
        assertEquals(10, lost(target), "the right one first");
        assertTrue(target.getFireTicks() > 50);
        assertTrue(target.hasPotionEffect(PotionEffectType.SLOWNESS));
        seconds(0.2);
        assertEquals(22, lost(target));
        seconds(2);
        assertEquals(22, lost(target), "only once");
        assertEquals(0, lost(beside));

        platform.attackStrength = 0.4f;
        target.setNoDamageTicks(0);
        swing(target, 2);
        seconds(1);
        assertEquals(24, lost(target), "quick clicking");
    }

    /** BurPath uses a skill when somebody presses the key while sneaking, and then cancels the event. */
    @Test
    void theKeyForSwappingHandsStillReachesOtherPlugins() {
        ItemStack left = draw();
        ItemStack right = player.getInventory().getItemInMainHand();
        List<String> skills = new ArrayList<>();
        Listener paths = new Listener() {
            @EventHandler(ignoreCancelled = true)
            public void on(PlayerSwapHandItemsEvent event) {
                if (event.getPlayer().isSneaking()) {
                    skills.add("used");
                    event.setCancelled(true);
                }
            }
        };
        server.getPluginManager().registerEvents(paths, plugin);
        platform.hint = "";
        player.setSneaking(true);
        assertFalse(new PlayerSwapHandItemsEvent(player, left, right).callEvent());
        assertEquals(List.of("used"), skills);
        assertEquals("", actionBar(), "the key did something, so there is nothing to explain");

        player.setSneaking(false);
        assertFalse(new PlayerSwapHandItemsEvent(player, left, right).callEvent(), "the blade stays");
        assertEquals(1, skills.size());
        assertTrue(actionBar().contains("left blade stays"), actionBar());

        HandlerList.unregisterAll(paths);
        platform.hint = "";
        player.setSneaking(true);
        assertFalse(new PlayerSwapHandItemsEvent(player, left, right).callEvent(), "without a skill");
        assertTrue(actionBar().contains("left blade stays"), actionBar());
    }

    /**
     * The arms of a player as Minecraft moves them: a swing is ignored until the one before is half over.
     */
    private static final class Arms {
        private final int duration;
        private boolean swinging;
        private int time;
        private final List<String> shown = new ArrayList<>();

        private Arms(int duration) {
            this.duration = duration;
        }

        private void swing(String arm) {
            if (!swinging || time >= duration / 2 || time < 0) {
                time = -1;
                swinging = true;
                shown.add(arm);
            }
        }

        private void tick() {
            time = swinging ? time + 1 : 0;
            if (time >= duration) {
                time = 0;
                swinging = false;
            }
        }
    }

    /**
     * Usually a swing takes six ticks, fewer with Haste and more with Mining Fatigue.
     *
     * @param late ticks between the hit and the swing of the right arm, which are sent one after the other
     */
    @ParameterizedTest
    @CsvSource({"6, 0", "6, 1", "4, 0", "5, 0", "8, 0", "10, 0"})
    void theLeftArmMovesAfterTheRightOne(int duration, int late) {
        draw();
        platform.attackStrength = 1;
        Arms arms = new Arms(duration);
        leftSwing = () -> arms.swing("left");
        swing(zombie(0.5, 2.5), 10);
        for (int tick = 0; tick < 20; tick++) {
            if (tick == late) {
                arms.swing("right");
            }
            // Tasks of plugins run before the players move.
            server.getScheduler().performOneTick();
            arms.tick();
        }
        assertEquals(List.of("right", "left"), arms.shown);
    }

    @Test
    void theLeftBladeMissesWhoIsGone() {
        draw();
        platform.attackStrength = 1;
        Zombie target = zombie(0.5, 2.5);
        swing(target, 10);
        assertTrue(cannotTeleport(target), "not between the two blades");
        bring(target, 12);
        seconds(0.5);
        assertEquals(10, lost(target), "brought away by a command");
        assertFalse(cannotTeleport(target));

        bring(target, 2.5);
        target.setNoDamageTicks(0);
        swing(target, 10);
        player.getInventory().setHeldItemSlot(4);
        seconds(0.5);
        assertEquals(20, lost(target), "the player has put it away");
    }

    /** As commands do, which no ability prevents. */
    private void bring(Zombie target, double z) {
        ((EntityMock) target).setLocation(new Location(player.getWorld(), 0.5, 5, z));
    }

    /** Clicks that follow each other at once count as the same one. The ability begins in the next tick. */
    private void rightClickAgain() {
        try {
            Thread.sleep(260);
        } catch (InterruptedException exception) {
            throw new IllegalStateException(exception);
        }
        rightClick();
        seconds(0.05);
    }

    private boolean cannotTeleport(Zombie target) {
        return !new EntityTeleportEvent(target, target.getLocation(), target.getLocation().add(9, 0, 0)).callEvent();
    }

    /** The client answers the swing of the left arm with one of its own, which would weaken the next hit. */
    @Test
    void theAnswerOfTheClientIsNoSwing() {
        platform.attackStrength = 1;
        draw();
        assertFalse(new PlayerAnimationEvent(player, PlayerAnimationType.OFF_ARM_SWING).callEvent());
        assertTrue(new PlayerAnimationEvent(player, PlayerAnimationType.ARM_SWING).callEvent());
        int before = platform.particles;
        swingArm(Action.LEFT_CLICK_AIR, PlayerAnimationType.OFF_ARM_SWING);
        seconds(1);
        assertEquals(before, platform.particles, "otherwise it would swing for ever with a bad connection");
        swingArm(Action.LEFT_CLICK_AIR, PlayerAnimationType.ARM_SWING);
        seconds(0.15);
        int right = platform.particles;
        assertTrue(right > before);
        seconds(1);
        assertTrue(platform.particles > right, "the left blade");

        hold("echo_saber");
        seconds(0.1);
        assertTrue(new PlayerAnimationEvent(player, PlayerAnimationType.OFF_ARM_SWING).callEvent(), "other weapons");
    }

    @Test
    void binaryStarHoldsBurnsAndBursts() {
        draw();
        Zombie target = zombie(0.5, 16);
        Zombie near = zombie(3.5, 17);
        Zombie outside = zombie(0.5, 26);
        platform.lookedAt = target;
        rightClickAgain();
        assertEquals(10, lost(target));
        assertEquals(10, lost(near));
        assertTrue(target.getFireTicks() > 0);
        assertTrue(cannotTeleport(target));
        assertTrue(target.hasPotionEffect(PotionEffectType.SLOWNESS));
        seconds(1.8);
        assertEquals(10 + 3 * 7, lost(target));
        assertTrue(cannotTeleport(near), "until it bursts");
        assertFalse(player.getWorld().getEntitiesByClass(Display.class).isEmpty());
        seconds(0.5);
        assertEquals(10 + 3 * 7 + 26, lost(target));
        assertEquals(10 + 3 * 7 + 26, lost(near));
        seconds(1);
        assertFalse(cannotTeleport(target));
        assertEquals(0, lost(outside));
        seconds(3);
        assertEquals(0, player.getWorld().getEntitiesByClass(Display.class).size());
        rightClickAgain();
        seconds(1);
        assertEquals(10 + 3 * 7 + 26, lost(target), "cooldown");
    }

    @Test
    void binaryStarCatchesWhoComesLaterAndLetsGoWhoIsBroughtAway() {
        draw();
        Zombie target = zombie(0.5, 16);
        Zombie late = zombie(0.5, 30);
        platform.lookedAt = target;
        rightClickAgain();
        bring(target, 40);
        bring(late, 17);
        seconds(0.6);
        assertTrue(cannotTeleport(late));
        seconds(3);
        assertEquals(10, lost(target));
        assertEquals(3 * 7 + 26, lost(late));
    }

    @Test
    void theBladesDoNotFlyAfterAPlayerWhoTeleports() {
        draw();
        platform.lookedAt = zombie(0.5, 10);
        rightClickAgain();
        player.teleport(new Location(player.getWorld(), 3000, 5, 0.5));
        for (int tick = 0; tick < 100; tick++) {
            seconds(0.05);
            for (Display display : player.getWorld().getEntitiesByClass(Display.class)) {
                assertTrue(display.getLocation().getX() < 50, "tick " + tick + " " + display.getLocation());
            }
        }
    }

    @Test
    void protectionPluginsStopBothBladesAndTheAbility() {
        draw();
        server.getPluginManager().registerEvents(new Listener() {
            @EventHandler
            public void on(EntityDamageByEntityEvent event) {
                event.setCancelled(true);
            }
        }, plugin);
        platform.attackStrength = 1;
        Zombie target = zombie(0.5, 2.5);
        platform.lookedAt = target;
        swing(target, 10);
        seconds(1);
        rightClickAgain();
        assertFalse(cannotTeleport(target));
        seconds(4);
        assertEquals(0, lost(target));
        assertTrue(target.getFireTicks() <= 0);
        assertFalse(target.hasPotionEffect(PotionEffectType.SLOWNESS));
    }

    @Test
    void onlyCloseWeaponsCanBePairs() throws IOException {
        String text = Files.readString(file("weapons.yml"));
        Files.writeString(file("weapons.yml"), text.replace("    type: BOW\n", "    type: BOW\n    pair: true\n"));
        player.setOp(true);
        assertTrue(run("ak reload").contains("6 problems"), "one for each bow");
        player.getInventory().setItemInMainHand(weapon("solstice_bow"));
        seconds(0.1);
        assertEquals(0, blades(player));
    }

    @Test
    void everyBladeHasItsPicture() throws IOException {
        java.nio.file.Path pack = java.nio.file.Path.of("resourcepack/assets");
        assertTrue(Files.exists(pack.resolve("akashic/items/gemini_left.json")));
        for (String name : List.of("gemini", "gemini_left", "gemini_pair")) {
            assertTrue(Files.exists(pack.resolve("akashic/models/item/" + name + ".json")), name);
            assertEquals(64 * 24, javax.imageio.ImageIO.read(pack.resolve("akashic/textures/item/" + name + ".png")
                    .toFile()).getHeight(), name);
        }
        String vanilla = Files.readString(pack.resolve("minecraft/models/item/netherite_sword.json")).replaceAll("\\s", "");
        ItemStack left = draw();
        assertEquals(7514, left.getItemMeta().getCustomModelData());
        assertTrue(vanilla.contains("{\"custom_model_data\":7514},\"model\":\"akashic:item/gemini_left\""));
        // The game takes the last one whose number is not higher, so they have to be in order.
        List<Integer> numbers = java.util.regex.Pattern.compile("\"custom_model_data\":(\\d+)").matcher(vanilla).results()
                .map(result -> Integer.valueOf(result.group(1))).toList();
        assertEquals(numbers.stream().sorted().toList(), numbers);
    }
}
