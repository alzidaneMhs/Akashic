package io.github.azenenen.akashic.ability;

import io.github.azenenen.akashic.core.Platform;
import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.UUID;
import org.bukkit.Location;
import org.bukkit.Material;
import org.bukkit.entity.LivingEntity;
import org.bukkit.entity.Player;
import org.bukkit.inventory.ItemStack;
import org.bukkit.potion.PotionEffect;
import org.bukkit.potion.PotionEffectType;
import org.bukkit.util.Vector;

/** The abilities of the five scythes. The numbers here only apply when weapons.yml leaves them out. */
final class ScytheAbilities {

    private static final int REAP_TICKS = 8;

    private final Combat combat;
    private final Timeline timeline;
    private final Platform platform;
    private final SharedMoves moves;
    private final BasicAttacks basic;

    ScytheAbilities(Combat combat, Timeline timeline, Platform platform, SharedMoves moves, BasicAttacks basic) {
        this.basic = basic;
        this.combat = combat;
        this.timeline = timeline;
        this.platform = platform;
        this.moves = moves;
    }

    Map<String, ActiveAbility> all() {
        return Map.of("soul_harvest", this::soulHarvest, "blood_moon", this::bloodMoon, "dusk_step", this::duskStep,
                "autumn_tempest", this::autumnTempest, "eclipse_waltz", this::eclipseWaltz);
    }

    /** A huge blade goes once around the player, and the souls of those it cuts fly back. */
    private String soulHarvest(Cast cast) {
        Player player = cast.player();
        Location center = cast.body();
        double radius = cast.number("radius", 5.5);
        double start = Math.toRadians(player.getLocation().getYaw());
        double[] healing = {cast.number("max-heal", 8)};
        cast.useSound();
        cast.effects().rune(cast.weapon(), player.getLocation(), radius * 0.8, 7, start);
        cast.effects().reap(cast.weapon(), center, radius, REAP_TICKS, start);
        double step = 2 * Math.PI * 2 / REAP_TICKS;
        cast.effects().props().whirl(moves.held(player), 4.5f, Props.flat(0), (float) -step, REAP_TICKS + 2,
                i -> center.clone().add(Math.cos(start + i * step) * radius * 0.6, 0,
                        Math.sin(start + i * step) * radius * 0.6));
        for (LivingEntity target : combat.around(player, center, radius)) {
            Vector way = target.getLocation().toVector().subtract(center.toVector());
            double angle = Math.atan2(way.getZ(), way.getX()) - start;
            double share = angle / (2 * Math.PI) - Math.floor(angle / (2 * Math.PI));
            // Everybody is hurt when the blade gets there.
            timeline.later(player, (int) (share * REAP_TICKS), () -> reap(cast, target, healing));
        }
        timeline.later(player, REAP_TICKS, () -> {
            cast.effects().nova(cast.weapon(), center, radius * 0.6);
            cast.effects().shockwave(cast.weapon(), player.getLocation(), radius * 1.2);
        });
        return null;
    }

    private void reap(Cast cast, LivingEntity target, double[] healing) {
        boolean dying = Combat.healthPercent(target) < cast.number("execute-below-percent", 40);
        Location middle = Cast.middle(target);
        if (!combat.hit(cast.player(), target,
                cast.number("damage", 26) + (dying ? cast.number("execute-damage", 14) : 0))) {
            return;
        }
        cast.impactSound(middle);
        cast.burst(middle, 0.4);
        if (dying) {
            cast.effects().cross(cast.weapon(), middle, SharedMoves.flatDirection(cast.player()), 1.6);
        }
        moves.flyHome(cast, middle, () -> {
            double heal = Math.min(healing[0], cast.number("heal", 2));
            healing[0] -= heal;
            Combat.heal(cast.player(), heal);
        });
    }

