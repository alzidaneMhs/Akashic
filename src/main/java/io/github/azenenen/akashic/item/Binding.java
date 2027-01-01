package io.github.azenenen.akashic.item;

import io.github.azenenen.akashic.core.Configuration;
import io.github.azenenen.akashic.core.Messages;
import io.github.azenenen.akashic.core.Platform;
import io.github.azenenen.akashic.item.Owners.Owner;
import io.github.azenenen.akashic.weapon.Category;
import io.github.azenenen.akashic.weapon.Weapon;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Set;
import java.util.UUID;
import net.kyori.adventure.text.Component;
import org.bukkit.GameMode;
import org.bukkit.entity.Item;
import org.bukkit.entity.Player;
import org.bukkit.event.EventHandler;
import org.bukkit.event.EventPriority;
import org.bukkit.event.Listener;
import org.bukkit.event.block.CrafterCraftEvent;
import org.bukkit.event.entity.EntityPickupItemEvent;
import org.bukkit.event.entity.PlayerDeathEvent;
import org.bukkit.event.inventory.CraftItemEvent;
import org.bukkit.event.inventory.InventoryClickEvent;
import org.bukkit.event.inventory.InventoryType;
import org.bukkit.event.inventory.PrepareItemCraftEvent;
import org.bukkit.event.player.PlayerItemDamageEvent;
import org.bukkit.event.player.PlayerJoinEvent;
import org.bukkit.event.player.PlayerQuitEvent;
import org.bukkit.inventory.ItemStack;
import org.bukkit.inventory.PlayerInventory;
import org.bukkit.inventory.meta.Damageable;

/**
 * Close and range weapons exist once and belong to the player who made them. Nobody else can take, craft
 * or use them, wherever they are. Items without an owner, such as those from older versions, belong to the
 * first player who carries them and has room.
 */
public final class Binding implements Listener {

    private enum State {
        /** It is the player's. */
        OWN,
        /** It has no owner yet, and the player may have it. */
        FREE,
        /** The one real weapon of somebody else. */
        FOREIGN,
        /** Without an owner, but the player may not have it. */
        REFUSED,
        /** A copy that was replaced by a newer one, or whose owner gave it up. */
        WORTHLESS
    }

    private static final long HINT_NANOS = 2_000_000_000;

    private final Configuration configuration;
    private final Platform platform;
    private final WeaponItems items;
    private final Owners owners;
    private final Map<UUID, Long> hinted = new HashMap<>();
    private final Map<UUID, Long> recalled = new HashMap<>();

    public Binding(Configuration configuration, Platform platform, WeaponItems items, Owners owners) {
        this.configuration = configuration;
        this.platform = platform;
        this.items = items;
        this.owners = owners;
    }

    /** Whether there is only one of this weapon. */
    public boolean isBound(Weapon weapon) {
        return configuration.settings().ownership() && weapon.type().category().owned();
    }

    /** These may carry everything, and what they carry gets no owner. */
    private static boolean isExempt(Player player) {
        return player.getGameMode() == GameMode.CREATIVE || player.getGameMode() == GameMode.SPECTATOR
                || player.hasPermission("akashic.bypass.limit");
    }

    /** The owner, or {@code null} if anybody could still make this weapon. */
    public Owner owner(Weapon weapon) {
        return isBound(weapon) ? owners.of(weapon.key()) : null;
    }

    private Weapon bound(ItemStack item) {
        Weapon weapon = items.weapon(item);
        return weapon != null && isBound(weapon) ? weapon : null;
    }

    /** What a player owns of a category, no matter where the items are. */
    public List<Weapon> owned(UUID player, Category category) {
        return configuration.catalog().all().stream().filter(weapon -> weapon.type().category() == category)
                .filter(weapon -> owner(weapon) != null && owner(weapon).player().equals(player)).toList();
    }

    private int limit(Weapon weapon) {
        return configuration.settings().ownedPerCategory().get(weapon.type().category());
    }

    private boolean hasRoom(Player player, Weapon weapon) {
        return isExempt(player)
                || owned(player.getUniqueId(), weapon.type().category()).size() < limit(weapon);
    }

    /** Whether the player may use the weapon in the hand. */
    public boolean mayUse(Player player, Weapon weapon) {
        Owner owner = owner(weapon);
        return owner == null || owner.player().equals(player.getUniqueId()) || isExempt(player);
    }

