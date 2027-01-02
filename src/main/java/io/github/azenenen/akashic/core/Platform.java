package io.github.azenenen.akashic.core;

import io.github.azenenen.akashic.weapon.ParticleSpec;
import java.util.Collection;
import java.util.List;
import java.util.function.Predicate;
import net.kyori.adventure.text.Component;
import org.bukkit.Location;
import org.bukkit.NamespacedKey;
import org.bukkit.World;
import org.bukkit.block.Block;
import org.bukkit.entity.Arrow;
import org.bukkit.entity.LivingEntity;
import org.bukkit.entity.Player;
import org.bukkit.inventory.ItemStack;
import org.bukkit.inventory.meta.ItemMeta;
import org.bukkit.util.Vector;

/**
 * Server functions that differ between Minecraft versions or that the simulated server of the tests
 * does not have.
 */
public interface Platform {

    /** Shows recipes in the recipe book of a player. */
    void discover(Player player, Collection<NamespacedKey> recipes);

    /** Shows a short text above the hotbar. */
    void hint(Player player, Component text);

    /** Every call is sent on its own to each of the viewers, however many particles it has. */
    void particle(ParticleSpec particle, List<Player> viewers, World world, double x, double y, double z, int count,
                  double spread);

    /** Only looks like lightning: no damage and no fire. */
    void lightning(Location location);

    /** How far the next swing is charged, from 0 to 1. */
    float attackStrength(Player player);

    /** Whether the player is eating, blocking or drawing something. */
    boolean isUsingItem(Player player);

    /** The first matching entity the player looks at, unless a block is in the way, or {@code null}. */
    LivingEntity targetEntity(Player player, double range, Predicate<LivingEntity> filter);

    /** The block the player looks at, or {@code null}. */
    Block targetBlock(Player player, double range);

    /** Whether a solid block is at the location. */
    boolean isSolid(Location location);

    /** Whether no solid block is between the location and the entity. */
    boolean isClear(Location from, LivingEntity target);

    boolean isUndead(LivingEntity entity);

    /** Shows the item when the mouse is on the text. */
    Component withTooltip(Component text, ItemStack item);

    boolean canHarvest(Block block, ItemStack tool);

    /**
     * Hurts the target. The player counts as the attacker.
     *
     * @param magic whether the damage ignores armor
     */
    void damage(LivingEntity target, double amount, Player player, boolean magic);

    Arrow shootArrow(Player player, Vector velocity);

    /** Sets how much faster the player mines, 1 being twice as fast and 0 removing the bonus. */
    void miningSpeed(Player player, double bonus);

    /** Lets the target neither walk, jump nor fall by itself, or ends that. A crash cannot leave it behind. */
    void still(LivingEntity target, boolean still);

    /**
     * Lets the player see the sky of midnight, or ends that. Nothing changes for the world.
     *
     * @return whether that was possible; somebody with a time of their own, for example from a command, keeps it
     */
    boolean darkSky(Player player, boolean dark);

    /** Whether the block is part of a tree top that nobody placed. */
    boolean isNaturalLeaf(Block block);

    /** Whether the block is such a leaf and no log is near enough to keep it. */
    boolean isLooseLeaf(Block block);

    /** Removes a leaf as if it had decayed. */
    void decay(Block leaf);

    byte[] writeItem(ItemStack item);

    /** @throws RuntimeException if the data cannot be read */
    ItemStack readItem(byte[] data);

    /** Gives the item its own model, if this Minecraft version supports that. */
    void itemModel(ItemMeta meta, NamespacedKey model);

    /** Gives the item its own frame around the tooltip, if this Minecraft version supports that. */
    void tooltipStyle(ItemMeta meta, NamespacedKey style);
}
