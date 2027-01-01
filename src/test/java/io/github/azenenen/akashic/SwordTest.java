package io.github.azenenen.akashic;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

import io.papermc.paper.event.entity.EntityKnockbackEvent;
import java.io.IOException;
import org.bukkit.GameMode;
import org.bukkit.Location;
import org.bukkit.Material;
import org.bukkit.attribute.Attribute;
import org.bukkit.damage.DamageSource;
import org.bukkit.damage.DamageType;
import org.bukkit.entity.Display;
import org.bukkit.entity.EntityType;
import org.bukkit.entity.ItemDisplay;
import org.bukkit.entity.LivingEntity;
import org.bukkit.entity.Player;
import org.bukkit.entity.Wolf;
import org.bukkit.entity.Zombie;
import org.bukkit.event.EventHandler;
import org.bukkit.event.Listener;
import org.bukkit.event.entity.EntityDamageByEntityEvent;
import org.bukkit.event.entity.EntityDamageEvent.DamageCause;
import org.bukkit.event.entity.EntityRegainHealthEvent;
import org.bukkit.event.entity.EntityTeleportEvent;
import org.bukkit.event.player.PlayerTeleportEvent;
import org.bukkit.event.player.PlayerTeleportEvent.TeleportCause;
import org.bukkit.potion.PotionEffectType;
import org.bukkit.util.Vector;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.ValueSource;
import org.mockbukkit.mockbukkit.entity.EntityMock;
import org.mockbukkit.mockbukkit.entity.PlayerMock;

@SuppressWarnings({"UnstableApiUsage", "deprecation"})
class SwordTest extends PluginTestBase {

    @Test
    void echoStrikeCriesThreeTimesAndResonatesOnce() {
        Zombie front = zombie(0.5, 4);
        Zombie behind = zombie(0.5, -4);
        Zombie far = zombie(0.5, 13);
        hold("echo_saber");
        rightClick();
        seconds(0.3);
        assertEquals(5, lost(front));
        seconds(1.2);
        assertEquals(15, lost(front));
        seconds(0.5);
        assertTrue(front.hasPotionEffect(PotionEffectType.SLOWNESS));
        seconds(3);
        assertEquals(23, lost(front));
        assertEquals(23, lost(far));
        assertEquals(0, lost(behind));
    }

    private void floor(int length) {
        for (int x = -8; x <= 8; x++) {
            for (int z = -2; z <= length; z++) {
                player.getWorld().getBlockAt(x, 4, z).setType(Material.STONE);
            }
        }
    }

    @Test
    void theTidalWaveBreaksAtWalls() {
        floor(20);
        Zombie target = zombie(0.5, 12);
        for (int y = 5; y < 8; y++) {
            player.getWorld().getBlockAt(0, y, 4).setType(Material.STONE);
        }
        hold("tidecaller");
        rightClick();
        seconds(3);
        assertEquals(0, lost(target));
        assertEquals(0, player.getWorld().getEntitiesByClass(Display.class).size());
    }

    @Test
    void theTidalWaveComesBack() {
        floor(24);
        Zombie near = zombie(3.5, 4);
        Zombie end = zombie(0.5, 14);
        Zombie beside = zombie(9.5, 4);
        hold("tidecaller");
        rightClick();
        seconds(0.4);
        assertEquals(10, lost(near));
        assertTrue(near.getVelocity().getZ() > 0.5);
        assertEquals(0, lost(end));
        assertTrue(player.getWorld().getEntitiesByClass(Display.class).size() > 20, "the water");
        seconds(0.9);
        assertEquals(10 + 10, lost(end), "carried and then thrown");
        assertTrue(end.getVelocity().getY() > 0.3);
        seconds(1);
        assertTrue(end.getVelocity().getZ() < -0.5, "back to the player");
        seconds(0.7);
        assertEquals(10 + 10 + 10, lost(end));
        assertEquals(10 + 10 + 24, lost(near));
        assertTrue(teleportIsPrevented(near), "cannot stand up at once");
        seconds(2);
        assertFalse(teleportIsPrevented(near));
        assertEquals(0, lost(beside));
        assertEquals(0, player.getWorld().getEntitiesByClass(Display.class).size());
    }

