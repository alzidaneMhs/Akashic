package io.github.azenenen.akashic.api;

import org.bukkit.NamespacedKey;
import org.bukkit.entity.Player;
import org.bukkit.event.Cancellable;
import org.bukkit.event.HandlerList;
import org.bukkit.event.player.PlayerEvent;

/** Called right before a player uses the ability of a weapon. Cancelling it does not start the cooldown. */
public final class WeaponAbilityEvent extends PlayerEvent implements Cancellable {

    private static final HandlerList HANDLERS = new HandlerList();

    private final NamespacedKey weapon;
    private final String ability;
    private boolean cancelled;

    public WeaponAbilityEvent(Player player, NamespacedKey weapon, String ability) {
        super(player);
        this.weapon = weapon;
        this.ability = ability;
    }

    /** For example {@code akashic:echo_saber}. */
    public NamespacedKey getWeapon() {
        return weapon;
    }

    /** For example {@code echo_strike}. */
    public String getAbility() {
        return ability;
    }

    @Override
    public boolean isCancelled() {
        return cancelled;
    }

    @Override
    public void setCancelled(boolean cancel) {
        cancelled = cancel;
    }

    @Override
    public HandlerList getHandlers() {
        return HANDLERS;
    }

    public static HandlerList getHandlerList() {
        return HANDLERS;
    }
}
