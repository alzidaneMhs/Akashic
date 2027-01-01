package io.github.azenenen.akashic.ability;

import io.github.azenenen.akashic.core.Platform;
import io.github.azenenen.akashic.core.Settings;
import io.papermc.paper.event.entity.EntityKnockbackEvent;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.UUID;
import java.util.function.BiConsumer;
import java.util.function.BooleanSupplier;
import java.util.function.Consumer;
import java.util.function.Function;
import java.util.function.Supplier;
import org.bukkit.GameMode;
import org.bukkit.Location;
import org.bukkit.entity.ArmorStand;
import org.bukkit.entity.LivingEntity;
import org.bukkit.entity.Player;
import org.bukkit.entity.Tameable;
import org.bukkit.event.EventHandler;
import org.bukkit.event.EventPriority;
import org.bukkit.event.Listener;
import org.bukkit.event.entity.EntityDamageByEntityEvent;
import org.bukkit.event.entity.EntityDamageEvent;
import org.bukkit.event.entity.EntityDamageEvent.DamageCause;
import org.bukkit.event.entity.EntityMountEvent;
import org.bukkit.event.entity.EntityRegainHealthEvent;
import org.bukkit.event.entity.EntityTeleportEvent;
import org.bukkit.event.entity.EntityToggleGlideEvent;
import org.bukkit.event.player.PlayerMoveEvent;
import org.bukkit.event.player.PlayerTeleportEvent;
import org.bukkit.potion.PotionEffect;
import org.bukkit.potion.PotionEffectType;
import org.bukkit.scoreboard.Team;
import org.bukkit.util.Vector;

/** Finds, hurts and holds the targets of abilities. Side effects are left to those a hit went through for. */
public final class Combat implements Listener {

    private static final String BOSS_TAG = "akashic.boss";

    /** Extra damage waiting for the next melee hit. */
    private record Boost(UUID target, String heldWeapon, long endNanos, double damage,
                         BiConsumer<LivingEntity, Double> onHit) {
    }

    /** Whoever strikes a player before the tick is hurt in return. */
    private record Briars(int end, double damage, Consumer<LivingEntity> onReturn) {
    }

    private record Near(LivingEntity target, double distance) {
    }

    /** Somebody who cannot leave the place until the tick. */
    private record Hold(LivingEntity target, Location place, int end) {

        private boolean left(Location now) {
            return now.getWorld() != place.getWorld() || now.distanceSquared(place) > LEEWAY * LEEWAY;
        }
    }

    /** Less than this is not worth a correction, which everybody around would have to be told about. */
    private static final double LEEWAY = 0.2;
    /** Most servers kick players who hang in the air for 80 ticks. */
    private static final int LONGEST_HOLD = 70;

    /** How players teleport by themselves. By name, because newer versions call eating a chorus fruit differently. */
    private static final Set<String> ESCAPES = Set.of("ENDER_PEARL", "CHORUS_FRUIT", "CONSUMABLE_EFFECT");

    private final Platform platform;
    private final Timeline timeline;
    private final Supplier<Settings> settings;
    private final Map<UUID, Map<String, Boost>> boosts = new HashMap<>();
    /** Nobody falls or flies this many blocks in a few ticks. */
    private static final double FAR = 20;

    private final Map<UUID, Briars> briars = new HashMap<>();
    /** Who cannot regain health, and until which tick. */
    private final Map<UUID, Integer> starved = new HashMap<>();
    /** Who cannot teleport, and until which tick. */
    private final Map<UUID, Integer> bound = new HashMap<>();
    /** Whose elytra stay shut, and until which tick. */
    private final Map<UUID, Integer> grounded = new HashMap<>();
    private final Map<UUID, Hold> held = new HashMap<>();
    private int tick;
    private Function<Player, String> heldWeapon = player -> null;
    private BooleanSupplier enchantmentRunning = () -> false;
    private int abilityDepth;
    private LivingEntity currentTarget;
    private boolean landed;
    private boolean steady;
    private boolean returning;

    public Combat(Platform platform, Timeline timeline, Supplier<Settings> settings) {
        this.platform = platform;
        this.timeline = timeline;
        this.settings = settings;
    }