    /** As commands such as /home do. Nobody there must be hurt, and nothing may run through the world behind them. */
    @ParameterizedTest
    @ValueSource(strings = {"tidecaller", "sunbreaker", "stormcaller", "glacial_edge", "astral_devourer", "thornfang",
            "seraphim", "verdant_fang", "abyssal_verdict"})
    void abilitiesDoNotFollowATargetThatTeleports(String key) {
        Location home = new Location(player.getWorld(), 3000, 5, 0.5);
        double reached = 0;
        for (int after : new int[] {5, 57, 85}) {
            Zombie target = zombie(0.5, 5);
            Zombie friend = zombie(3001, 0.5);
            platform.lookedAt = target;
            player.setOp(true);
            run("ak reset " + player.getName());
            hold(key);
            if (after == 5) {
                rightClick();
            } else {
                rightClickAgain();
            }
            server.getScheduler().performTicks(after);
            double before = lost(target);
            reached = Math.max(reached, before);
            ((EntityMock) target).setLocation(home);
            seconds(5);
            assertEquals(before, lost(target), "after " + after + " ticks");
            assertEquals(0, lost(friend), "after " + after + " ticks");
            target.remove();
            friend.remove();
        }
        assertTrue(reached > 10, "the ability worked: " + reached);
    }

    @ParameterizedTest
    @ValueSource(strings = {"tidecaller", "sunbreaker", "crimson_moon", "astral_devourer", "abyssal_verdict"})
    void abilitiesDoNotRunAfterAPlayerWhoTeleports(String key) {
        platform.lookedAt = zombie(0.5, 5);
        hold(key);
        rightClick();
        seconds(0.5);
        player.setLocation(new Location(player.getWorld(), 3000, 5, 0.5));
        for (int tick = 0; tick < 160; tick++) {
            server.getScheduler().performOneTick();
            for (Display display : player.getWorld().getEntitiesByClass(Display.class)) {
                double x = display.getLocation().getX();
                assertTrue(x < 60 || x > 2900, "at " + x);
            }
        }
        platform.particles = 0;
        seconds(1);
        assertEquals(0, platform.particles, "it has ended");
        assertEquals(0, player.getWorld().getEntitiesByClass(Display.class).size());
    }

    /** Whoever died and is back must not be hit by what was meant for their last life. */
    @Test
    void theBladeFallsWhereTheMarkedTargetDies() {
        Zombie marked = zombie(0.5, 8);
        Zombie beside = zombie(3, 8);
        platform.lookedAt = marked;
        hold("abyssal_verdict");
        rightClick();
        seconds(1);
        assertEquals(0, lost(beside));
        marked.setHealth(0);
        seconds(0.4);
        assertEquals(12, lost(beside));
        seconds(4);
        assertEquals(12, lost(beside), "only once");
    }

    @Test
    void theSunFollowsThePlayerAndFallsOnTheTarget() {
        Zombie near = zombie(3, 0.5);
        Zombie aimed = zombie(0.5, 16);
        Zombie far = zombie(10, 0.5);
        double health = player.getHealth();
        platform.lookedAt = aimed;
        hold("sunbreaker");
        rightClick();
        for (Zombie target : new Zombie[] {near, aimed}) {
            assertEquals(10, lost(target));
            assertEquals(80, target.getFireTicks());
            assertTrue(teleportIsPrevented(target));
        }
        assertEquals(0, lost(far));
        platform.lookedAt = null;
        seconds(2.2);
        assertEquals(10 + 4 * 4, lost(near));
        assertEquals(10 + 4 * 4, lost(aimed), "still burns whom the player looked at");
        assertFalse(teleportIsPrevented(aimed));
        // Everything the sun shines on is near the player, wherever that is.
        player.teleport(new Location(player.getWorld(), 10.5, 5, 3));
        seconds(1.9);
        assertEquals(4 * 4, lost(far), "the sun came along");
        assertEquals(10 + 8 * 4, lost(aimed));
        seconds(0.6);
        assertEquals(10 + 8 * 4 + 26, lost(aimed));
        assertTrue(teleportIsPrevented(aimed), "held once more");
        assertEquals(4 * 4, lost(far), "out of reach of the explosion");
        assertEquals(health, player.getHealth());
        seconds(3);
        assertEquals(10 + 8 * 4 + 26, lost(aimed));
        assertEquals(0, player.getWorld().getEntitiesByClass(Display.class).size());
    }

