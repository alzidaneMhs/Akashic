package io.github.azenenen.akashic.item;

import org.bukkit.block.Container;
import org.bukkit.event.EventHandler;
import org.bukkit.event.EventPriority;
import org.bukkit.event.Listener;
import org.bukkit.event.block.CrafterCraftEvent;
import org.bukkit.event.inventory.PrepareAnvilEvent;
import org.bukkit.event.inventory.PrepareGrindstoneEvent;
import org.bukkit.event.inventory.PrepareItemCraftEvent;
import org.bukkit.inventory.ItemStack;

/** Keeps weapons from being used up as if they were ordinary swords, bows and pickaxes. */
public final class WeaponProtection implements Listener {

    @EventHandler(priority = EventPriority.HIGH)
    public void onCraft(PrepareItemCraftEvent event) {
        if (containsWeapon(event.getInventory().getMatrix())) {
            event.getInventory().setResult(null);
        }
    }

    @EventHandler(priority = EventPriority.HIGH, ignoreCancelled = true)
    public void onCrafter(CrafterCraftEvent event) {
        if (event.getBlock().getState(false) instanceof Container crafter
                && containsWeapon(crafter.getInventory().getContents())) {
            event.setCancelled(true);
        }
    }

    /** Runs after BurEnchant. Combining two of the same weapon is allowed; books are not weapons. */
    @EventHandler(priority = EventPriority.HIGHEST)
    public void onAnvil(PrepareAnvilEvent event) {
        String second = WeaponItems.key(event.getInventory().getSecondItem());
        if (second != null && !second.equals(WeaponItems.key(event.getInventory().getFirstItem()))) {
            event.setResult(null);
        }
    }

    @EventHandler(priority = EventPriority.HIGHEST)
    public void onGrindstone(PrepareGrindstoneEvent event) {
        ItemStack upper = event.getInventory().getUpperItem();
        ItemStack lower = event.getInventory().getLowerItem();
        if (upper != null && lower != null && containsWeapon(upper, lower)) {
            event.setResult(null);
        }
    }

    private static boolean containsWeapon(ItemStack... items) {
        for (ItemStack item : items) {
            if (WeaponItems.key(item) != null) {
                return true;
            }
        }
        return false;
    }
}
