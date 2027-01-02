package io.github.azenenen.akashic.ability;

import io.github.azenenen.akashic.api.WeaponAbilityEvent;
import io.github.azenenen.akashic.core.Configuration;
import io.github.azenenen.akashic.core.Messages;
import io.github.azenenen.akashic.core.Platform;
import io.github.azenenen.akashic.item.WeaponItems;
import io.github.azenenen.akashic.weapon.Weapon;
import io.github.azenenen.akashic.weapon.WeaponType;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import java.util.function.BiPredicate;
import java.util.function.DoubleSupplier;
import java.util.logging.Level;
import net.kyori.adventure.text.Component;
import org.bukkit.GameMode;
import org.bukkit.Location;
import org.bukkit.NamespacedKey;
import org.bukkit.entity.AbstractArrow;
import org.bukkit.entity.LivingEntity;
import org.bukkit.entity.Player;
import org.bukkit.entity.Trident;
import org.bukkit.event.Event;
import org.bukkit.event.EventHandler;
import org.bukkit.event.EventPriority;
import org.bukkit.event.Listener;
import org.bukkit.event.block.Action;
import org.bukkit.event.entity.EntityDamageByEntityEvent;
import org.bukkit.event.entity.EntityShootBowEvent;
import org.bukkit.event.entity.PlayerDeathEvent;
import org.bukkit.event.entity.ProjectileHitEvent;
import org.bukkit.event.entity.ProjectileLaunchEvent;
import org.bukkit.event.player.PlayerChangedWorldEvent;
import org.bukkit.event.player.PlayerInteractEvent;
import org.bukkit.event.player.PlayerQuitEvent;
import org.bukkit.inventory.EquipmentSlot;
import org.bukkit.persistence.PersistentDataType;
import org.bukkit.plugin.Plugin;

/** Decides when an ability is used, and follows the arrows of bows. */
public final class AbilityService implements Listener {

    /** Marks arrows with the key of the weapon whose ability they carry. */
    private static final NamespacedKey SHOT = new NamespacedKey(Weapon.NAMESPACE, "shot");
    private static final long REPEAT_NANOS = 250_000_000;

    private final Plugin plugin;
    private final Configuration configuration;
    private final Platform platform;
    private final Cooldowns cooldowns;
    private final Combat combat;
    private final Timeline timeline;
    private final Mining mining;
    private final Workload workload;
    private final Visuals visuals;
    private final Effects effects;
    private final BasicAttacks basic;
    private final Map<String, ActiveAbility> active = new HashMap<>();
    private final Map<String, BowAbility> bows;
    private final Map<UUID, Long> lastUse = new HashMap<>();
    private final BiPredicate<Player, Weapon> owns;
    private final Timber timber;
    private final SpearAbilities spears;

    /** @param owns whether the player may use a weapon, or whether it belongs to somebody else */
    public AbilityService(Plugin plugin, Configuration configuration, Platform platform, Cooldowns cooldowns,
                          BiPredicate<Player, Weapon> owns, DoubleSupplier random) {
        this.plugin = plugin;
        this.configuration = configuration;
        this.platform = platform;
        this.cooldowns = cooldowns;
        this.owns = owns;
        this.workload = new Workload(plugin.getLogger());
        this.timeline = new Timeline(plugin, workload);
        this.visuals = new Visuals(platform, configuration::settings, workload::share);
        Props props = new Props(plugin, () -> configuration.settings().displays(), workload);
        this.effects = new Effects(plugin, platform, visuals, props, random, workload);
        this.combat = new Combat(platform, timeline, configuration::settings);
        this.basic = new BasicAttacks(combat, timeline, platform, this::basicAttack, random);
        this.combat.heldWeapon(AbilityService::held);
        this.mining = new Mining(combat, timeline, platform, configuration::settings,
                (player, weapon) -> weapon.equals(held(player)), random);
        SharedMoves moves = new SharedMoves(combat, timeline, platform);
        active.putAll(new SwordAbilities(combat, timeline, platform, moves).all());
        active.putAll(new TimeAbilities(combat, timeline, moves).all());
        active.putAll(new GroveAbilities(combat, timeline, moves).all());
        active.putAll(new LightAbilities(combat, timeline, moves).all());
        active.putAll(new ElementAbilities(combat, timeline, platform, moves).all());
        active.putAll(new SkyAbilities(combat, timeline, platform, moves).all());
        active.putAll(new PairAbilities(combat, timeline, moves).all());
        active.putAll(new ScytheAbilities(combat, timeline, platform, moves).all());
        active.putAll(new EclipseAbility(combat, timeline, platform, moves, basic).all());
        active.putAll(new AxeAbilities(combat, timeline, platform, moves).all());
        active.putAll(new TridentAbilities(combat, timeline, platform, moves).all());
        this.spears = new SpearAbilities(combat, timeline, platform, moves, basic);
        active.putAll(spears.all());
        active.putAll(mining.all());
        this.timber = new Timber(combat, timeline, platform, configuration::settings, this::basicAttack);
        bows = new BowAbilities(combat, timeline, platform, moves, AbilityService::tag).all();
    }

