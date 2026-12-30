package io.github.azenenen.akashic;

import io.github.azenenen.burenchant.BurEnchantPlugin;
import java.io.IOException;
import java.io.InputStream;
import java.net.URI;
import java.net.URL;
import org.mockbukkit.mockbukkit.MockBukkit;

/** BurEnchant with its own files. On a server every plugin has its own class path, in a test they share one. */
public class TestBurEnchant extends BurEnchantPlugin {

    static void load() {
        try (InputStream description = open("plugin.yml")) {
            MockBukkit.loadWith(TestBurEnchant.class, description);
        } catch (IOException exception) {
            throw new IllegalStateException(exception);
        }
    }

    @Override
    public InputStream getResource(String name) {
        try {
            return open(name);
        } catch (IOException exception) {
            return null;
        }
    }

    private static InputStream open(String name) throws IOException {
        URL jar = BurEnchantPlugin.class.getProtectionDomain().getCodeSource().getLocation();
        return URI.create("jar:" + jar + "!/" + name).toURL().openStream();
    }
}