    @Test
    void nobodyLeavesTheThornPrison() {
        Zombie target = zombie(0.5, 17);
        Zombie late = zombie(0.5, 40);
        Zombie outside = zombie(0.5, 9);
        platform.lookedAt = target;
        hold("thornfang");
        rightClick();
        seconds(0.2);
        assertEquals(5, lost(target), "held at once");
        assertEquals(6, target.getPotionEffect(PotionEffectType.SLOWNESS).getAmplifier());
        assertTrue(teleportIsPrevented(target));
        assertFalse(teleportIsPrevented(late));
        seconds(2);
        double before = lost(target);
        late.teleport(target.getLocation());
        seconds(0.5);
        assertTrue(lost(target) > before);
        assertTrue(teleportIsPrevented(late), "whoever comes in is caught as well");
        seconds(1.1);
        assertEquals(8 * 5, lost(target), 1e-9);
        seconds(0.5);
        assertEquals(8 * 5 + 22, lost(target), 1e-9);
        assertEquals(0, lost(outside));
        assertFalse(teleportIsPrevented(target));
        assertFalse(teleportIsPrevented(late));
        seconds(2);
        assertEquals(0, player.getWorld().getEntitiesByClass(Display.class).size());
    }

    /** What an enderman does to get away. */
    private static boolean teleportIsPrevented(LivingEntity mob) {
        return !new EntityTeleportEvent(mob, mob.getLocation(), mob.getLocation().add(9, 0, 0)).callEvent();
    }

    private static boolean teleportIsPrevented(Player target, TeleportCause cause) {
        return !new PlayerTeleportEvent(target, target.getLocation(), target.getLocation().add(9, 0, 0), cause)
                .callEvent();
    }

    @Test
    void heldPlayersCanOnlyBeTeleportedByTheServer() {
        PlayerMock other = addPlayer("Other");
        other.teleport(new Location(player.getWorld(), 0.5, 5, 6));
        other.getAttribute(Attribute.GENERIC_MAX_HEALTH).setBaseValue(200);
        platform.lookedAt = other;
        for (String key : new String[] {"thornfang", "seraphim", "verdant_fang"}) {
            other.setHealth(200);
            assertFalse(teleportIsPrevented(other, TeleportCause.ENDER_PEARL), key);
            hold(key);
            rightClickAgain();
            seconds(0.5);
            assertTrue(teleportIsPrevented(other, TeleportCause.ENDER_PEARL), key);
            assertTrue(teleportIsPrevented(other, TeleportCause.CHORUS_FRUIT), key);
            assertFalse(teleportIsPrevented(other, TeleportCause.COMMAND), key);
            assertFalse(teleportIsPrevented(player, TeleportCause.ENDER_PEARL), key);
            seconds(5);
        }
    }

    @Test
    void thornsHurtWhoeverStrikesTheirOwner() {
        Zombie attacker = zombie(0.5, 1.5);
        platform.lookedAt = zombie(0.5, 17);
        hold("thornfang");
        strike(attacker);
        seconds(0.1);
        assertEquals(0, lost(attacker));
        rightClick();
        strike(attacker);
        seconds(0.1);
        assertEquals(12, lost(attacker));
        seconds(6);
        strike(attacker);
        seconds(0.1);
        assertEquals(12, lost(attacker), "they wither");
    }

    private void strike(LivingEntity attacker) {
        new EntityDamageByEntityEvent(attacker, player, DamageCause.ENTITY_ATTACK,
                DamageSource.builder(DamageType.MOB_ATTACK).withCausingEntity(attacker).withDirectEntity(attacker)
                        .build(), 1).callEvent();
    }


    @Test
    void theBlackHoleFeedsThePlayerAndStarsFallInTheEnd() {
        Zombie center = zombie(0.5, 17);
        Zombie side = zombie(5, 17);
        Zombie outside = zombie(9.5, 17);
        platform.lookedAt = center;
        player.setHealth(10);
        hold("astral_devourer");
        rightClick();
        seconds(0.3);
        assertEquals(4, lost(side));
        assertTrue(side.getVelocity().getX() < -0.3);
        assertTrue(teleportIsPrevented(side));
        assertEquals(10, player.getHealth(), "the life is still on its way");
        seconds(2.1);
        assertEquals(5 * 4, lost(side));
        assertTrue(player.getHealth() > 12, "" + player.getHealth());
        seconds(0.3);
        assertEquals(5 * 4 + 24, lost(side));
        seconds(2);
        assertEquals(5 * 4 + 24 + 3 * 5, lost(side));
        assertEquals(5 * 4 + 24 + 3 * 5, lost(center), "the stars take turns");
        assertEquals(10 + 5 * 1, player.getHealth());
        assertEquals(0, lost(outside));
        seconds(2);
        assertEquals(0, player.getWorld().getEntitiesByClass(Display.class).size());
    }

