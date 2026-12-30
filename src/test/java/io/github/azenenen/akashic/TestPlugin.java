package io.github.azenenen.akashic;

import io.github.azenenen.akashic.core.Platform;

/** The plugin with the simulated platform. */
public class TestPlugin extends AkashicPlugin {

    final FakePlatform platform = new FakePlatform();

    @Override
    protected Platform createPlatform() {
        return platform;
    }
}
