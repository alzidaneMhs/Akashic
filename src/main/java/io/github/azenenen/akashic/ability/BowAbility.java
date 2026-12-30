package io.github.azenenen.akashic.ability;

import org.bukkit.Location;
import org.bukkit.entity.AbstractArrow;
import org.bukkit.entity.LivingEntity;

/** An ability carried by an arrow. */
public interface BowAbility {

    /** The arrow leaves the bow. */
    default void shoot(Cast cast, AbstractArrow arrow) {
    }

    /** Returns the damage the arrow deals to the target. */
    default double damage(Cast cast, AbstractArrow arrow, double damage) {
        return damage;
    }

    /** The arrow hurt the target. */
    default void hurt(Cast cast, AbstractArrow arrow, LivingEntity target, double finalDamage) {
    }

    /** The arrow hit a block or an entity. Runs one tick later, so that the arrow's own damage comes first. */
    default void land(Cast cast, Location location) {
    }
}