    /** Every ability ID with the type of weapon it works on. */
    public static Map<String, WeaponType> types() {
        Map<String, WeaponType> types = new HashMap<>();
        Map.of(WeaponType.SWORD, List.of("echo_strike", "solar_burst", "thorn_prison", "tidal_wave", "void_collapse",
                        "absolute_zero", "blood_pact", "divine_judgment", "natures_wrath", "thunderclap",
                        "execution_mark", "event_horizon", "time_stop", "binary_star"),
                WeaponType.SCYTHE, List.of("soul_harvest", "blood_moon", "dusk_step", "autumn_tempest",
                        "eclipse_waltz"),
                WeaponType.GREAT_AXE, List.of("world_rend", "twin_wyrms", "rain_of_axes"),
                WeaponType.AXE, List.of("ancient_treefall", "blood_hunt"),
                WeaponType.SPEAR, List.of("sky_dive", "phoenix_flight", "moonfall"),
                WeaponType.BOW, List.of("solar_arrow", "phantom_shot", "vine_snare", "frost_barrage", "blood_piercer",
                        "thunder_volley"),
                WeaponType.TRIDENT, List.of("maelstrom"),
                WeaponType.PICKAXE, List.of("solar_excavation", "void_extraction", "permafrost_mining",
                        "greed_of_the_grove", "magma_impact", "titans_might"))
                .forEach((type, ids) -> ids.forEach(id -> types.put(id, type)));
        return types;
    }

    /** Must be called in every tick. */
    public void nextTick() {
        workload.nextTick();
        effects.nextTick();
        combat.nextTick();
        basic.nextTick(plugin.getServer().getOnlinePlayers());
    }

    public Combat combat() {
        return combat;
    }

    public Effects effects() {
        return effects;
    }

    public Workload workload() {
        return workload;
    }

    /** Everything that needs to receive events. */
    public Listener[] listeners() {
        return new Listener[] {this, workload, combat, mining, basic, timber, spears};
    }

    private static String held(Player player) {
        return WeaponItems.key(player.getInventory().getItemInMainHand());
    }

    private static void tag(Weapon weapon, AbstractArrow arrow) {
        arrow.getPersistentDataContainer().set(SHOT, PersistentDataType.STRING, weapon.key());
    }

    /** Clicking air counts as cancelled in this event, so only an explicit denial is respected. */
    @EventHandler(priority = EventPriority.HIGH)
    public void onInteract(PlayerInteractEvent event) {
        if (!event.getAction().isRightClick() || event.getHand() != EquipmentSlot.HAND
                || event.useItemInHand() == Event.Result.DENY) {
            return;
        }
        Player player = event.getPlayer();
        Weapon weapon = configuration.catalog().find(WeaponItems.key(event.getItem()));
        if (weapon == null || weapon.type() == WeaponType.BOW || opensBlock(event)) {
            return;
        }
        if (weapon.type().needsSneaking() && !player.isSneaking()) {
            return; // It is thrown, or held forward for a charge, as usual.
        }
        if (weapon.type().needsSneaking() || weapon.type().fells()) {
            // Otherwise that would happen as well, and an axe would strip the log in front of it.
            event.setUseItemInHand(Event.Result.DENY);
        }
        if (isRepeated(player)) {
            return;
        }
        use(player, weapon, cast -> active.get(weapon.ability()).use(cast));
    }

