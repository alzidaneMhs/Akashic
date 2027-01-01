package io.github.azenenen.akashic;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

import com.destroystokyo.paper.event.server.ServerTickEndEvent;
import java.io.IOException;
import java.nio.file.Files;
import java.util.ArrayList;
import java.util.HashSet;
import java.util.List;
import java.util.Set;
import java.util.UUID;
import java.util.logging.Handler;
import java.util.logging.LogRecord;
import org.bukkit.Location;
import org.bukkit.attribute.Attribute;
import org.bukkit.configuration.file.YamlConfiguration;
import org.bukkit.entity.Display;
import org.bukkit.entity.Zombie;
import org.bukkit.event.EventHandler;
import org.bukkit.event.HandlerList;
import org.bukkit.event.Listener;
import org.bukkit.event.entity.EntityDamageByEntityEvent;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.ValueSource;
import org.mockbukkit.mockbukkit.entity.PlayerMock;

/** What abilities cost the server. */
class WorkloadTest extends PluginTestBase {

    private static final int MOST = 400;

    private final List<String> log = new ArrayList<>();

    private void listenToLog() {
        plugin.getLogger().addHandler(new Handler() {
            @Override
            public void publish(LogRecord record) {
                log.add(record.getMessage());
            }

            @Override
            public void flush() {
            }

            @Override
            public void close() {
            }
        });
    }

    private void crowd() {
        for (int i = 0; i < 8; i++) {
            Zombie zombie = zombie(i % 4 * 1.5 - 1.7, 3.5 + i / 4 * 2);
            zombie.getAttribute(Attribute.GENERIC_MAX_HEALTH).setBaseValue(1e5);
            zombie.setHealth(1e5);
            platform.lookedAt = zombie;
        }
    }

    /** As a server that needs so long for every tick. */
    private void ticks(int count, double millis) {
        for (int i = 0; i < count; i++) {
            server.getScheduler().performOneTick();
            new ServerTickEndEvent(i, millis, 0).callEvent();
        }
    }

    @ParameterizedTest
    @ValueSource(strings = {"echo_saber", "stormcaller", "verdant_fang", "glacial_edge", "tidecaller", "sunbreaker",
            "seraphim", "thornfang", "astral_devourer", "gemini", "worldsplitter", "autumns_end"})
    void abilitiesStayWithinTheLimits(String key) {
        crowd();
        hold(key);
        seconds(0.2);
        rightClick();
        Set<UUID> known = new HashSet<>();
        int all = 0;
        for (int tick = 0; tick < 140; tick++) {
            platform.packets = 0;
            server.getScheduler().performOneTick();
            assertTrue(platform.packets <= MOST, tick + ": " + platform.packets);
            all += platform.packets;
            int before = known.size();
            player.getWorld().getEntitiesByClass(Display.class).forEach(display -> known.add(display.getUniqueId()));
            // Those of a click come on top of those of the tick.
            assertTrue(known.size() - before <= (tick == 0 ? 40 : 20), tick + ": " + (known.size() - before));
        }
        assertTrue(all > 1500, "there is still a lot to see: " + all);
        seconds(8);
        assertEquals(0, player.getWorld().getEntitiesByClass(Display.class).size());
    }

    /** Thinner pictures lose points everywhere, not one effect as a whole. */
    @Test
    void smallEffectsAreComplete() {
        platform.attackStrength = 1;
        hold("sunbreaker");
        seconds(0.1);
        swing(zombie(0.5, 2.5), 8);
        seconds(1);
        int complete = platform.packets;
        assertTrue(complete > 50, "" + complete);
        platform.packets = 0;
        ticks(60, 100);
        Zombie target = zombie(0.5, 2.5);
        swing(target, 8);
        ticks(20, 100);
        assertTrue(platform.packets < complete, platform.packets + " of " + complete);
        assertTrue(platform.packets > complete / 4, platform.packets + " of " + complete);
    }

    /** @return the packets, and every hit in order */
    private List<Object> sunbreaker(double millis) {
        List<Object> result = new ArrayList<>();
        Listener listener = new Listener() {
            @EventHandler
            public void on(EntityDamageByEntityEvent event) {
                result.add(event.getDamage());
            }
        };
        server.getPluginManager().registerEvents(listener, plugin);
        ticks(60, millis);
        platform.packets = 0;
        rightClick();
        ticks(200, millis);
        HandlerList.unregisterAll(listener);
        result.addFirst(platform.packets);
        return result;
    }

