package io.github.azenenen.akashic.hook;

import io.github.azenenen.akashic.ability.Combat;
import io.github.azenenen.akashic.core.Settings;
import io.github.azenenen.burenchant.api.BurEnchantApi;
import io.github.azenenen.burenchant.api.EnchantmentActivateEvent;
import java.util.function.Supplier;
import org.bukkit.Server;
import org.bukkit.event.EventHandler;
import org.bukkit.event.Listener;
import org.bukkit.plugin.Plugin;

/**
 * Keeps abilities and enchantments from setting each other off. Enchantments can be put on weapons
 * without this class, because weapons are based on vanilla items. Only load it while BurEnchant runs.
 */
public final class BurEnchantHook implements Listener {

    private final Combat combat;
    private final Supplier<Settings> settings;

    private BurEnchantHook(Combat combat, Supplier<Settings> settings) {
        this.combat = combat;
        this.settings = settings;
    }

    /**
     * Connects the plugins.
     *
     * @return {@code false} if the installed BurEnchant is too old or did not start
     */
    public static boolean connect(Plugin plugin, Combat combat, Supplier<Settings> settings) {
        Server server = plugin.getServer();
        BurEnchantApi api = server.getServicesManager().load(BurEnchantApi.class);
        if (api == null) {
            return false;
        }
        try {
            EnchantmentActivateEvent.class.getMethod("getTrigger");
            BurEnchantApi.class.getMethod("isActivating");
        } catch (NoSuchMethodException exception) {
            return false;
        }
        combat.enchantmentSource(api::isActivating);
        server.getPluginManager().registerEvents(new BurEnchantHook(combat, settings), plugin);
        return true;
    }

    @EventHandler(ignoreCancelled = true)
    public void onEnchantment(EnchantmentActivateEvent event) {
        if (combat.isAbilityRunning() && settings.get().ignoredTriggers().contains(event.getTrigger())) {
            event.setCancelled(true);
        }
    }
}
