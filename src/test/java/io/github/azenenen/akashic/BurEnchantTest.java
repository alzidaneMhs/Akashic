package io.github.azenenen.akashic;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

import io.github.azenenen.akashic.item.WeaponItems;
import io.github.azenenen.burenchant.api.BurEnchantApi;
import io.github.azenenen.burenchant.api.EnchantmentActivateEvent;
import java.util.ArrayList;
import java.util.List;
import org.bukkit.Material;
import org.bukkit.NamespacedKey;
import org.bukkit.block.Block;
import org.bukkit.entity.Zombie;
import org.bukkit.event.EventHandler;
import org.bukkit.event.EventPriority;
import org.bukkit.event.Listener;
import org.bukkit.event.block.BlockBreakEvent;
import org.bukkit.inventory.ItemStack;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

/** Both plugins on the same server. */
class BurEnchantTest extends PluginTestBase {

    private final List<String> activated = new ArrayList<>();

    @Override
    protected void beforeLoad() {
        TestBurEnchant.load();
    }

    @BeforeEach
    void recordActivations() {
        player.getWorld().loadChunk(0, 0);
        server.getPluginManager().registerEvents(new Listener() {
            @EventHandler(priority = EventPriority.MONITOR, ignoreCancelled = true)
            public void on(EnchantmentActivateEvent event) {
                activated.add(event.getEnchantment().getKey());
            }
        }, plugin);
    }

    private BurEnchantApi api() {
        return server.getServicesManager().load(BurEnchantApi.class);
    }

    private void holdEnchanted(String weapon, String... enchantments) {
        ItemStack item = weapon(weapon);
        for (String enchantment : enchantments) {
            item = api().apply(item, new NamespacedKey("burenchant", enchantment), 1).orElseThrow();
        }
        player.getInventory().setItemInMainHand(item);
    }

    @Test
    void enchantingKeepsTheWeaponAndItsText() {
        int lines = weapon("echo_saber").lore().size();
        holdEnchanted("echo_saber", "executioner", "soulbound");
        ItemStack item = player.getInventory().getItemInMainHand();
        assertEquals("echo_saber", WeaponItems.key(item));
        assertEquals(lines + 2, item.lore().size());
        ItemStack removed = api().remove(item, new NamespacedKey("burenchant", "executioner")).orElseThrow();
        assertEquals("echo_saber", WeaponItems.key(removed));
        assertEquals(lines + 1, removed.lore().size());
    }

    @Test
    void enchantmentsWorkOnSwingsButNotOnAbilities() {
        Zombie target = zombie(2, 0.5);
        target.setHealth(20);
        platform.lookedAt = target;
        holdEnchanted("void_reaver", "executioner");
        rightClick();
        seconds(0.2);
        assertEquals(19, target.getHealth());
        assertEquals(List.of(), activated);
        swing(target, 1);
        assertEquals(List.of("executioner"), activated);
    }

    @Test
    void ignoredTriggersCanBeConfigured() throws Exception {
        change("config.yml", "ignore-abilities: [player_attack, ", "ignore-abilities: [");
        player.setOp(true);
        run("ak reload");
        Zombie target = zombie(2, 0.5);
        target.setHealth(20);
        platform.lookedAt = target;
        holdEnchanted("void_reaver", "executioner");
        rightClick();
        seconds(0.2);
        assertEquals(List.of("executioner"), activated);
    }

    /** Vein Miner breaks the neighbors while the enchantment runs, which is when the event below arrives. */
    @Test
    void bonusDropsDoNotRollForBlocksOfAnEnchantment() throws Exception {
        change("weapons.yml", "chance: 35", "chance: 100");
        player.setOp(true);
        run("ak reload");
        holdEnchanted("voidbreaker", "vein_miner");
        rightClick();
        Block first = player.getWorld().getBlockAt(0, 5, 3);
        Block second = player.getWorld().getBlockAt(1, 5, 3);
        first.setType(Material.IRON_ORE);
        second.setType(Material.IRON_ORE);
        List<Integer> amounts = new ArrayList<>();
        server.getPluginManager().registerEvents(new Listener() {
            @EventHandler
            public void on(BlockBreakEvent event) {
                if (event.getBlock().equals(second)) {
                    assertTrue(api().isActivating());
                    amounts.add(PickaxeTest.drops(BurEnchantTest.this, second, new ItemStack(Material.RAW_IRON))
                            .getFirst().getAmount());
                }
            }
        }, plugin);
        new BlockBreakEvent(first, player).callEvent();
        assertFalse(api().isActivating());
        amounts.add(PickaxeTest.drops(this, first, new ItemStack(Material.RAW_IRON)).getFirst().getAmount());
        assertEquals(List.of(1, 2), amounts);
    }

    private Material neighborAfterMagmaImpact() {
        holdEnchanted("infernal_crusher", "vein_miner");
        for (int x = 0; x < 4; x++) {
            player.getWorld().getBlockAt(x, 5, 3).setType(Material.IRON_ORE);
        }
        platform.targetBlock = player.getWorld().getBlockAt(0, 5, 3);
        rightClick();
        assertEquals(Material.AIR, platform.targetBlock.getType());
        return player.getWorld().getBlockAt(1, 5, 3).getType();
    }

    @Test
    void magmaImpactDoesNotStartVeinMiner() {
        assertEquals(Material.IRON_ORE, neighborAfterMagmaImpact());
    }

    @Test
    void magmaImpactCanBeAllowedToStartVeinMiner() throws Exception {
        change("config.yml", "projectile_launch, block_break]", "projectile_launch]");
        player.setOp(true);
        run("ak reload");
        assertEquals(Material.AIR, neighborAfterMagmaImpact());
    }

    @Test
    void bonusDropsAreSmeltedAndCollected() throws Exception {
        change("weapons.yml", "chance: 35", "chance: 100");
        player.setOp(true);
        run("ak reload");
        holdEnchanted("voidbreaker", "auto_smelt", "telekinesis");
        rightClick();
        Block ore = player.getWorld().getBlockAt(3, 5, 3);
        ore.setType(Material.IRON_ORE);
        assertTrue(PickaxeTest.drops(this, ore, new ItemStack(Material.RAW_IRON, 2)).isEmpty());
        assertTrue(player.getInventory().contains(Material.IRON_INGOT, 3));
    }
}
