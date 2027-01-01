package io.github.azenenen.akashic;

import static org.junit.jupiter.api.Assertions.assertEquals;

import io.github.azenenen.akashic.api.AkashicApi;
import java.io.File;
import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.List;
import java.util.logging.Handler;
import java.util.logging.Level;
import java.util.logging.LogRecord;
import net.kyori.adventure.text.Component;
import net.kyori.adventure.text.serializer.plain.PlainTextComponentSerializer;
import org.bukkit.Location;
import org.bukkit.NamespacedKey;
import org.bukkit.attribute.Attribute;
import org.bukkit.block.BlockFace;
import org.bukkit.entity.Arrow;
import org.bukkit.entity.EntityType;
import org.bukkit.entity.LivingEntity;
import org.bukkit.entity.Zombie;
import org.bukkit.event.EventHandler;
import org.bukkit.event.Listener;
import org.bukkit.event.block.Action;
import org.bukkit.event.entity.EntityDamageByEntityEvent;
import org.bukkit.event.entity.EntityDamageEvent.DamageCause;
import org.bukkit.event.entity.EntityRegainHealthEvent;
import org.bukkit.event.player.PlayerInteractEvent;
import org.bukkit.inventory.EquipmentSlot;
import org.bukkit.inventory.ItemStack;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.mockbukkit.mockbukkit.MockBukkit;
import org.mockbukkit.mockbukkit.ServerMock;
import org.mockbukkit.mockbukkit.entity.PlayerMock;

/** Starts the whole plugin on a mocked server with one player, who looks along the z axis. */
public abstract class PluginTestBase {

    protected ServerMock server;
    protected TestPlugin plugin;
    protected FakePlatform platform;
    protected PlayerMock player;
    /** Receives every swing of a left arm. */
    protected Runnable leftSwing = () -> { };
    protected final List<LogRecord> severe = new ArrayList<>();

    @BeforeEach
    void startPlugin() {
        server = MockBukkit.mock();
        beforeLoad();
        plugin = MockBukkit.loadWith(TestPlugin.class, new File("src/main/resources/plugin.yml"));
        // A server does this itself.
        plugin.getDescription().getPermissions().forEach(permission -> {
            if (server.getPluginManager().getPermission(permission.getName()) == null) {
                server.getPluginManager().addPermission(permission);
            }
        });
        platform = plugin.platform;
        plugin.getLogger().addHandler(new Handler() {
            @Override
            public void publish(LogRecord record) {
                if (record.getLevel() == Level.SEVERE) {
                    severe.add(record);
                }
            }

            @Override
            public void flush() {
            }

            @Override
            public void close() {
            }
        });
        player = addPlayer("Tester");
        player.setLocation(new Location(player.getWorld(), 0.5, 5, 0.5, 0, 0));
    }

    /** Lets a test load other plugins first. */
    protected void beforeLoad() {
    }

    /** A player with the functions that MockBukkit lacks. */
    protected PlayerMock addPlayer(String name) {
        PlayerMock added = new PlayerMock(server, name) {
            private int noDamageTicks;

            @Override
            public void swingOffHand() {
                leftSwing.run();
            }

            @Override
            public void heal(double amount, EntityRegainHealthEvent.RegainReason reason) {
                setHealth(Math.min(20, getHealth() + amount));
            }

            @Override
            public int getNoDamageTicks() {
                return noDamageTicks;
            }

            @Override
            public void setNoDamageTicks(int ticks) {
                noDamageTicks = ticks;
            }
        };
        server.addPlayer(added);
        return added;
    }

    /** Errors in an ability are only logged, so that they do not disturb the server. Here they must not pass. */
    @AfterEach
    void nothingFailedSilently() {
        assertEquals(List.of(), severe.stream()
                .map(record -> record.getMessage() + " " + record.getThrown()).toList());
    }

    @AfterEach
    void stopPlugin() {
        // Unlike on a server, a mocked player without an open menu has no upper inventory.
        server.getOnlinePlayers().forEach(online -> online.openInventory(server.createInventory(null, 9)));
        MockBukkit.unmock();
    }

    protected ItemStack weapon(String key) {
        return server.getServicesManager().load(AkashicApi.class).createWeapon(new NamespacedKey("akashic", key))
                .orElseThrow();
    }

    protected void hold(String key) {
        player.getInventory().setItemInMainHand(weapon(key));
    }

    /** Uses the held item on air. */
    protected void rightClick() {
        new PlayerInteractEvent(player, Action.RIGHT_CLICK_AIR, player.getInventory().getItemInMainHand(), null,
                BlockFace.SELF, EquipmentSlot.HAND).callEvent();
    }

    protected Zombie zombie(double x, double z) {
        Zombie zombie = (Zombie) player.getWorld().spawnEntity(new Location(player.getWorld(), x, 5, z),
                EntityType.ZOMBIE);
        zombie.getAttribute(Attribute.GENERIC_MAX_HEALTH).setBaseValue(200);
        zombie.setHealth(200);
        return zombie;
    }

    protected static double lost(LivingEntity entity) {
        return 200 - entity.getHealth();
    }

    protected void seconds(double seconds) {
        server.getScheduler().performTicks(Math.round(seconds * 20));
    }

    protected Arrow arrow() {
        return platform.shootArrow(player, player.getLocation().getDirection().multiply(3));
    }

    /** An ordinary hit with the held item. */
    protected void swing(LivingEntity target, double damage) {
        platform.damage(target, damage, player, false);
    }

    /** Counts the damage that ignores armor. */
    protected double[] countPiercing(LivingEntity target) {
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

    protected Path file(String name) {
        return plugin.getDataFolder().toPath().resolve(name);
    }

    protected void change(String file, String from, String to) throws IOException {
        String text = Files.readString(file(file));
        if (!text.contains(from)) {
            throw new IllegalArgumentException(from + " is not in " + file);
        }
        Files.writeString(file(file), text.replace(from, to));
    }

    /** All chat messages since the last call, without colors. */
    protected String chat() {
        List<String> lines = new ArrayList<>();
        for (Component line = player.nextComponentMessage(); line != null; line = player.nextComponentMessage()) {
            lines.add(PlainTextComponentSerializer.plainText().serialize(line));
        }
        return String.join("\n", lines);
    }

    /** The last text above the hotbar. */
    protected String actionBar() {
        return platform.hint;
    }

    protected String run(String command) {
        chat();
        player.performCommand(command);
        return chat();
    }
}