    /** Why the player cannot become the owner, or {@code null}. */
    private Component obstacle(Player player, Weapon weapon) {
        if (!isBound(weapon)) {
            return null;
        }
        Owner owner = owner(weapon);
        if (owner != null) {
            return owner.player().equals(player.getUniqueId()) ? text("ownership.yours-already", weapon)
                    : text("ownership.taken", weapon, "owner", owner.name());
        }
        if (hasRoom(player, weapon)) {
            return null;
        }
        List<Weapon> owned = owned(player.getUniqueId(), weapon.type().category());
        return text("ownership.limit", weapon, "limit", limit(weapon),
                "owned", owned.isEmpty() ? Component.text("-") : WeaponItems.name(owned.getFirst()));
    }

    private Component text(String key, Weapon weapon, Object... more) {
        Messages messages = configuration.messages();
        List<Object> placeholders = new ArrayList<>(List.of(more));
        placeholders.addAll(List.of("weapon", WeaponItems.name(weapon), "category", messages.text(
                "category." + weapon.type().category().name().toLowerCase(Locale.ROOT))));
        return messages.prefixed(key, placeholders.toArray());
    }

    private State state(Player player, ItemStack item, Weapon weapon) {
        Owner owner = owners.of(weapon.key());
        UUID serial = WeaponItems.serial(item);
        if (serial == null) {
            boolean fresh = owner != null && !owner.marked() && owner.player().equals(player.getUniqueId());
            return fresh || obstacle(player, weapon) == null ? State.FREE : State.REFUSED;
        }
        if (owner == null && !owners.isReleased(weapon.key())) {
            owner = owners.restore(weapon.key(), WeaponItems.owner(item), WeaponItems.ownerName(item), serial);
        }
        if (owner == null || !serial.equals(owner.serial())) {
            return State.WORTHLESS;
        }
        return owner.player().equals(player.getUniqueId()) ? State.OWN : State.FOREIGN;
    }

    private Component refusal(Player player, Weapon weapon) {
        Component reason = obstacle(player, weapon);
        return reason != null ? reason : text("ownership.worthless", weapon);
    }

    /** The server tries to pick up items all the time, so this is not in the chat and not always shown. */
    private void hint(Player player, Component text) {
        long now = System.nanoTime();
        Long last = hinted.get(player.getUniqueId());
        if (last == null || now - last > HINT_NANOS) {
            hinted.put(player.getUniqueId(), now);
            platform.hint(player, text);
        }
    }

    // ------------------------------------------------------------ getting weapons

    /**
     * Makes the player the owner before the crafted item has arrived.
     *
     * @return takes it back, for a click that had no effect
     */
    public Runnable claimCrafted(Player player, Weapon weapon) {
        if (!isBound(weapon)) {
            return () -> { };
        }
        Owner owner = owners.claim(weapon.key(), player.getUniqueId(), player.getName());
        return () -> {
            if (owners.of(weapon.key()) == owner) {
                owners.undo(weapon.key());
            }
        };
    }

    /**
     * Hands out a new weapon. What does not fit into the inventory falls to the ground.
     *
     * @return why that is not possible, or {@code null}
     */
    public Component give(Player player, Weapon weapon) {
        ItemStack item = items.create(weapon);
        if (isBound(weapon) && !isExempt(player)) {
            Component obstacle = obstacle(player, weapon);
            if (obstacle != null) {
                return obstacle;
            }
            item = mark(owners.claim(weapon.key(), player.getUniqueId(), player.getName()), item);
        }
        for (ItemStack left : player.getInventory().addItem(item).values()) {
            player.getWorld().dropItem(player.getLocation(), left).setOwner(player.getUniqueId());
        }
        return null;
    }

    private ItemStack mark(Owner owner, ItemStack item) {
        ItemStack marked = items.mark(item, owner.player(), owner.name(), owner.serial());
        owners.seen(owner, marked);
        return marked;
    }

    @EventHandler(priority = EventPriority.HIGHEST)
    public void onPrepare(PrepareItemCraftEvent event) {
        Weapon weapon = bound(event.getInventory().getResult());
        if (weapon != null && event.getView().getPlayer() instanceof Player player) {
            Component obstacle = obstacle(player, weapon);
            if (obstacle != null) {
                event.getInventory().setResult(null);
                hint(player, obstacle);
            }
        }
    }

