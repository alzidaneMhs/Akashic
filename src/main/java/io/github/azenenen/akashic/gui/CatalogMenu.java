package io.github.azenenen.akashic.gui;

import io.github.azenenen.akashic.core.Configuration;
import io.github.azenenen.akashic.core.Messages;
import io.github.azenenen.akashic.item.Binding;
import io.github.azenenen.akashic.item.Owners.Owner;
import io.github.azenenen.akashic.item.WeaponItems;
import io.github.azenenen.akashic.weapon.Category;
import io.github.azenenen.akashic.weapon.RecipeSpec;
import io.github.azenenen.akashic.weapon.Weapon;
import io.github.azenenen.akashic.weapon.WeaponType;
import java.time.Instant;
import java.time.LocalDate;
import java.time.ZoneId;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.HashMap;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.UUID;
import java.util.function.Consumer;
import net.kyori.adventure.text.Component;
import org.bukkit.Material;
import org.bukkit.entity.Player;
import org.bukkit.event.EventHandler;
import org.bukkit.event.Listener;
import org.bukkit.event.inventory.ClickType;
import org.bukkit.event.inventory.InventoryClickEvent;
import org.bukkit.event.inventory.InventoryDragEvent;
import org.bukkit.inventory.Inventory;
import org.bukkit.inventory.InventoryHolder;
import org.bukkit.inventory.ItemStack;
import org.bukkit.inventory.meta.ItemMeta;
import org.bukkit.inventory.meta.SkullMeta;
import org.bukkit.plugin.Plugin;

/** Shows the weapons of each category, the recipe of each one, and who owns what. */
public final class CatalogMenu implements Listener {

    private static final int COLUMNS = 9;
    private static final int SIZE = 54;
    /** The buttons for the categories and the owners are in the row below. */
    private static final int CONTENT = 45;
    private static final int OWNERS = 53;
    private static final int RECIPE_SIZE = 45;
    /** Upper left corner of the crafting grid. */
    private static final int GRID = 10;
    private static final int TABLE = 23;
    private static final int RESULT = 25;
    private static final int BACK = 36;
    private static final int TAKE = 44;

    private static final class Holder implements InventoryHolder {
        private final Map<Integer, Consumer<ClickType>> buttons = new HashMap<>();
        private Inventory inventory;

        @Override
        public Inventory getInventory() {
            return inventory;
        }
    }

    private final Plugin plugin;
    private final Configuration configuration;
    private final WeaponItems items;
    private final Binding binding;

    public CatalogMenu(Plugin plugin, Configuration configuration, WeaponItems items, Binding binding) {
        this.plugin = plugin;
        this.configuration = configuration;
        this.items = items;
        this.binding = binding;
    }

    public void open(Player player) {
        open(player, Category.CLOSE);
    }

    private void open(Player player, Category category) {
        Holder holder = new Holder();
        Map<Integer, ItemStack> icons = new HashMap<>();
        List<List<Weapon>> groups = Arrays.stream(WeaponType.values()).filter(type -> type.category() == category)
                .map(type -> configuration.catalog().all().stream().filter(weapon -> weapon.type() == type).toList())
                .toList();
        // Each type starts in a new row, unless there are too many weapons for that.
        boolean separate = groups.stream().mapToInt(group -> rows(group.size())).sum() <= CONTENT / COLUMNS;
        int slot = 0;
        for (List<Weapon> group : groups) {
            for (Weapon weapon : group) {
                if (slot < CONTENT) {
                    icons.put(slot, icon(player, weapon));
                    holder.buttons.put(slot++, click -> {
                        if (click.isRightClick()) {
                            take(player, weapon);
                        } else {
                            openRecipe(player, weapon);
                        }
                    });
                }
            }
            slot = separate ? rows(slot) * COLUMNS : slot;
        }
        navigation(player, holder, icons, category);
        show(player, holder, SIZE, text("menu.title"), icons);
    }

    private static int rows(int slots) {
        return (slots + COLUMNS - 1) / COLUMNS;
    }

