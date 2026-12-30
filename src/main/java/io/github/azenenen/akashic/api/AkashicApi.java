package io.github.azenenen.akashic.api;

import java.util.Collection;
import java.util.Optional;
import java.util.UUID;
import org.bukkit.NamespacedKey;
import org.bukkit.inventory.ItemStack;

/**
 * Access for other plugins. Obtain it with
 * {@code Bukkit.getServicesManager().load(AkashicApi.class)}. Call it on the main thread.
 */
public interface AkashicApi {

    /** IDs of all enabled weapons. */
    Collection<NamespacedKey> weapons();

    /** The weapon this item is, also if it is currently disabled. */
    Optional<NamespacedKey> weaponOn(ItemStack item);

    /** Who owns this weapon. Empty if nobody does, or if there can be more than one of it. */
    Optional<UUID> ownerOf(NamespacedKey id);

    /** Creates a weapon, or returns empty if the ID is unknown or disabled. */
    Optional<ItemStack> createWeapon(NamespacedKey id);
}