    /** The scythe flies in front of a red moon, and comes back into the hand. */
    private String bloodMoon(Cast cast) {
        Player player = cast.player();
        Vector direction = player.getEyeLocation().getDirection();
        double range = cast.number("range", 13);
        int out = Math.max(4, (int) Math.ceil(range));
        Location start = cast.body();
        Location[] blade = {start.clone()};
        boolean[] returning = {false};
        int[] turned = {0};
        double[] healing = {cast.number("max-heal", 8)};
        Set<UUID> cut = new HashSet<>();
        cast.useSound();
        moon(cast, player.getLocation().add(direction.clone().setY(0).multiply(3)).add(0, 6.5, 0), out * 2 + 10);
        cast.effects().props().whirl(moves.held(player), 3.4f, Props.flat(0.25), -2.2f, out * 5,
                i -> blade[0] == null || !player.isValid() ? null : blade[0].clone());
        timeline.repeat(player, 0, 1, out * 5, step -> {
            Location here = blade[0];
            if (returning[0]) {
                Vector way = cast.body().toVector().subtract(here.toVector());
                double speed = Math.min(1.8, 0.4 + (step - turned[0]) * 0.12);
                // Back in the hand, or the player teleported away.
                if (way.length() <= speed + 0.6 || way.length() > range * 4) {
                    return false;
                }
                here.add(way.normalize().multiply(speed));
            } else {
                double share = Math.sin(Math.PI / 2 * Math.min(1, (step + 1.0) / out));
                Location next = start.clone().add(direction.clone().multiply(range * share));
                if (platform.isSolid(next) || step + 1 >= out) {
                    returning[0] = true;
                    turned[0] = step;
                    // The way back cuts everybody again.
                    cut.clear();
                } else {
                    blade[0] = next;
                }
            }
            slice(cast, blade[0], step);
            for (LivingEntity target : combat.around(player, blade[0], cast.number("radius", 2))) {
                if (cut.add(target.getUniqueId())
                        && combat.hit(player, target, cast.number(returning[0] ? "return-damage" : "damage", 7))) {
                    Location middle = Cast.middle(target);
                    cast.impactSound(middle);
                    cast.burst(middle, 0.4);
                    double heal = Math.min(healing[0], cast.number("heal", 1.5));
                    healing[0] -= heal;
                    Combat.heal(player, heal);
                }
            }
            return true;
        }, () -> {
            blade[0] = null;
            cast.effects().nova(cast.weapon(), cast.body(), 1.8);
            cast.effects().shockwave(cast.weapon(), player.getLocation(), 2.5);
        });
        return null;
    }

    /** The crescents behind a whirling scythe. */
    private static void slice(Cast cast, Location blade, int step) {
        double turn = step * 1.1;
        cast.visuals().draw(cast.weapon(), blade, Shapes.arc(1.9, turn, turn + 1.7, 9), 1.6, 4);
        cast.visuals().draw(cast.weapon(), blade, Shapes.arc(1.9, turn + Math.PI, turn + Math.PI + 1.7, 9), 1.6, 4);
        cast.visuals().draw(cast.weapon(), blade, Shapes.arc(1.4, turn, turn + 1.2, 5), 1.1, 0);
    }

    private static void moon(Cast cast, Location place, int ticks) {
        cast.effects().props().core(place, Material.REDSTONE_BLOCK, 2.2f, ticks);
        Vector side = SharedMoves.flatDirection(cast.player());
        cast.effects().animate(3, Math.max(1, ticks / 3), step -> {
            cast.visuals().draw(cast.weapon(), place, Shapes.ring(side, 2.1, 20, step * 0.15), 1.8, 0);
            cast.visuals().draw(cast.weapon(), place, Shapes.ring(side, 2.7, 10, -step * 0.2), 1.1, 5);
        });
    }

    /** The player is behind the enemies before they notice, and all cuts open at the same moment. */
    private String duskStep(Cast cast) {
        Player player = cast.player();
        Location start = player.getLocation();
        double range = cast.number("range", 9);
        Vector direction = start.getDirection();
        Location end = furthest(start, direction, range);
        if (end.distance(start) < 1.5) {
            // Somebody who looks at the floor still wants to go forward.
            direction = SharedMoves.flatDirection(player);
            end = furthest(start, direction, range);
        }
        double distance = end.distance(start);
        if (distance < 1.5) {
            return "ability.no-room";
        }
        Vector way = direction;
        Set<LivingEntity> targets = moves.along(cast, start.clone().add(0, 1, 0), way, distance,
                cast.number("radius", 2));
        ItemStack scythe = moves.held(player);
        if (!player.teleport(end)) {
            return "ability.no-room";
        }
        player.setFallDistance(0);
        cast.useSound();
        cast.effects().sonic(cast.weapon(), start.clone().add(0, 1, 0), way, 1.8);
        cast.effects().swirl(cast.weapon(), end, 1.3, 2, 10);
        cast.visuals().draw(cast.weapon(), start.clone().add(0, 1, 0),
                Shapes.line(new Vector(), way.clone().multiply(distance), 0.25), 1.5, 3);
        // Shadows of the player's scythe stay behind on the way.
        int shadows = (int) Math.max(1, distance / 2.5);
        for (int i = 0; i < shadows; i++) {
            Location shadow = start.clone().add(way.clone().multiply((i + 0.5) * distance / shadows)).add(0, 1.2, 0);
            cast.effects().props().whirl(scythe, 2.4f, Props.flat(i % 2 == 0 ? 0.5 : -0.5), 0.9f,
                    cast.ticks("delay", 0.5) + 4, step -> shadow.clone());
        }
        double middleOfWay = distance / 2;
        timeline.later(player, cast.ticks("delay", 0.5), () -> {
            Location middle = start.clone().add(way.clone().multiply(middleOfWay)).add(0, 1, 0);
            cast.impactSound(middle);
            for (int i = 0; i < 4; i++) {
                Vector cut = way.clone().multiply(middleOfWay + 1).setY((i - 1.5) * 0.7);
                cast.visuals().draw(cast.weapon(), middle, Shapes.line(cut.clone().multiply(-1), cut, 0.3), 1.7, 6);
            }
            for (LivingEntity target : targets) {
                if (combat.hit(player, target, cast.number("damage", 22))) {
                    cast.effects().cross(cast.weapon(), Cast.middle(target), way, 1.9);
                    cast.burst(Cast.middle(target), 0.5);
                    target.addPotionEffect(new PotionEffect(PotionEffectType.DARKNESS, cast.ticks("darkness", 3), 0));
                }
            }
        });
        return null;
    }

