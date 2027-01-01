package io.github.azenenen.akashic;

import io.github.azenenen.akashic.ability.AbilityService;
import io.github.azenenen.akashic.ability.Cooldowns;
import io.github.azenenen.akashic.api.AkashicApi;
import io.github.azenenen.akashic.command.AkashicCommand;
import io.github.azenenen.akashic.core.Configuration;
import io.github.azenenen.akashic.core.PaperPlatform;
import io.github.azenenen.akashic.core.Platform;
import io.github.azenenen.akashic.gui.CatalogMenu;
import io.github.azenenen.akashic.hook.BurCoreHook;
import io.github.azenenen.akashic.hook.BurEnchantHook;
import io.github.azenenen.akashic.item.Announcements;
import io.github.azenenen.akashic.item.ApiImplementation;
import io.github.azenenen.akashic.item.Binding;
import io.github.azenenen.akashic.item.Owners;
import io.github.azenenen.akashic.item.PairedBlades;
import io.github.azenenen.akashic.item.Recipes;
import io.github.azenenen.akashic.item.ResourcePack;
import io.github.azenenen.akashic.item.Titles;
import io.github.azenenen.akashic.item.WeaponItems;
import io.github.azenenen.akashic.item.WeaponProtection;
import io.github.azenenen.akashic.weapon.CatalogLoader;
import java.util.Objects;
import java.util.concurrent.ThreadLocalRandom;
import java.util.logging.Level;
import org.bukkit.command.PluginCommand;
import org.bukkit.entity.Player;
import org.bukkit.event.Listener;
import org.bukkit.plugin.ServicePriority;
import org.bukkit.plugin.java.JavaPlugin;

/** Plugin entry point. Wires the services together and owns their lifecycle. */
public class AkashicPlugin extends JavaPlugin {

    /** How often the inventory of a player is checked for its weapons and the title. */
    private static final int CHECK_TICKS = 10;
    private static final int SAVE_TICKS = 6000;

    private AbilityService abilities;
    private Recipes recipes;
    private Titles titles;
    private Owners owners;
    private PairedBlades pairs;
    private int tick;

    /** Tests replace this, because their simulated server lacks some functions. */
    protected Platform createPlatform() {
        return new PaperPlatform();
    }

    @Override
    public void onEnable() {
        Configuration configuration = new Configuration(this, new CatalogLoader(AbilityService.types()));
        if (configuration.load() < 0) {
            getLogger().severe("Akashic will be disabled. Correct the file and restart the server.");
            getServer().getPluginManager().disablePlugin(this);
            return;
        }
        Platform platform = createPlatform();
        WeaponItems items = new WeaponItems(configuration, platform);
        Cooldowns cooldowns = new Cooldowns(System::currentTimeMillis);
        owners = new Owners(getDataFolder().toPath().resolve("owners.yml"), platform, getLogger());
        owners.load();
        Binding binding = new Binding(configuration, platform, items, owners);
        pairs = new PairedBlades(configuration, platform, items, binding);
        CatalogMenu menu = new CatalogMenu(this, configuration, items, binding);
        ResourcePack pack = new ResourcePack(this, configuration);
        recipes = new Recipes(getServer(), platform, configuration, items);
        abilities = new AbilityService(this, configuration, platform, cooldowns, binding::mayUse,
                () -> ThreadLocalRandom.current().nextDouble());

        titles = new Titles(configuration, items, getServer().getScoreboardManager().getMainScoreboard());
        titles.clear();

        listen(abilities.listeners());
        Announcements announcements = new Announcements(this, platform, configuration, abilities.effects(), titles,
                binding);
        listen(new WeaponProtection(), menu, recipes, pack, binding, pairs, titles, announcements);
        getServer().getScheduler().runTaskTimer(this, () -> tick(binding), 1, 1);
        recipes.update();
        pack.extract();

        PluginCommand command = Objects.requireNonNull(getCommand("akashic"), "akashic command in plugin.yml");
        AkashicCommand executor = new AkashicCommand(configuration, menu, binding, announcements, cooldowns, () -> {
            int problems = configuration.load();
            if (problems >= 0) {
                recipes.update();
            }
            return problems;
        });
        command.setExecutor(executor);
        command.setTabCompleter(executor);
        AkashicApi api = new ApiImplementation(configuration, items, binding);
        getServer().getServicesManager().register(AkashicApi.class, api, this, ServicePriority.Normal);
        connectBurCore(api);
        connectBurEnchant(configuration);
        getLogger().info("Loaded " + configuration.catalog().all().size() + " weapons.");
    }

    /** Every player has a turn, but not all of them in the same tick. */
    private void tick(Binding binding) {
        tick++;
        abilities.nextTick();
        abilities.workload().measure("inventories", () -> checkPlayers(binding));
        if (tick % SAVE_TICKS == 0) {
            owners.saveIfChanged();
        }
    }

    private void checkPlayers(Binding binding) {
        for (Player player : getServer().getOnlinePlayers()) {
            if (player.isDead()) {
                continue;
            }
            if (Math.floorMod(player.getEntityId() + tick, CHECK_TICKS) == 0) {
                pairs.sweep(player);
                binding.check(player);
                titles.check(player);
            }
            pairs.check(player);
        }
    }

    private void connectBurCore(AkashicApi api) {
        if (!getServer().getPluginManager().isPluginEnabled("BurCore")) {
            return;
        }
        try {
            if (BurCoreHook.connect(this, api)) {
                getLogger().info("Connected to BurCore.");
            } else {
                getLogger().warning("This version of BurCore does not fit. Akashic works without it.");
            }
        } catch (LinkageError | RuntimeException error) {
            getLogger().log(Level.WARNING, "Could not connect to BurCore. Akashic works without it.", error);
        }
    }

    private void connectBurEnchant(Configuration configuration) {
        if (!getServer().getPluginManager().isPluginEnabled("BurEnchant")) {
            return;
        }
        if (BurEnchantHook.connect(this, abilities.combat(), configuration::settings)) {
            getLogger().info("Connected to BurEnchant.");
        } else {
            getLogger().warning("This BurEnchant is too old to be connected. Its enchantments work on the weapons, "
                    + "but abilities may set them off more often than intended.");
        }
    }

    /** Bukkit removes listeners, tasks and services itself. */
    @Override
    public void onDisable() {
        if (abilities != null) {
            abilities.stop(getServer().getOnlinePlayers());
            recipes.clear();
            titles.clear();
            pairs.clear(getServer().getOnlinePlayers());
            owners.saveIfChanged();
            CatalogMenu.closeAll(getServer().getOnlinePlayers());
        }
    }

    private void listen(Listener... listeners) {
        for (Listener listener : listeners) {
            getServer().getPluginManager().registerEvents(listener, this);
        }
    }
}