    @SuppressWarnings("deprecation") // There is no other way to tell whether the click opens a container.
    private static boolean opensBlock(PlayerInteractEvent event) {
        return event.getAction() == Action.RIGHT_CLICK_BLOCK && !event.getPlayer().isSneaking()
                && event.useInteractedBlock() != Event.Result.DENY
                && event.getClickedBlock().getType().isInteractable();
    }

    /** One click can arrive twice, and holding the button repeats it. */
    private boolean isRepeated(Player player) {
        long now = System.nanoTime();
        Long last = lastUse.put(player.getUniqueId(), now);
        return last != null && now - last < REPEAT_NANOS;
    }

    @EventHandler(priority = EventPriority.MONITOR, ignoreCancelled = true)
    public void onShoot(EntityShootBowEvent event) {
        if (!(event.getEntity() instanceof Player player)
                || !(event.getProjectile() instanceof AbstractArrow arrow)) {
            return;
        }
        Weapon weapon = configuration.catalog().find(WeaponItems.key(event.getBow()));
        if (weapon == null || weapon.type() != WeaponType.BOW) {
            return;
        }
        // Only arrows from a fully drawn bow are critical.
        if (player.isSneaking() && arrow.isCritical()) {
            use(player, weapon, cast -> {
                tag(weapon, arrow);
                cast.useSound();
                bows.get(weapon.ability()).shoot(cast, arrow);
                basic.trail(cast, arrow, 0.5);
                return null;
            });
        }
        Cast cast = basicAttack(player, weapon.key());
        if (cast != null && shot(arrow) == null) {
            basic.follow(cast, event);
        }
    }

    @EventHandler(priority = EventPriority.MONITOR, ignoreCancelled = true)
    public void onThrow(ProjectileLaunchEvent event) {
        if (event.getEntity() instanceof Trident trident && trident.getShooter() instanceof Player player) {
            Cast cast = basicAttack(player, WeaponItems.key(trident.getItemStack()));
            if (cast != null) {
                basic.follow(cast, trident, 0.45);
            }
        }
    }

    /** Ordinary hits have no cooldown, but the same rules on who may use a weapon where. */
    private Cast basicAttack(Player player, String key) {
        Weapon weapon = configuration.catalog().find(key);
        return weapon != null && mayUse(player, weapon) ? cast(player, weapon) : null;
    }

    private Cast cast(Player player, Weapon weapon) {
        return new Cast(player, weapon, visuals, effects);
    }

    private boolean mayUse(Player player, Weapon weapon) {
        GameMode mode = player.getGameMode();
        return player.hasPermission("akashic.use") && mode != GameMode.SPECTATOR && !player.isDead()
                && (mode != GameMode.CREATIVE || configuration.settings().allowInCreative())
                && !configuration.settings().disabledWorlds().contains(player.getWorld().getName())
                && owns.test(player, weapon);
    }

