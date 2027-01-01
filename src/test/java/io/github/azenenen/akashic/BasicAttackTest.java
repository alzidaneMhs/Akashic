package io.github.azenenen.akashic;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

import org.bukkit.damage.DamageSource;
import org.bukkit.damage.DamageType;
import org.bukkit.entity.Arrow;
import org.bukkit.entity.Zombie;
import org.bukkit.event.block.Action;
import org.bukkit.event.entity.EntityDamageByEntityEvent;
import org.bukkit.event.entity.EntityDamageEvent.DamageCause;
import org.bukkit.event.entity.EntityShootBowEvent;
import org.bukkit.event.player.PlayerInteractEvent;
import org.bukkit.inventory.EquipmentSlot;
import org.bukkit.block.BlockFace;
import org.bukkit.potion.PotionEffectType;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

/** What swords and bows do without their ability. */
class BasicAttackTest extends PluginTestBase {

    private Zombie target;

    @BeforeEach
    void charge() {
        platform.attackStrength = 1;
        target = zombie(0.5, 2.5);
    }

    private void hitWith(String key) {
        hold(key);
        target.setNoDamageTicks(0);
        swing(target, 10);
        seconds(0.1);
    }

    @Test
    void sunbreakerBurnsAndSpreads() {
        Zombie beside = zombie(1.5, 2.5);
        hitWith("sunbreaker");
        assertEquals(10, lost(target));
        assertTrue(target.getFireTicks() > 70);
        assertEquals(3, lost(beside));
        assertTrue(beside.getFireTicks() > 70);
        seconds(0.3);
        assertEquals(15.5, lost(target), "sunlight");
    }

    @Test
    void quickClickingBringsNothing() {
        platform.attackStrength = 0.4f;
        hitWith("sunbreaker");
        assertEquals(10, lost(target));
        assertTrue(target.getFireTicks() <= 0);
        assertEquals(0, platform.particles);
    }

    @Test
    void echoFollows() {
        hitWith("echo_saber");
        assertEquals(10, lost(target));
        seconds(1);
        assertEquals(13, lost(target));
    }

    @Test
    void bleedingEnds() {
        hitWith("thornfang");
        seconds(5);
        assertEquals(10 + 2 * 2.5, lost(target));
    }

    @Test
    void conditionsFitTheWeapon() {
        hitWith("void_reaver");
        assertTrue(target.hasPotionEffect(PotionEffectType.WITHER));
        assertTrue(target.getVelocity().getZ() < 0, "pulled");
        hitWith("tidecaller");
        assertTrue(target.getVelocity().getZ() > 0, "pushed");
        hitWith("glacial_edge");
        assertTrue(target.hasPotionEffect(PotionEffectType.SLOWNESS));
        assertTrue(target.getFreezeTicks() > 140);
        hitWith("verdant_fang");
        assertTrue(target.hasPotionEffect(PotionEffectType.POISON));
        assertTrue(player.hasPotionEffect(PotionEffectType.REGENERATION));
    }

    @Test
    void bloodOathHeals() {
        player.setHealth(10);
        hitWith("blood_oath");
        assertEquals(10 + 0.25 + 3, player.getHealth(), 1e-6);
        assertEquals(0, player.getAbsorptionAmount());
    }

    @Test
    void bloodOathTurnsSurplusHealthIntoGoldenHearts() {
        player.setHealth(18);
        hitWith("blood_oath");
        assertEquals(20, player.getHealth());
        assertEquals(1.25, player.getAbsorptionAmount(), 1e-6);
        assertTrue(player.hasPotionEffect(PotionEffectType.ABSORPTION), "otherwise the game allows no golden hearts");
        hitWith("blood_oath");
        hitWith("blood_oath");
        assertEquals(6, player.getAbsorptionAmount(), 1e-6);
        player.setAbsorptionAmount(16);
        hitWith("blood_oath");
        assertEquals(16, player.getAbsorptionAmount(), "from something else, must not be taken away");
    }