    /** As far as the body of the player fits. */
    private Location furthest(Location start, Vector direction, double range) {
        Location best = start.clone();
        for (double way = 0.5; way <= range; way += 0.5) {
            Location next = start.clone().add(direction.clone().multiply(way));
            if (platform.isSolid(next) || platform.isSolid(next.clone().add(0, 1, 0))
                    || platform.isSolid(next.clone().add(0, 1.8, 0))) {
                break;
            }
            best = next;
        }
        return best;
    }

    /** A storm of leaves that wanders forward, keeps everybody inside and finally tears apart. */
    private String autumnTempest(Cast cast) {
        Player player = cast.player();
        Vector direction = SharedMoves.flatDirection(player);
        double radius = cast.number("radius", 4);
        double height = 6;
        int duration = Math.max(10, cast.ticks("duration", 3));
        int interval = Math.max(2, cast.ticks("interval", 0.5));
        double speed = cast.number("range", 9) / duration;
        Location[] eye = {combat.ground(player.getLocation().add(direction.clone().multiply(2)))};
        // Whether the first hit went through decides if the target may be moved.
        Map<UUID, Boolean> caught = new HashMap<>();
        cast.useSound();
        List<Material> leaves = List.of(Material.ORANGE_TERRACOTTA, Material.RED_TERRACOTTA,
                Material.HONEYCOMB_BLOCK, Material.YELLOW_TERRACOTTA);
        for (int i = 0; i < 14; i++) {
            double offset = i * 2.4;
            double level = (i + 0.5) / 14;
            cast.effects().props().debris(leaves.get(i % leaves.size()), 0.35f, duration, step -> eye[0] == null
                    ? null : eye[0].clone().add(new Vector(Math.cos(offset + step * 0.8), 0,
                    Math.sin(offset + step * 0.8)).multiply(radius * (0.25 + 0.65 * level))
                    .setY(0.3 + level * height)));
        }
        timeline.repeat(player, 0, 1, duration, step -> {
            Location next = eye[0].clone().add(direction.clone().multiply(speed));
            if (!platform.isSolid(next.clone().add(0, 1, 0))) {
                eye[0] = platform.isSolid(next) ? next.add(0, 1, 0) : combat.ground(next);
            }
            if (step % 2 == 0) {
                cast.visuals().draw(cast.weapon(), eye[0], Shapes.funnel(radius * 0.9, height, 3, 42, step * 0.45),
                        1.6, 6);
                cast.visuals().draw(cast.weapon(), eye[0].clone().add(0, 0.2, 0),
                        Shapes.circle(radius, 16, step * 0.3), 1.2, 5);
            }
            if (step % interval == 0) {
                cast.impactSound(eye[0]);
            }
            if (step % 3 != 0 && step % interval != 0) {
                return true;
            }
            for (LivingEntity target : combat.around(player, eye[0].clone().add(0, 1, 0), radius)) {
                boolean first = !caught.containsKey(target.getUniqueId());
                if (first || step % interval == 0) {
                    caught.put(target.getUniqueId(), combat.hit(player, target, cast.number("damage", 7)));
                }
                if (step % 3 == 0 && caught.get(target.getUniqueId())) {
                    combat.tether(target, 5);
                    combat.pull(target, eye[0].clone().add(0, 2.5, 0), cast.number("pull", 0.4));
                }
            }
            return true;
        }, () -> {
            Location center = eye[0].clone().add(0, 1, 0);
            cast.effects().nova(cast.weapon(), center, radius * 1.2);
            cast.effects().shockwave(cast.weapon(), eye[0], radius * 1.5);
            cast.effects().pillar(cast.weapon(), eye[0], height);
            Location last = eye[0];
            eye[0] = null;
            moves.explode(cast, center, radius, cast.number("burst-damage", 30),
                    target -> combat.launch(target, last, cast.number("launch", 0.8)));
        });
        return null;
    }