    /** A crafter has no player who could become the owner. */
    @EventHandler(priority = EventPriority.HIGH, ignoreCancelled = true)
    public void onCrafter(CrafterCraftEvent event) {
        if (bound(event.getResult()) != null) {
            event.setCancelled(true);
        }
    }

    /** Crafting, and taking out of chests, anvils and everything else that is open. */
    @EventHandler(priority = EventPriority.HIGH, ignoreCancelled = true)
    public void onClick(InventoryClickEvent event) {
        if (!(event.getWhoClicked() instanceof Player player)
                || event.getClickedInventory() == null || event.getClickedInventory() instanceof PlayerInventory) {
            return;
        }
        if (event instanceof CraftItemEvent craft) {
            Weapon crafted = bound(craft.getRecipe().getResult());
            Component obstacle = crafted == null ? null : obstacle(player, crafted);
            if (obstacle != null) {
                event.setCancelled(true);
                player.sendMessage(obstacle);
            }
            return;
        }
        ItemStack item = event.getCurrentItem();
        Weapon weapon = bound(item);
        if (weapon == null || isExempt(player)) {
            return;
        }
        State state = state(player, item, weapon);
        if (state != State.OWN && state != State.FREE) {
            event.setCancelled(true);
            player.sendMessage(refusal(player, weapon));
            if (state == State.WORTHLESS) {
                event.setCurrentItem(null);
            }
        } else if (state == State.OWN && event.getClickedInventory().getType() == InventoryType.GRINDSTONE) {
            // Otherwise hiding it at once and recalling it would bring its enchantments back.
            owners.seen(owners.of(weapon.key()), item);
        }
    }

    @EventHandler(priority = EventPriority.HIGH, ignoreCancelled = true)
    public void onPickup(EntityPickupItemEvent event) {
        ItemStack item = event.getItem().getItemStack();
        Weapon weapon = bound(item);
        if (weapon == null) {
            return;
        }
        if (!(event.getEntity() instanceof Player player)) {
            event.setCancelled(true);
            return;
        }
        if (isExempt(player)) {
            return;
        }
        State state = state(player, item, weapon);
        if (state != State.OWN && state != State.FREE) {
            event.setCancelled(true);
            hint(player, refusal(player, weapon));
            if (state == State.WORTHLESS) {
                event.getItem().remove();
            }
        }
    }

    // ------------------------------------------------------------ keeping weapons

    /** Finds out about every weapon in the inventory, however it got there. */
    public void check(Player player) {
        PlayerInventory inventory = player.getInventory();
        Set<String> found = new HashSet<>();
        int held = inventory.getHeldItemSlot();
        // The one in the hand first: of several without an owner, it is the one the player wants.
        for (int i = -1; i < inventory.getSize(); i++) {
            int slot = i < 0 ? held : i;
            ItemStack item = i == held ? null : inventory.getItem(slot);
            ItemStack kept = settle(player, items.renew(item), found);
            if (kept != item) {
                inventory.setItem(slot, kept);
            }
        }
        ItemStack cursor = player.getItemOnCursor();
        ItemStack kept = settle(player, items.renew(cursor), found);
        if (kept != cursor) {
            player.setItemOnCursor(kept);
        }
        handOver(player);
    }

    /** @return the same item if nothing changes, or what replaces it */
    private ItemStack settle(Player player, ItemStack item, Set<String> found) {
        Weapon weapon = bound(item);
        if (weapon == null) {
            return item;
        }
        Owner owner = owners.of(weapon.key());
        if (isExempt(player) && !(owner != null && !owner.marked() && owner.player().equals(player.getUniqueId()))) {
            return item;
        }
        switch (state(player, item, weapon)) {
            case OWN -> {
                if (found.add(weapon.key())) {
                    owners.seen(owners.of(weapon.key()), item);
                    return item;
                }
                player.sendMessage(text("ownership.worthless", weapon));
            }
            case FREE -> {
                if (owner == null) {
                    owner = owners.claim(weapon.key(), player.getUniqueId(), player.getName());
                    player.sendMessage(text("ownership.bound", weapon));
                }
                found.add(weapon.key());
                return mark(owner, item);
            }
            case FOREIGN -> {
                player.sendMessage(text("ownership.returned-to-owner", weapon, "owner", owners.of(weapon.key()).name()));
                owners.callBack(owners.of(weapon.key()), item);
            }
            case WORTHLESS -> player.sendMessage(text("ownership.worthless", weapon));
            case REFUSED -> {
                player.sendMessage(refusal(player, weapon));
                player.sendMessage(text("ownership.dropped", weapon));
                Item dropped = player.getWorld().dropItem(player.getLocation(), item);
                dropped.setPickupDelay(40);
            }
        }
        return null;
    }

