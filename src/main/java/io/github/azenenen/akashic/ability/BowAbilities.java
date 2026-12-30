package io.github.azenenen.akashic.ability;

import io.github.azenenen.akashic.core.Platform;
import io.github.azenenen.akashic.weapon.Weapon;
import java.util.Map;
import java.util.function.BiConsumer;
import org.bukkit.Location;
import org.bukkit.Material;
import org.bukkit.NamespacedKey;
import org.bukkit.entity.AbstractArrow;
import org.bukkit.entity.Arrow;
import org.bukkit.entity.LivingEntity;
import org.bukkit.entity.Player;
import org.bukkit.persistence.PersistentDataType;
import org.bukkit.util.Vector;

/** The abilities of the six bows. */
final class BowAbilities {

    private static final NamespacedKey PIERCED = new NamespacedKey(Weapon.NAMESPACE, "pierced");

    private final Combat combat;
    private final Timeline timeline;
    private final Platform platform;
    private final SharedMoves moves;
    private final BiConsumer<Weapon, AbstractArrow> tag;

    /** @param tag marks an additional arrow as belonging to the ability of a weapon */
    BowAbilities(Combat combat, Timeline timeline, Platform platform, SharedMoves moves,
                 BiConsumer<Weapon, AbstractArrow> tag) {
        this.combat = combat;
        this.timeline = timeline;
        this.platform = platform;
        this.moves = moves;
        this.tag = tag;
    }

    Map<String, BowAbility> all() {
        return Map.of("solar_arrow", new SolarArrow(), "phantom_shot", new PhantomShot(),
                "vine_snare", new VineSnare(), "frost_barrage", new FrostBarrage(),
                "blood_piercer", new BloodPiercer(), "thunder_volley", new ThunderVolley());
    }

    private final class SolarArrow implements BowAbility {
        @Override
        public void land(Cast cast, Location location) {
            moves.explode(cast, location, cast.number("radius", 2.5), cast.number("damage", 7),
                    target -> combat.ignite(target, cast.ticks("burn", 2)));
            double radius = cast.number("radius", 2.5);
            cast.effects().props().core(location.clone().add(0, 1.2, 0), Material.SHROOMLIGHT, 1.1f, 16);
            cast.effects().nova(cast.weapon(), location, radius);
            cast.effects().shockwave(cast.weapon(), location, radius * 1.3);
            cast.effects().pillar(cast.weapon(), location, 4);
        }
    }

    /** Flies through several targets and loses strength with each. */
    private static final class PhantomShot implements BowAbility {
        @Override
        public void shoot(Cast cast, AbstractArrow arrow) {
            arrow.setPierceLevel(Math.clamp(cast.params().integer("max-targets", 3) - 1, 0, 127));
        }

        @Override
        public double damage(Cast cast, AbstractArrow arrow, double damage) {
            int pierced = arrow.getPersistentDataContainer().getOrDefault(PIERCED, PersistentDataType.INTEGER, 0);
            double kept = Math.max(0, 1 - cast.number("loss-percent", 30) / 100);
            return (damage + cast.number("damage", 5)) * Math.pow(kept, pierced);
        }

        @Override
        public void hurt(Cast cast, AbstractArrow arrow, LivingEntity target, double finalDamage) {
            int pierced = arrow.getPersistentDataContainer().getOrDefault(PIERCED, PersistentDataType.INTEGER, 0);
            arrow.getPersistentDataContainer().set(PIERCED, PersistentDataType.INTEGER, pierced + 1);
            cast.impactSound(target.getLocation());
            cast.burst(Cast.middle(target), 0.3);
            cast.effects().nova(cast.weapon(), Cast.middle(target), 1.5);
            cast.effects().cross(cast.weapon(), Cast.middle(target), cast.player().getLocation().getDirection(), 1.4);
        }
    }