    /** Sun and moon dance around the player until they meet. */
    private String eclipseWaltz(Cast cast) {
        Player player = cast.player();
        double radius = cast.number("radius", 3.6);
        int duration = Math.max(10, cast.ticks("duration", 3.2));
        int interval = Math.max(2, cast.ticks("interval", 0.4));
        ItemStack blade = moves.held(player);
        boolean[] dancing = {true};
        cast.useSound();
        player.addPotionEffect(new PotionEffect(PotionEffectType.SPEED, duration + 20,
                Math.max(0, cast.params().integer("speed-level", 2) - 1)));
        for (int i = 0; i < 2; i++) {
            double offset = i * Math.PI;
            cast.effects().props().whirl(blade, 2.8f, Props.flat(i == 0 ? 0.2 : -0.2), i == 0 ? 1.7f : -1.7f,
                    duration, step -> !dancing[0] || !player.isOnline() ? null
                            : cast.body().add(orbit(radius * 0.72, offset + step * 0.55)));
        }
        timeline.repeat(player, 0, 1, duration, step -> {
            double turn = step * 0.275;
            for (int i = 0; i < 2; i++) {
                cast.visuals().draw(cast.weapon(), cast.body(),
                        Shapes.arc(radius * 0.95, turn + i * Math.PI - 1.1, turn + i * Math.PI, 9), 1.5, 4);
            }
            if (step % 5 == 0) {
                cast.effects().rune(cast.weapon(), player.getLocation(), radius, 8, step * 0.05);
            }
            if (step % interval == 0) {
                for (LivingEntity target : combat.around(player, cast.body(), radius)) {
                    // The many cuts must not push anybody out of the dance.
                    if (combat.strike(player, target, cast.number("damage", 5))) {
                        cast.impactSound(target.getLocation());
                        cast.burst(Cast.middle(target), 0.3);
                    }
                }
            }
            return true;
        }, () -> {
            dancing[0] = false;
            eclipse(cast);
        });
        return null;
    }

    private static Vector orbit(double radius, double angle) {
        return new Vector(Math.cos(angle) * radius, 0, Math.sin(angle) * radius);
    }

    /** A black sun with a burning rim, which then falls on everybody. */
    private void eclipse(Cast cast) {
        Player player = cast.player();
        double radius = cast.number("eclipse-radius", 5.5);
        int delay = 10;
        Vector side = SharedMoves.flatDirection(player);
        cast.effects().props().core(player.getLocation().add(0, 4.2, 0), Material.BLACK_CONCRETE, 2f, delay + 6);
        cast.effects().animate(2, delay / 2, step -> {
            Location sun = player.getLocation().add(0, 4.2, 0);
            cast.visuals().draw(cast.weapon(), sun, Shapes.ring(side, 1.9, 24, step * 0.2), 2, 4);
            cast.visuals().draw(cast.weapon(), sun, Shapes.ring(side, 2.5 + step * 0.2, 12, -step * 0.3), 1.2, 0);
        });
        timeline.later(player, delay, () -> {
            Location center = cast.body();
            cast.effects().nova(cast.weapon(), center, radius);
            cast.effects().shockwave(cast.weapon(), player.getLocation(), radius * 1.3);
            cast.effects().pillar(cast.weapon(), player.getLocation(), 8);
            moves.explode(cast, center, radius, cast.number("eclipse-damage", 28),
                    target -> combat.push(target, target.getLocation().toVector().subtract(center.toVector())
                            .add(new Vector(0.01, 0, 0)), cast.number("knockback", 0.5)));
            // The shadow stays in both blades.
            basic.sharpen(cast, cast.ticks("umbra", 0), cast.number("umbra-damage", 0));
        });
    }
}