    /** Must be called in every tick. */
    void nextTick() {
        tick++;
        bound.values().removeIf(end -> end <= tick);
        starved.values().removeIf(end -> end <= tick);
        briars.values().removeIf(armor -> armor.end() <= tick);
        grounded.values().removeIf(end -> end <= tick);
        if (!held.isEmpty()) {
            List.copyOf(held.values()).forEach(this::keep);
        }
    }

    private void keep(Hold hold) {
        LivingEntity target = hold.target();
        if (hold.end() <= tick || !isStillNear(target, hold.place())) {
            release(target.getUniqueId());
        } else if (!(target instanceof Player) && hold.left(target.getLocation())) {
            // Players report every step they take, see onMove.
            target.setVelocity(new Vector());
            returning = true;
            try {
                target.teleport(hold.place());
            } finally {
                returning = false;
            }
        }
    }

    private void release(UUID id) {
        Hold hold = held.remove(id);
        if (hold != null) {
            platform.still(hold.target(), false);
            // What happened before does not count for the fall from here.
            hold.target().setFallDistance(0);
        }
    }

    /** Lets everybody go. */
    void releaseAll() {
        List.copyOf(held.keySet()).forEach(this::release);
    }

    /** Whether the damage, shot or broken block being processed comes from an ability. */
    public boolean isAbilityRunning() {
        return abilityDepth > 0;
    }

    /** Whether it comes from an enchantment of BurEnchant. */
    public boolean isEnchantmentRunning() {
        return enchantmentRunning.getAsBoolean();
    }

    public void enchantmentSource(BooleanSupplier running) {
        enchantmentRunning = running;
    }

    /** Runs something whose events must be recognized as part of an ability. */
    public void asAbility(Runnable action) {
        abilityDepth++;
        try {
            action.run();
        } finally {
            abilityDepth--;
        }
    }

    public boolean canTarget(Player player, LivingEntity target) {
        if (target.equals(player) || !target.isValid() || target.isDead() || target.isInvulnerable()
                || target instanceof ArmorStand || target.hasMetadata("NPC")
                || settings.get().protectedEntities().contains(target.getType())
                || target.getPassengers().contains(player)) {
            return false;
        }
        if (settings.get().protectPets() && target instanceof Tameable pet
                && player.getUniqueId().equals(pet.getOwnerUniqueId())) {
            return false;
        }
        if (!(target instanceof Player other)) {
            return true;
        }
        Team team = player.getScoreboard().getEntryTeam(player.getName());
        boolean teammate = team != null && !team.allowFriendlyFire() && team.hasEntry(other.getName());
        return !teammate && other.getWorld().getPVP()
                && other.getGameMode() != GameMode.CREATIVE && other.getGameMode() != GameMode.SPECTATOR;
    }

    /** Targets touching the sphere that are not behind a wall, nearest first. */
    public List<LivingEntity> around(Player player, Location center, double radius) {
        return around(player, center, radius, settings.get().maxTargets());
    }

    public List<LivingEntity> around(Player player, Location center, double radius, int limit) {
        Location from = center.clone().add(0, 0.5, 0);
        // Abilities ask this in almost every tick, so the distance is only measured once.
        List<Near> near = new ArrayList<>();
        // Only as wide as it must be, because the crowd is mostly beside the area and not above it.
        for (LivingEntity target : center.getWorld().getNearbyLivingEntities(center, radius + 0.5, radius + 3)) {
            double distance = distance(center, target);
            if (distance <= radius && canTarget(player, target)) {
                near.add(new Near(target, distance));
            }
        }
        near.sort(Comparator.comparingDouble(Near::distance));
        // Looking for walls takes the longest by far, so that ends as soon as there are enough.
        return near.stream().map(Near::target).filter(target -> platform.isClear(from, target))
                .limit(Math.max(0, Math.min(limit, settings.get().maxTargets()))).toList();
    }

    /**
     * Whether the target is still about where it was. Otherwise it was brought away, for example by a command, and an
     * ability must not follow it there.
     */
    static boolean isStillNear(LivingEntity target, Location place) {
        return target.isValid() && isWithin(target, place, FAR);
    }

    static boolean isWithin(LivingEntity target, Location place, double distance) {
        return target.getWorld() == place.getWorld()
                && target.getLocation().distanceSquared(place) <= distance * distance;
    }

