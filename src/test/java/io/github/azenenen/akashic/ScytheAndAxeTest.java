package io.github.azenenen.akashic;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.List;
import org.bukkit.Material;
import org.bukkit.attribute.Attribute;
import org.bukkit.block.Block;
import org.bukkit.block.BlockFace;
import org.bukkit.enchantments.Enchantment;
import org.bukkit.entity.Display;
import org.bukkit.entity.Zombie;
import org.bukkit.event.Event;
import org.bukkit.event.EventHandler;
import org.bukkit.event.Listener;
import org.bukkit.event.block.Action;
import org.bukkit.event.block.BlockBreakEvent;
import org.bukkit.event.player.PlayerInteractEvent;
import org.bukkit.inventory.EquipmentSlot;
import org.bukkit.inventory.ItemStack;
import org.bukkit.potion.PotionEffectType;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.CsvSource;
import org.junit.jupiter.params.provider.ValueSource;

/** The abilities of scythes, axes and the trident, and felling trees. */
class ScytheAndAxeTest extends PluginTestBase {

    @BeforeEach
    void floor() {
        for (int x = -12; x <= 12; x++) {
            for (int z = -6; z <= 24; z++) {
                player.getWorld().getBlockAt(x, 4, z).setType(Material.STONE);
            }
        }
    }

    private int displays() {
        return player.getWorld().getEntitiesByClass(Display.class).size();
    }

    /** Whatever happens in between, nothing stays behind. */
    @ParameterizedTest
    @ValueSource(strings = {"soulreaper", "crimson_moon", "duskbringer", "autumns_end", "eclipse_twinblade",
            "worldsplitter", "wyrmcleaver", "ragnarok", "elderwood", "bloodhowl", "leviathan"})
    void everyAbilityHurtsShowsSomethingAndCleansUp(String key) {
        Zombie target = zombie(0.5, 5);
        platform.lookedAt = target;
        hold(key);
        player.setSneaking(key.equals("leviathan"));
        rightClick();
        assertFalse(actionBar().isEmpty());
        int most = 0;
        for (int tick = 0; tick < 100; tick++) {
            most = Math.max(most, displays());
            seconds(0.05);
        }
        // The mocked zombie is not moved, so storms that wander on leave it behind.
        assertTrue(lost(target) >= 20 && lost(target) <= 68, key + " " + lost(target));
        assertTrue(platform.particles > 500, key + " " + platform.particles);
        assertTrue(most > 0 || key.equals("wyrmcleaver"), key);
        seconds(8);
        assertEquals(0, displays(), key);
    }

    /** That is what Echo Saber is for. */
    @ParameterizedTest
    @ValueSource(strings = {"soulreaper", "crimson_moon", "duskbringer", "autumns_end", "eclipse_twinblade",
            "worldsplitter", "wyrmcleaver", "ragnarok", "elderwood", "bloodhowl", "leviathan"})
    void theyDoNotIgnoreArmor(String key) {
        Zombie target = zombie(0.5, 3);
        platform.lookedAt = target;
        platform.attackStrength = 1;
        double[] piercing = countPiercing(target);
        hold(key);
        player.setSneaking(key.equals("leviathan"));
        rightClick();
        for (int i = 0; i < 4; i++) {
            target.setNoDamageTicks(0);
            swing(target, 10);
            seconds(1);
        }
        assertTrue(lost(target) > 45, key + " " + lost(target));
        assertEquals(0, piercing[0]);
    }

    @Test
    void theSecondCutFollowsTheFirst() {
        Zombie target = zombie(0.5, 3);
        platform.attackStrength = 1;
        target.setRotation(180, 0);
        hold("duskbringer");
        swing(target, 10);
        seconds(0.4);
        assertEquals(10, lost(target));
        seconds(0.3);
        assertEquals(10 + 15, lost(target));
    }

    /** Dusk Step leads there. */
    @ParameterizedTest
    @CsvSource({"0, 16", "60, 16", "-60, 16", "90, 0", "180, 0", "-120, 0"})
    void hitsFromBehindAreStronger(float yaw, double more) {
        Zombie target = zombie(0.5, 3);
        target.setRotation(yaw, 30);
        platform.attackStrength = 1;
        hold("duskbringer");
        swing(target, 10);
        assertEquals(10 + more, lost(target));
    }

    @Test
    void duskStepEndsBehindTheTarget() {
        Zombie target = zombie(0.5, 5);
        target.setRotation(180, 0);
        platform.attackStrength = 1;
        hold("duskbringer");
        rightClick();
        seconds(0.6);
        assertEquals(22, lost(target));
        swing(target, 10);
        assertEquals(22 + 10 + 16, lost(target));
    }

