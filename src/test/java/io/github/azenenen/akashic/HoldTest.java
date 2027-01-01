package io.github.azenenen.akashic;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.util.Comparator;
import java.util.List;
import org.bukkit.Location;
import org.bukkit.attribute.Attribute;
import org.bukkit.entity.EntityType;
import org.bukkit.entity.Horse;
import org.bukkit.entity.ItemDisplay;
import org.bukkit.entity.Zombie;
import org.bukkit.event.EventHandler;
import org.bukkit.event.Listener;
import org.bukkit.event.entity.EntityDamageByEntityEvent;
import org.bukkit.event.entity.EntityMountEvent;
import org.bukkit.event.entity.EntityToggleGlideEvent;
import org.bukkit.event.player.PlayerMoveEvent;
import org.bukkit.event.player.PlayerTeleportEvent;
import org.bukkit.event.player.PlayerTeleportEvent.TeleportCause;
import org.bukkit.potion.PotionEffectType;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.ValueSource;
import org.mockbukkit.mockbukkit.entity.EntityMock;
import org.mockbukkit.mockbukkit.entity.PlayerMock;

/** Nobody gets away from an ability that holds them, whatever they try. */
@SuppressWarnings("UnstableApiUsage")
class HoldTest extends PluginTestBase {

    private PlayerMock flyer;

    @BeforeEach
    void somebodyFliesBy() {
        flyer = addPlayer("Flyer");
        flyer.setLocation(new Location(player.getWorld(), 0.5, 8, 3.5, 0, 0));
        flyer.setGliding(true);
        flyer.getAttribute(Attribute.GENERIC_MAX_HEALTH).setBaseValue(200);
        flyer.setHealth(200);
    }

    private void flyAway() {
        flyer.setLocation(new Location(player.getWorld(), 0.5, 5, 500));
    }

    private PlayerMoveEvent move(double x, double y, double z) {
        Location from = flyer.getLocation();
        PlayerMoveEvent event = new PlayerMoveEvent(flyer, from, new Location(from.getWorld(), x, y, z, 90, 20));
        event.callEvent();
        return event;
    }

    private boolean mayGlide() {
        return new EntityToggleGlideEvent(flyer, true).callEvent();
    }

    private boolean mayTeleport(TeleportCause cause, Location to) {
        return new PlayerTeleportEvent(flyer, flyer.getLocation(), to, cause).callEvent();
    }

    @Test
    void elytraAndFireworksDoNotHelpWhileTimeStandsStill() {
        assertTrue(mayGlide());
        hold("paradox");
        rightClick();
        assertFalse(flyer.isGliding());
        assertFalse(mayGlide());
        assertTrue(platform.still.contains(flyer.getUniqueId()));
        Location place = flyer.getLocation();
        for (double seconds : new double[] {0.1, 1, 1.4}) {
            seconds(seconds);
            Location back = move(0.5, 9, 6).getTo();
            assertEquals(place.toVector(), back.toVector());
            assertEquals(90, back.getYaw(), "looking around is fine");
            assertEquals(20, back.getPitch());
        }
        assertEquals(3.6, move(0.5, 8, 3.6).getTo().getZ(), 1e-9, "not worth a correction");
        assertFalse(mayTeleport(TeleportCause.ENDER_PEARL, place.clone().add(0, 0, 30)));
        assertTrue(platform.still.contains(flyer.getUniqueId()));
        seconds(0.3);
        assertFalse(platform.still.contains(flyer.getUniqueId()), "after the last blade");
        assertEquals(9, move(0.5, 8, 9).getTo().getZ());
        assertFalse(mayGlide(), "the elytra stay shut a little longer");
        seconds(2);
        assertTrue(mayGlide());
    }

    @Test
    void everyBladeHurtsWhoeverTriedToFlyAway() {
        hold("paradox");
        rightClick();
        for (int i = 0; i < 60; i++) {
            seconds(0.05);
            Location to = move(0.5, 8, flyer.getLocation().getZ() + 1.5).getTo();
            if (to.distance(flyer.getLocation()) > 0.01) {
                flyer.setLocation(to);
            }
        }
        assertEquals(6 * 6 + 32, lost(flyer));
    }

    @Test
    void theDeadAreLetGo() {
        hold("paradox");
        rightClick();
        flyer.setHealth(0);
        seconds(0.1);
        assertFalse(platform.still.contains(flyer.getUniqueId()));
    }

    @Test
    void nobodyRidesAway() {
        Horse horse = (Horse) player.getWorld().spawnEntity(flyer.getLocation(), EntityType.HORSE);
        horse.addPassenger(flyer);
        assertTrue(flyer.isInsideVehicle());
        hold("paradox");
        rightClick();
        assertFalse(flyer.isInsideVehicle());
        assertFalse(new EntityMountEvent(flyer, horse).callEvent());
        seconds(3);
        assertTrue(new EntityMountEvent(flyer, horse).callEvent());
    }

    @Test
    void commandsEndTheHold() {
        hold("paradox");
        rightClick();
        Location home = flyer.getLocation().add(0, 0, 200);
        assertTrue(mayTeleport(TeleportCause.COMMAND, home));
        assertFalse(platform.still.contains(flyer.getUniqueId()));
        assertEquals(300, move(0.5, 8, 300).getTo().getZ());
    }

