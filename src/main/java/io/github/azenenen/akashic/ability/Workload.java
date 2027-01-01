package io.github.azenenen.akashic.ability;

import com.destroystokyo.paper.event.server.ServerTickEndEvent;
import java.util.HashMap;
import java.util.Locale;
import java.util.Map;
import java.util.logging.Logger;
import org.bukkit.event.EventHandler;
import org.bukkit.event.Listener;

/**
 * Measures how long the plugin needs, and how busy the whole server is. Abilities show less while it is too busy, and
 * the log tells whether the plugin is the reason. What abilities do never depends on it, only how they look.
 */
public final class Workload implements Listener {

    /** A tick may take 50 milliseconds. From the first number on abilities show less, at the second one the least. */
    private static final double BUSY = 35;
    private static final double LAGGING = 50;
    private static final double LEAST = 0.25;
    /** A single long tick, for example while the world is saved, must not count for long. */
    private static final double LONGEST = 200;
    /** How much a tick counts for the average. This way it is about the last second. */
    private static final double WEIGHT = 0.1;
    /** Longer than this in one tick is worth a line in the log, but only one in a minute. */
    private static final double SLOW = 15;
    private static final int MINUTE = 1200;
    private static final String OTHER = "ordinary hits";

    private final Logger logger;
    /** Nanoseconds in this tick. */
    private final Map<String, Long> parts = new HashMap<>();
    private String part;
    private double server;
    private double own;
    private int tick;
    private int nextSlow;
    private int nextLag;

    Workload(Logger logger) {
        this.logger = logger;
    }

    /** What is being measured now, so that what it starts for later can be counted for the same. */
    String part() {
        return part == null ? OTHER : part;
    }

    /** Runs something and counts its time. Inside another measurement, it belongs to that one. */
    public void measure(String name, Runnable work) {
        if (part != null) {
            work.run();
            return;
        }
        part = name;
        long start = System.nanoTime();
        try {
            work.run();
        } finally {
            parts.merge(name, System.nanoTime() - start, Long::sum);
            part = null;
        }
    }

    /** From 1, when the server has time for everything, down to {@link #LEAST}. */
    double share() {
        return Math.clamp(1 - (1 - LEAST) * (server - BUSY) / (LAGGING - BUSY), LEAST, 1);
    }

    @EventHandler
    public void onTickEnd(ServerTickEndEvent event) {
        server += (Math.min(LONGEST, event.getTickDuration()) - server) * WEIGHT;
    }

    /** Must be called in every tick, before everything else. */
    void nextTick() {
        tick++;
        double sum = 0;
        Map.Entry<String, Long> most = null;
        for (Map.Entry<String, Long> entry : parts.entrySet()) {
            sum += entry.getValue() / 1e6;
            most = most == null || entry.getValue() > most.getValue() ? entry : most;
        }
        own += (sum - own) * WEIGHT;
        if (sum >= SLOW && tick >= nextSlow) {
            nextSlow = tick + MINUTE;
            logger.info(String.format(Locale.ROOT, "Akashic needed %.0f ms in one tick, of which %.0f ms for %s.", sum,
                    most.getValue() / 1e6, most.getKey()));
        }
        // Besides the inventories there is only something while somebody fights. What the server does otherwise is not the business of this plugin.
        if (server >= LAGGING && tick >= nextLag && parts.size() > 1) {
            nextLag = tick + MINUTE;
            logger.info(String.format(Locale.ROOT, "The server is too slow: %.0f ms per tick, of which Akashic needs "
                    + "%.1f ms. Abilities show less until it is faster.", server, own));
        }
        parts.clear();
    }
}
