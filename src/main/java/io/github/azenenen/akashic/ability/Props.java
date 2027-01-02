package io.github.azenenen.akashic.ability;

import java.util.ArrayDeque;
import java.util.HashSet;
import java.util.List;
import java.util.Queue;
import java.util.Set;
import java.util.function.BooleanSupplier;
import java.util.function.Consumer;
import java.util.function.IntFunction;
import java.util.function.IntToDoubleFunction;
import java.util.function.IntUnaryOperator;
import java.util.function.Supplier;
import org.bukkit.Location;
import org.bukkit.Material;
import org.bukkit.entity.BlockDisplay;
import org.bukkit.entity.Display;
import org.bukkit.entity.ItemDisplay;
import org.bukkit.inventory.ItemStack;
import org.bukkit.plugin.Plugin;
import org.bukkit.util.Transformation;
import org.bukkit.util.Vector;
import org.joml.Matrix3f;
import org.joml.Quaternionf;
import org.joml.Vector3f;

/**
 * Short-lived blocks and items that belong to the look of an ability. They are display entities, so they
 * neither collide with anything nor change the world, and they are never saved.
 */
final class Props {

    private static final int MAX_ALIVE = 150;
    /** Making one and telling everybody about it takes long, so a whole circle of them appears over some ticks. */
    private static final int MAX_BORN = 20;
    /** The client needs a moment to know the entity before it can animate it. */
    private static final int START_DELAY = 2;
    /** How often something looks where the one is that it belongs to. */
    private static final int FOLLOW_TICKS = 3;
    private static final Display.Brightness BRIGHT = new Display.Brightness(15, 15);

    private final Plugin plugin;
    private final BooleanSupplier enabled;
    private final Workload workload;
    private final Set<Display> alive = new HashSet<>();
    private final Queue<Runnable> waiting = new ArrayDeque<>();
    private int born;

    Props(Plugin plugin, BooleanSupplier enabled, Workload workload) {
        this.plugin = plugin;
        this.enabled = enabled;
        this.workload = workload;
    }

    /** Must be called in every tick. */
    void nextTick() {
        born = 0;
        while (!waiting.isEmpty() && mayBeBorn()) {
            born++;
            waiting.poll().run();
        }
    }

    private boolean mayBeBorn() {
        return born < Math.ceil(MAX_BORN * workload.share());
    }

    /** Now, or in one of the next ticks. */
    private void bear(Runnable birth) {
        if (!enabled.getAsBoolean() || alive.size() + waiting.size() >= MAX_ALIVE * workload.share()) {
            return;
        }
        if (waiting.isEmpty() && mayBeBorn()) {
            born++;
            birth.run();
        } else {
            String part = workload.part();
            waiting.add(() -> workload.measure(part, birth));
        }
    }

    /**
     * A spike that grows out of the ground and sinks back.
     *
     * @param lean how far it leans away from its own yaw direction, in radians
     */
    void spike(Location base, Material material, float width, float height, float yaw, float lean, int life) {
        Quaternionf rotation = new Quaternionf().rotateY(yaw).rotateX(lean);
        block(base, material, bottom(rotation, new Vector3f(width, 0.01f, width)), display -> {
            change(display, 3, bottom(rotation, new Vector3f(width, height, width)));
            later(life - 4, display, () -> change(display, 4, bottom(rotation, new Vector3f(width, 0.01f, width))));
        }, life + 1);
    }

    /**
     * A thin beam that shoots out of a point, and gets thinner until it is gone. It stays where it is, so showing it
     * takes hardly more than making it.
     *
     * @param direction must have length 1
     */
    void ray(Location start, Vector direction, Material material, float width, float length, int life) {
        Quaternionf rotation = new Quaternionf().rotationTo(new Vector3f(0, 1, 0), direction.toVector3f());
        block(start, material, bottom(rotation, new Vector3f(width, 0.01f, width)), display -> {
            change(display, 4, bottom(rotation, new Vector3f(width, length, width)));
            later(life - 4, display, () -> change(display, 4, bottom(rotation, new Vector3f(0.01f, length, 0.01f))));
        }, life + 1);
    }

