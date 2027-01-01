package io.github.azenenen.akashic;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.util.EnumMap;
import java.util.Map;
import org.bukkit.block.BlockFace;
import org.bukkit.damage.DamageSource;
import org.bukkit.damage.DamageType;
import org.bukkit.entity.Arrow;
import org.bukkit.entity.Zombie;
import org.bukkit.event.block.Action;
import org.bukkit.event.entity.EntityDamageByEntityEvent;
import org.bukkit.event.entity.EntityDamageEvent.DamageCause;
import org.bukkit.event.entity.EntityDamageEvent.DamageModifier;
import org.bukkit.event.entity.EntityRegainHealthEvent;
import org.bukkit.event.entity.EntityShootBowEvent;
import org.bukkit.event.player.PlayerInteractEvent;
import org.bukkit.inventory.EquipmentSlot;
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
        assertEquals(4, lost(beside));
        assertTrue(beside.getFireTicks() > 70);
        hitWith("sunbreaker");
        assertEquals(10 + 10 + 9, lost(target), "burning by now");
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

    /** The last three hits are as strong as each other. */
    @Test
    void thornsMakeTheNextHitsStronger() {
        Zombie other = zombie(3, 2.5);
        double expected = 0;
        for (int thorns : new int[] {0, 1, 2, 3, 4, 5, 5}) {
            hitWith("thornfang");
            expected += 10 + 3 * thorns;
            assertEquals(expected, lost(target));
        }
        swing(other, 10);
        assertEquals(10, lost(other), "only in the one that was hit");
        seconds(6.2);
        hitWith("thornfang");
        assertEquals(expected + 10, lost(target), "they fall out");
    }

    @Test
    void bleedingEnds() {
        hitWith("crimson_moon");
        seconds(5);
        assertEquals(10 + 3 * 5, lost(target));
    }

    @Test
    void frozenEnemiesTakeMoreAndSwingSlower() {
        hitWith("glacial_edge");
        assertEquals(10, lost(target));
        assertEquals(0, target.getPotionEffect(PotionEffectType.MINING_FATIGUE).getAmplifier());
        hitWith("glacial_edge");
        assertEquals(20 + 3, lost(target));
    }

    @Test
    void venomSpreadsAndMakesHitsStronger() {
        Zombie beside = zombie(1.5, 2.5);
        Zombie far = zombie(6, 2.5);
        hitWith("verdant_fang");
        assertEquals(10, lost(target));
        assertEquals(3, lost(beside));
        assertTrue(beside.hasPotionEffect(PotionEffectType.POISON));
        assertFalse(far.hasPotionEffect(PotionEffectType.POISON));
        hitWith("verdant_fang");
        assertEquals(20 + 4, lost(target));
    }

    @Test
    void theMoreEnemiesTheHarderAstralDevourerHits() {
        hitWith("astral_devourer");
        assertEquals(10 + 6, lost(target), "the target alone");
        zombie(1.5, 2.5);
        hitWith("astral_devourer");
        assertEquals(16 + 10 + 12, lost(target));
        for (int i = 0; i < 5; i++) {
            zombie(1.5, 2.5);
        }
        hitWith("astral_devourer");
        assertEquals(38 + 10 + 18, lost(target), "up to a limit");
    }

    @Test
    void everySecondHitOfTidecallerIsAHighWave() {
        Zombie beside = zombie(1.5, 2.5);
        player.setHealth(5);
        hitWith("tidecaller");
        assertEquals(10, lost(target));
        assertEquals(6, lost(beside));
        assertEquals(5.5, player.getHealth());
        hitWith("tidecaller");
        assertEquals(20 + 9, lost(target));
        assertEquals(5.5 + 0.5 + 1, player.getHealth());
        hitWith("tidecaller");
        assertEquals(30 + 9, lost(target));
    }

    @Test
    void nobodyHealsAfterAHitWithVoidReaver() {
        hitWith("void_reaver");
        seconds(3.5);
        assertFalse(new EntityRegainHealthEvent(target, 1, EntityRegainHealthEvent.RegainReason.REGEN).callEvent());
        seconds(0.6);
        assertTrue(new EntityRegainHealthEvent(target, 1, EntityRegainHealthEvent.RegainReason.REGEN).callEvent());
    }

    /** A hit of 20 of which the armor keeps 12 away. */
    @Test
    @SuppressWarnings({"UnstableApiUsage", "removal", "deprecation"})
    void theEchoIsLouderTheThickerTheArmorIs() {
        hold("echo_saber");
        Map<DamageModifier, Double> parts = new EnumMap<>(DamageModifier.class);
        parts.put(DamageModifier.BASE, 20.0);
        parts.put(DamageModifier.ARMOR, -12.0);
        Map<DamageModifier, com.google.common.base.Function<? super Double, Double>> functions =
                new EnumMap<>(DamageModifier.class);
        functions.put(DamageModifier.BASE, value -> -0.0);
        functions.put(DamageModifier.ARMOR, value -> -0.6 * value);
        assertTrue(new EntityDamageByEntityEvent(player, target, DamageCause.ENTITY_ATTACK,
                DamageSource.builder(DamageType.PLAYER_ATTACK).withCausingEntity(player).withDirectEntity(player)
                        .build(), parts, functions, false).callEvent());
        seconds(1);
        assertEquals(3 + 12 * 0.3, lost(target), 1e-9, "the echo alone");
    }

    @Test
    void conditionsFitTheWeapon() {
        hitWith("void_reaver");
        assertTrue(target.hasPotionEffect(PotionEffectType.WITHER));
        assertTrue(target.getVelocity().getZ() < 0, "pulled");
        target.setVelocity(new org.bukkit.util.Vector());
        hitWith("leviathan");
        assertEquals(0, target.getVelocity().getZ(), "stays within reach");
        assertTrue(target.hasPotionEffect(PotionEffectType.SLOWNESS));
        target.removePotionEffect(PotionEffectType.SLOWNESS);
        hitWith("glacial_edge");
        assertTrue(target.hasPotionEffect(PotionEffectType.SLOWNESS));
        assertTrue(target.getFreezeTicks() > 140);
        hitWith("verdant_fang");
        assertTrue(target.hasPotionEffect(PotionEffectType.POISON));
        assertTrue(player.hasPotionEffect(PotionEffectType.REGENERATION));
    }

    @Test
    void weaponsCanPushIfTheOwnerWantsThat() throws java.io.IOException {
        change("weapons.yml", "weight of the sea.\"", "weight of the sea.\"\n      knockback: 0.5");
        player.setOp(true);
        assertFalse(run("ak reload").contains("problems"));
        hitWith("leviathan");
        assertTrue(target.getVelocity().getZ() > 0);
    }

    @Test
    void bloodOathHeals() {
        player.setHealth(10);
        hitWith("blood_oath");
        assertEquals(10 + 4, lost(target), "half of the health is gone");
        assertEquals(10 + 4, player.getHealth(), 1e-6, "not more with one hit");
        assertEquals(0, player.getAbsorptionAmount());
    }

    @Test
    void bloodOathTurnsSurplusHealthIntoGoldenHearts() {
        player.setHealth(18);
        hitWith("blood_oath");
        assertEquals(20, player.getHealth());
        assertEquals(4 - 2, player.getAbsorptionAmount(), 1e-6);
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
        assertEquals(30 + 16, lost(target));
        hitWith("paradox");
        hitWith("paradox");
        assertEquals(50 + 16, lost(target), "starts again");
        platform.damage(other, 10, player, false);
        seconds(0.1);
        hitWith("paradox");
        assertEquals(60 + 16, lost(target), "must be in a row");
    }

    @Test
    void seraphimHatesTheUndead() {
        hitWith("seraphim");
        assertEquals(18, lost(target));
        assertTrue(player.hasPotionEffect(PotionEffectType.REGENERATION));
    }

    @Test
    void abyssalVerdictExecutesTheWeak() {
        hitWith("abyssal_verdict");
        assertEquals(10, lost(target));
        target.setHealth(60);
        hitWith("abyssal_verdict");
        assertEquals(60 - 24, target.getHealth());
    }

    @Test
    void lightningOfStormcallerAlwaysJumps() {
        Zombie beside = zombie(2, 2.5);
        for (int i = 1; i <= 5; i++) {
            hitWith("stormcaller");
            assertEquals(7 * i, lost(beside));
        }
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