    /** Weapons on their way back wait until there is a free slot. */
    private void handOver(Player player) {
        for (Weapon weapon : configuration.catalog().all()) {
            Owner owner = owner(weapon);
            if (owner == null || !owner.waiting() || !owner.player().equals(player.getUniqueId())) {
                continue;
            }
            int slot = player.getInventory().firstEmpty();
            if (slot < 0) {
                hint(player, text("ownership.no-space", weapon));
                return;
            }
            ItemStack item = items.mark(owner.item() == null ? items.create(weapon) : owner.item(), owner.player(),
                    owner.name(), owner.serial());
            player.getInventory().setItem(slot, item);
            owners.handedOver(owner, item);
            player.sendMessage(text("ownership.back", weapon));
        }
    }

    /** Brings the weapons of a player back that are not in the inventory. Tells the player what happened. */
    public void recall(Player player) {
        Messages messages = configuration.messages();
        Set<String> carried = new HashSet<>();
        for (ItemStack item : player.getInventory().getContents()) {
            carried.add(WeaponItems.key(item));
        }
        carried.add(WeaponItems.key(player.getItemOnCursor()));
        List<Weapon> missing = configuration.catalog().all().stream().filter(weapon -> owner(weapon) != null
                && owner(weapon).player().equals(player.getUniqueId()) && !carried.contains(weapon.key())).toList();
        if (missing.isEmpty()) {
            player.sendMessage(messages.prefixed("ownership.nothing-to-recall"));
            return;
        }
        long now = System.nanoTime();
        Long last = recalled.get(player.getUniqueId());
        double left = last == null ? 0 : configuration.settings().recallCooldown() - (now - last) / 1e9;
        if (left > 0) {
            player.sendMessage(messages.prefixed("ownership.recall-cooldown", "seconds", Messages.number(left)));
            return;
        }
        recalled.put(player.getUniqueId(), now);
        missing.forEach(weapon -> owners.callBack(owner(weapon), null));
        handOver(player);
    }

    /** Lets a weapon go. Items of it that still exist fall apart. */
    public void release(Weapon weapon) {
        owners.release(weapon.key());
    }

    /** Players keep their own weapons when they die. Early, before a plugin puts everything into a grave. */
    @EventHandler(priority = EventPriority.LOWEST, ignoreCancelled = true)
    public void onDeath(PlayerDeathEvent event) {
        if (!configuration.settings().keepOnDeath() || event.getKeepInventory()) {
            return;
        }
        for (ItemStack item : new ArrayList<>(event.getDrops())) {
            Weapon weapon = bound(item);
            if (weapon != null && state(event.getEntity(), item, weapon) == State.OWN) {
                event.getDrops().remove(item);
                event.getItemsToKeep().add(item);
            }
        }
    }

    /** Nobody could make a broken weapon again, so the last bit of durability stays. */
    @EventHandler(priority = EventPriority.HIGHEST, ignoreCancelled = true)
    public void onWear(PlayerItemDamageEvent event) {
        if (bound(event.getItem()) != null && event.getItem().getItemMeta() instanceof Damageable meta
                && meta.getDamage() + event.getDamage() >= event.getItem().getType().getMaxDurability()) {
            event.setCancelled(true);
            hint(event.getPlayer(), configuration.messages().text("ownership.worn-out"));
        }
    }

    @EventHandler
    public void onJoin(PlayerJoinEvent event) {
        owners.rename(event.getPlayer().getUniqueId(), event.getPlayer().getName());
    }

    @EventHandler
    public void onQuit(PlayerQuitEvent event) {
        if (!event.getPlayer().isDead()) {
            check(event.getPlayer());
        }
        owners.saveIfChanged();
        hinted.remove(event.getPlayer().getUniqueId());
    }
}
