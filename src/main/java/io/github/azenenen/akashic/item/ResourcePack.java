package io.github.azenenen.akashic.item;

import io.github.azenenen.akashic.core.Configuration;
import io.github.azenenen.akashic.core.Settings;
import java.io.IOException;
import java.io.InputStream;
import java.nio.file.Files;
import java.nio.file.Path;
import java.security.MessageDigest;
import java.security.NoSuchAlgorithmException;
import java.util.Arrays;
import java.util.HexFormat;
import java.util.UUID;
import java.util.logging.Level;
import net.kyori.adventure.text.serializer.legacy.LegacyComponentSerializer;
import org.bukkit.event.EventHandler;
import org.bukkit.event.Listener;
import org.bukkit.event.player.PlayerJoinEvent;
import org.bukkit.plugin.java.JavaPlugin;

/** Puts the resource pack into the plugin folder and offers it to players, if a link is configured. */
public final class ResourcePack implements Listener {

    private static final String FILE = "Akashic-ResourcePack.zip";
    /** Lets players keep other packs of the server at the same time. */
    private static final UUID PACK_ID = UUID.fromString("6f0f8c1e-7b0a-4d53-9f5e-a7c05e1b24aa");

    private final JavaPlugin plugin;
    private final Configuration configuration;
    private byte[] includedHash = new byte[0];

    public ResourcePack(JavaPlugin plugin, Configuration configuration) {
        this.plugin = plugin;
        this.configuration = configuration;
    }

    /** Writes the included pack, replacing one of an older plugin version. */
    public void extract() {
        try (InputStream stream = plugin.getResource(FILE)) {
            if (stream == null) {
                return;
            }
            byte[] included = stream.readAllBytes();
            includedHash = MessageDigest.getInstance("SHA-1").digest(included);
            Path target = plugin.getDataFolder().toPath().resolve(FILE);
            if (!Files.exists(target) || !Arrays.equals(Files.readAllBytes(target), included)) {
                Files.createDirectories(target.getParent());
                Files.write(target, included);
            }
        } catch (IOException | NoSuchAlgorithmException exception) {
            plugin.getLogger().log(Level.WARNING, "Could not write " + FILE, exception);
        }
    }

    @EventHandler
    public void onJoin(PlayerJoinEvent event) {
        Settings settings = configuration.settings();
        if (!settings.packUrl().isEmpty()) {
            event.getPlayer().addResourcePack(PACK_ID, settings.packUrl(), hash(settings.packSha1()),
                    LegacyComponentSerializer.legacySection().serialize(
                            configuration.messages().text("resource-pack.prompt")), settings.packRequired());
        }
    }

    private byte[] hash(String configured) {
        if (configured.isEmpty()) {
            return includedHash;
        }
        try {
            byte[] hash = HexFormat.of().parseHex(configured);
            if (hash.length == 20) {
                return hash;
            }
        } catch (IllegalArgumentException ignored) {
            // Reported below.
        }
        plugin.getLogger().warning("config.yml, resource-pack.sha1: must have 40 hexadecimal digits");
        return includedHash;
    }
}