    @Test
    void bothBladesGoAround() {
        Zombie target = zombie(0.5, 3);
        Zombie beside = zombie(2.5, 3);
        Zombie far = zombie(8, 3);
        platform.attackStrength = 1;
        hold("eclipse_twinblade");
        swing(target, 10);
        seconds(0.1);
        assertEquals(10, lost(target));
        assertEquals(6, lost(beside));
        seconds(0.4);
        assertEquals(10 + 16, lost(target));
        assertEquals(6 + 6, lost(beside));
        assertEquals(0, lost(far));
    }

    @Test
    void theSecondBladeAlsoGoesAroundADeadTarget() {
        Zombie target = zombie(0.5, 3);
        Zombie beside = zombie(2.5, 3);
        target.setHealth(5);
        platform.attackStrength = 1;
        hold("eclipse_twinblade");
        swing(target, 10);
        seconds(0.5);
        assertTrue(target.isDead());
        assertEquals(12, lost(beside));
    }

    /** The mocked target stays safe after a hit until somebody changes that. */
    private void strikeAgain(Zombie target) {
        target.setNoDamageTicks(0);
        swing(target, 10);
    }

    /** What the eclipse leaves behind, for eight seconds. */
    @Test
    void theShadowStaysInBothBlades() {
        Zombie target = zombie(0.5, 3);
        platform.attackStrength = 1;
        hold("eclipse_twinblade");
        rightClick();
        strikeAgain(target);
        assertEquals(10, lost(target), "not before the eclipse");
        seconds(3.5);
        double before = lost(target);
        assertEquals(10 + 16 + 8 * 5 + 28, before);
        strikeAgain(target);
        seconds(0.5);
        assertEquals(before + 10 + 8 + 16 + 8, lost(target));
        seconds(7);
        before = lost(target);
        strikeAgain(target);
        seconds(0.5);
        assertEquals(before + 10 + 16, lost(target), "it is over");
    }

    @Test
    void theShadowIsForgottenWithThePlayer() {
        hold("eclipse_twinblade");
        rightClick();
        seconds(4);
        player.disconnect();
        player.reconnect();
        Zombie target = zombie(0.5, 3);
        platform.attackStrength = 1;
        swing(target, 10);
        assertEquals(10, lost(target));
    }

    /** The owner of the weapon leaves or dies in the middle of it. */
    @ParameterizedTest
    @ValueSource(strings = {"crimson_moon", "autumns_end", "eclipse_twinblade", "bloodhowl", "leviathan", "tidecaller"})
    void abilitiesOfDeadPlayersEnd(String key) {
        platform.lookedAt = zombie(0.5, 12);
        hold(key);
        player.setSneaking(key.equals("leviathan"));
        rightClick();
        seconds(0.3);
        player.setHealth(0);
        seconds(8);
        assertEquals(0, displays(), key);
    }

    @Test
    void soulHarvestHealsAndExecutes() {
        Zombie strong = zombie(3, 0.5);
        Zombie weak = zombie(-3, 0.5);
        weak.setHealth(60);
        player.setHealth(5);
        hold("soulreaper");
        rightClick();
        seconds(2);
        assertEquals(26, lost(strong));
        assertEquals(140 + 40, lost(weak));
        assertEquals(5 + 8, player.getHealth(), 1e-9);
    }

    @Test
    void bloodMoonCutsOnBothWays() {
        Zombie target = zombie(0.5, 6);
        player.setHealth(5);
        hold("crimson_moon");
        rightClick();
        seconds(0.4);
        assertEquals(18, lost(target));
        seconds(3);
        assertEquals(18 + 24, lost(target));
        assertEquals(5 + 2 * 2, player.getHealth(), 1e-9);
    }

    /** It turns around in the hand, and had nowhere to fly back to. */
    @Test
    void bloodMoonMayBeThrownAgainstAWall() {
        Zombie target = zombie(1.5, 0.5);
        for (int i = 0; i < 9; i++) {
            player.getWorld().getBlockAt(0, 5 + i % 3, 1 + i / 3).setType(Material.STONE);
        }
        hold("crimson_moon");
        rightClick();
        seconds(5);
        assertEquals(24, lost(target), "on the way back");
        assertEquals(0, displays());
    }

