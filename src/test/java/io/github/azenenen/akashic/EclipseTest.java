package io.github.azenenen.akashic;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

import org.bukkit.Location;
import org.bukkit.Material;
import org.bukkit.attribute.Attribute;
import org.bukkit.block.BlockFace;
import org.bukkit.entity.BlockDisplay;
import org.bukkit.entity.Display;
import org.bukkit.entity.Zombie;
import org.bukkit.event.EventHandler;
import org.bukkit.event.Listener;
import org.bukkit.event.block.Action;
import org.bukkit.event.entity.EntityDamageByEntityEvent;
import org.bukkit.event.entity.EntityToggleGlideEvent;
import org.bukkit.event.player.PlayerInteractEvent;
import org.bukkit.event.player.PlayerTeleportEvent;
import org.bukkit.event.player.PlayerTeleportEvent.TeleportCause;
import org.bukkit.inventory.EquipmentSlot;
import org.bukkit.potion.PotionEffectType;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.mockbukkit.mockbukkit.entity.PlayerMock;

/** Eclipse Twinblade: the dance, the black sun, and what stays in the blades. */
class EclipseTest extends PluginTestBase {

    private static final double DANCE = 8 * 6;
    private static final double BEAMS = 3 * 10;
    private static final double FALL = 42;

    @BeforeEach
    void floor() {
        for (int x = -12; x <= 12; x++) {
            for (int z = -6; z <= 24; z++) {
                player.getWorld().getBlockAt(x, 4, z).setType(Material.STONE);
            }
        }
        platform.attackStrength = 1;
        hold("eclipse_twinblade");
    }

    private PlayerMock somebody(double y, double z) {
        PlayerMock other = addPlayer("Other");
        other.getAttribute(Attribute.GENERIC_MAX_HEALTH).setBaseValue(200);
        other.setHealth(200);
        other.setLocation(new Location(player.getWorld(), 0.5, y, z, 0, 0));
        return other;
    }

    private void swingAtAir() {
        new PlayerInteractEvent(player, Action.LEFT_CLICK_AIR, player.getInventory().getItemInMainHand(), null,
                BlockFace.SELF, EquipmentSlot.HAND).callEvent();
    }

    /** The mocked target stays safe after a hit until somebody changes that. */
    private void strike(Zombie target) {
        target.setNoDamageTicks(0);
        swing(target, 10);
    }

    private boolean isDark(PlayerMock who) {
        return platform.dark.contains(who.getUniqueId());
    }

    @Test
    void sunAndMoonDanceUntilTheyFallTogether() {
        Zombie near = zombie(0.5, 4);
        Zombie outside = zombie(0.5, 8.2);
        Zombie far = zombie(0.5, 14);
        player.setHealth(5);
        rightClick();
        seconds(1.95);
        assertEquals(DANCE, lost(near));
        assertEquals(0, lost(outside), "only the black sun reaches them");
        assertTrue(near.getFireTicks() > 0);
        assertEquals(5 + 4, player.getHealth(), "every second cut heals");
        seconds(1.4);
        assertEquals(DANCE + BEAMS, lost(near));
        assertEquals(BEAMS, lost(outside));
        seconds(0.3);
        assertEquals(DANCE + BEAMS + FALL, lost(near));
        assertEquals(BEAMS + FALL, lost(outside));
        assertEquals(0, lost(far));
    }

    @Test
    void nobodyLeavesBeforeTheSunFalls() {
        PlayerMock flyer = somebody(8, 3.5);
        flyer.setGliding(true);
        rightClick();
        seconds(0.1);
        assertFalse(flyer.isGliding());
        PlayerTeleportEvent pearl = new PlayerTeleportEvent(flyer, flyer.getLocation(),
                flyer.getLocation().add(0, 0, 30), TeleportCause.ENDER_PEARL);
        assertFalse(pearl.callEvent());
        seconds(2);
        assertTrue(flyer.getVelocity().getY() > 0.3, "the moon lifts them");
        seconds(0.3);
        assertTrue(platform.still.contains(flyer.getUniqueId()));
        assertTrue(flyer.hasPotionEffect(PotionEffectType.DARKNESS));
        assertFalse(new EntityToggleGlideEvent(flyer, true).callEvent());
        seconds(1);
        assertTrue(platform.still.contains(flyer.getUniqueId()));
        seconds(0.3);
        assertFalse(platform.still.contains(flyer.getUniqueId()));
        assertEquals(DANCE + BEAMS + FALL, lost(flyer));
        seconds(1.2);
        assertTrue(new EntityToggleGlideEvent(flyer, true).callEvent());
    }

    @Test
    void protectedPlayersAreLeftAlone() {
        PlayerMock other = somebody(5, 3.5);
        server.getPluginManager().registerEvents(new Listener() {
            @EventHandler
            public void on(EntityDamageByEntityEvent event) {
                event.setCancelled(true);
            }
        }, plugin);
        player.setHealth(5);
        rightClick();
        seconds(3);
        assertEquals(0, platform.still.size());
        assertFalse(other.hasPotionEffect(PotionEffectType.DARKNESS));
        assertEquals(0, other.getVelocity().length());
        assertEquals(5, player.getHealth());
    }

