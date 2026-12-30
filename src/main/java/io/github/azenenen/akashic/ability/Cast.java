package io.github.azenenen.akashic.ability;

import io.github.azenenen.akashic.weapon.Params;
import io.github.azenenen.akashic.weapon.Weapon;
import org.bukkit.Location;
import org.bukkit.entity.LivingEntity;
import org.bukkit.entity.Player;

/** One use of an ability, with shortcuts for the settings and effects of the weapon. */
public record Cast(Player player, Weapon weapon, Visuals visuals, Effects effects) {

    public Params params() {
        return weapon.params();
    }

    public double number(String key, double fallback) {
        return params().number(key, fallback);
    }

    public int ticks(String key, double fallbackSeconds) {
        return params().ticks(key, fallbackSeconds);
    }

    public void useSound() {
        visuals.sounds(weapon, player.getLocation(), false);
    }

    public void impactSound(Location location) {
        visuals.sounds(weapon, location, true);
    }

    public void burst(Location location, double spread) {
        visuals.burst(weapon, location, spread);
    }

    public void dot(Location location) {
        visuals.dot(weapon, location);
    }

    /** The middle of the player's body. */
    public Location body() {
        return player.getLocation().add(0, 1, 0);
    }

    /** The middle of a target. */
    static Location middle(LivingEntity target) {
        return target.getLocation().add(0, target.getHeight() / 2, 0);
    }
}