    @Test
    void everyThirdHitOfParadoxCountsAgain() {
        Zombie other = zombie(1.5, 2.5);
        hitWith("paradox");
        hitWith("paradox");
        assertEquals(20, lost(target));
        hitWith("paradox");
        assertEquals(30 + 9, lost(target));
        hitWith("paradox");
        hitWith("paradox");
        assertEquals(50 + 9, lost(target), "starts again");
        platform.damage(other, 10, player, false);
        seconds(0.1);
        hitWith("paradox");
        assertEquals(60 + 9, lost(target), "must be in a row");
    }

    @Test
    void seraphimHatesTheUndead() {
        hitWith("seraphim");
        assertEquals(15, lost(target));
        seconds(0.5);
        assertEquals(16.5, lost(target), "light that ignores armor");
    }

    @Test
    void abyssalVerdictExecutesTheWeak() {
        hitWith("abyssal_verdict");
        assertEquals(10, lost(target));
        target.setHealth(60);
        hitWith("abyssal_verdict");
        assertEquals(60 - 15, target.getHealth());
    }

    @Test
    void stormcallerSometimesChains() {
        Zombie beside = zombie(2, 2.5);
        int chained = 0;
        for (int i = 0; i < 100; i++) {
            double before = lost(beside);
            hitWith("stormcaller");
            chained += lost(beside) > before ? 1 : 0;
            target.setHealth(200);
            beside.setHealth(200);
        }
        assertTrue(chained > 35 && chained < 85, "60 of 100 expected, not " + chained);
    }

    @Test
    void swingsInTheAirAreVisible() {
        hold("astral_devourer");
        new PlayerInteractEvent(player, Action.LEFT_CLICK_AIR, player.getInventory().getItemInMainHand(), null,
                BlockFace.SELF, EquipmentSlot.HAND).callEvent();
        seconds(0.3);
        assertTrue(platform.particles > 20);
    }

    @Test
    void cancelledHitsHaveNoEffect() {
        server.getPluginManager().registerEvents(new org.bukkit.event.Listener() {
            @org.bukkit.event.EventHandler
            public void on(EntityDamageByEntityEvent event) {
                event.setCancelled(true);
            }
        }, plugin);
        hitWith("sunbreaker");
        assertTrue(target.getFireTicks() <= 0);
    }

    @SuppressWarnings({"UnstableApiUsage", "removal", "deprecation"})
    private Arrow shootAndHit(String key, boolean fullDraw) {
        hold(key);
        Arrow arrow = arrow();
        arrow.setCritical(fullDraw);
        new EntityShootBowEvent(player, player.getInventory().getItemInMainHand(), null, arrow, EquipmentSlot.HAND,
                1f, true).callEvent();
        seconds(0.2);
        new EntityDamageByEntityEvent(arrow, target, DamageCause.PROJECTILE,
                DamageSource.builder(DamageType.ARROW).withDirectEntity(arrow).withCausingEntity(player).build(), 10)
                .callEvent();
        seconds(0.1);
        return arrow;
    }

    @Test
    void fullyDrawnArrowsHaveTheirOwnEffect() {
        shootAndHit("solstice_bow", false);
        assertTrue(target.getFireTicks() <= 0);
        assertEquals(0, platform.particles);
        shootAndHit("solstice_bow", true);
        assertTrue(target.getFireTicks() > 70);
        assertTrue(platform.particles > 5, "trail");
        assertFalse(target.hasPotionEffect(PotionEffectType.POISON));
        shootAndHit("wildheart_longbow", true);
        assertTrue(target.hasPotionEffect(PotionEffectType.POISON));
    }

    @Test
    void abilityArrowsDoNotCountTwice() {
        player.setSneaking(true);
        shootAndHit("wildheart_longbow", true);
        assertFalse(target.hasPotionEffect(PotionEffectType.POISON));
    }
}
