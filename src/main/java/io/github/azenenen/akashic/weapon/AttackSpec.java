package io.github.azenenen.akashic.weapon;

import java.util.Set;

/**
 * What ordinary hits, arrows of a bow and thrown tridents do in addition.
 *
 * @param text   one line for the item, in MiniMessage
 * @param params only the effects that are listed happen
 */
public record AttackSpec(String text, Params params) {

    /** Every setting that has a meaning. */
    public static final Set<String> KEYS = Set.of("chance", "burn", "slow", "slow-level", "freeze", "poison",
            "poison-level", "wither", "wither-level", "weakness", "darkness", "glow", "regeneration", "knockback",
            "pull", "heal", "lifesteal-percent", "max-heal", "max-absorption", "undead-damage", "execute-percent",
            "execute-damage", "bleed-damage", "bleed-piercing-damage", "bleed-hits", "delayed-damage", "delay",
            "combo", "combo-damage", "splash-damage", "splash-radius", "chain-damage", "chain-radius",
            "chain-targets", "lance-damage", "lance-length", "speed-damage", "max-speed-damage", "mark",
            "mark-damage", "left-damage", "left-delay", "echo-damage", "echo-percent", "burning-damage", "frozen-damage",
            "poisoned-damage", "low-health-damage", "crowd-damage", "max-crowd-damage", "wounds", "wound-damage",
            "wound-time", "combo-heal", "numb", "numb-level", "no-heal", "behind-damage", "delayed-splash-damage");
}