    @Test
    void leavingAndStoppingThePluginEndTheHold() {
        hold("paradox");
        rightClick();
        Zombie zombie = zombie(2, 2);
        assertTrue(platform.still.contains(flyer.getUniqueId()));
        flyer.disconnect();
        assertFalse(platform.still.contains(flyer.getUniqueId()));
        seconds(20);
        rightClickLater();
        assertTrue(platform.still.contains(zombie.getUniqueId()));
        server.getOnlinePlayers().forEach(online -> online.openInventory(server.createInventory(null, 9)));
        server.getPluginManager().disablePlugin(plugin);
        assertEquals(0, platform.still.size());
    }

    /** Clicks within a quarter of a second count as one, by the real clock. */
    private void rightClickLater() {
        try {
            Thread.sleep(260);
        } catch (InterruptedException exception) {
            throw new IllegalStateException(exception);
        }
        player.addAttachment(plugin, "akashic.bypass.cooldown", true);
        rightClick();
    }

    @Test
    void mobsAreBroughtBack() {
        Zombie zombie = zombie(2, 2);
        Location place = zombie.getLocation();
        hold("paradox");
        rightClick();
        ((EntityMock) zombie).setLocation(place.clone().add(1, 0, 0));
        seconds(0.1);
        assertEquals(place.toVector(), zombie.getLocation().toVector());
        seconds(3);
        ((EntityMock) zombie).setLocation(place.clone().add(1, 0, 0));
        seconds(0.1);
        assertEquals(place.getX() + 1, zombie.getLocation().getX());
    }

    /** The blades used to hang where the target had been. */
    @ParameterizedTest
    @ValueSource(booleans = {true, false})
    void theBladesHangAroundTheTargetWhereverItIs(boolean boss) {
        flyAway();
        Zombie target = zombie(2, 2);
        if (boss) {
            target.addScoreboardTag("akashic.boss");
        }
        hold("paradox");
        rightClick();
        for (int i = 0; i < 36; i++) {
            if (boss) {
                ((EntityMock) target).setLocation(target.getLocation().add(0, 0, 0.15));
            }
            seconds(0.05);
        }
        List<ItemDisplay> blades = List.copyOf(player.getWorld().getEntitiesByClass(ItemDisplay.class));
        assertEquals(6, blades.size());
        Location middle = target.getLocation().add(0, target.getHeight() / 2, 0);
        double farthest = blades.stream().map(blade -> blade.getLocation().distance(middle))
                .max(Comparator.naturalOrder()).orElseThrow();
        assertTrue(farthest < 2.6, "one is " + farthest + " blocks away");
    }

    /** Roots used to hold everybody but those who fly. */
    @ParameterizedTest
    @ValueSource(strings = {"thornfang", "glacial_edge", "sunbreaker", "tidecaller", "elderwood", "leviathan"})
    void otherHoldsShutTheElytraAsWell(String key) {
        flyer.setLocation(new Location(player.getWorld(), 0.5, 5, 3.5, 0, 0));
        platform.lookedAt = flyer;
        hold(key);
        player.setSneaking(key.equals("leviathan"));
        rightClick();
        seconds(0.3);
        assertFalse(flyer.isGliding());
        assertFalse(mayGlide());
        seconds(8);
        assertTrue(mayGlide());
    }

    @Test
    void protectedPlayersFlyOn() {
        server.getPluginManager().registerEvents(new Listener() {
            @EventHandler
            public void on(EntityDamageByEntityEvent event) {
                event.setCancelled(true);
            }
        }, plugin);
        hold("paradox");
        rightClick();
        seconds(0.5);
        assertTrue(flyer.isGliding());
        assertTrue(mayGlide());
        assertEquals(0, platform.still.size());
        assertEquals(20, move(0.5, 8, 20).getTo().getZ());
    }

    @Test
    void theCrackEruptsBelowThoseItThrowsUp() {
        flyAway();
        Zombie near = zombie(0.5, 3);
        Zombie end = zombie(0.5, 14);
        Zombie beside = zombie(5, 3);
        hold("worldsplitter");
        rightClick();
        seconds(0.5);
        assertEquals(16, lost(near));
        seconds(1.5);
        assertEquals(16 + 38, lost(near));
        assertEquals(16 + 38, lost(end), "not twice");
        assertEquals(0, lost(beside));
        assertTrue(near.getFireTicks() > 0);
    }

    @Test
    void theWyrmsBurstAroundTheFirstOneBothHaveBitten() {
        flyAway();
        Zombie near = zombie(0.5, 4);
        Zombie behind = zombie(1.5, 7);
        Zombie far = zombie(0.5, 16);
        hold("wyrmcleaver");
        rightClick();
        seconds(1.5);
        assertEquals(12 + 12 + 30, lost(near));
        assertEquals(30, lost(behind));
        assertEquals(0, lost(far));
    }

    @Test
    void theAxeStrikesALonelyEnemyThreeTimes() {
        flyAway();
        Zombie only = zombie(0.5, 6);
        platform.lookedAt = only;
        hold("bloodhowl");
        rightClick();
        seconds(4);
        assertEquals(3 * 16, lost(only));
    }

    @Test
    void axesPinDownUntilTheLastOneFalls() {
        flyAway();
        Zombie target = zombie(0.5, 6);
        platform.lookedAt = target;
        hold("ragnarok");
        rightClick();
        seconds(1.5);
        assertTrue(target.hasPotionEffect(PotionEffectType.SLOWNESS));
        seconds(1.5);
        assertEquals(10 + 10 + 40, lost(target));
    }
}