    /** What makes Echo Saber special. */
    @ParameterizedTest
    @ValueSource(strings = {"echo_saber", "sunbreaker", "thornfang", "tidecaller", "void_reaver", "glacial_edge",
            "blood_oath", "seraphim", "verdant_fang", "stormcaller", "abyssal_verdict", "astral_devourer", "paradox",
            "gemini"})
    void onlyEchoSaberIgnoresArmor(String key) {
        floor(12);
        Zombie target = zombie(0.5, 3);
        platform.lookedAt = target;
        platform.attackStrength = 1;
        double[] piercing = countPiercing(target);
        hold(key);
        seconds(0.3);
        rightClick();
        for (int i = 0; i < 4; i++) {
            target.setNoDamageTicks(0);
            swing(target, 10);
            seconds(1);
        }
        seconds(4);
        assertTrue(lost(target) > 55, "" + lost(target));
        assertEquals(key.equals("echo_saber") ? 3 * 5 + 8 + 4 * 3 : 0, piercing[0]);
    }

    @Test
    void nobodyHealsInTheVoid() {
        Zombie target = zombie(0.5, 8);
        Zombie outside = zombie(0.5, 20);
        Zombie boss = zombie(1.5, 8);
        boss.addScoreboardTag("akashic.boss");
        platform.lookedAt = target;
        assertTrue(heals(target));
        hold("void_reaver");
        rightClick();
        seconds(5);
        assertFalse(heals(target));
        assertTrue(heals(outside));
        assertTrue(heals(boss));
        seconds(1.5);
        assertTrue(heals(target));
    }

    private static boolean heals(LivingEntity target) {
        return new EntityRegainHealthEvent(target, 1, EntityRegainHealthEvent.RegainReason.SATIATED).callEvent();
    }

    /** A server pushes the target with every hit, which the mocked one does not. */
    @Test
    @SuppressWarnings("UnstableApiUsage")
    void bladesDoNotThrowTheirTargetsOutOfTheArea() {
        int[] pushes = {0};
        server.getPluginManager().registerEvents(new Listener() {
            @EventHandler
            public void on(EntityDamageByEntityEvent event) {
                if (new EntityKnockbackEvent(event.getEntity(),
                        EntityKnockbackEvent.Cause.ENTITY_ATTACK, new Vector(0, 0.4, 0.4)).callEvent()) {
                    pushes[0]++;
                }
            }
        }, plugin);
        platform.lookedAt = zombie(0.5, 4);
        for (String key : new String[] {"thornfang", "glacial_edge", "paradox"}) {
            hold(key);
            rightClickAgain();
            seconds(6);
            assertEquals(0, pushes[0], key);
        }
        assertTrue(new EntityKnockbackEvent(platform.lookedAt, EntityKnockbackEvent.Cause.ENTITY_ATTACK,
                new Vector(0, 0.4, 0.4)).callEvent(), "only during these hits");
        hold("echo_saber");
        rightClickAgain();
        seconds(3);
        assertTrue(pushes[0] > 0, "waves of sound still push");
    }

    @Test
    void everyRiftOfTheVoidSendsABlade() {
        Zombie center = zombie(0.5, 10);
        Zombie side = zombie(3, 10);
        Zombie far = zombie(0.5, 16);
        platform.lookedAt = center;
        hold("void_reaver");
        rightClick();
        seconds(0.3);
        assertEquals(1, lost(side));
        assertTrue(side.getVelocity().getX() < 0);
        assertFalse(player.getWorld().getEntitiesByClass(Display.class).isEmpty(), "rifts");
        seconds(0.4);
        assertFalse(player.getWorld().getEntitiesByClass(ItemDisplay.class).isEmpty(), "blades");
        seconds(0.8);
        assertTrue(lost(side) > 6 && lost(side) < 41, "one after another, not " + lost(side));
        seconds(1.5);
        assertEquals(1 + 8 * 5 + 28, lost(side));
        assertEquals(0, lost(far));
    }