    /** A block that grows in the air while it spins, and collapses at the end. */
    void core(Location center, Material material, float size, int life) {
        int period = 5;
        block(center, material, middle(new Quaternionf(), 0.05f), display -> {
            for (int start = 0; start < life - period; start += period) {
                float share = Math.min(1, (start + period) / (life * 0.6f));
                float turn = (start / period + 1) * 1.3f;
                later(start, display, () -> change(display, period,
                        middle(new Quaternionf().rotateY(turn).rotateX(turn * 0.7f), size * share)));
            }
            later(life - 3, display, () -> change(display, 3, middle(new Quaternionf(), 0.01f)));
        }, life + 1);
    }

    /** The weapon itself, falling with its tip first until the tip is in the ground. */
    void fallingSword(Location ground, ItemStack sword, float size, int delay, int fall, int stay) {
        // The texture has its tip in a corner, 0.7 sizes away from the middle.
        float landed = size * 0.6f;
        item(ground, sword, sword(landed + 14, size * 0.3f), display -> later(delay, display, () ->
                change(display, fall, sword(landed, size))), delay + fall + stay);
    }

    /** The weapon hanging above something, until {@code place} returns {@code null}. */
    void hangingSword(ItemStack sword, float size, int life, Supplier<Location> place) {
        Location start = place.get();
        if (start != null) {
            item(start, sword, sword(0, 0.1f), display -> {
                change(display, 5, sword(0, size));
                follow(display, place, life);
            }, life + 1);
        }
    }

    /** The weapon lying flat in the air, leaning by some radians. For {@link #whirl}. */
    static Quaternionf flat(double lean) {
        return new Quaternionf().rotateX((float) (Math.PI / 2 - lean));
    }

    /** The weapon upright, so that it rolls in a direction like a wheel. */
    static Quaternionf upright(Vector direction) {
        return new Quaternionf().rotateY((float) -Math.atan2(direction.getZ(), direction.getX()));
    }

    /**
     * The weapon whirling around its own middle.
     *
     * @param plane how it lies in the air
     * @param turn  radians every two ticks, less than half a turn
     * @param place where it is after so many times two ticks; {@code null} ends it
     */
    void whirl(ItemStack weapon, float size, Quaternionf plane, float turn, int life, IntFunction<Location> place) {
        Location start = place.apply(0);
        if (start != null) {
            item(start, weapon, turned(plane, 0, 0.1f), display -> move(display, 1, life / 2, place,
                    step -> turned(plane, step * turn, size)), life + 4);
        }
    }

    /** A block that is carried along, for example as part of a wave. */
    void carried(Material material, Vector3f scale, Quaternionf rotation, int life, IntFunction<Location> place) {
        carried(material, scale, rotation, life, stride(), place);
    }

    /** The same for something slow, such as a cloud, which needs half as many steps. */
    void drifting(Material material, Vector3f scale, Quaternionf rotation, int life, IntFunction<Location> place) {
        carried(material, scale, rotation, life, 2, place);
    }

    private void carried(Material material, Vector3f scale, Quaternionf rotation, int life, int stride,
                         IntFunction<Location> place) {
        Location start = place.apply(0);
        if (start != null) {
            block(start, material, bottom(rotation, new Vector3f(scale.x, 0.05f, scale.z)), display ->
                    move(display, 1, life / 2, step -> stride, place, step -> bottom(rotation, scale)), life + 4);
        }
    }

    /** A small block that tumbles through the air. */
    void debris(Material material, float size, int life, IntFunction<Location> place) {
        int stride = stride();
        Location start = place.apply(0);
        if (start != null) {
            block(start, material, middle(new Quaternionf(), 0.05f), display -> move(display, 1, life / 2, step -> stride, place,
                    step -> middle(new Quaternionf().rotateY(step * 0.9f).rotateX(step * 0.6f), size)), life + 4);
        }
    }