    /** Abilities ask this for everybody around in almost every tick, so it does not create any objects. */
    private static double distance(Location point, LivingEntity target) {
        double x = point.getX() - target.getX();
        double z = point.getZ() - target.getZ();
        double flat = Math.max(0, Math.sqrt(x * x + z * z) - target.getWidth() / 2);
        double feet = target.getY();
        double y = point.getY() - Math.clamp(point.getY(), feet, feet + target.getHeight());
        return Math.sqrt(flat * flat + y * y);
    }

    public LivingEntity lookedAt(Player player, double range) {
        return platform.targetEntity(player, range, target -> canTarget(player, target));
    }

    /** The ground at the entity or block the player looks at, or as far as the range goes. */
    public Location aimedPoint(Player player, double range) {
        LivingEntity target = lookedAt(player, range);
        if (target != null) {
            return target.getLocation();
        }
        Location eye = player.getEyeLocation();
        Vector look = eye.getDirection();
        // Stop just before a wall, and right above a floor.
        for (double distance = 0.5; distance <= range; distance += 0.5) {
            Location next = eye.clone().add(look.clone().multiply(distance));
            if (platform.isSolid(next)) {
                return ground(eye.clone().add(look.clone().multiply(distance - 0.5)));
            }
        }
        return ground(eye.clone().add(look.multiply(range)));
    }

    /** Moves the location down onto the next solid block, at most eight blocks. */
    public Location ground(Location location) {
        Location lowest = location.clone();
        for (int i = 0; i < 8; i++) {
            Location below = lowest.clone().subtract(0, 1, 0);
            if (platform.isSolid(below)) {
                lowest.setY(Math.floor(lowest.getY()));
                return lowest;
            }
            lowest = below;
        }
        return location;
    }

    public boolean hit(Player player, LivingEntity target, double amount) {
        return hit(player, target, amount, false);
    }

    /**
     * Hurts the target in the name of the player.
     *
     * @return whether damage was dealt; protection plugins can prevent it
     */
    public boolean hit(Player player, LivingEntity target, double amount, boolean magic) {
        if (amount <= 0 || !canTarget(player, target)) {
            return false;
        }
        LivingEntity outerTarget = currentTarget;
        boolean outerLanded = landed;
        currentTarget = target;
        landed = false;
        int protection = target.getNoDamageTicks();
        try {
            // Otherwise a hit shortly before, such as the sword swing, would swallow this one.
            target.setNoDamageTicks(0);
            asAbility(() -> platform.damage(target, amount, player, magic));
            return landed;
        } finally {
            // The hit adds to others and must not make the target safe, nor take away what it had.
            target.setNoDamageTicks(protection);
            currentTarget = outerTarget;
            landed = outerLanded;
        }
    }

    /**
     * Hurts like a blade and does not push the target. Otherwise many small hits would throw it out of the very area
     * that is hurting it.
     */
    public boolean strike(Player player, LivingEntity target, double amount) {
        return hitSteadily(player, target, amount, false);
    }

    /** The same, but ignores armor. Of the weapons that are included only Echo Saber does that. */
    public boolean pierce(Player player, LivingEntity target, double amount) {
        return hitSteadily(player, target, amount, true);
    }

    private boolean hitSteadily(Player player, LivingEntity target, double amount, boolean magic) {
        boolean outer = steady;
        steady = true;
        try {
            return hit(player, target, amount, magic);
        } finally {
            steady = outer;
        }
    }

    @EventHandler(ignoreCancelled = true)
    public void onKnockback(EntityKnockbackEvent event) {
        if (steady && event.getEntity().equals(currentTarget) || held.containsKey(event.getEntity().getUniqueId())) {
            event.setCancelled(true);
        }
    }

    /** How much of a pull, root or slowness reaches the target, from 0 to 1. */
    private double control(LivingEntity target) {
        return target.getScoreboardTags().contains(BOSS_TAG) ? 0
                : 1 - settings.get().resistance().getOrDefault(target.getType(), 0.0);
    }

    public void slow(LivingEntity target, int ticks, int level) {
        int effective = (int) (ticks * control(target));
        if (effective > 0 && level > 0) {
            target.addPotionEffect(new PotionEffect(PotionEffectType.SLOWNESS, effective, level - 1));
        }
    }