    @Test
    void aSlowServerShowsLessButHurtsTheSame() throws InterruptedException {
        crowd();
        hold("sunbreaker");
        player.addAttachment(plugin, "akashic.bypass.cooldown", true);
        List<Object> fast = sunbreaker(10);
        Thread.sleep(260);
        List<Object> slow = sunbreaker(60);
        assertTrue(fast.size() > 50, fast.toString());
        assertEquals(fast.subList(1, fast.size()), slow.subList(1, slow.size()));
        int shown = (int) slow.getFirst();
        int before = (int) fast.getFirst();
        assertTrue(shown < before * 0.55 && shown > before * 0.1, shown + " of " + before);
        // As soon as the server is fast again, everything is back.
        Thread.sleep(260);
        ticks(60, 10);
        assertTrue((int) sunbreaker(10).getFirst() > before * 0.9);
    }

    @Test
    void theLogTellsWhoIsToBlame() {
        listenToLog();
        crowd();
        ticks(100, 80);
        assertEquals(List.of(), log, "nobody fights");
        hold("echo_saber");
        ticks(5, 80);
        rightClick();
        ticks(60, 80);
        List<String> lines = log.stream().filter(line -> line.contains("The server is too slow")).toList();
        assertEquals(1, lines.size(), log.toString());
        assertTrue(lines.getFirst().matches("The server is too slow: 80 ms per tick, of which Akashic needs "
                + "\\d+\\.\\d ms\\. Abilities show less until it is faster\\."), lines.getFirst());
    }

    @Test
    void aLongTickOfThePluginIsInTheLog() {
        listenToLog();
        crowd();
        boolean[] slow = {true};
        server.getPluginManager().registerEvents(new Listener() {
            @EventHandler
            public void on(EntityDamageByEntityEvent event) throws InterruptedException {
                if (slow[0]) {
                    slow[0] = false;
                    Thread.sleep(30);
                }
            }
        }, plugin);
        hold("glacial_edge");
        seconds(0.1);
        rightClick();
        seconds(4);
        List<String> lines = log.stream().filter(line -> line.startsWith("Akashic needed")).toList();
        assertEquals(1, lines.size(), log.toString());
        assertTrue(lines.getFirst().endsWith("ms for glacial_edge."), lines.getFirst());
    }

    @Test
    void onlyThoseNearbyAreTold() {
        PlayerMock near = addPlayer("Near");
        near.setLocation(new Location(player.getWorld(), 30, 5, 0));
        PlayerMock far = addPlayer("Far");
        far.setLocation(new Location(player.getWorld(), 200, 5, 0));
        crowd();
        hold("echo_saber");
        seconds(0.1);
        rightClick();
        seconds(1);
        assertEquals(List.of(player, near), platform.lastViewers);
    }

    /** What everybody has to be told counts, not only what is drawn. */
    @Test
    void manyViewersSeeLess() {
        for (int i = 0; i < 11; i++) {
            addPlayer("Viewer" + i).setLocation(new Location(player.getWorld(), 10 + i, 5, 0));
        }
        crowd();
        hold("echo_saber");
        seconds(0.1);
        rightClick();
        int most = 0;
        for (int tick = 0; tick < 100; tick++) {
            platform.packets = 0;
            server.getScheduler().performOneTick();
            most = Math.max(most, platform.packets);
        }
        assertEquals(12, platform.lastViewers.size());
        assertTrue(most <= MOST / 2 && most > 100, "" + most);
    }

    @ParameterizedTest
    @ValueSource(ints = {2500, 900})
    void theOldLimitIsReplacedUnlessSomebodyChangedIt(int before) throws IOException {
        YamlConfiguration config = YamlConfiguration.loadConfiguration(file("config.yml").toFile());
        config.set("version", 4);
        config.set("particles.max-per-tick", before);
        config.set("particles.density", 0.5);
        config.set("ownership.close", 3);
        config.save(file("config.yml").toFile());
        player.setOp(true);
        assertFalse(run("ak reload").contains("problems"));
        config = YamlConfiguration.loadConfiguration(file("config.yml").toFile());
        assertEquals(5, config.getInt("version"));
        assertEquals(before == 2500 ? MOST : before, config.getInt("particles.max-per-tick"));
        assertEquals(0.5, config.getDouble("particles.density"));
        assertEquals(3, config.getInt("ownership.close"));
        assertTrue(Files.readString(file("config.yml")).contains("more than 35 ms per tick"), "with its comment");
        run("ak reload");
        assertFalse(Files.exists(file("config-old-2.yml")), "only once");
    }
}
