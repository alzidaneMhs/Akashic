package io.github.azenenen.akashic;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.io.IOException;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.List;
import org.bukkit.Material;
import org.bukkit.block.Block;
import org.bukkit.block.BlockState;
import org.bukkit.entity.Item;
import org.bukkit.event.EventHandler;
import org.bukkit.event.Listener;
import org.bukkit.event.block.BlockBreakEvent;
import org.bukkit.event.block.BlockDropItemEvent;
import org.bukkit.inventory.ItemStack;
import org.junit.jupiter.api.Test;

class PickaxeTest extends PluginTestBase {

    private Block block(Material material) {
        Block block = player.getWorld().getBlockAt(3, 5, 3);
        block.setType(material);
        return block;
    }

    /** Fires the drop event as the server does after breaking, and returns what would be dropped. */
    static List<ItemStack> drops(PluginTestBase test, Block block, ItemStack... drops) {
        BlockState state = block.getState();
        block.setType(Material.AIR);
        List<Item> entities = new ArrayList<>(Arrays.stream(drops)
                .map(drop -> block.getWorld().dropItem(block.getLocation(), drop)).toList());
        new BlockDropItemEvent(block, state, test.player, entities).callEvent();
        return entities.stream().map(Item::getItemStack).toList();
    }

    private double speed() {
        return platform.miningSpeed.getOrDefault(player.getUniqueId(), 0.0);
    }

    @Test
    void miningSpeedEndsWithTheTimeAndTheItem() {
        hold("sunforged_pickaxe");
        rightClick();
        seconds(1);
        assertEquals(1, speed());
        player.getInventory().setItemInMainHand(new ItemStack(Material.STICK));
        seconds(0.5);
        assertEquals(0, speed());
        hold("sunforged_pickaxe");
        seconds(0.5);
        assertEquals(1, speed());
        seconds(7);
        assertEquals(0, speed());
    }

    @Test
    void frostbiteDrillOnlyHelpsOnStoneAndOres() {
        hold("frostbite_drill");
        rightClick();
        platform.targetBlock = block(Material.OAK_LOG);
        seconds(0.5);
        assertEquals(0, speed());
        platform.targetBlock = block(Material.DEEPSLATE);
        seconds(0.5);
        assertEquals(0.8, speed());
    }

    @Test
    void miningSpeedEndsWithDeath() {
        hold("titans_relic");
        platform.targetBlock = block(Material.STONE);
        rightClick();
        seconds(1);
        assertEquals(1.2, speed());
        player.setHealth(0);
        assertEquals(0, speed());
    }

    @Test
    void bonusDropIsOneItemAndOnlyFromOres() throws IOException {
        change("weapons.yml", "chance: 35", "chance: 100");
        player.setOp(true);
        run("ak reload");
        hold("voidbreaker");
        assertEquals(4, drops(this, block(Material.IRON_ORE), new ItemStack(Material.RAW_IRON, 4)).getFirst()
                .getAmount(), "not active yet");
        rightClick();
        assertEquals(5, drops(this, block(Material.IRON_ORE), new ItemStack(Material.RAW_IRON, 4)).getFirst()
                .getAmount());
        assertEquals(1, drops(this, block(Material.IRON_ORE), new ItemStack(Material.IRON_ORE)).getFirst()
                .getAmount(), "silk touch");
        assertEquals(1, drops(this, block(Material.STONE), new ItemStack(Material.COBBLESTONE)).getFirst()
                .getAmount());
        assertEquals(1, drops(this, block(Material.CHEST), new ItemStack(Material.DIAMOND)).getFirst().getAmount());
    }

    @Test
    void magmaImpactBreaksOneBlock() {
        platform.targetBlock = block(Material.STONE);
        Block neighbor = player.getWorld().getBlockAt(4, 5, 3);
        neighbor.setType(Material.STONE);
        hold("infernal_crusher");
        rightClick();
        assertEquals(Material.AIR, platform.targetBlock.getType());
        assertEquals(Material.STONE, neighbor.getType());
    }

    @Test
    void magmaImpactLeavesSpecialBlocksAlone() throws InterruptedException {
        hold("infernal_crusher");
        for (Material material : new Material[] {Material.BEDROCK, Material.CHEST, Material.SPAWNER, Material.WATER}) {
            platform.targetBlock = block(material);
            Thread.sleep(260);
            rightClick();
            assertEquals(material, platform.targetBlock.getType());
            assertTrue(actionBar().contains("cannot be broken"), material.name());
        }
    }

    @Test
    void magmaImpactRespectsProtection() {
        server.getPluginManager().registerEvents(new Listener() {
            @EventHandler
            public void on(BlockBreakEvent event) {
                event.setCancelled(true);
            }
        }, plugin);
        platform.targetBlock = block(Material.STONE);
        hold("infernal_crusher");
        rightClick();
        assertEquals(Material.STONE, platform.targetBlock.getType());
        assertTrue(actionBar().contains("cannot be broken"));
    }
}