    /**
     * Nothing moves the target until the time is over, not even gravity, a horse or a firework.
     *
     * @param shut for how many ticks after that its elytra do not open
     * @return for how many ticks it is held
     */
    int still(LivingEntity target, int ticks, int shut) {
        int effective = Math.min(LONGEST_HOLD, (int) (ticks * control(target)));
        if (effective <= 0) {
            return 0;
        }
        target.leaveVehicle();
        ground(target, effective + shut);
        tether(target, ticks);
        target.addPotionEffect(new PotionEffect(PotionEffectType.SLOWNESS, effective, 6));
        target.setVelocity(new Vector());
        platform.still(target, true);
        held.put(target.getUniqueId(), new Hold(target, target.getLocation(), tick + effective));
        return effective;
    }

    /** Commands and other plugins may still bring somebody away, and then the hold is over. */
    @EventHandler(priority = EventPriority.MONITOR, ignoreCancelled = true)
    public void onBroughtAway(PlayerTeleportEvent event) {
        Hold hold = held.get(event.getPlayer().getUniqueId());
        if (hold != null && hold.left(event.getTo())) {
            release(event.getPlayer().getUniqueId());
        }
    }

    /** The client moves its player by itself, for example with a firework, so the server has to take that back. */
    @EventHandler(ignoreCancelled = true)
    public void onMove(PlayerMoveEvent event) {
        Hold hold = held.isEmpty() ? null : held.get(event.getPlayer().getUniqueId());
        if (hold != null && hold.left(event.getTo())) {
            Location back = hold.place().clone();
            back.setYaw(event.getTo().getYaw());
            back.setPitch(event.getTo().getPitch());
            event.setTo(back);
        }
    }

    @EventHandler(ignoreCancelled = true)
    public void onMount(EntityMountEvent event) {
        if (held.containsKey(event.getEntity().getUniqueId())) {
            event.setCancelled(true);
        }
    }

    /** Shuts the elytra of the target. Whoever glides is moved by the client and would just fly on. */
    private void ground(LivingEntity target, int ticks) {
        if (target instanceof Player player && ticks > 0) {
            grounded.merge(player.getUniqueId(), tick + ticks, Math::max);
            if (player.isGliding()) {
                player.setGliding(false);
            }
        }
    }

    @EventHandler(ignoreCancelled = true)
    public void onGlide(EntityToggleGlideEvent event) {
        if (event.isGliding() && grounded.containsKey(event.getEntity().getUniqueId())) {
            event.setCancelled(true);
        }
    }

    /** Keeps the target in place. */
    public void root(Player player, LivingEntity target, int ticks) {
        int effective = (int) (ticks * control(target));
        if (effective <= 0) {
            return;
        }
        ground(target, effective);
        // From level 7 on nobody can walk, but jumping still needs to be stopped.
        target.addPotionEffect(new PotionEffect(PotionEffectType.SLOWNESS, effective, 6));
        timeline.repeat(player, 1, 2, Math.max(1, effective / 2), step -> {
            if (target.isValid()) {
                target.setVelocity(new Vector(0, Math.min(0, target.getVelocity().getY()), 0));
            }
            return target.isValid();
        }, () -> { });
    }

    /** Keeps the target in place, and does not let it teleport away either. */
    public void bind(Player player, LivingEntity target, int ticks) {
        root(player, target, ticks);
        tether(target, ticks);
    }

    /** Only prevents the target from teleporting and from flying away with elytra. */
    public void tether(LivingEntity target, int ticks) {
        int effective = (int) (ticks * control(target));
        if (effective > 0) {
            bound.merge(target.getUniqueId(), tick + effective, Math::max);
            ground(target, effective);
        }
    }

    /** Makes the arms of the target heavy. Players get ready for their next swing a tenth slower for every level. */
    public void numb(LivingEntity target, int ticks, int level) {
        int effective = (int) (ticks * control(target));
        if (effective > 0 && level > 0) {
            target.addPotionEffect(new PotionEffect(PotionEffectType.MINING_FATIGUE, effective, level - 1));
        }
    }

    /** The target cannot regain health, whether by food, potions or abilities. Golden hearts still work. */
    public void denyHealing(LivingEntity target, int ticks) {
        int effective = (int) (ticks * control(target));
        if (effective > 0) {
            starved.merge(target.getUniqueId(), tick + effective, Math::max);
        }
    }

