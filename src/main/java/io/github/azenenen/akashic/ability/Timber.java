package io.github.azenenen.akashic.ability;

import io.github.azenenen.akashic.core.Platform;
import io.github.azenenen.akashic.core.Settings;
import io.github.azenenen.akashic.item.WeaponItems;
import java.util.ArrayDeque;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.HashSet;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Queue;
import java.util.Set;
import java.util.function.BiFunction;
import java.util.function.Supplier;
import org.bukkit.Location;
import org.bukkit.Material;
import org.bukkit.Tag;
import org.bukkit.block.Block;
import org.bukkit.block.BlockFace;
import org.bukkit.entity.Player;
import org.bukkit.event.EventHandler;
import org.bukkit.event.EventPriority;
import org.bukkit.event.Listener;
import org.bukkit.event.block.BlockBreakEvent;

/** Brings down the whole tree when one log is broken with an axe. */
final class Timber implements Listener {

    private static final List<BlockFace> SIDES = List.of(BlockFace.UP, BlockFace.DOWN, BlockFace.NORTH,
            BlockFace.SOUTH, BlockFace.EAST, BlockFace.WEST);
    /** How far branches may be away from the broken log, to the sides. */
    private static final int MAX_DISTANCE = 7;
    /** Fewer leaves than this, and it is not a tree but something a player built. */
    private static final int MIN_LEAVES = 3;
    private static final int MAX_LEAVES = 1000;
    /** How far a leaf can be away from a log. */
    private static final int LEAF_REACH = 6;
    private static final int FALL_TICKS = 20;
    /** Leaves find out one after another that their log is gone. */
    private static final int LEAF_DELAY = 10;
    private static final int LEAF_TICKS = 20;

    private final Combat combat;
    private final Timeline timeline;
    private final Platform platform;
    private final Supplier<Settings> settings;
    private final BiFunction<Player, String, Cast> casts;

    /** @param casts gives the weapon with a key if the player may use it here, or {@code null} */
    Timber(Combat combat, Timeline timeline, Platform platform, Supplier<Settings> settings,
           BiFunction<Player, String, Cast> casts) {
        this.combat = combat;
        this.timeline = timeline;
        this.platform = platform;
        this.settings = settings;
        this.casts = casts;
    }

    @EventHandler(priority = EventPriority.MONITOR, ignoreCancelled = true)
    public void onBreak(BlockBreakEvent event) {
        Player player = event.getPlayer();
        Block first = event.getBlock();
        if (!settings.get().treeFelling() || player.isSneaking() || combat.isAbilityRunning()
                || combat.isEnchantmentRunning() || !isTrunk(first.getType())) {
            return;
        }
        String key = heldKey(player);
        Cast cast = key == null ? null : casts.apply(player, key);
        if (cast == null || !cast.weapon().type().fells()) {
            return;
        }
        List<Block> logs = tree(first);
        if (!logs.isEmpty()) {
            fell(cast, first, logs);
        }
    }

    private static String heldKey(Player player) {
        return WeaponItems.key(player.getInventory().getItemInMainHand());
    }

    /** Natural trees have no stripped logs. */
    private static boolean isTrunk(Material material) {
        return Tag.LOGS.isTagged(material) && !material.name().startsWith("STRIPPED");
    }

    /** The other logs of the tree from the bottom to the top, or nothing if it is not a tree. */
    private List<Block> tree(Block first) {
        int limit = settings.get().maxLogs();
        Set<Block> logs = new LinkedHashSet<>(List.of(first));
        Set<Block> leaves = new HashSet<>();
        Queue<Block> open = new ArrayDeque<>(logs);
        while (!open.isEmpty()) {
            Block log = open.remove();
            if (leaves.size() < MIN_LEAVES) {
                SIDES.stream().map(log::getRelative).filter(this::isTop).forEach(leaves::add);
            }
            for (int x = -1; x <= 1; x++) {
                for (int y = -1; y <= 1; y++) {
                    for (int z = -1; z <= 1; z++) {
                        Block next = log.getRelative(x, y, z);
                        if (logs.size() < limit && next.getY() >= first.getY()
                                && Math.abs(next.getX() - first.getX()) <= MAX_DISTANCE
                                && Math.abs(next.getZ() - first.getZ()) <= MAX_DISTANCE
                                && next.getType() == first.getType() && logs.add(next)) {
                            open.add(next);
                        }
                    }
                }
            }
        }
        if (leaves.size() < MIN_LEAVES) {
            return List.of();
        }
        logs.remove(first);
        return logs.stream().sorted(Comparator.comparingInt(Block::getY)).toList();
    }

    private boolean isTop(Block block) {
        return platform.isNaturalLeaf(block) || Tag.WART_BLOCKS.isTagged(block.getType());
    }

    private void fell(Cast cast, Block first, List<Block> logs) {
        Player player = cast.player();
        Material wood = first.getType();
        Location stump = first.getLocation().add(0.5, 0, 0.5);
        int perTick = (logs.size() + FALL_TICKS - 1) / FALL_TICKS;
        cast.effects().swirl(cast.weapon(), stump, 1.4, 3, 12);
        timeline.repeat(player, 1, 1, (logs.size() + perTick - 1) / perTick, step -> {
            for (Block log : logs.subList(step * perTick, Math.min(logs.size(), (step + 1) * perTick))) {
                if (!cast.weapon().key().equals(heldKey(player))) {
                    return false;
                }
                if (log.getType() == wood) {
                    // As the player: protection plugins are asked, and drops and wear are as usual.
                    combat.asAbility(() -> player.breakBlock(log));
                    cast.dot(log.getLocation().add(0.5, 0.5, 0.5));
                }
            }
            return true;
        }, () -> {
            cast.effects().shockwave(cast.weapon(), stump, 3);
            if (settings.get().fellLeaves()) {
                timeline.later(player, LEAF_DELAY, () -> clearLeaves(player, first, logs));
            }
        });
    }

    /** Only those that would decay by themselves in the next minutes. */
    private void clearLeaves(Player player, Block first, List<Block> logs) {
        Set<Block> seen = new LinkedHashSet<>();
        List<Block> edge = new ArrayList<>(logs);
        edge.add(first);
        for (int distance = 0; distance < LEAF_REACH && seen.size() < MAX_LEAVES; distance++) {
            List<Block> next = new ArrayList<>();
            for (Block block : edge) {
                for (BlockFace side : SIDES) {
                    Block leaf = block.getRelative(side);
                    if (platform.isNaturalLeaf(leaf) && seen.add(leaf)) {
                        next.add(leaf);
                    }
                }
            }
            edge = next;
        }
        List<Block> leaves = List.copyOf(seen);
        if (leaves.isEmpty()) {
            return;
        }
        int perTick = (leaves.size() + LEAF_TICKS - 1) / LEAF_TICKS;
        timeline.repeat(player, 1, 1, (leaves.size() + perTick - 1) / perTick, step -> {
            leaves.subList(step * perTick, Math.min(leaves.size(), (step + 1) * perTick)).stream()
                    .filter(platform::isLooseLeaf).forEach(platform::decay);
            return true;
        }, () -> { });
    }
}