    /** The lowest row. {@code null} stands for the list of owners. */
    private void navigation(Player player, Holder holder, Map<Integer, ItemStack> icons, Category shown) {
        for (int slot = CONTENT; slot < SIZE; slot++) {
            icons.put(slot, named(Material.BLACK_STAINED_GLASS_PANE, Component.empty()));
        }
        Map<Category, Material> buttons = Map.of(Category.CLOSE, Material.NETHERITE_SWORD, Category.RANGE,
                Material.BOW, Category.TRIDENT, Material.TRIDENT, Category.PICKAXE, Material.NETHERITE_PICKAXE);
        for (Category category : Category.values()) {
            int slot = CONTENT + category.ordinal();
            icons.put(slot, button(buttons.get(category),
                    text("menu.category-" + category.name().toLowerCase(Locale.ROOT)), category == shown));
            holder.buttons.put(slot, click -> open(player, category));
        }
        if (configuration.settings().ownership()) {
            icons.put(OWNERS, button(Material.PLAYER_HEAD, text("menu.owners"), shown == null));
            holder.buttons.put(OWNERS, click -> openOwners(player));
        }
    }

    private static ItemStack button(Material material, Component name, boolean selected) {
        ItemStack item = named(material, name);
        if (selected) {
            ItemMeta meta = item.getItemMeta();
            meta.setEnchantmentGlintOverride(true);
            item.setItemMeta(meta);
        }
        return item;
    }

    /** One head for every player who owns something. */
    public void openOwners(Player player) {
        Map<UUID, List<Weapon>> owners = new LinkedHashMap<>();
        for (Weapon weapon : configuration.catalog().all()) {
            Owner owner = binding.owner(weapon);
            if (owner != null) {
                owners.computeIfAbsent(owner.player(), id -> new ArrayList<>()).add(weapon);
            }
        }
        Holder holder = new Holder();
        Map<Integer, ItemStack> icons = new HashMap<>();
        for (Map.Entry<UUID, List<Weapon>> entry : owners.entrySet()) {
            if (icons.size() < CONTENT) {
                icons.put(icons.size(), head(entry.getKey(), entry.getValue()));
            }
        }
        if (icons.isEmpty()) {
            icons.put(CONTENT / 2, named(Material.PAPER, text("menu.no-owners")));
        }
        navigation(player, holder, icons, null);
        show(player, holder, SIZE, text("menu.owners-title"), icons);
    }

    private ItemStack head(UUID id, List<Weapon> weapons) {
        ItemStack head = named(Material.PLAYER_HEAD, text("menu.owner", "owner",
                binding.owner(weapons.getFirst()).name()));
        SkullMeta meta = (SkullMeta) head.getItemMeta();
        meta.setOwningPlayer(plugin.getServer().getOfflinePlayer(id));
        List<Component> lore = new ArrayList<>();
        for (Weapon weapon : weapons) {
            LocalDate since = LocalDate.ofInstant(Instant.ofEpochMilli(binding.owner(weapon).since()),
                    ZoneId.systemDefault());
            lore.add(Messages.upright(text("menu.owned-weapon", "weapon", WeaponItems.name(weapon), "since", since,
                    "type", text("type." + weapon.type().key()))));
        }
        meta.lore(lore);
        head.setItemMeta(meta);
        return head;
    }