    @EventHandler(ignoreCancelled = true)
    public void onRegain(EntityRegainHealthEvent event) {
        if (starved.containsKey(event.getEntity().getUniqueId())) {
            event.setCancelled(true);
        }
    }

    /** Endermen, shulkers and the like. */
    @EventHandler(ignoreCancelled = true)
    public void onTeleport(EntityTeleportEvent event) {
        if (!returning && bound.containsKey(event.getEntity().getUniqueId())) {
            event.setCancelled(true);
        }
    }

    /** Commands and other plugins may still move a player. */
    @EventHandler(ignoreCancelled = true)
    public void onTeleport(PlayerTeleportEvent event) {
        if (bound.containsKey(event.getPlayer().getUniqueId()) && ESCAPES.contains(event.getCause().name())) {
            event.setCancelled(true);
        }
    }

    public void pull(LivingEntity target, Location center, double strength) {
        Vector way = center.toVector().subtract(target.getLocation().toVector());
        double force = strength * control(target);
        if (force > 0 && way.lengthSquared() > 0.5) {
            target.setVelocity(way.normalize().multiply(force).setY(Math.min(0.25, Math.max(0.05, way.getY()))));
        }
    }

    public void push(LivingEntity target, Vector direction, double strength) {
        double force = strength * control(target);
        if (force > 0) {
            target.setVelocity(direction.clone().setY(0).normalize().multiply(force).setY(0.35));
        }
    }

    /** Takes the target along, as a wave does. */
    public void carry(LivingEntity target, Vector direction, double speed) {
        double force = speed * control(target);
        if (force > 0) {
            target.setVelocity(direction.clone().setY(0).normalize().multiply(force).setY(0.08));
        }
    }

    /** Throws the target into the air, and a little away from the center. */
    public void launch(LivingEntity target, Location center, double up) {
        double force = up * control(target);
        if (force > 0) {
            Vector way = target.getLocation().toVector().subtract(center.toVector()).setY(0);
            way = way.lengthSquared() < 0.01 ? new Vector() : way.normalize().multiply(force * 0.4);
            target.setVelocity(way.setY(force));
        }
    }

    /** Throws the target far away from the center. */
    void fling(LivingEntity target, Location center, double out, double up) {
        double part = control(target);
        if (part > 0) {
            Vector way = target.getLocation().toVector().subtract(center.toVector()).setY(0);
            way = way.lengthSquared() < 0.01 ? new Vector() : way.normalize().multiply(out * part);
            target.setVelocity(way.setY(up * part));
        }
    }

    public void ignite(LivingEntity target, int ticks) {
        target.setFireTicks(Math.max(target.getFireTicks(), ticks));
    }

    public void freeze(LivingEntity target, int ticks) {
        target.setFreezeTicks(Math.max(target.getFreezeTicks(), ticks));
    }

    @SuppressWarnings("deprecation") // The replacement for getMaxHealth has a different name in every version.
    static double healthPercent(LivingEntity target) {
        return target.getHealth() / target.getMaxHealth() * 100;
    }

    public static void heal(Player player, double amount) {
        if (amount > 0 && !player.isDead()) {
            player.heal(amount);
        }
    }

    /** Heals, and turns what is more than full health into golden hearts. */
    @SuppressWarnings("deprecation") // The replacement for getMaxHealth has a different name in every version.
    static void healOrShield(Player player, double amount, double mostShield, int ticks) {
        double surplus = amount - (player.getMaxHealth() - player.getHealth());
        heal(player, amount);
        shield(player, surplus, mostShield, ticks);
    }

    /**
     * Gives golden hearts, without taking away those the player has.
     *
     * @param most no more than this in total
     */
    static void shield(Player player, double amount, double most, int ticks) {
        if (amount <= 0 || most <= 0 || player.isDead()) {
            return;
        }
        double before = player.getAbsorptionAmount();
        // Only this effect makes room for golden hearts. It also fills all of them, so the amount is set again.
        player.addPotionEffect(new PotionEffect(PotionEffectType.ABSORPTION, ticks,
                (int) Math.ceil(most / 4) - 1, false, false));
        player.setAbsorptionAmount(Math.max(before, Math.min(most, before + amount)));
    }

