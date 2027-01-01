package io.github.azenenen.akashic.ability;

import java.util.function.IntPredicate;
import org.bukkit.World;
import org.bukkit.entity.Player;
import org.bukkit.plugin.Plugin;
import org.bukkit.scheduler.BukkitRunnable;

/** Runs the later parts of an ability. They stop when the player leaves, dies or changes the world. */
public final class Timeline {

    private final Plugin plugin;
    private final Workload workload;

    public Timeline(Plugin plugin, Workload workload) {
        this.plugin = plugin;
        this.workload = workload;
    }

    public void later(Player player, int ticks, Runnable action) {
        repeat(player, Math.max(1, ticks), 1, 1, step -> true, action);
    }

    /**
     * Calls {@code step} with 0, 1, 2 and so on.
     *
     * @param step returns {@code false} to finish early
     * @param end  runs together with the last step, also after finishing early
     */
    public void repeat(Player player, int delay, int period, int steps, IntPredicate step, Runnable end) {
        World world = player.getWorld();
        String part = workload.part();
        new BukkitRunnable() {
            private int count;

            @Override
            public void run() {
                if (!player.isOnline() || player.isDead() || player.getWorld() != world) {
                    cancel();
                    return;
                }
                workload.measure(part, () -> {
                    boolean more = step.test(count++);
                    if (!more || count >= steps) {
                        cancel();
                        end.run();
                    }
                });
            }
        }.runTaskTimer(plugin, delay, period);
    }
}