    /** While the server is slow, small things move in longer steps. */
    private int stride() {
        return workload.share() < 1 ? 2 : 1;
    }

    /** Blocks that turn inside each other, the next one always a little larger. */
    void orb(List<Material> layers, float size, int life, IntFunction<Location> place) {
        orb(layers, size, life, step -> 1, place);
    }

    /** @param stride how many steps at once from a step on, which are two ticks each */
    void orb(List<Material> layers, float size, int life, IntUnaryOperator stride, IntFunction<Location> place) {
        Location start = place.apply(0);
        if (start == null) {
            return;
        }
        for (int i = 0; i < layers.size(); i++) {
            int layer = i;
            float spin = i % 2 == 0 ? 0.3f : -0.22f;
            float full = size * (1 + i * 0.22f);
            block(start, layers.get(i), middle(new Quaternionf(), 0.05f), display -> move(display, 1, life / 2,
                    stride, place,
                    step -> middle(new Quaternionf().rotateY(step * spin + layer).rotateX(layer * 0.8f + step * 0.12f),
                            full * Math.min(1, step / 5f))), life + 4);
        }
    }

    private void move(Display display, int step, int steps, IntFunction<Location> place,
                      IntFunction<Transformation> look) {
        move(display, step, steps, now -> 1, place, look);
    }

    private void move(Display display, int step, int steps, IntUnaryOperator stride, IntFunction<Location> place,
                      IntFunction<Transformation> look) {
        move(display, step, steps, stride, place, look, null, null);
    }

    /**
     * @param stride how many steps at once from a step on; the client fills the gap, and the server sends less
     * @param was    where it was in the last step, or {@code null}
     * @param before how it looked then, or {@code null}
     */
    private void move(Display display, int step, int steps, IntUnaryOperator stride, IntFunction<Location> place,
                      IntFunction<Transformation> look, Location was, Transformation before) {
        Location next = step > steps ? null : place.apply(step);
        if (next == null || next.getWorld() != display.getWorld()) {
            remove(display);
            return;
        }
        int together = stride.applyAsInt(step);
        int ticks = together * 2;
        // Many only turn and do not move, or the other way round. Telling everybody the same again would double what is
        // sent.
        Location here = upright(next);
        if (!here.equals(was)) {
            display.setTeleportDuration(ticks);
            display.teleport(here);
        }
        Transformation shape = look.apply(step);
        if (!shape.equals(before)) {
            change(display, ticks, shape);
        }
        later(ticks, display, () -> move(display, step + together, steps, stride, place, look, here, shape));
    }

    private static Transformation turned(Quaternionf plane, float angle, float size) {
        return new Transformation(new Vector3f(), new Quaternionf(plane).rotateZ(angle), new Vector3f(size),
                new Quaternionf());
    }

    /**
     * The weapon flying with its tip first, gone at the end.
     *
     * @param direction must have length 1
     * @param delay     how long it hangs in the air before
     */
    void thrown(ItemStack weapon, float size, Location start, Vector direction, double distance, float roll,
                int delay, int ticks) {
        Quaternionf aim = aimed(direction, roll);
        Location end = upright(start.clone().add(direction.clone().multiply(distance)));
        item(start, weapon, turned(aim, 0, 0.05f), display -> {
            change(display, Math.clamp(delay, 1, 6), turned(aim, 0, size));
            later(delay, display, () -> {
                display.setTeleportDuration(ticks);
                display.teleport(end);
            });
        }, delay + ticks + 1);
    }

