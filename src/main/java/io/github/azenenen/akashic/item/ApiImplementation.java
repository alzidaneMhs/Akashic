package io.github.azenenen.akashic.item;

import io.github.azenenen.akashic.api.AkashicApi;
import io.github.azenenen.akashic.core.Configuration;
import io.github.azenenen.akashic.weapon.Weapon;
import java.util.Collection;
import java.util.Optional;
import java.util.UUID;
import org.bukkit.NamespacedKey;
import org.bukkit.inventory.ItemStack;

/** Translates between the public API and the internal model. */
public final class ApiImplementation implements AkashicApi {

    private final Configuration configuration;
    private final WeaponItems items;
    private final Binding binding;

    public ApiImplementation(Configuration configuration, WeaponItems items, Binding binding) {
        this.configuration = configuration;
        this.items = items;
        this.binding = binding;
    }

    @Override
    public Collection<NamespacedKey> weapons() {
        return configuration.catalog().all().stream().map(Weapon::id).toList();
    }

    @Override
    public Optional<NamespacedKey> weaponOn(ItemStack item) {
        return Optional.ofNullable(WeaponItems.key(item)).map(key -> new NamespacedKey(Weapon.NAMESPACE, key));
    }

    @Override
    public Optional<UUID> ownerOf(NamespacedKey id) {
        return id.getNamespace().equals(Weapon.NAMESPACE)
                ? Optional.ofNullable(configuration.catalog().find(id.getKey())).map(binding::owner)
                        .map(Owners.Owner::player)
                : Optional.empty();
    }

    @Override
    public Optional<ItemStack> createWeapon(NamespacedKey id) {
        return id.getNamespace().equals(Weapon.NAMESPACE)
                ? Optional.ofNullable(configuration.catalog().find(id.getKey())).map(items::create)
                : Optional.empty();
    }
}
