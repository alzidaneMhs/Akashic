package io.github.azenenen.akashic.gui;

import io.github.azenenen.akashic.core.Configuration;
import io.github.azenenen.akashic.core.Messages;
import io.github.azenenen.akashic.gui.MenuDesign.Background;
import io.github.azenenen.akashic.gui.MenuDesign.Light;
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
import org.bukkit.inventory.ItemFlag;
import org.bukkit.inventory.ItemStack;
import org.bukkit.inventory.meta.ItemMeta;
import org.bukkit.inventory.meta.SkullMeta;
import org.bukkit.plugin.Plugin;

/**
 * Shows the weapons of each category, the recipe of each one, and who owns what. {@link MenuDesign} draws what is behind
 * the items.
 */
public final class CatalogMenu implements Listener {

    private static final int SIZE = 54;
    /** The buttons for the categories and the owners are in the row below. */
    private static final int CONTENT = MenuRows.ROWS * MenuRows.COLUMNS;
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
        MenuDesign design = new MenuDesign(Background.CATALOG);
        List<List<Weapon>> groups = Arrays.stream(WeaponType.values()).filter(type -> type.category() == category)
                .map(type -> configuration.catalog().all().stream().filter(weapon -> weapon.type() == type).toList())
                .filter(group -> !group.isEmpty()).toList();
        List<Integer> starts = MenuRows.starts(groups.stream().map(List::size).toList());
        for (int i = 0; i < groups.size(); i++) {
            int slot = starts.get(i);
            for (Weapon weapon : groups.get(i)) {
                if (slot < CONTENT) {
                    icons.put(slot, icon(player, weapon));
                    design.light(slot, light(player, weapon));
                    holder.buttons.put(slot++, click -> {
                        if (click.isRightClick()) {
                            take(player, weapon);
                        } else {
                            openRecipe(player, weapon);
                        }
                    });
                }
            }
        }
        navigation(player, holder, icons, design, category);
        show(player, holder, SIZE, design.title(text("menu.title")), icons);
    }

    /** The lowest row. {@code null} stands for the list of owners. */
    private void navigation(Player player, Holder holder, Map<Integer, ItemStack> icons, MenuDesign design,
                            Category shown) {
        Map<Category, Material> buttons = Map.of(Category.CLOSE, Material.NETHERITE_SWORD, Category.RANGE,
                Material.BOW, Category.TRIDENT, Material.TRIDENT, Category.PICKAXE, Material.NETHERITE_PICKAXE);
        for (Category category : Category.values()) {
            int slot = CONTENT + category.ordinal();
            String name = category.name().toLowerCase(Locale.ROOT);
            icons.put(slot, named(buttons.get(category), text("menu.category-" + name), name));
            design.light(slot, category == shown ? Light.SELECTED : Light.BUTTON);
            holder.buttons.put(slot, click -> open(player, category));
        }
        if (configuration.settings().ownership()) {
            icons.put(OWNERS, named(Material.PLAYER_HEAD, text("menu.owners"), "owners"));
            design.light(OWNERS, shown == null ? Light.SELECTED : Light.BUTTON);
            holder.buttons.put(OWNERS, click -> openOwners(player));
        }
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
        MenuDesign design = new MenuDesign(Background.CATALOG);
        for (Map.Entry<UUID, List<Weapon>> entry : owners.entrySet()) {
            int slot = icons.size();
            if (slot < CONTENT) {
                icons.put(slot, head(entry.getKey(), entry.getValue()));
                design.light(slot, entry.getKey().equals(player.getUniqueId()) ? Light.MINE : Light.FREE);
            }
        }
        if (icons.isEmpty()) {
            icons.put(CONTENT / 2, named(Material.PAPER, text("menu.no-owners"), "nobody"));
            design.light(CONTENT / 2, Light.FREE);
        }
        navigation(player, holder, icons, design, null);
        show(player, holder, SIZE, design.title(text("menu.owners-title")), icons);
    }

    private ItemStack head(UUID id, List<Weapon> weapons) {
        ItemStack head = named(Material.PLAYER_HEAD, text("menu.owner", "owner",
                binding.owner(weapons.getFirst()).name()), null);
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
        MenuDesign design = new MenuDesign(Background.RECIPE);
        RecipeSpec recipe = configuration.settings().crafting() ? weapon.recipe() : null;
        for (int cell = 0; cell < 9; cell++) {
            int row = cell / 3;
            int column = cell % 3;
            Material material = recipe == null ? null : recipe.at(row, column);
            if (material != null) {
                ItemStack ingredient = new ItemStack(material);
                items.decorate(ingredient, null);
                icons.put(GRID + row * MenuRows.COLUMNS + column, ingredient);
            }
        }
        Owner owner = binding.owner(weapon);
        icons.put(TABLE, recipe == null ? named(Material.BARRIER, text("menu.no-recipe"), "locked")
                : owner != null ? named(Material.BARRIER, status(player, weapon), "locked")
                : named(Material.CRAFTING_TABLE, text("menu.how-to-craft"), "craft"));
        design.light(TABLE, recipe == null ? Light.TAKEN : owner == null ? Light.BUTTON : light(player, weapon));
        ItemStack result = items.create(weapon);
        items.decorate(result, "large/" + weapon.key());
        icons.put(RESULT, result);
        icons.put(BACK, named(Material.ARROW, text("menu.back"), "back"));
        design.light(BACK, Light.BUTTON);
        holder.buttons.put(BACK, click -> open(player, weapon.type().category()));
        if (player.hasPermission("akashic.give")) {
            icons.put(TAKE, named(Material.CHEST, text("menu.take-copy-button"), "take"));
            design.light(TAKE, Light.BUTTON);
            holder.buttons.put(TAKE, click -> take(player, weapon));
        }
        show(player, holder, RECIPE_SIZE,
                design.title(text("menu.recipe-title", "weapon", WeaponItems.name(weapon))), icons);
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

    /** @param picture one of the buttons in the resource pack, or {@code null} for the item itself */
    private ItemStack named(Material material, Component name, String picture) {
        ItemStack item = new ItemStack(material);
        ItemMeta meta = item.getItemMeta();
        meta.displayName(Messages.upright(name));
        // Otherwise the sword of a button would show its damage.
        meta.addItemFlags(ItemFlag.HIDE_ATTRIBUTES);
        item.setItemMeta(meta);
        items.decorate(item, picture == null ? null : "menu/" + picture);
        return item;
    }

    private Light light(Player player, Weapon weapon) {
        Owner owner = binding.owner(weapon);
        return owner == null ? Light.FREE
                : owner.player().equals(player.getUniqueId()) ? Light.MINE : Light.TAKEN;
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
        items.decorate(icon, null);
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