    /**
     * The weapon hanging beside somebody with its tip towards them, until it flies into them. It goes where they go.
     *
     * @param middle where they are, or {@code null} once they are gone
     * @param away   from them to the weapon
     * @param still  whether they cannot move, so that nobody has to look where they are in the meantime
     * @param delay  how long it hangs in the air before
     */
    void poised(ItemStack weapon, float size, Supplier<Location> middle, Vector away, float roll, int delay, int ticks,
                boolean still) {
        Location first = middle.get();
        if (first == null) {
            return;
        }
        Quaternionf aim = aimed(away.clone().normalize().multiply(-1), roll);
        Location[] last = {first};
        item(first.clone().add(away), weapon, turned(aim, 0, 0.05f), display -> {
            change(display, Math.clamp(delay, 1, 6), turned(aim, 0, size));
            for (int wait = 0; !still && wait < delay - FOLLOW_TICKS; wait += FOLLOW_TICKS) {
                later(wait, display, () -> {
                    Location now = middle.get();
                    if (now != null && now.getWorld() == last[0].getWorld() && now.distanceSquared(last[0]) > 0.01) {
                        last[0] = now;
                        display.setTeleportDuration(FOLLOW_TICKS);
                        display.teleport(upright(now.clone().add(away)));
                    }
                });
            }
            later(delay, display, () -> {
                Location now = middle.get();
                display.setTeleportDuration(ticks);
                display.teleport(upright(now != null && now.getWorld() == last[0].getWorld() ? now : last[0]));
            });
        }, delay + ticks + 1);
    }

    /** Turns a weapon so that its tip goes ahead. */
    private static Quaternionf aimed(Vector direction, float roll) {
        // The tip of the texture points to the upper left as seen from the front of the display.
        Vector side = Effects.sideOf(direction);
        Vector up = side.clone().crossProduct(direction).normalize();
        Vector normal = side.multiply(Math.cos(roll)).add(up.multiply(Math.sin(roll)));
        Vector across = direction.clone().crossProduct(normal);
        return new Quaternionf().setFromNormalized(new Matrix3f(across.toVector3f(),
                direction.toVector3f(), normal.toVector3f())).rotateZ((float) Math.toRadians(-45));
    }

    /** A dark tear in the air. It faces a direction, opens and closes again. */
    void rift(Location center, Vector direction, float height, int life) {
        Quaternionf facing = new Quaternionf().rotateY(Effects.yawOf(direction));
        tear(center, Material.PURPLE_STAINED_GLASS, facing, new Vector3f(0.75f, height * 1.1f, 0.03f), life);
        // Two that are tilted against each other look less like a door.
        tear(center, Material.BLACK_CONCRETE, new Quaternionf(facing).rotateZ(0.16f),
                new Vector3f(0.4f, height, 0.05f), life);
        tear(center, Material.BLACK_CONCRETE, new Quaternionf(facing).rotateZ(-0.16f),
                new Vector3f(0.4f, height, 0.06f), life);
    }

    private void tear(Location center, Material material, Quaternionf rotation, Vector3f size, int life) {
        Transformation closed = middle(rotation, new Vector3f(0.01f, size.y * 0.3f, size.z));
        block(center, material, closed, display -> {
            change(display, 5, middle(rotation, size));
            later(life - 4, display, () -> change(display, 4, closed));
        }, life + 1);
    }

    /**
     * The hand of a clock that lies on the ground.
     *
     * @param angle where it points after so many times two ticks, in radians; less than half a turn at once
     */
    void hand(Location center, Material material, float length, float width, int life, IntToDoubleFunction angle) {
        IntFunction<Transformation> look = step -> {
            Quaternionf rotation = new Quaternionf().rotateY((float) angle.applyAsDouble(step));
            return new Transformation(new Vector3f(-width / 2, 0, -width).rotate(rotation), rotation,
                    new Vector3f(width, 0.08f, length + width), new Quaternionf());
        };
        block(center, material, look.apply(0), display -> move(display, 1, life / 2, step -> center, look), life + 4);
    }

    /** A huge flower that stays a bud for a while and then opens upwards. */
    void bloom(Location ground, Material flower, float size, int delay, int open, int stay) {
        block(ground, flower, flower(0.01f, 0.01f, 0), display -> {
            change(display, Math.max(1, delay), flower(size * 0.25f, size * 0.5f, 0.4f));
            later(delay, display, () -> change(display, open, flower(size, size, 1.6f)));
            later(delay + open + stay - 5, display, () -> change(display, 5, flower(0.01f, 0.01f, 2.4f)));
        }, delay + open + stay);
    }