    @Test
    void timeStopsAndEveryBladeStrikesAfterwards() {
        Zombie target = zombie(0.5, 4);
        Zombie boss = zombie(3, 2);
        boss.addScoreboardTag("akashic.boss");
        Zombie dead = zombie(-3, 2);
        Zombie late = zombie(0.5, 12);
        hold("paradox");
        rightClick();
        assertEquals(6, lost(target));
        assertTrue(target.hasPotionEffect(PotionEffectType.SLOWNESS));
        assertEquals(3, target.getPotionEffect(PotionEffectType.MINING_FATIGUE).getAmplifier(), "the arms as well");
        assertFalse(boss.hasPotionEffect(PotionEffectType.SLOWNESS));
        player.setHealth(9);
        seconds(1.8);
        assertEquals(6, lost(target), "time stands still");
        assertTrue(platform.still.contains(target.getUniqueId()));
        assertTrue(teleportIsPrevented(target));
        assertFalse(platform.still.contains(boss.getUniqueId()));
        assertEquals(9, player.getHealth());
        assertTrue(player.getWorld().getEntitiesByClass(ItemDisplay.class).size() >= 6, "blades in the air");
        late.teleport(target.getLocation());
        dead.setHealth(0);
        seconds(0.3);
        assertEquals(17, player.getHealth(), "8 of the 11 points come back");
        seconds(1);
        assertEquals(6 * 6 + 32, lost(target));
        assertEquals(68, lost(boss));
        assertEquals(0, lost(late));
        assertEquals(0, platform.still.size());
    }

    @Test
    void stoppedTimeDoesNotHealAboveTheStart() {
        player.setHealth(6);
        hold("paradox");
        rightClick();
        player.setHealth(5);
        seconds(3);
        assertEquals(6, player.getHealth());
        assertEquals(0, player.getWorld().getEntitiesByClass(Display.class).size());
    }

    /** Clicks within a quarter of a second count as one, by the real clock. */
    private void rightClickAgain() {
        try {
            Thread.sleep(260);
        } catch (InterruptedException exception) {
            throw new IllegalStateException(exception);
        }
        rightClick();
    }

    @Test
    void everybodyButBossesFreezesUntilTheIceShatters() {
        Zombie target = zombie(0.5, 17);
        Zombie boss = zombie(1.5, 17);
        boss.addScoreboardTag("akashic.boss");
        platform.lookedAt = target;
        hold("glacial_edge");
        rightClick();
        assertEquals(10, lost(target));
        assertEquals(10, lost(boss));
        assertEquals(6, target.getPotionEffect(PotionEffectType.SLOWNESS).getAmplifier());
        assertEquals(5, target.getPotionEffect(PotionEffectType.MINING_FATIGUE).getAmplifier(), "heavy arms");
        assertTrue(teleportIsPrevented(target));
        assertFalse(boss.hasPotionEffect(PotionEffectType.SLOWNESS));
        assertFalse(boss.hasPotionEffect(PotionEffectType.MINING_FATIGUE));
        assertFalse(teleportIsPrevented(boss));
        seconds(2.2);
        assertEquals(10 + 4 * 2, lost(target));
        seconds(0.4);
        assertEquals(10 + 4 * 2 + 24, lost(target));
        assertEquals(lost(target), lost(boss));
        assertFalse(teleportIsPrevented(target));
    }

    @Test
    void bloodPactCostsHealthAndStrengthensOneHit() {
        Zombie target = zombie(0.5, 2);
        hold("blood_oath");
        rightClick();
        assertEquals(18, player.getHealth());
        assertEquals(6, player.getAbsorptionAmount());
        player.setHealth(5);
        swing(target, 5);
        seconds(0.1);
        assertEquals(5 + 18, lost(target));
        assertEquals(5 + 2 + 18 / 2.0, player.getHealth(), 1e-9);
        assertEquals(6, player.getAbsorptionAmount());
        target.setNoDamageTicks(0);
        swing(target, 5);
        seconds(0.1);
        assertEquals(28, lost(target));
    }

