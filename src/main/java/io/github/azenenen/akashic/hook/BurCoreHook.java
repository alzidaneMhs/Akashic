package io.github.azenenen.akashic.hook;

import io.github.azenenen.akashic.api.AkashicApi;
import io.github.azenenen.burcore.api.BurCoreApi;
import io.github.azenenen.burcore.api.damage.DamageContext;
import io.github.azenenen.burcore.api.damage.DamageContributor;
import io.github.azenenen.burcore.api.damage.DamageDetails;
import io.github.azenenen.burcore.api.damage.DamageModifier;
import io.github.azenenen.burcore.api.damage.DamageScene;
import io.github.azenenen.burcore.api.damage.DamageStage;
import io.github.azenenen.burcore.api.version.ApiVersion;
import java.util.Collection;
import java.util.List;
import org.bukkit.plugin.Plugin;

/**
 * Tells other plugins through BurCore which mythical weapon has hit. The weapons themselves change the damage as they do
 * without BurCore. Only load this class while BurCore runs.
 */
public final class BurCoreHook implements DamageContributor {

    /** The version of the package {@code api}. Raise it when something is added there. */
    private static final ApiVersion API_VERSION = ApiVersion.parse("1.0.0");

    private final AkashicApi api;

    private BurCoreHook(AkashicApi api) {
        this.api = api;
    }

    /**
     * Connects the plugins. The API has to be registered already.
     *
     * @return {@code false} if the installed BurCore does not fit
     */
    public static boolean connect(Plugin plugin, AkashicApi api) {
        BurCoreApi core = plugin.getServer().getServicesManager().load(BurCoreApi.class);
        ApiVersion builtAgainst = ApiVersion.parse(BurCoreApi.API_VERSION);
        if (core == null || !core.version().supports(builtAgainst)) {
            return false;
        }
        core.integrations().announce(plugin, AkashicApi.class, API_VERSION, builtAgainst);
        core.damage().register(plugin, new BurCoreHook(api));
        return true;
    }

    @Override
    public DamageStage stage() {
        return DamageStage.WEAPON;
    }

    @Override
    public void describe(DamageScene scene, DamageDetails details) {
        scene.weapon().flatMap(api::weaponOn).ifPresent(details::weapon);
    }

    @Override
    public Collection<DamageModifier> modifiers(DamageScene scene, DamageContext context) {
        return List.of();
    }
}