    /** Spore blossoms hang from a ceiling. This turns them over and puts that end on the location. */
    private static Transformation flower(float width, float height, float turn) {
        Quaternionf rotation = new Quaternionf().rotateY(turn).rotateX((float) Math.PI);
        Vector3f stem = new Vector3f(width / 2, height, width / 2).rotate(rotation).negate();
        return new Transformation(stem, rotation, new Vector3f(width, height, width), new Quaternionf());
    }

    /**
     * A ring that lies in the air and turns slowly.
     *
     * @param still from so many times two ticks on, its center does not move anymore
     */
    void halo(Material material, double radius, int parts, int life, int still, IntFunction<Location> center) {
        Vector3f size = new Vector3f((float) (2 * Math.PI * radius / parts * 0.6), 0.18f, 0.3f);
        for (int i = 0; i < parts; i++) {
            double start = 2 * Math.PI * i / parts;
            IntFunction<Location> place = step -> {
                double angle = start + step * 0.06;
                return center.apply(step).clone().add(Math.cos(angle) * radius, 0, Math.sin(angle) * radius);
            };
            block(place.apply(0), material, middle(new Quaternionf(), 0.01f), display -> move(display, 2, life / 2,
                            step -> step < still ? 2 : 4, place,
                    step -> middle(new Quaternionf().rotateY((float) (-start - step * 0.06 - Math.PI / 2)), size)),
                    life + 4);
        }
    }

    /** One tooth of {@link Effects#jaws}. */
    void tooth(Location base, Material material, float width, float height, float yaw, int open, int life) {
        Quaternionf wide = new Quaternionf().rotateY(yaw).rotateX(0.7f);
        Quaternionf shut = new Quaternionf().rotateY(yaw).rotateX(-0.75f);
        Vector3f scale = new Vector3f(width, height, width);
        block(base, material, bottom(wide, new Vector3f(width, 0.01f, width)), display -> {
            change(display, 5, bottom(wide, scale));
            later(open, display, () -> change(display, 3, bottom(shut, scale)));
            later(life - 4, display, () -> change(display, 4, bottom(shut, new Vector3f(width, 0.01f, width))));
        }, life + 1);
    }

    /** Ticks from the call until a tree has fallen. */
    static final int TREE_FALL = START_DELAY + 20;

    /** A tree that shoots up and falls in a direction. */
    void tree(Location base, Vector direction, Material wood, Material leaves, float height) {
        float yaw = Effects.yawOf(direction);
        // It falls faster and faster. A part at a time, because the client moves everything in straight lines.
        float[] lean = {0.12f, 0.45f, 0.95f, 1.5f};
        int[] at = {9, 13, 16, 18};
        int[] ticks = {4, 3, 2, 2};
        block(base, wood, bottom(new Quaternionf(), new Vector3f(1, 0.01f, 1)), display -> {
            change(display, 7, bottom(new Quaternionf().rotateY(yaw), new Vector3f(1, height, 1)));
            for (int i = 0; i < lean.length; i++) {
                Quaternionf rotation = new Quaternionf().rotateY(yaw).rotateX(lean[i]);
                int duration = ticks[i];
                later(at[i], display, () -> change(display, duration, bottom(rotation, new Vector3f(1, height, 1))));
            }
            later(38, display, () -> change(display, 6, bottom(new Quaternionf().rotateY(yaw).rotateX(1.5f),
                    new Vector3f(0.01f, height, 0.01f))));
        }, 46);
        float[][] crown = {{0, height - 1.5f, 0, 4.2f}, {0, height + 0.6f, 0, 3}, {0, height + 2, 0, 1.6f}};
        for (float[] part : crown) {
            Vector3f place = new Vector3f(part[0], part[1], part[2]);
            block(base, leaves, around(new Quaternionf(), new Vector3f(0, 0.5f, 0), 0.05f), display -> {
                change(display, 7, around(new Quaternionf().rotateY(yaw), place, part[3]));
                for (int i = 0; i < lean.length; i++) {
                    Quaternionf rotation = new Quaternionf().rotateY(yaw).rotateX(lean[i]);
                    int duration = ticks[i];
                    later(at[i], display, () -> change(display, duration, around(rotation, place, part[3])));
                }
                later(38, display, () -> change(display, 6,
                        around(new Quaternionf().rotateY(yaw).rotateX(1.5f), place, 0.05f)));
            }, 46);
        }
    }