    @Test
    void bloodPactDrinksFromEverybodyAround() {
        Zombie target = zombie(0.5, 2);
        Zombie near = zombie(2.5, 3);
        Zombie far = zombie(0.5, 9);
        hold("blood_oath");
        rightClick();
        swing(target, 5);
        seconds(2);
        assertEquals(4, lost(near));
        assertEquals(0, lost(far));
        assertEquals(20, player.getHealth());
        assertEquals(10, player.getAbsorptionAmount(), "everything above full health, up to the limit");
    }

    @Test
    void bloodPactNeverKillsAndKeepsTheCooldownFree() {
        hold("blood_oath");
        player.setHealth(5);
        rightClick();
        assertEquals(5, player.getHealth());
        assertTrue(actionBar().contains("enough health"));
        player.setHealth(20);
        rightClickAgain();
        assertEquals(18, player.getHealth());
    }

    @Test
    void divineJudgmentHoldsFromFarAway() {
        Zombie target = zombie(0.5, 22);
        platform.lookedAt = target;
        hold("seraphim");
        rightClick();
        assertEquals(2, lost(target));
        assertTrue(teleportIsPrevented(target));
        assertEquals(4, player.getAbsorptionAmount(), "golden hearts");
        assertTrue(player.hasPotionEffect(PotionEffectType.RESISTANCE));
        seconds(1.3);
        assertEquals(2 + 6 * 2, lost(target), "six blades");
        seconds(0.15);
        assertEquals(2 + 6 * 2 + 26, lost(target));
        assertTrue(teleportIsPrevented(target));
        seconds(1.1);
        assertFalse(teleportIsPrevented(target));
    }

    @Test
    void thePlaceStaysHoly() {
        Zombie target = zombie(0.5, 3);
        Zombie later = zombie(0.5, 30);
        platform.lookedAt = target;
        hold("seraphim");
        rightClick();
        seconds(1.5);
        player.setHealth(10);
        later.teleport(target.getLocation());
        seconds(6);
        assertEquals(2 + 6 * 2 + 26 + 10, lost(target));
        assertEquals(10, lost(later));
        assertEquals(12.5, player.getHealth(), 1e-9);
        assertEquals(0, player.getWorld().getEntitiesByClass(Display.class).size());
    }

    @Test
    void naturesWrathSeizesSixEnemiesAndBites() {
        for (int i = 0; i < 8; i++) {
            zombie(1 + i * 0.4, 2);
        }
        hold("verdant_fang");
        rightClick();
        seconds(0.3);
        assertEquals(6, player.getWorld().getEntitiesByClass(Zombie.class).stream()
                .filter(zombie -> lost(zombie) == 16 && teleportIsPrevented(zombie)).count());
        assertEquals(2, player.getWorld().getEntitiesByClass(Zombie.class).stream()
                .filter(zombie -> lost(zombie) == 0).count());
    }

    @Test
    void venomBringsHealthUntilTheFangsSnapShut() {
        Zombie target = zombie(0.5, 10.5);
        Zombie away = zombie(-4, 0.5);
        Zombie far = zombie(0.5, 14);
        hold("verdant_fang");
        player.setHealth(10);
        rightClick();
        seconds(1);
        assertEquals(16 + 3, lost(target));
        // As another plugin could do it. An ordinary teleport would be prevented.
        ((EntityMock) away).setLocation(new Location(player.getWorld(), 0.5, 5, 60));
        double before = lost(away);
        seconds(2.5);
        assertEquals(16 + 6 * 3, lost(target));
        assertTrue(teleportIsPrevented(target));
        seconds(0.4);
        assertEquals(16 + 6 * 3 + 18, lost(target));
        assertFalse(teleportIsPrevented(target));
        assertEquals(before, lost(away));
        assertEquals(0, lost(far));
        seconds(2);
        assertEquals(12, player.getHealth(), 1e-9);
        assertEquals(0, player.getWorld().getEntitiesByClass(Display.class).size());
    }

