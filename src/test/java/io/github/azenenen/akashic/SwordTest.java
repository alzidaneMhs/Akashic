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
import org.bukkit.potion.PotionEffectType;
import org.bukkit.util.Vector;
import org.junit.jupiter.api.Test;
import org.mockbukkit.mockbukkit.entity.PlayerMock;

class SwordTest extends PluginTestBase {

    @Test
    void echoStrikeCriesThreeTimesAndResonatesOnce() {
        Zombie front = zombie(0.5, 4);
        Zombie behind = zombie(0.5, -4);
        Zombie far = zombie(0.5, 13);
        hold("echo_saber");
        rightClick();
        seconds(0.3);
        assertEquals(4, lost(front));
        seconds(1.2);
        assertEquals(12, lost(front));
        seconds(0.5);
        assertTrue(front.hasPotionEffect(PotionEffectType.SLOWNESS));
        seconds(3);
        assertEquals(18, lost(front));
        assertEquals(18, lost(far));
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
    void theTidalWaveCarriesEverybodyAndBreaks() {
        floor(20);
        Zombie near = zombie(3.5, 4);
        Zombie end = zombie(0.5, 14);
        Zombie beside = zombie(9, 4);
        hold("tidecaller");
        rightClick();
        seconds(0.5);
        assertEquals(8, lost(near));
        assertTrue(near.getVelocity().getZ() > 0.5);
        assertEquals(0, lost(end));
        assertTrue(player.getWorld().getEntitiesByClass(Display.class).size() > 20, "the water");
        seconds(3);
        assertEquals(16, lost(end), "carried and then thrown");
        assertTrue(end.getVelocity().getY() > 0.5);
        assertEquals(0, lost(beside));
        assertEquals(0, player.getWorld().getEntitiesByClass(Display.class).size());
    }

    @Test
    void solarBurstBurnsOnlyThoseInRange() {
        Zombie near = zombie(3, 0.5);
        Zombie far = zombie(9, 0.5);
        double health = player.getHealth();
        hold("sunbreaker");
        rightClick();
        assertEquals(12, lost(near));
        assertEquals(100, near.getFireTicks());
        assertEquals(0, lost(far));
        assertEquals(health, player.getHealth());
    }

    @Test
    void thornPrisonHoldsAndHurtsRepeatedly() {
        Zombie target = zombie(0.5, 5);
        platform.lookedAt = target;
        hold("thornfang");
        rightClick();
        seconds(0.5);
        assertEquals(6, target.getPotionEffect(PotionEffectType.SLOWNESS).getAmplifier());
        seconds(4);
        assertEquals(6 * (2 + 2) + 6, lost(target), 1e-9);
    }

    @Test
    void singularitiesPullAndExplode() {
        Zombie center = zombie(0.5, 7);
        Zombie side = zombie(3, 7);
        platform.lookedAt = center;
        hold("astral_devourer");
        rightClick();
        seconds(0.5);
        assertTrue(side.getVelocity().getX() < 0);
        seconds(3);
        assertEquals(18, lost(side));
    }

    /** Counts the damage that ignores armor. */
    private double[] countPiercing(LivingEntity target) {
        double[] sum = {0};
        server.getPluginManager().registerEvents(new Listener() {
            @EventHandler
            public void on(EntityDamageByEntityEvent event) {
                if (event.getEntity().equals(target) && event.getCause() == DamageCause.MAGIC) {
                    sum[0] += event.getDamage();
                }
            }
        }, plugin);
        return sum;
    }

    /** A server pushes the target with every hit, which the mocked one does not. */
    @Test
    @SuppressWarnings("UnstableApiUsage")
    void bladesDoNotThrowTheirTargetsOutOfTheArea() {
        int[] pushes = {0};
        server.getPluginManager().registerEvents(new Listener() {
            @EventHandler
            public void on(EntityDamageByEntityEvent event) {
                if (event.getCause() == DamageCause.MAGIC && new EntityKnockbackEvent(event.getEntity(),
                        EntityKnockbackEvent.Cause.ENTITY_ATTACK, new Vector(0, 0.4, 0.4)).callEvent()) {
                    pushes[0]++;
                }
            }
        }, plugin);
        platform.lookedAt = zombie(0.5, 4);
        for (String key : new String[] {"void_reaver", "seraphim", "paradox"}) {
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
        double[] piercing = countPiercing(side);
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
        assertTrue(lost(side) > 3 && lost(side) < 17, "one after another, not " + lost(side));
        seconds(1.5);
        assertEquals(1 + 8 * 2 + 10 + 4, lost(side));
        assertEquals(8 * 2 + 4, piercing[0]);
        assertEquals(0, lost(far));
    }

    @Test
    void timeStopsAndEveryBladeStrikesAfterwards() {
        Zombie target = zombie(0.5, 4);
        Zombie boss = zombie(3, 2);
        boss.addScoreboardTag("akashic.boss");
        Zombie escaped = zombie(-3, 2);
        Zombie late = zombie(0.5, 12);
        double[] piercing = countPiercing(target);
        hold("paradox");
        rightClick();
        assertEquals(2, lost(target));
        assertTrue(target.hasPotionEffect(PotionEffectType.SLOWNESS));
        assertFalse(boss.hasPotionEffect(PotionEffectType.SLOWNESS));
        player.setHealth(9);
        seconds(1.8);
        assertEquals(2, lost(target), "time stands still");
        assertEquals(9, player.getHealth());
        assertTrue(player.getWorld().getEntitiesByClass(ItemDisplay.class).size() >= 6, "blades in the air");
        late.teleport(target.getLocation());
        escaped.teleport(new Location(player.getWorld(), 0.5, 5, 40));
        seconds(0.3);
        assertEquals(17, player.getHealth(), "8 of the 11 points come back");
        seconds(1);
        assertEquals(6 * 2 + 6, lost(target));
        assertEquals(18, piercing[0]);
        assertEquals(18, lost(boss));
        assertEquals(2, lost(escaped));
        assertEquals(0, lost(late));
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
    void bossesCannotBeSlowed() {
        Zombie target = zombie(0.5, 5);
        Zombie boss = zombie(1.5, 5);
        boss.addScoreboardTag("akashic.boss");
        platform.lookedAt = target;
        hold("glacial_edge");
        rightClick();
        assertEquals(11, lost(target));
        assertEquals(11, lost(boss));
        assertTrue(target.hasPotionEffect(PotionEffectType.SLOWNESS));
        assertFalse(boss.hasPotionEffect(PotionEffectType.SLOWNESS));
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
        assertEquals(17 + 4, lost(target));
        assertEquals(5 + 1 + (12 + 4) / 2.0, player.getHealth(), 1e-9);
        assertEquals(6, player.getAbsorptionAmount());
        target.setNoDamageTicks(0);
        swing(target, 5);
        seconds(0.1);
        assertEquals(26, lost(target));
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
    void divineJudgmentComesLater() {
        Zombie target = zombie(0.5, 8);
        platform.lookedAt = target;
        hold("seraphim");
        rightClick();
        seconds(0.4);
        assertEquals(1, lost(target));
        assertEquals(3, target.getPotionEffect(PotionEffectType.SLOWNESS).getAmplifier(), "cannot run away");
        seconds(0.45);
        assertEquals(1 + 15 + 6, lost(target));
        assertTrue(target.hasPotionEffect(PotionEffectType.SLOWNESS));
    }

    @Test
    void thePlaceStaysHoly() {
        Zombie target = zombie(0.5, 3);
        Zombie later = zombie(0.5, 20);
        platform.lookedAt = target;
        hold("seraphim");
        rightClick();
        seconds(0.9);
        player.setHealth(10);
        later.teleport(target.getLocation());
        seconds(5);
        assertEquals(1 + 15 + 6 + 8, lost(target));
        assertEquals(8, lost(later));
        assertEquals(12, player.getHealth(), 1e-9);
        assertEquals(0, player.getWorld().getEntitiesByClass(Display.class).size());
    }

    @Test
    void naturesWrathIsLimitedToFiveTargets() {
        for (int i = 0; i < 7; i++) {
            zombie(1 + i * 0.4, 2);
        }
        hold("verdant_fang");
        player.setHealth(10);
        rightClick();
        assertEquals(12, player.getHealth(), 1e-9);
        assertEquals(5, player.getWorld().getEntitiesByClass(Zombie.class).stream()
                .filter(zombie -> lost(zombie) == 8 + 4).count());
        assertTrue(player.hasPotionEffect(PotionEffectType.REGENERATION));
    }

    @Test
    void thunderclapHasALimitAndNeverBurnsBlocks() {
        for (int i = 0; i < 6; i++) {
            zombie(i * 0.5, 7);
        }
        platform.lookedAt = player.getWorld().getEntitiesByClass(Zombie.class).iterator().next();
        hold("stormcaller");
        rightClick();
        assertEquals(4, platform.lightning.size());
    }

    @Test
    void executionMarkOnlyWorksOnTheMarkedTarget() {
        Zombie marked = zombie(0.5, 5);
        Zombie other = zombie(2, 5);
        hold("abyssal_verdict");
        rightClick();
        assertTrue(actionBar().contains("No target"));
        platform.lookedAt = marked;
        rightClickAgain();
        swing(other, 4);
        assertEquals(4, lost(other));
        swing(marked, 4);
        assertEquals(20, lost(marked));
        marked.setNoDamageTicks(0);
        swing(marked, 4);
        assertEquals(24, lost(marked));
    }

    @Test
    void cooldownSurvivesOtherItemsAndRejoining() {
        Zombie near = zombie(2, 0.5);
        hold("sunbreaker");
        rightClick();
        assertEquals(12, lost(near));
        hold("sunbreaker");
        rightClickAgain();
        assertEquals(12, lost(near));
        assertTrue(actionBar().contains("ready in"));
        player.disconnect();
        player.reconnect();
        hold("sunbreaker");
        rightClickAgain();
        assertEquals(12, lost(near));
        player.setOp(true);
        run("ak reset " + player.getName());
        rightClickAgain();
        assertEquals(24, lost(near));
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
                "seraphim", "paradox"}) {
            hold(key);
            rightClickAgain();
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
        assertEquals(12, lost(golem));
        assertEquals(12, lost(snowman));
        assertEquals(12, lost(chicken));
        assertEquals(8, other.getHealth());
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
        assertEquals(12, lost(wolf));
    }

    @Test
    void shownBlocksAndItemsDisappear() {
        platform.lookedAt = zombie(0.5, 6);
        for (String key : new String[] {"sunbreaker", "thornfang", "void_reaver", "glacial_edge", "seraphim",
                "verdant_fang", "abyssal_verdict", "astral_devourer", "paradox"}) {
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
