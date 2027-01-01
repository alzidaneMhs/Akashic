package io.github.azenenen.akashic.item;

import io.github.azenenen.akashic.core.Configuration;
import io.github.azenenen.akashic.core.Platform;
import io.github.azenenen.akashic.weapon.Weapon;
import org.bukkit.GameMode;
import org.bukkit.entity.HumanEntity;
import org.bukkit.entity.Player;
import org.bukkit.event.Cancellable;
import org.bukkit.event.EventHandler;
import org.bukkit.event.EventPriority;
import org.bukkit.event.Listener;
import org.bukkit.event.entity.ItemSpawnEvent;
import org.bukkit.event.entity.PlayerDeathEvent;
import org.bukkit.event.inventory.ClickType;
import org.bukkit.event.inventory.InventoryClickEvent;
import org.bukkit.event.inventory.InventoryDragEvent;
import org.bukkit.event.player.PlayerArmorStandManipulateEvent;
import org.bukkit.event.player.PlayerInteractAtEntityEvent;
import org.bukkit.event.player.PlayerInteractEntityEvent;
import org.bukkit.event.player.PlayerInteractEvent;
import org.bukkit.event.player.PlayerItemHeldEvent;
import org.bukkit.event.player.PlayerQuitEvent;
import org.bukkit.event.player.PlayerSwapHandItemsEvent;
import org.bukkit.inventory.EquipmentSlot;
import org.bukkit.inventory.ItemStack;
import org.bukkit.inventory.PlayerInventory;

/**
 * Puts the second blade of a pair into the left hand.
 *
 * <p>Only the right blade is a weapon that somebody crafts and owns. The left one is its shadow: it is there while the
 * player holds the right one, cannot be taken out of the hand, and falls apart anywhere else. So nobody can lose half
 * of a pair, and a copy of the left blade is worth nothing. It never takes the place of another item.
 */
public final class PairedBlades implements Listener {

    private static final int LEFT_HAND = 40;

    private final Configuration configuration;
    private final Platform platform;
    private final WeaponItems items;
    private final Binding binding;

    public PairedBlades(Configuration configuration, Platform platform, WeaponItems items, Binding binding) {
        this.configuration = configuration;
        this.platform = platform;
        this.items = items;
        this.binding = binding;
    }

    private static boolean isLeft(ItemStack item) {
        return WeaponItems.pairOf(item) != null;
    }

    private static boolean holdsLeft(HumanEntity player) {
        return isLeft(player.getInventory().getItemInOffHand());
    }

    /** Shows or takes away the left blade. Must be called in every tick, whatever else has changed the hands. */
    public void check(Player player) {
        PlayerInventory inventory = player.getInventory();
        ItemStack left = inventory.getItemInOffHand();
        String shown = WeaponItems.pairOf(left);
        Weapon pair = items.weapon(inventory.getItemInMainHand());
        if (pair != null && (!pair.pair() || player.getGameMode() == GameMode.SPECTATOR
                || !binding.mayUse(player, pair))) {
            pair = null;
        }
        if (shown != null && (pair == null || !shown.equals(pair.key()))) {
            inventory.setItemInOffHand(null);
            shown = null;
            left = null;
        }
        if (pair != null && shown == null && (left == null || left.isEmpty())) {
            inventory.setItemInOffHand(items.createLeft(pair));
        }
    }

    /** Removes left blades from every other place a player has. Nobody can put one there, but other plugins might. */
    public void sweep(Player player) {
        PlayerInventory inventory = player.getInventory();
        for (int slot = 0; slot < inventory.getSize(); slot++) {
            if (slot != LEFT_HAND && isLeft(inventory.getItem(slot))) {
                inventory.setItem(slot, null);
            }
        }
        if (isLeft(player.getItemOnCursor())) {
            player.setItemOnCursor(null);
        }
    }

    private static void takeAway(Player player) {
        if (holdsLeft(player)) {
            player.getInventory().setItemInOffHand(null);
        }
    }

    /** When the plugin is turned off. */
    public void clear(Iterable<? extends Player> players) {
        players.forEach(PairedBlades::takeAway);
    }