    @Test
    void thunderclapHasALimitAndNeverBurnsBlocks() {
        for (int i = 0; i < 8; i++) {
            zombie(i * 0.5, 7);
        }
        platform.lookedAt = player.getWorld().getEntitiesByClass(Zombie.class).iterator().next();
        hold("stormcaller");
        rightClick();
        seconds(0.2);
        assertEquals(6, player.getWorld().getEntitiesByClass(Zombie.class).stream()
                .filter(zombie -> lost(zombie) == 8 && teleportIsPrevented(zombie)).count());
        assertEquals(1, platform.lightning.size(), "only looks like lightning, and only once at a time");
        assertTrue(player.hasPotionEffect(PotionEffectType.SPEED));
        seconds(4);
        assertEquals(7, platform.lightning.size());
    }

    @Test
    void theStormFollowsItsTarget() {
        Zombie target = zombie(0.5, 18);
        platform.lookedAt = target;
        hold("stormcaller");
        rightClick();
        seconds(0.2);
        assertEquals(8, lost(target));
        ((EntityMock) target).setLocation(new Location(player.getWorld(), 5.5, 5, 18));
        seconds(1.5);
        assertEquals(4 * 8, lost(target));
        ((EntityMock) target).setLocation(new Location(player.getWorld(), 10.5, 5, 18));
        seconds(1.8);
        assertEquals(6 * 8 + 24, lost(target), "out of reach of the place where it began");
        seconds(2);
        assertEquals(6 * 8 + 24, lost(target));
        assertEquals(0, player.getWorld().getEntitiesByClass(Display.class).size());
    }

    @Test
    void executionMarkWaitsForTheHitOnTheMarkedTarget() {
        Zombie marked = zombie(0.5, 18);
        Zombie other = zombie(0.5, 2);
        hold("abyssal_verdict");
        player.setRotation(90, 0);
        rightClick();
        assertTrue(actionBar().contains("No target"));
        player.setRotation(0, 0);
        platform.lookedAt = marked;
        rightClickAgain();
        assertEquals(5, lost(marked));
        seconds(0.2);
        assertTrue(marked.getVelocity().getZ() < -0.5, "dragged to the player");
        assertTrue(teleportIsPrevented(marked));
        swing(other, 4);
        assertEquals(4, lost(other));
        marked.setNoDamageTicks(0);
        swing(marked, 4);
        assertEquals(5 + 4 + 12, lost(marked));
        seconds(0.1);
        assertEquals(5 + 4 + 12 + 28, lost(marked));
        marked.setNoDamageTicks(0);
        swing(marked, 4);
        seconds(4);
        assertEquals(5 + 4 + 12 + 28 + 4, lost(marked), "only once");
        assertEquals(4, lost(other));
        assertEquals(0, player.getWorld().getEntitiesByClass(Display.class).size());
    }

    @Test
    void theVerdictComesWithoutAHitAsWell() {
        Zombie marked = zombie(0.5, 10);
        Zombie beside = zombie(3, 10);
        marked.setHealth(90);
        hold("abyssal_verdict");
        // Nobody is in the middle of the view, but somebody is close to it.
        player.getWorld().getBlockAt(0, 6, 12).setType(Material.STONE);
        rightClick();
        assertEquals(85, marked.getHealth());
        seconds(2.9);
        assertEquals(85, marked.getHealth());
        assertEquals(0, lost(beside));
        seconds(0.3);
        assertEquals(85 - 28 - 12, marked.getHealth(), "harder on the weak");
        assertEquals(12, lost(beside));
    }

    @Test
    void cooldownSurvivesOtherItemsAndRejoining() {
        Zombie near = zombie(2, 0.5);
        hold("sunbreaker");
        rightClick();
        assertEquals(10, lost(near));
        hold("sunbreaker");
        rightClickAgain();
        assertEquals(10, lost(near));
        assertTrue(actionBar().contains("ready in"));
        player.disconnect();
        player.reconnect();
        hold("sunbreaker");
        rightClickAgain();
        assertEquals(10, lost(near));
        player.setOp(true);
        run("ak reset " + player.getName());
        rightClickAgain();
        assertEquals(20, lost(near));
    }

