package io.github.azenenen.akashic;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.util.List;
import org.bukkit.damage.DamageSource;
import org.bukkit.damage.DamageType;
import org.bukkit.entity.AbstractArrow;
import org.bukkit.entity.Arrow;
import org.bukkit.entity.Zombie;
import org.bukkit.event.entity.EntityDamageByEntityEvent;
import org.bukkit.event.entity.EntityDamageEvent.DamageCause;
import org.bukkit.event.entity.EntityShootBowEvent;
import org.bukkit.event.entity.ProjectileHitEvent;
import org.bukkit.inventory.EquipmentSlot;
import org.bukkit.potion.PotionEffectType;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.ValueSource;

/** MockBukkit has no arrow physics, so the tests fire the events of a hit themselves. */
class BowTest extends PluginTestBase {

    private Arrow shoot(String key, boolean sneaking, boolean fullDraw) {
        hold(key);
        player.setSneaking(sneaking);
        Arrow arrow = arrow();
        arrow.setCritical(fullDraw);
        new EntityShootBowEvent(player, player.getInventory().getItemInMainHand(), null, arrow, EquipmentSlot.HAND,
                1f, true).callEvent();
        return arrow;
    }

    /** Returns the damage after the plugins changed it, without applying it. */
    @SuppressWarnings({"UnstableApiUsage", "removal", "deprecation"})
    private double hit(Arrow arrow, Zombie target) {
        new ProjectileHitEvent(arrow, target).callEvent();
        EntityDamageByEntityEvent event =
                new EntityDamageByEntityEvent(arrow, target, DamageCause.PROJECTILE,
                        DamageSource.builder(DamageType.ARROW).withDirectEntity(arrow).withCausingEntity(player).build(),
                        10);
        event.callEvent();
        return event.getDamage();
    }

    @Test
    void ordinaryShotsStayOrdinary() {
        Zombie target = zombie(0.5, 5);
        assertEquals(10, hit(shoot("bloodstring", false, true), target));
        assertEquals(10, hit(shoot("bloodstring", true, false), target));
        assertEquals(19, hit(shoot("bloodstring", true, true), target));
        assertEquals(10, hit(shoot("bloodstring", true, true), target), "on cooldown");
    }

    @Test
    void solarArrowExplodesAround() {
        Zombie target = zombie(0.5, 5);
        Zombie beside = zombie(2, 5);
        hit(shoot("solstice_bow", true, true), target);
        seconds(0.2);
        assertEquals(9, lost(beside));
        assertEquals(80, beside.getFireTicks(), 5);
    }

    @Test
    void phantomShotLosesStrength() {
        Arrow arrow = shoot("phantom_string", true, true);
        assertEquals(4, arrow.getPierceLevel());
        assertEquals(22, hit(arrow, zombie(0.5, 5)), 1e-9);
        assertEquals(19.8, hit(arrow, zombie(0.5, 6)), 1e-9);
        assertEquals(17.82, hit(arrow, zombie(0.5, 7)), 1e-9);
    }

    @ParameterizedTest
    @ValueSource(strings = {"solstice_bow", "phantom_string", "wildheart_longbow", "winters_grasp", "bloodstring",
            "tempest_arc"})
    void arrowsDoNotIgnoreArmor(String key) {
        Zombie target = zombie(0.5, 5);
        double[] piercing = countPiercing(target);
        hit(shoot(key, false, true), target);
        seconds(2);
        if (key.equals("phantom_string")) {
            assertEquals(9, lost(target), "the phantom");
        }
        hit(shoot(key, true, true), target);
        seconds(4);
        assertEquals(0, piercing[0]);
    }

    @Test
    void vineSnareHoldsWhereItLands() {
        Zombie target = zombie(0.5, 5);
        Zombie beside = zombie(2, 5);
        hit(shoot("wildheart_longbow", true, true), target);
        seconds(0.5);
        assertTrue(beside.hasPotionEffect(PotionEffectType.SLOWNESS));
        seconds(4);
        assertEquals(9, lost(beside));
    }

    @Test
    void frostBarrageShootsArrowsThatCannotBeCollected() {
        shoot("winters_grasp", true, true);
        seconds(2);
        var arrows = List.copyOf(platform.arrows);
        assertEquals(5, arrows.size());
        assertEquals(4, arrows.stream()
                .filter(arrow -> arrow.getPickupStatus() == AbstractArrow.PickupStatus.CREATIVE_ONLY).count());
        Zombie target = zombie(0.5, 5);
        arrows.forEach(arrow -> hit(arrow, target));
        assertTrue(target.hasPotionEffect(PotionEffectType.SLOWNESS));
    }

    @Test
    void bloodPiercerHealsWithALimit() {
        player.setHealth(10);
        hit(shoot("bloodstring", true, true), zombie(0.5, 5));
        assertEquals(10 + 5.7, player.getHealth(), 1e-6);
    }

    @Test
    void thunderVolleyJumpsToNeighbors() {
        Zombie target = zombie(0.5, 5);
        Zombie beside = zombie(1.5, 5);
        Zombie far = zombie(9, 5);
        hit(shoot("tempest_arc", true, true), target);
        seconds(0.2);
        assertEquals(9, lost(target));
        assertEquals(6, lost(beside));
        assertEquals(0, lost(far));
        assertEquals(2, platform.lightning.size());
    }
}
