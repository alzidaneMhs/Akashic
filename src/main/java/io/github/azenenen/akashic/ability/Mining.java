package io.github.azenenen.akashic.ability;

import io.github.azenenen.akashic.core.Platform;
import io.github.azenenen.akashic.core.Settings;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import java.util.function.BiPredicate;
import java.util.function.DoubleSupplier;
import java.util.function.Supplier;
import org.bukkit.GameMode;
import org.bukkit.Location;
import org.bukkit.Material;
import org.bukkit.block.Block;
import org.bukkit.block.TileState;
import org.bukkit.entity.Item;
import org.bukkit.entity.Player;
import org.bukkit.event.EventHandler;
import org.bukkit.event.EventPriority;
import org.bukkit.event.Listener;
import org.bukkit.event.block.BlockBreakEvent;
import org.bukkit.event.block.BlockDropItemEvent;
import org.bukkit.inventory.ItemStack;

/** The abilities of the six pickaxes. */
public final class Mining implements Listener {

    /** Bedrock and other unbreakable blocks report a negative hardness. */
    private static final float UNBREAKABLE = 0;
    private static final double REACH = 6;

    private final Combat combat;
    private final Timeline timeline;
    private final Platform platform;
    private final Supplier<Settings> settings;
    private final BiPredicate<Player, String> holds;
    private final DoubleSupplier random;
    private final Map<UUID, Cast> active = new HashMap<>();

    /**
     * @param holds  whether the player holds the weapon with this key
     * @param random returns values from 0 (inclusive) to 1 (exclusive)
     */
    public Mining(Combat combat, Timeline timeline, Platform platform, Supplier<Settings> settings,
                  BiPredicate<Player, String> holds, DoubleSupplier random) {
        this.combat = combat;
        this.timeline = timeline;
        this.platform = platform;
        this.settings = settings;
        this.holds = holds;
        this.random = random;
    }

    Map<String, ActiveAbility> all() {
        return Map.of("solar_excavation", this::strengthen, "void_extraction", this::strengthen,
                "permafrost_mining", this::strengthen, "greed_of_the_grove", this::strengthen,
                "titans_might", this::strengthen, "magma_impact", this::magmaImpact);
    }

    /** Faster mining and bonus drops for some time, as far as the weapon has settings for them. */
    private String strengthen(Cast cast) {
        Player player = cast.player();
        double bonus = cast.number("speed-bonus", 0);
        active.put(player.getUniqueId(), cast);
        cast.useSound();
        cast.burst(cast.body(), 0.5);
        timeline.repeat(player, 0, 2, Math.max(1, cast.ticks("duration", 8) / 2), step -> {
            if (active.get(player.getUniqueId()) != cast) {
                return false;
            }
            boolean held = holds.test(player, cast.weapon().key());
            if (bonus > 0) {
                platform.miningSpeed(player, held && coversAimedBlock(cast) ? bonus : 0);
            }
            if (held && step % 5 == 0) {
                cast.visuals().draw(cast.weapon(), player.getLocation().add(0, 0.2, 0),
                        Shapes.circle(0.8, 16, 0), 1, 4);
            }
            return true;
        }, () -> {
            if (active.remove(player.getUniqueId(), cast)) {
                platform.miningSpeed(player, 0);
            }
        });
        return null;
    }

    private boolean coversAimedBlock(Cast cast) {
        if (cast.params().materials().isEmpty()) {
            return true;
        }
        Block block = platform.targetBlock(cast.player(), REACH);
        return block != null && cast.params().covers(block.getType());
    }

    /** Ends what is active, also after death, where the timeline stops without its last step. */
    void stop(Player player) {
        if (active.remove(player.getUniqueId()) != null) {
            platform.miningSpeed(player, 0);
        }
    }

    private Cast activeWith(Player player) {
        Cast cast = active.get(player.getUniqueId());
        return cast != null && holds.test(player, cast.weapon().key()) ? cast : null;
    }

    private String magmaImpact(Cast cast) {
        Player player = cast.player();
        Block block = platform.targetBlock(player, cast.number("range", 5));
        ItemStack tool = player.getInventory().getItemInMainHand();
        if (block == null || block.getType().isAir() || block.isLiquid()
                || block.getType().getHardness() < UNBREAKABLE
                || block.getType().getHardness() > cast.number("max-hardness", 50)
                || !cast.params().covers(block.getType()) || block.getState() instanceof TileState
                || !platform.canHarvest(block, tool)) {
            return "ability.invalid-block";
        }
        Location center = block.getLocation().add(0.5, 0.5, 0.5);
        boolean[] broken = {false};
        // Breaks it as the player: protection plugins are asked, and drops and wear are as usual.
        combat.asAbility(() -> broken[0] = player.breakBlock(block));
        if (!broken[0]) {
            return "ability.invalid-block";
        }
        cast.useSound();
        cast.impactSound(center);
        cast.burst(center, 0.4);
        return null;
    }

    @EventHandler(priority = EventPriority.MONITOR, ignoreCancelled = true)
    public void onBreak(BlockBreakEvent event) {
        Cast cast = activeWith(event.getPlayer());
        if (cast != null && !combat.isEnchantmentRunning() && cast.params().covers(event.getBlock().getType())) {
            cast.dot(event.getBlock().getLocation().add(0.5, 0.5, 0.5));
        }
    }

    /**
     * Adds a single item, no matter how much Fortune or other plugins add. Runs before BurEnchant, so
     * that Auto Smelt and Telekinesis also handle the extra item.
     */
    @EventHandler(priority = EventPriority.NORMAL, ignoreCancelled = true)
    public void onDrops(BlockDropItemEvent event) {
        Cast cast = activeWith(event.getPlayer());
        Material block = event.getBlockState().getType();
        if (cast == null || event.getPlayer().getGameMode() == GameMode.CREATIVE
                || event.getBlockState() instanceof TileState || !cast.params().covers(block)
                || combat.isEnchantmentRunning() && !settings.get().bonusFromEnchantments()
                || random.getAsDouble() * 100 >= cast.params().chance(block)) {
            return;
        }
        List<Item> drops = event.getItems();
        for (Item drop : drops) {
            ItemStack stack = drop.getItemStack();
            // A block that drops itself could be placed and mined again without end.
            if (stack.getType() != block && stack.getAmount() < stack.getMaxStackSize()) {
                ItemStack more = stack.clone();
                more.setAmount(stack.getAmount() + 1);
                drop.setItemStack(more);
                Location center = event.getBlock().getLocation().add(0.5, 0.5, 0.5);
                cast.impactSound(center);
                cast.burst(center, 0.3);
                return;
            }
        }
    }
}