    private void refuse(Cancellable event, HumanEntity who) {
        event.setCancelled(true);
        if (who instanceof Player player) {
            platform.hint(player, configuration.messages().text("pair.fixed"));
        }
    }

    /** Somebody who keeps a shield or totem there should know why there is only one blade. */
    @EventHandler(priority = EventPriority.MONITOR, ignoreCancelled = true)
    public void onHold(PlayerItemHeldEvent event) {
        Player player = event.getPlayer();
        Weapon weapon = items.weapon(player.getInventory().getItem(event.getNewSlot()));
        ItemStack left = player.getInventory().getItemInOffHand();
        if (weapon != null && weapon.pair() && !left.isEmpty() && !isLeft(left)) {
            platform.hint(player, configuration.messages().text("pair.hand-full"));
        }
    }

    // ------------------------------------------------------------ the left blade stays where it is

    /** Also receives the clicks in creative mode, which may put a copy of any item anywhere. */
    @EventHandler(priority = EventPriority.LOWEST, ignoreCancelled = true)
    public void onClick(InventoryClickEvent event) {
        HumanEntity player = event.getWhoClicked();
        if (isLeft(event.getCurrentItem())) {
            refuse(event, player);
            if (!(event.getClickedInventory() instanceof PlayerInventory) || event.getSlot() != LEFT_HAND) {
                event.setCurrentItem(null);
            }
        } else if (isLeft(event.getCursor()) || event.getClick() == ClickType.SWAP_OFFHAND && holdsLeft(player)) {
            refuse(event, player);
        }
    }

    @EventHandler(priority = EventPriority.LOWEST, ignoreCancelled = true)
    public void onDrag(InventoryDragEvent event) {
        if (isLeft(event.getOldCursor())) {
            refuse(event, event.getWhoClicked());
        }
    }

    /** After the other plugins: some of them, like BurPath, use a skill with this key and then cancel it themselves. */
    @EventHandler(priority = EventPriority.HIGHEST, ignoreCancelled = true)
    public void onSwap(PlayerSwapHandItemsEvent event) {
        if (holdsLeft(event.getPlayer())) {
            refuse(event, event.getPlayer());
        }
    }

    /** Whoever drops it. Cancelling the drop itself would put it into the inventory. */
    @EventHandler(priority = EventPriority.LOWEST)
    public void onSpawn(ItemSpawnEvent event) {
        if (isLeft(event.getEntity().getItemStack())) {
            event.setCancelled(true);
        }
    }

    /** Early, before a plugin puts everything into a grave. */
    @EventHandler(priority = EventPriority.LOWEST)
    public void onDeath(PlayerDeathEvent event) {
        event.getDrops().removeIf(PairedBlades::isLeft);
        takeAway(event.getEntity());
    }

    /** Early, so that it is not saved with the player. */
    @EventHandler(priority = EventPriority.LOWEST)
    public void onQuit(PlayerQuitEvent event) {
        takeAway(event.getPlayer());
    }

    /** Shelves and decorated pots accept any item. */
    @EventHandler(priority = EventPriority.LOWEST)
    public void onUse(PlayerInteractEvent event) {
        keep(event, event.getHand(), event.getPlayer());
    }

    /** Item frames and allays. */
    @EventHandler(priority = EventPriority.LOWEST)
    public void onUse(PlayerInteractEntityEvent event) {
        keep(event, event.getHand(), event.getPlayer());
    }

    @EventHandler(priority = EventPriority.LOWEST)
    public void onUse(PlayerInteractAtEntityEvent event) {
        keep(event, event.getHand(), event.getPlayer());
    }

    @EventHandler(priority = EventPriority.LOWEST)
    public void onUse(PlayerArmorStandManipulateEvent event) {
        keep(event, event.getHand(), event.getPlayer());
    }

    private static void keep(Cancellable event, EquipmentSlot hand, Player player) {
        if (hand == EquipmentSlot.OFF_HAND && holdsLeft(player)) {
            event.setCancelled(true);
        }
    }
}
