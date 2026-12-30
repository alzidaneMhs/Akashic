package io.github.azenenen.akashic;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertNull;

import java.lang.reflect.Proxy;
import java.util.Map;
import org.bukkit.Material;
import org.bukkit.event.inventory.PrepareAnvilEvent;
import org.bukkit.event.inventory.PrepareGrindstoneEvent;
import org.bukkit.event.inventory.PrepareItemCraftEvent;
import org.bukkit.inventory.AnvilInventory;
import org.bukkit.inventory.CraftingInventory;
import org.bukkit.inventory.GrindstoneInventory;
import org.bukkit.inventory.InventoryView;
import org.bukkit.inventory.ItemStack;
import org.junit.jupiter.api.Test;

/** Weapons must not be used up as if they were vanilla items. */
class ProtectionTest extends PluginTestBase {

    private final ItemStack result = new ItemStack(Material.NETHERITE_SWORD);

    /** Answers the named getters and ignores everything else. */
    private <T> T fake(Class<T> type, Map<String, Object> answers) {
        return type.cast(Proxy.newProxyInstance(type.getClassLoader(), new Class<?>[] {type}, (proxy, method, args) -> {
            if (method.getName().equals("setResult")) {
                crafted = (ItemStack) args[0];
            }
            return answers.get(method.getName());
        }));
    }

    private ItemStack crafted = result;

    private InventoryView view(Object top) {
        return fake(InventoryView.class, Map.of("getTopInventory", top));
    }

    private static Map<String, Object> slots(String first, ItemStack one, String second, ItemStack two) {
        Map<String, Object> slots = new java.util.HashMap<>();
        slots.put(first, one);
        slots.put(second, two);
        return slots;
    }

    private ItemStack anvil(ItemStack first, ItemStack second) {
        AnvilInventory anvil = fake(AnvilInventory.class, slots("getFirstItem", first, "getSecondItem", second));
        @SuppressWarnings("UnstableApiUsage")
        PrepareAnvilEvent event = new PrepareAnvilEvent(fake(org.bukkit.inventory.view.AnvilView.class,
                Map.of("getTopInventory", anvil)), result);
        event.callEvent();
        return event.getResult();
    }

    private ItemStack grindstone(ItemStack upper, ItemStack lower) {
        PrepareGrindstoneEvent event = new PrepareGrindstoneEvent(view(fake(GrindstoneInventory.class,
                slots("getUpperItem", upper, "getLowerItem", lower))), result);
        event.callEvent();
        return event.getResult();
    }

    private ItemStack craft(ItemStack... matrix) {
        crafted = result;
        CraftingInventory table = fake(CraftingInventory.class, Map.of("getMatrix", matrix));
        new PrepareItemCraftEvent(table, view(table), false).callEvent();
        return crafted;
    }

    @Test
    void craftingDoesNotUseUpWeapons() {
        assertNotNull(craft(new ItemStack(Material.NETHERITE_SWORD), new ItemStack(Material.NETHER_STAR)));
        assertNull(craft(weapon("echo_saber"), new ItemStack(Material.NETHER_STAR)));
    }

    @Test
    void anvilCombinesOnlyTheSameWeapon() {
        ItemStack sword = new ItemStack(Material.NETHERITE_SWORD);
        assertNull(anvil(sword, weapon("echo_saber")));
        assertNull(anvil(weapon("sunbreaker"), weapon("echo_saber")));
        assertEquals(result, anvil(weapon("echo_saber"), weapon("echo_saber")));
        assertEquals(result, anvil(weapon("echo_saber"), new ItemStack(Material.ENCHANTED_BOOK)));
        assertEquals(result, anvil(weapon("echo_saber"), null));
    }

    @Test
    void grindstoneCleansButDoesNotMergeWeapons() {
        assertEquals(result, grindstone(weapon("echo_saber"), null));
        assertNull(grindstone(weapon("echo_saber"), new ItemStack(Material.NETHERITE_SWORD)));
    }
}
