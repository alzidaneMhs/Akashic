package io.github.azenenen.akashic;

import java.util.UUID;
import org.bukkit.entity.Player;
import org.bukkit.projectiles.ProjectileSource;
import org.mockbukkit.mockbukkit.ServerMock;
import org.mockbukkit.mockbukkit.entity.ArrowMock;

/** An arrow that knows who shot it. */
final class TestArrow extends ArrowMock {

    private final Player shooter;

    TestArrow(Player shooter) {
        super((ServerMock) shooter.getServer(), UUID.randomUUID());
        this.shooter = shooter;
        setLocation(shooter.getEyeLocation());
    }

    @Override
    public ProjectileSource getShooter() {
        return shooter;
    }
}