    /** A cube with its middle at a place, which is turned around the location together with the cube. */
    private static Transformation around(Quaternionf rotation, Vector3f place, float size) {
        Vector3f corner = new Vector3f(place).sub(size / 2, size / 2, size / 2).rotate(rotation);
        return new Transformation(corner, rotation, new Vector3f(size), new Quaternionf());
    }

    private void follow(Display display, Supplier<Location> place, int left) {
        later(2, display, () -> {
            Location next = place.get();
            if (next == null || left <= 0 || next.getWorld() != display.getWorld()) {
                remove(display);
                return;
            }
            display.setTeleportDuration(2);
            display.teleport(next);
            follow(display, place, left - 2);
        });
    }

    private static Transformation sword(float height, float size) {
        return new Transformation(new Vector3f(0, height, 0), new Quaternionf().rotateZ((float) Math.toRadians(135)),
                new Vector3f(size), new Quaternionf());
    }

    /** Blocks start in a corner. This puts the middle of the lower side on the location. */
    private static Transformation bottom(Quaternionf rotation, Vector3f scale) {
        Vector3f offset = new Vector3f(scale.x / 2, 0, scale.z / 2).rotate(rotation).negate();
        return new Transformation(offset, rotation, scale, new Quaternionf());
    }

    private static Transformation middle(Quaternionf rotation, float size) {
        return middle(rotation, new Vector3f(size));
    }

    private static Transformation middle(Quaternionf rotation, Vector3f scale) {
        Vector3f offset = new Vector3f(scale).mul(0.5f).rotate(rotation).negate();
        return new Transformation(offset, rotation, scale, new Quaternionf());
    }

    private void block(Location location, Material material, Transformation start,
                       Consumer<Display> animation, int life) {
        Location place = upright(location);
        bear(() -> show(place.getWorld().spawn(place, BlockDisplay.class, display -> {
            display.setBlock(material.createBlockData());
            prepare(display, start);
        }), animation, life));
    }

    private void item(Location location, ItemStack item, Transformation start,
                      Consumer<Display> animation, int life) {
        Location place = upright(location);
        bear(() -> show(place.getWorld().spawn(place, ItemDisplay.class, display -> {
            display.setItemStack(item);
            prepare(display, start);
        }), animation, life));
    }

    /** The direction of the location would turn the display as well. */
    private static Location upright(Location location) {
        return new Location(location.getWorld(), location.getX(), location.getY(), location.getZ());
    }

    private static void prepare(Display display, Transformation start) {
        display.setPersistent(false);
        display.setBrightness(BRIGHT);
        display.setTransformation(start);
    }

    private void show(Display display, Consumer<Display> animation, int life) {
        alive.add(display);
        later(START_DELAY, display, () -> animation.accept(display));
        plugin.getServer().getScheduler().runTaskLater(plugin, () -> remove(display), START_DELAY + life);
    }

    private void later(int ticks, Display display, Runnable action) {
        String part = workload.part();
        plugin.getServer().getScheduler().runTaskLater(plugin, () -> {
            if (alive.contains(display) && display.isValid()) {
                workload.measure(part, action);
            }
        }, Math.max(0, ticks));
    }

    private static void change(Display display, int ticks, Transformation transformation) {
        display.setInterpolationDelay(0);
        display.setInterpolationDuration(ticks);
        display.setTransformation(transformation);
    }

    private void remove(Display display) {
        if (alive.remove(display)) {
            display.remove();
        }
    }

    void clear() {
        waiting.clear();
        List.copyOf(alive).forEach(this::remove);
    }
}