    /**
     * Strengthens the next direct melee hit.
     *
     * @param key        replaces an earlier boost with the same key
     * @param target     the only target it works on, or {@code null}
     * @param heldWeapon the weapon that must be used, or {@code null}
     * @param onHit      receives the target and the extra damage that was dealt after armor
     */
    public void boostNextHit(Player player, String key, LivingEntity target, String heldWeapon, double seconds,
                             double damage, BiConsumer<LivingEntity, Double> onHit) {
        boosts.computeIfAbsent(player.getUniqueId(), id -> new HashMap<>()).put(key, new Boost(
                target == null ? null : target.getUniqueId(), heldWeapon,
                System.nanoTime() + (long) (seconds * 1e9), damage, onHit));
    }

    /**
     * Hurts whoever strikes the player in the next ticks. Abilities and projectiles do not count.
     *
     * @param onReturn receives everybody who was hurt
     */
    void retaliate(Player player, int ticks, double damage, Consumer<LivingEntity> onReturn) {
        briars.put(player.getUniqueId(), new Briars(tick + ticks, damage, onReturn));
    }

    @EventHandler(priority = EventPriority.MONITOR, ignoreCancelled = true)
    public void onStruck(EntityDamageByEntityEvent event) {
        if (isAbilityRunning() || isEnchantmentRunning() || event.getCause() != DamageCause.ENTITY_ATTACK
                || !(event.getEntity() instanceof Player player) || !(event.getDamager() instanceof LivingEntity attacker)) {
            return;
        }
        Briars armor = briars.get(player.getUniqueId());
        if (armor != null) {
            // Later, so that the hit itself is finished first.
            timeline.later(player, 1, () -> {
                if (strike(player, attacker, armor.damage())) {
                    armor.onReturn().accept(attacker);
                }
            });
        }
    }

    void forget(Player player) {
        boosts.remove(player.getUniqueId());
        briars.remove(player.getUniqueId());
        bound.remove(player.getUniqueId());
        grounded.remove(player.getUniqueId());
        release(player.getUniqueId());
        starved.remove(player.getUniqueId());
    }

    /** Sets how to find out which weapon a player holds. */
    void heldWeapon(Function<Player, String> lookup) {
        heldWeapon = lookup;
    }

    private List<String> matching(EntityDamageByEntityEvent event) {
        if (isAbilityRunning() || isEnchantmentRunning() || event.getCause() != DamageCause.ENTITY_ATTACK
                || !(event.getDamager() instanceof Player player) || !(event.getEntity() instanceof LivingEntity)
                || !boosts.containsKey(player.getUniqueId())) {
            return List.of();
        }
        Map<String, Boost> waiting = boosts.get(player.getUniqueId());
        waiting.values().removeIf(boost -> boost.endNanos() < System.nanoTime());
        String held = heldWeapon.apply(player);
        return waiting.entrySet().stream()
                .filter(entry -> entry.getValue().target() == null
                        || entry.getValue().target().equals(event.getEntity().getUniqueId()))
                .filter(entry -> entry.getValue().heldWeapon() == null || entry.getValue().heldWeapon().equals(held))
                .map(Map.Entry::getKey).toList();
    }

    /** Before BurEnchant, whose damage enchantments then see the boosted hit. */
    @EventHandler(priority = EventPriority.NORMAL, ignoreCancelled = true)
    public void onMelee(EntityDamageByEntityEvent event) {
        for (String key : matching(event)) {
            event.setDamage(event.getDamage() + boosts.get(event.getDamager().getUniqueId()).get(key).damage());
        }
    }

    @EventHandler(priority = EventPriority.MONITOR, ignoreCancelled = true)
    public void afterMelee(EntityDamageByEntityEvent event) {
        for (String key : matching(event)) {
            Boost boost = boosts.get(event.getDamager().getUniqueId()).remove(key);
            double share = event.getDamage() <= 0 ? 0 : event.getFinalDamage() / event.getDamage();
            boost.onHit().accept((LivingEntity) event.getEntity(), boost.damage() * share);
        }
    }

    @EventHandler(priority = EventPriority.MONITOR, ignoreCancelled = true)
    public void afterDamage(EntityDamageEvent event) {
        if (event.getEntity().equals(currentTarget)) {
            landed = true;
        }
    }
}