    @Test
    void duskStepMovesThePlayerAndCutsLater() {
        Zombie passed = zombie(0.5, 5);
        Zombie beyond = zombie(0.5, 14);
        hold("duskbringer");
        rightClick();
        assertEquals(9.5, player.getLocation().getZ(), 1e-6);
        assertEquals(0, lost(passed));
        seconds(0.6);
        assertEquals(22, lost(passed));
        assertTrue(passed.hasPotionEffect(PotionEffectType.DARKNESS));
        assertEquals(0, lost(beyond));
    }

    @Test
    void duskStepNeedsRoom() {
        for (int y = 5; y < 8; y++) {
            player.getWorld().getBlockAt(0, y, 1).setType(Material.STONE);
        }
        hold("duskbringer");
        rightClick();
        assertEquals(0.5, player.getLocation().getZ());
        assertTrue(actionBar().contains("no room"), actionBar());
    }

    @Test
    void worldRendStopsAtWalls() {
        Zombie target = zombie(0.5, 12);
        for (int y = 5; y < 8; y++) {
            player.getWorld().getBlockAt(0, y, 4).setType(Material.STONE);
        }
        hold("worldsplitter");
        rightClick();
        seconds(3);
        assertEquals(0, lost(target));
    }

    @Test
    void bloodHuntJumpsFromOneToTheNext() {
        List<Zombie> pack = List.of(zombie(0.5, 6), zombie(4, 9), zombie(-2, 12));
        Zombie far = zombie(0.5, 23);
        player.setHealth(5);
        hold("bloodhowl");
        rightClick();
        assertTrue(actionBar().toLowerCase().contains("target"), actionBar());
        platform.lookedAt = pack.getFirst();
        pause();
        rightClick();
        seconds(4);
        pack.forEach(target -> assertEquals(2 * 16, lost(target), "six strikes for three enemies"));
        assertEquals(0, lost(far));
        assertEquals(13, player.getHealth(), 1e-9, "never more than 8");
    }

    /** Clicks within a quarter of a second count as one, by the real clock. */
    private static void pause() {
        try {
            Thread.sleep(260);
        } catch (InterruptedException exception) {
            throw new IllegalStateException(exception);
        }
    }

    private PlayerInteractEvent click(Action action, Block block) {
        PlayerInteractEvent event = new PlayerInteractEvent(player, action,
                player.getInventory().getItemInMainHand(), block, BlockFace.NORTH, EquipmentSlot.HAND);
        event.callEvent();
        return event;
    }

    @Test
    void theTridentIsOnlyHeldBackWhileSneaking() {
        platform.lookedAt = zombie(0.5, 6);
        hold("leviathan");
        assertEquals(Event.Result.DEFAULT, click(Action.RIGHT_CLICK_AIR, null).useItemInHand());
        seconds(4);
        assertEquals(0, lost(platform.lookedAt), "a normal throw");
        player.setSneaking(true);
        assertEquals(Event.Result.DENY, click(Action.RIGHT_CLICK_AIR, null).useItemInHand());
        seconds(4);
        assertEquals(4 * 6 + 40, lost(platform.lookedAt));
    }

    @Test
    void axesDoNotStripTheLogInFrontOfThem() {
        Block log = player.getWorld().getBlockAt(0, 5, 2);
        log.setType(Material.OAK_LOG);
        hold("elderwood");
        assertEquals(Event.Result.DENY, click(Action.RIGHT_CLICK_BLOCK, log).useItemInHand());
    }

    @Test
    void weaponsHaveTheStrengthAndEnchantmentsOfTheirFile() {
        ItemStack trident = weapon("leviathan");
        assertEquals(3, trident.getEnchantmentLevel(Enchantment.LOYALTY));
        assertEquals(Material.TRIDENT, trident.getType());
        assertEquals(25, weapon("worldsplitter").getItemMeta().getAttributeModifiers(Attribute.GENERIC_ATTACK_DAMAGE)
                .iterator().next().getAmount(), 1e-9);
        assertTrue(weapon("ragnarok").getItemMeta().lore().toString().contains("GREAT AXE"));
        assertTrue(weapon("bloodhowl").getItemMeta().lore().toString().contains("Fells whole trees"));
        assertFalse(weapon("soulreaper").getItemMeta().lore().toString().contains("Fells whole trees"));
    }

    // ------------------------------------------------------------ trees