    private final class VineSnare implements BowAbility {
        @Override
        public void land(Cast cast, Location location) {
            moves.prison(cast, combat.ground(location), Material.MANGROVE_ROOTS, 0.4f);
        }
    }

    private final class FrostBarrage implements BowAbility {
        @Override
        public void shoot(Cast cast, AbstractArrow first) {
            Player player = cast.player();
            double speed = first.getVelocity().length();
            double damage = first.getDamage();
            int extra = Math.max(0, cast.params().integer("arrows", 3) - 1);
            if (extra == 0) {
                return;
            }
            int interval = Math.max(1, cast.ticks("interval", 0.25));
            timeline.repeat(player, interval, interval, extra, step -> {
                Vector velocity = player.getEyeLocation().getDirection().multiply(speed);
                combat.asAbility(() -> {
                    Arrow arrow = platform.shootArrow(player, velocity);
                    arrow.setDamage(damage);
                    arrow.setCritical(true);
                    // These arrows cost nothing, so nobody may collect them.
                    arrow.setPickupStatus(AbstractArrow.PickupStatus.CREATIVE_ONLY);
                    tag.accept(cast.weapon(), arrow);
                });
                cast.useSound();
                return true;
            }, () -> { });
        }

        @Override
        public void hurt(Cast cast, AbstractArrow arrow, LivingEntity target, double finalDamage) {
            combat.slow(target, cast.ticks("slow", 2), cast.params().integer("slow-level", 2));
            combat.freeze(target, cast.ticks("slow", 2) + 140);
            cast.impactSound(target.getLocation());
            cast.burst(Cast.middle(target), 0.3);
            cast.effects().spikes(target.getLocation(), 1.1, Material.BLUE_ICE, 0.3f, 1.4f, 24);
            cast.effects().shockwave(cast.weapon(), target.getLocation(), 1.8);
        }
    }

    private static final class BloodPiercer implements BowAbility {
        @Override
        public double damage(Cast cast, AbstractArrow arrow, double damage) {
            return damage + cast.number("damage", 6);
        }

        @Override
        public void hurt(Cast cast, AbstractArrow arrow, LivingEntity target, double finalDamage) {
            Combat.heal(cast.player(), Math.min(cast.number("max-heal", 4),
                    finalDamage * cast.number("lifesteal-percent", 20) / 100));
            Location middle = Cast.middle(target);
            cast.impactSound(middle);
            cast.burst(middle, 0.3);
            cast.effects().nova(cast.weapon(), middle, 1.4);
            cast.effects().cross(cast.weapon(), middle, cast.player().getLocation().getDirection(), 1.6);
            cast.effects().tendril(cast.weapon(), middle, cast.body());
        }
    }

    private final class ThunderVolley implements BowAbility {
        @Override
        public void hurt(Cast cast, AbstractArrow arrow, LivingEntity target, double finalDamage) {
            Location center = target.getLocation();
            // Later, so that the arrow finishes its own hit first.
            timeline.later(cast.player(), 1, () -> {
                cast.impactSound(center);
                cast.effects().shockwave(cast.weapon(), center, cast.number("radius", 2.5));
                strike(cast, target, center.clone().add(0, 8, 0), cast.number("damage", 7));
                combat.around(cast.player(), center, cast.number("radius", 2.5),
                                cast.params().integer("extra-targets", 2) + 1).stream()
                        .filter(other -> !other.equals(target))
                        .limit(cast.params().integer("extra-targets", 2))
                        .forEach(other -> strike(cast, other, Cast.middle(target),
                                cast.number("extra-damage", 4)));
            });
        }

        private void strike(Cast cast, LivingEntity target, Location from, double damage) {
            if (combat.hit(cast.player(), target, damage)) {
                platform.lightning(target.getLocation());
                cast.effects().bolt(cast.weapon(), from, Cast.middle(target), 0.5);
                cast.burst(Cast.middle(target), 0.4);
            }
        }
    }
}