    /** Shows the crafting grid of a weapon. */
    public void openRecipe(Player player, Weapon weapon) {
        Holder holder = new Holder();
        Map<Integer, ItemStack> icons = new HashMap<>();
        for (int slot = 0; slot < RECIPE_SIZE; slot++) {
            icons.put(slot, named(Material.BLACK_STAINED_GLASS_PANE, Component.empty()));
        }
        RecipeSpec recipe = configuration.settings().crafting() ? weapon.recipe() : null;
        for (int cell = 0; cell < 9; cell++) {
            int row = cell / 3;
            int column = cell % 3;
            Material material = recipe == null ? null : recipe.at(row, column);
            icons.put(GRID + row * COLUMNS + column, material == null ? null : new ItemStack(material));
        }
        Owner owner = binding.owner(weapon);
        icons.put(TABLE, recipe == null ? named(Material.BARRIER, text("menu.no-recipe"))
                : owner != null ? named(Material.BARRIER, status(player, weapon))
                : named(Material.CRAFTING_TABLE, text("menu.how-to-craft")));
        icons.put(RESULT, items.create(weapon));
        icons.put(BACK, named(Material.ARROW, text("menu.back")));
        holder.buttons.put(BACK, click -> open(player, weapon.type().category()));
        if (player.hasPermission("akashic.give")) {
            icons.put(TAKE, named(Material.CHEST, text("menu.take-copy-button")));
            holder.buttons.put(TAKE, click -> take(player, weapon));
        }
        show(player, holder, RECIPE_SIZE, text("menu.recipe-title", "weapon", WeaponItems.name(weapon)), icons);
    }

    private void take(Player player, Weapon weapon) {
        Component obstacle = player.hasPermission("akashic.give") ? binding.give(player, weapon) : null;
        if (obstacle != null) {
            player.sendMessage(obstacle);
        }
    }

    private static void show(Player player, Holder holder, int size, Component title, Map<Integer, ItemStack> icons) {
        holder.inventory = player.getServer().createInventory(holder, size, title);
        icons.forEach(holder.inventory::setItem);
        player.openInventory(holder.inventory);
    }

    private Component text(String key, Object... placeholders) {
        return configuration.messages().text(key, placeholders);
    }

    private static ItemStack named(Material material, Component name) {
        ItemStack item = new ItemStack(material);
        ItemMeta meta = item.getItemMeta();
        meta.displayName(Messages.upright(name));
        item.setItemMeta(meta);
        return item;
    }

    /** Whether the weapon can still be made. */
    private Component status(Player player, Weapon weapon) {
        Owner owner = binding.owner(weapon);
        return owner == null ? text("menu.available")
                : text(owner.player().equals(player.getUniqueId()) ? "menu.yours" : "menu.unavailable",
                        "owner", owner.name());
    }

    private ItemStack icon(Player player, Weapon weapon) {
        ItemStack icon = items.create(weapon);
        ItemMeta meta = icon.getItemMeta();
        List<Component> lore = new ArrayList<>(meta.lore());
        lore.add(Component.empty());
        if (binding.isBound(weapon)) {
            lore.add(Messages.upright(status(player, weapon)));
        }
        lore.add(Messages.upright(text("menu.recipe")));
        if (player.hasPermission("akashic.give")) {
            lore.add(Messages.upright(text("menu.take-copy")));
        }
        meta.lore(lore);
        icon.setItemMeta(meta);
        return icon;
    }

    @EventHandler
    public void onClick(InventoryClickEvent event) {
        if (!(event.getInventory().getHolder() instanceof Holder holder)) {
            return;
        }
        event.setCancelled(true);
        Consumer<ClickType> button = event.getClickedInventory() == event.getInventory()
                ? holder.buttons.get(event.getSlot()) : null;
        if (button != null && (event.getClick().isLeftClick() || event.getClick().isRightClick())) {
            Player player = (Player) event.getWhoClicked();
            // Another inventory must not be opened while this click is still being handled.
            plugin.getServer().getScheduler().runTask(plugin, () -> {
                if (player.isOnline() && player.getOpenInventory().getTopInventory().getHolder() == holder) {
                    button.accept(event.getClick());
                }
            });
        }
    }

    @EventHandler
    public void onDrag(InventoryDragEvent event) {
        if (event.getInventory().getHolder() instanceof Holder) {
            event.setCancelled(true);
        }
    }

    /** The menus stop being protected once the plugin is off, so nobody may keep one open. */
    public static void closeAll(Iterable<? extends Player> players) {
        for (Player player : players) {
            if (player.getOpenInventory().getTopInventory().getHolder() instanceof Holder) {
                player.closeInventory();
            }
        }
    }
}