    /** Six logs with leaves around the top. */
    private List<Block> tree(int x, int z, boolean natural) {
        List<Block> logs = new ArrayList<>();
        for (int y = 5; y < 11; y++) {
            Block log = player.getWorld().getBlockAt(x, y, z);
            log.setType(Material.OAK_LOG);
            logs.add(log);
        }
        for (int dx = -2; dx <= 2; dx++) {
            for (int dz = -2; dz <= 2; dz++) {
                for (int y = 9; y < 12; y++) {
                    Block leaf = player.getWorld().getBlockAt(x + dx, y, z + dz);
                    if (leaf.getType().isAir()) {
                        leaf.setType(Material.OAK_LEAVES);
                        if (natural) {
                            platform.leaves.add(leaf);
                        }
                    }
                }
            }
        }
        return logs;
    }

    private static long left(List<Block> logs) {
        return logs.stream().filter(log -> !log.getType().isAir()).count();
    }

    @Test
    void oneLogBringsDownTheTree() {
        List<Block> logs = tree(3, 3, true);
        hold("elderwood");
        player.breakBlock(logs.getFirst());
        assertEquals(5, left(logs), "not all at once");
        seconds(3);
        assertEquals(0, left(logs));
        assertEquals(0, platform.leaves.size());
    }

    @Test
    void onlyTheLogsAboveAreFelled() {
        List<Block> logs = tree(3, 3, true);
        hold("ragnarok");
        player.breakBlock(logs.get(3));
        seconds(3);
        assertEquals(3, left(logs));
    }

    @Test
    void housesSneakingAndOtherWeaponsBreakOneLog() {
        List<Block> house = tree(3, 3, false);
        hold("elderwood");
        player.breakBlock(house.getFirst());
        seconds(3);
        assertEquals(5, left(house), "leaves that a player placed");

        List<Block> tree = tree(-5, 3, true);
        player.setSneaking(true);
        player.breakBlock(tree.get(5));
        player.setSneaking(false);
        hold("soulreaper");
        player.breakBlock(tree.get(4));
        player.getInventory().setItemInMainHand(new ItemStack(Material.NETHERITE_AXE));
        player.breakBlock(tree.get(3));
        seconds(3);
        assertEquals(3, left(tree));
    }

    @Test
    void puttingTheAxeAwayStopsTheTree() {
        List<Block> logs = tree(3, 3, true);
        hold("elderwood");
        player.breakBlock(logs.getFirst());
        seconds(0.1);
        player.getInventory().setItemInMainHand(null);
        seconds(3);
        assertEquals(3, left(logs), 1);
    }

    @Test
    void protectedLogsStay() {
        List<Block> logs = tree(3, 3, true);
        server.getPluginManager().registerEvents(new Listener() {
            @EventHandler
            public void on(BlockBreakEvent event) {
                event.setCancelled(event.getBlock().getY() > 7);
            }
        }, plugin);
        hold("elderwood");
        player.breakBlock(logs.getFirst());
        seconds(3);
        assertEquals(3, left(logs));
    }

    @Test
    void theLimitOfLogsHolds() throws IOException {
        change("config.yml", "max-logs: 160", "max-logs: 3");
        player.setOp(true);
        run("ak reload");
        List<Block> logs = tree(3, 3, true);
        hold("elderwood");
        player.breakBlock(logs.get(2));
        seconds(3);
        assertEquals(3, left(logs), "the broken one and two others");
    }

    /** The picture of the inventory looks short and plump in the hand, so there is another one, also for throwing. */
    @Test
    void theTridentHasAPictureForTheHand() throws IOException {
        Path pack = Path.of("resourcepack/assets/akashic");
        String item = Files.readString(pack.resolve("items/leviathan.json")).replaceAll("\\s", "");
        for (String view : List.of("firstperson", "thirdperson")) {
            assertTrue(item.contains(view + "_righthand") && item.contains(view + "_lefthand"), item);
        }
        assertTrue(item.contains("\"on_false\":{\"type\":\"minecraft:model\",\"model\":\"akashic:item/leviathan_in_hand\""));
        assertTrue(item.contains("\"on_true\":{\"type\":\"minecraft:model\",\"model\":\"akashic:item/leviathan_throwing\""));
        assertTrue(item.contains("\"fallback\":{\"type\":\"minecraft:model\",\"model\":\"akashic:item/leviathan\""));
        for (String model : List.of("leviathan_in_hand", "leviathan_throwing")) {
            assertTrue(Files.readString(pack.resolve("models/item/" + model + ".json"))
                    .contains("\"layer0\": \"akashic:item/leviathan_in_hand\""), model);
        }
        java.awt.image.BufferedImage frames =
                javax.imageio.ImageIO.read(pack.resolve("textures/item/leviathan_in_hand.png").toFile());
        assertEquals(64, frames.getWidth());
        assertEquals(64 * 24, frames.getHeight());
    }
}