    /** Somebody who dies in the middle of it takes the sun along. */
    @Test
    void nobodyKeepsHangingWhenThePlayerDies() {
        PlayerMock other = somebody(5, 3.5);
        rightClick();
        seconds(2.5);
        assertTrue(platform.still.contains(other.getUniqueId()));
        player.setHealth(0);
        seconds(2);
        assertEquals(0, platform.still.size());
        assertEquals(DANCE + 2 * 10, lost(other));
        assertFalse(isDark(other));
        seconds(2);
        assertEquals(0, player.getWorld().getEntitiesByClass(Display.class).size());
    }

    @Test
    void theSkyOnlyTurnsDarkForAWhile() {
        PlayerMock other = somebody(5, 30);
        PlayerMock far = somebody(5, 90);
        PlayerMock own = somebody(5, 20);
        platform.ownTime.add(own.getUniqueId());
        rightClick();
        assertTrue(isDark(player) && isDark(other));
        assertFalse(isDark(far) || isDark(own));
        seconds(3.4);
        assertTrue(isDark(player));
        seconds(0.2);
        assertFalse(isDark(player) || isDark(other));
    }

    @Test
    void theSkyComesBackWithoutThePlugin() {
        rightClick();
        assertTrue(isDark(player));
        player.openInventory(server.createInventory(null, 9));
        server.getPluginManager().disablePlugin(plugin);
        assertFalse(isDark(player));
    }

    @Test
    void whoeverLeavesGetsTheSkyBack() {
        PlayerMock other = somebody(5, 20);
        rightClick();
        assertTrue(isDark(other));
        other.disconnect();
        assertFalse(isDark(other));
        seconds(4);
        assertEquals(0, platform.dark.size());
    }

    @Test
    void atNightItIsDarkAnyway() {
        player.getWorld().setTime(15_000);
        rightClick();
        assertFalse(isDark(player));
    }

    @Test
    void theOwnerCanKeepTheSky() throws java.io.IOException {
        change("weapons.yml", "sky-range: 48", "sky-range: 0");
        player.setOp(true);
        run("ak reload");
        rightClick();
        assertFalse(isDark(player));
    }

    @Test
    void theSunStaysBelowTheCeiling() {
        for (int x = -6; x <= 6; x++) {
            for (int z = -6; z <= 6; z++) {
                player.getWorld().getBlockAt(x, 11, z).setType(Material.STONE);
            }
        }
        rightClick();
        double highest = 0;
        for (int tick = 0; tick < 70; tick++) {
            seconds(0.05);
            for (BlockDisplay display : player.getWorld().getEntitiesByClass(BlockDisplay.class)) {
                if (display.getBlock().getMaterial() == Material.BLACK_CONCRETE) {
                    highest = Math.max(highest, display.getLocation().getY());
                }
            }
        }
        assertTrue(highest >= 8 && highest <= 9.5, "the sun is at " + highest);
    }

    /** What the eclipse leaves behind, for ten seconds. */
    @Test
    void theShadowStaysInBothBlades() {
        Zombie target = zombie(0.5, 3);
        rightClick();
        strike(target);
        assertEquals(10, lost(target), "not before the eclipse");
        seconds(4);
        double before = lost(target);
        assertEquals(10 + 16 + DANCE + BEAMS + FALL, before);
        target.setHealth(200);
        strike(target);
        seconds(0.5);
        assertEquals(10 + 8 + 16 + 8, lost(target), "the crescent flies past whom the blade has hit");
        seconds(9.5);
        before = lost(target);
        strike(target);
        seconds(0.5);
        assertEquals(before + 10 + 16, lost(target), "it is over");
    }

    @Test
    void everySwingSendsOutACrescent() {
        Zombie near = zombie(0.5, 6);
        Zombie behind = zombie(0.5, 9);
        Zombie beside = zombie(6, 9);
        Zombie far = zombie(0.5, 15);
        swingAtAir();
        seconds(0.5);
        assertEquals(0, lost(near), "not before the eclipse");
        rightClick();
        seconds(4);
        for (Zombie zombie : new Zombie[] {near, behind, beside, far}) {
            zombie.setHealth(200);
        }
        swingAtAir();
        seconds(0.5);
        assertEquals(12, lost(near));
        assertEquals(12, lost(behind));
        assertEquals(0, lost(beside));
        assertEquals(0, lost(far));
        platform.attackStrength = 0.5f;
        swingAtAir();
        seconds(0.5);
        assertEquals(12, lost(near), "clicking quickly brings nothing");
        platform.attackStrength = 1;
        for (int i = 0; i < 9; i++) {
            player.getWorld().getBlockAt(i % 3 - 1, 5 + i / 3, 3).setType(Material.STONE);
        }
        swingAtAir();
        seconds(0.5);
        assertEquals(12, lost(near), "behind a wall");
        hold("soulreaper");
        for (int i = 0; i < 9; i++) {
            player.getWorld().getBlockAt(i % 3 - 1, 5 + i / 3, 3).setType(Material.AIR);
        }
        swingAtAir();
        seconds(0.5);
        assertEquals(12, lost(near), "only with this weapon");
    }

    @Test
    void theShadowIsForgottenWithThePlayer() {
        rightClick();
        seconds(4);
        player.disconnect();
        player.reconnect();
        Zombie target = zombie(0.5, 3);
        strike(target);
        assertEquals(10, lost(target));
    }
}