    private void use(Player player, Weapon weapon, ActiveAbility ability) {
        if (!mayUse(player, weapon) || weapon.type() != WeaponType.BOW && platform.isUsingItem(player)) {
            return;
        }
        Messages messages = configuration.messages();
        double remaining = cooldowns.remaining(player, weapon.key());
        boolean bypass = player.hasPermission("akashic.bypass.cooldown");
        if (remaining > 0 && !bypass) {
            platform.hint(player, messages.text("ability.cooldown", "ability", weapon.abilityName(),
                    "seconds", Messages.number(Math.max(0.1, remaining))));
            return;
        }
        if (!new WeaponAbilityEvent(player, weapon.id(), weapon.ability()).callEvent()) {
            return;
        }
        String[] answer = {null};
        try {
            workload.measure(weapon.key(), () -> answer[0] = ability.use(cast(player, weapon)));
        } catch (RuntimeException | LinkageError error) {
            // Start the cooldown anyway, so that a broken ability cannot fill the log.
            plugin.getLogger().log(Level.SEVERE, "The ability of " + weapon.key() + " failed.", error);
        }
        String problem = answer[0];
        if (problem != null) {
            platform.hint(player, messages.text(problem));
            return;
        }
        if (!bypass) {
            cooldowns.start(player, weapon.key(), weapon.cooldown());
        }
        platform.hint(player, messages.text("ability.used", "ability",
                Component.text(weapon.abilityName(), weapon.rarity().color())));
    }

    /** The shot an arrow belongs to, or {@code null} for an ordinary arrow. */
    private Cast shot(Object projectile) {
        if (projectile instanceof AbstractArrow arrow && arrow.getShooter() instanceof Player player) {
            Weapon weapon = configuration.catalog().find(
                    arrow.getPersistentDataContainer().get(SHOT, PersistentDataType.STRING));
            if (weapon != null && weapon.type() == WeaponType.BOW) {
                return cast(player, weapon);
            }
        }
        return null;
    }

    @EventHandler(priority = EventPriority.NORMAL, ignoreCancelled = true)
    public void onArrowDamage(EntityDamageByEntityEvent event) {
        Cast cast = shot(event.getDamager());
        if (cast != null) {
            event.setDamage(bows.get(cast.weapon().ability())
                    .damage(cast, (AbstractArrow) event.getDamager(), event.getDamage()));
        }
    }

    @EventHandler(priority = EventPriority.MONITOR, ignoreCancelled = true)
    public void afterArrowDamage(EntityDamageByEntityEvent event) {
        Cast cast = shot(event.getDamager());
        if (cast != null && event.getEntity() instanceof LivingEntity target) {
            bows.get(cast.weapon().ability()).hurt(cast, (AbstractArrow) event.getDamager(), target,
                    event.getFinalDamage());
        }
    }

    @EventHandler(priority = EventPriority.MONITOR, ignoreCancelled = true)
    public void onArrowHit(ProjectileHitEvent event) {
        Cast cast = shot(event.getEntity());
        if (cast == null) {
            return;
        }
        if (event.getHitEntity() instanceof LivingEntity target && combat.canTarget(cast.player(), target)) {
            // The arrows of one volley follow each other faster than a target can normally be hurt.
            target.setNoDamageTicks(0);
        }
        timeline.later(cast.player(), 1, () ->
                bows.get(cast.weapon().ability()).land(cast, landing(event)));
    }

    private static Location landing(ProjectileHitEvent event) {
        return event.getHitEntity() != null ? event.getHitEntity().getLocation().add(0, 0.5, 0)
                : event.getEntity().getLocation();
    }

    @EventHandler
    public void onDeath(PlayerDeathEvent event) {
        mining.stop(event.getEntity());
        basic.forget(event.getEntity());
        spears.forget(event.getEntity());
        combat.forget(event.getEntity());
    }

    @EventHandler
    public void onWorldChange(PlayerChangedWorldEvent event) {
        mining.stop(event.getPlayer());
    }

    @EventHandler
    public void onQuit(PlayerQuitEvent event) {
        mining.stop(event.getPlayer());
        basic.forget(event.getPlayer());
        spears.forget(event.getPlayer());
        combat.forget(event.getPlayer());
        effects.forget(event.getPlayer());
        cooldowns.forget(event.getPlayer());
        lastUse.remove(event.getPlayer().getUniqueId());
    }

    /** Ends the mining bonuses and removes everything that is still shown when the plugin is turned off. */
    public void stop(Iterable<? extends Player> players) {
        players.forEach(mining::stop);
        combat.releaseAll();
        effects.clear();
    }
}
