package io.github.azenenen.akashic.item;

import io.github.azenenen.akashic.core.Configuration;
import io.github.azenenen.akashic.core.Platform;
import io.github.azenenen.akashic.weapon.RecipeSpec;
import io.github.azenenen.akashic.weapon.Weapon;
import java.util.ArrayList;
import java.util.List;
import org.bukkit.NamespacedKey;
import org.bukkit.Server;
import org.bukkit.entity.Player;
import org.bukkit.event.EventHandler;
import org.bukkit.event.Listener;
import org.bukkit.event.player.PlayerJoinEvent;
import org.bukkit.inventory.ShapedRecipe;

/** Registers the crafting recipes and shows them in the recipe book. */
public final class Recipes implements Listener {

    private final Server server;
    private final Platform platform;
    private final Configuration configuration;
    private final WeaponItems items;
    private final List<NamespacedKey> registered = new ArrayList<>();

    public Recipes(Server server, Platform platform, Configuration configuration, WeaponItems items) {
        this.server = server;
        this.platform = platform;
        this.configuration = configuration;
        this.items = items;
    }

    /** Replaces the recipes of an earlier call. */
    public void update() {
        clear();
        if (configuration.settings().crafting()) {
            for (Weapon weapon : configuration.catalog().all()) {
                RecipeSpec spec = weapon.recipe();
                if (spec != null) {
                    ShapedRecipe recipe = new ShapedRecipe(weapon.id(), items.create(weapon));
                    recipe.shape(spec.shape().toArray(String[]::new));
                    spec.ingredients().forEach(recipe::setIngredient);
                    if (server.addRecipe(recipe)) {
                        registered.add(weapon.id());
                    }
                }
            }
        }
        server.getOnlinePlayers().forEach(this::show);
    }

    public void clear() {
        registered.forEach(server::removeRecipe);
        registered.clear();
    }

    private void show(Player player) {
        platform.discover(player, registered);
    }

    @EventHandler
    public void onJoin(PlayerJoinEvent event) {
        show(event.getPlayer());
    }
}