    @Test
    void protectionPluginsStopDamageAndSideEffects() {
        server.getPluginManager().registerEvents(new Listener() {
            @EventHandler
            public void on(EntityDamageByEntityEvent event) {
                event.setCancelled(true);
            }
        }, plugin);
        Zombie target = zombie(0.5, 4);
        platform.lookedAt = target;
        for (String key : new String[] {"sunbreaker", "tidecaller", "void_reaver", "thornfang", "glacial_edge",
                "seraphim", "verdant_fang", "paradox", "stormcaller", "abyssal_verdict", "astral_devourer"}) {
            hold(key);
            rightClickAgain();
            assertFalse(teleportIsPrevented(target), key);
            seconds(3);
        }
        assertEquals(0, lost(target));
        assertTrue(target.getFireTicks() <= 0);
        assertFalse(target.hasPotionEffect(PotionEffectType.SLOWNESS));
        assertEquals(0, target.getVelocity().length(), 1e-9);
    }

    private LivingEntity mob(EntityType type) {
        LivingEntity mob = (LivingEntity) player.getWorld().spawnEntity(
                new Location(player.getWorld(), 2, 5, 0.5), type);
        mob.getAttribute(Attribute.GENERIC_MAX_HEALTH).setBaseValue(200);
        mob.setHealth(200);
        return mob;
    }

    /** Before version 2 abilities did not hurt villagers and golems. */
    @Test
    void abilitiesHurtEveryKindOfMobAndPlayers() {
        LivingEntity golem = mob(EntityType.IRON_GOLEM);
        LivingEntity snowman = mob(EntityType.SNOW_GOLEM);
        LivingEntity chicken = mob(EntityType.CHICKEN);
        PlayerMock other = addPlayer("Other");
        other.teleport(new Location(player.getWorld(), 0.5, 5, 2));
        hold("sunbreaker");
        rightClick();
        assertEquals(10, lost(golem));
        assertEquals(10, lost(snowman));
        assertEquals(10, lost(chicken));
        assertEquals(10, other.getHealth());
    }

    @Test
    void serversCanStillProtectMobsAndPeacefulWorlds() throws IOException {
        LivingEntity golem = mob(EntityType.IRON_GOLEM);
        Player other = server.addPlayer();
        other.teleport(new Location(player.getWorld(), 0.5, 5, 2));
        player.getWorld().setPVP(false);
        change("config.yml", "protected-entities: []", "protected-entities: [IRON_GOLEM]");
        player.setOp(true);
        run("ak reload");
        hold("sunbreaker");
        rightClick();
        assertEquals(0, lost(golem));
        assertEquals(20, other.getHealth());
    }

    @Test
    void ownPetsAreSafeUnlessTurnedOff() throws IOException {
        Wolf wolf = (Wolf) mob(EntityType.WOLF);
        wolf.setOwner(player);
        hold("sunbreaker");
        rightClick();
        assertEquals(0, lost(wolf));
        change("config.yml", "protect-own-pets: true", "protect-own-pets: false");
        player.setOp(true);
        run("ak reload");
        run("ak reset " + player.getName());
        rightClickAgain();
        assertEquals(10, lost(wolf));
    }

    @Test
    void shownBlocksAndItemsDisappear() {
        Zombie target = zombie(0.5, 6);
        platform.lookedAt = target;
        for (String key : new String[] {"sunbreaker", "thornfang", "void_reaver", "glacial_edge", "seraphim",
                "verdant_fang", "stormcaller", "abyssal_verdict", "astral_devourer", "paradox"}) {
            target.setHealth(200);
            hold(key);
            rightClickAgain();
            seconds(0.3);
            assertFalse(player.getWorld().getEntitiesByClass(Display.class).isEmpty(), key);
            seconds(8);
            assertEquals(0, player.getWorld().getEntitiesByClass(Display.class).size(), key);
        }
        player.setOp(true);
        run("ak reset " + player.getName());
        hold("glacial_edge");
        rightClickAgain();
        player.openInventory(server.createInventory(null, 9));
        plugin.onDisable();
        assertEquals(0, player.getWorld().getEntitiesByClass(Display.class).size());
    }

    @Test
    void spectatorsAndDisabledWorldsCannotUseAbilities() throws IOException {
        Zombie near = zombie(2, 0.5);
        hold("sunbreaker");
        player.setGameMode(GameMode.SPECTATOR);
        rightClick();
        player.setGameMode(GameMode.SURVIVAL);
        change("config.yml", "disabled-worlds: []", "disabled-worlds: [" + player.getWorld().getName() + "]");
        player.setOp(true);
        assertTrue(run("ak reload").contains("Reloaded"));
        rightClickAgain();
        assertEquals(0, lost(near));
    }
}
