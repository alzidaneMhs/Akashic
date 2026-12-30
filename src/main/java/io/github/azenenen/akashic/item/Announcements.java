package io.github.azenenen.akashic.item;

import io.github.azenenen.akashic.ability.Effects;
import io.github.azenenen.akashic.core.Configuration;
import io.github.azenenen.akashic.core.Platform;
import io.github.azenenen.akashic.weapon.Weapon;
import java.util.Arrays;
import java.util.Objects;
import net.kyori.adventure.text.Component;
import org.bukkit.NamespacedKey;
import org.bukkit.Registry;
import org.bukkit.SoundCategory;
import org.bukkit.entity.Player;
import org.bukkit.event.EventHandler;
import org.bukkit.event.EventPriority;
import org.bukkit.event.Listener;
import org.bukkit.event.inventory.CraftItemEvent;
import org.bukkit.inventory.ItemStack;
import org.bukkit.plugin.Plugin;

/** Gives a crafted weapon to its maker and tells everybody. */
public final class Announcements implements Listener {

    private final Plugin plugin;
    private final Platform platform;
    private final Configuration configuration;
    private final Effects effects;
    private final Titles titles;
    private final Binding binding;

    public Announcements(Plugin plugin, Platform platform, Configuration configuration, Effects effects,
                         Titles titles, Binding binding) {
        this.plugin = plugin;
        this.platform = platform;
        this.configuration = configuration;
        this.effects = effects;
        this.titles = titles;
        this.binding = binding;
    }

    @EventHandler(priority = EventPriority.MONITOR, ignoreCancelled = true)
    public void onCraft(CraftItemEvent event) {
        ItemStack result = event.getRecipe().getResult();
        Weapon weapon = configuration.catalog().find(WeaponItems.key(result));
        if (weapon == null || !(event.getWhoClicked() instanceof Player player)) {
            return;
        }
        // Right now, because somebody else could craft the same weapon in this very moment.
        Runnable undo = binding.claimCrafted(player, weapon);
        int before = amount(event.getInventory().getMatrix());
        // A click can also do nothing, with a full inventory for example. Then the ingredients are still there.
        plugin.getServer().getScheduler().runTask(plugin, () -> {
            if (amount(event.getInventory().getMatrix()) >= before) {
                undo.run();
                return;
            }
            if (player.isOnline() && !player.isDead()) {
                binding.check(player);
            }
            if (configuration.settings().announced().contains(weapon.type())) {
                announce(player, weapon, result);
            }
        });
    }

    private static int amount(ItemStack[] items) {
        return Arrays.stream(items).filter(Objects::nonNull).mapToInt(ItemStack::getAmount).sum();
    }

    private void announce(Player player, Weapon weapon, ItemStack item) {
        if (player.isOnline()) {
            titles.check(player);
        }
        boolean titled = configuration.settings().titles() && weapon.title() != null;
        Component text = configuration.messages().text(titled ? "announcement.crafted-title" : "announcement.crafted",
                "player", player.getName(), "weapon", platform.withTooltip(WeaponItems.name(weapon), item),
                "title", titled ? Titles.title(weapon) : Component.empty());
        broadcast(text);
        String id = configuration.settings().announceSound();
        NamespacedKey sound = id.isEmpty() ? null : NamespacedKey.fromString(id);
        if (sound != null && Registry.SOUNDS.get(sound) != null) {
            for (Player other : plugin.getServer().getOnlinePlayers()) {
                other.playSound(other.getLocation(), sound.toString(), SoundCategory.PLAYERS, 0.7f, 1);
            }
        }
        effects.celebrate(weapon, player);
    }

    private void broadcast(Component text) {
        plugin.getServer().getConsoleSender().sendMessage(text);
        plugin.getServer().getOnlinePlayers().forEach(player -> player.sendMessage(text));
    }

    /** Somebody gave a weapon up, so it can be crafted again. */
    public void released(Weapon weapon) {
        if (configuration.settings().announced().contains(weapon.type())) {
            broadcast(configuration.messages().text("announcement.released", "weapon", WeaponItems.name(weapon)));
        }
    }
}
