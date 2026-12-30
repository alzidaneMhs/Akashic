package io.github.azenenen.akashic.ability;

import java.util.ArrayList;
import java.util.List;
import java.util.function.DoubleSupplier;
import org.bukkit.util.Vector;

/** Points of geometric shapes around the origin, y being up. */
final class Shapes {

    private Shapes() {
    }

    static List<Vector> circle(double radius, int points, double turn) {
        List<Vector> result = new ArrayList<>(points);
        for (int i = 0; i < points; i++) {
            result.add(flat(radius, turn + 2 * Math.PI * i / points));
        }
        return result;
    }

    /** A part of a circle on the ground. */
    static List<Vector> arc(double radius, double from, double to, int points) {
        List<Vector> result = new ArrayList<>(points);
        for (int i = 0; i < points; i++) {
            result.add(flat(radius, from + (to - from) * i / Math.max(1, points - 1)));
        }
        return result;
    }

    /** The twelve strokes of a clock on the ground. Every third one is longer. */
    static List<Vector> dial(double radius) {
        List<Vector> result = new ArrayList<>();
        for (int hour = 0; hour < 12; hour++) {
            double angle = Math.PI * hour / 6;
            result.addAll(line(flat(radius * (hour % 3 == 0 ? 0.78 : 0.88), angle), flat(radius * 0.97, angle), 0.3));
        }
        return result;
    }

    /** A circle that faces a direction, which must have length 1. */
    static List<Vector> ring(Vector direction, double radius, int points, double turn) {
        Vector side = Effects.sideOf(direction);
        Vector up = side.clone().crossProduct(direction).normalize();
        List<Vector> result = new ArrayList<>(points);
        for (int i = 0; i < points; i++) {
            double angle = turn + 2 * Math.PI * i / points;
            result.add(side.clone().multiply(Math.cos(angle) * radius).add(up.clone().multiply(Math.sin(angle) * radius)));
        }
        return result;
    }

    /** A moon that is seen from a direction, which must have length 1. */
    static List<Vector> crescent(Vector direction, double radius, int points) {
        Vector side = Effects.sideOf(direction);
        Vector up = side.clone().crossProduct(direction).normalize();
        List<Vector> result = new ArrayList<>(points);
        for (int i = 0; i < points; i++) {
            // Two circles that meet in the tips. The smaller one is what the moon lacks.
            boolean outer = i * 5 < points * 3;
            double share = outer ? i * 5.0 / (points * 3) : (i * 5.0 - points * 3) / (points * 2);
            double tip = Math.toRadians(outer ? 51 : 77);
            double angle = outer ? tip + share * 2 * (Math.PI - tip) : -tip - share * 2 * (Math.PI - tip);
            double size = outer ? 1 : 0.8;
            result.add(side.clone().multiply((Math.cos(angle) * size + (outer ? 0 : 0.45)) * radius)
                    .add(up.clone().multiply(Math.sin(angle) * size * radius)));
        }
        return result;
    }

    /**
     * Two wings on both sides of a direction, from the body to the tips.
     *
     * @param beat from -1, where the tips are down, to 1, where they are up
     */
    static List<Vector> wings(Vector direction, double span, double beat, int points) {
        Vector side = Effects.sideOf(direction);
        Vector up = side.clone().crossProduct(direction).normalize();
        List<Vector> result = new ArrayList<>(points);
        for (int i = 0; i < points; i++) {
            double out = (double) (i / 2) / Math.max(1, (points - 1) / 2);
            int feather = i / 2 % 4;
            double back = span * 0.45 * out * out + feather * 0.3 * (1 - out * 0.6);
            double high = Math.sin(out * 2) * 0.35 + beat * out * out * span * 0.45;
            result.add(side.clone().multiply((i % 2 == 0 ? 1 : -1) * (0.25 + out * span))
                    .add(up.clone().multiply(high)).add(direction.clone().multiply(-back)));
        }
        return result;
    }

    /** Arms that wind from the outside to the middle. The outer end is {@code height} higher. */
    static List<Vector> whirlpool(double radius, double height, int arms, int points, double turn) {
        List<Vector> result = new ArrayList<>(points);
        for (int i = 0; i < points; i++) {
            double share = Math.sqrt((i + 1.0) / points);
            result.add(flat(radius * share, turn - share * 4 + 2 * Math.PI * (i % arms) / arms)
                    .setY(height * share * share));
        }
        return result;
    }

    /** Several strands of wind that get wider towards the top. */
    static List<Vector> funnel(double radius, double height, int strands, int points, double turn) {
        List<Vector> result = new ArrayList<>(points);
        for (int i = 0; i < points; i++) {
            double share = (double) i / points;
            result.add(flat(radius * (0.2 + 0.8 * share),
                    turn + 2 * Math.PI * (share * 2.2 + (double) (i % strands) / strands)).setY(height * share));
        }
        return result;
    }

    /** The lines of a star with straight sides. {@code skip} 1 gives a polygon. */
    static List<Vector> star(double radius, int corners, int skip, double turn, int pointsPerLine) {
        List<Vector> result = new ArrayList<>(corners * pointsPerLine);
        for (int corner = 0; corner < corners; corner++) {
            Vector from = flat(radius, turn + 2 * Math.PI * corner / corners);
            Vector to = flat(radius, turn + 2 * Math.PI * (corner + skip) / corners);
            for (int i = 0; i < pointsPerLine; i++) {
                result.add(between(from, to, (double) i / pointsPerLine));
            }
        }
        return result;
    }

    /** Evenly spread over the whole surface. */
    static List<Vector> sphere(double radius, int points) {
        List<Vector> result = new ArrayList<>(points);
        double golden = Math.PI * (3 - Math.sqrt(5));
        for (int i = 0; i < points; i++) {
            double y = points == 1 ? 0 : 1 - 2.0 * i / (points - 1);
            double around = Math.sqrt(1 - y * y);
            result.add(new Vector(Math.cos(golden * i) * around, y, Math.sin(golden * i) * around).multiply(radius));
        }
        return result;
    }

    /** Several strands that wind upwards. */
    static List<Vector> helix(double radius, double height, double windings, int strands, int points, double turn) {
        List<Vector> result = new ArrayList<>(points);
        for (int i = 0; i < points; i++) {
            double share = (double) i / points;
            result.add(flat(radius, turn + 2 * Math.PI * (share * windings + (double) (i % strands) / strands))
                    .setY(height * share));
        }
        return result;
    }

    static List<Vector> line(Vector from, Vector to, double gap) {
        int steps = steps(from, to, gap);
        List<Vector> result = new ArrayList<>(steps + 1);
        for (int i = 0; i <= steps; i++) {
            result.add(between(from, to, (double) i / steps));
        }
        return result;
    }

    /** A line that rises in the middle. */
    static List<Vector> arch(Vector from, Vector to, double height, double gap) {
        List<Vector> result = line(from, to, gap);
        for (int i = 0; i < result.size(); i++) {
            result.get(i).add(new Vector(0, height * Math.sin(Math.PI * i / (result.size() - 1)), 0));
        }
        return result;
    }

    /** A jagged line, as lightning draws it. */
    static List<Vector> bolt(Vector from, Vector to, double jitter, DoubleSupplier random) {
        List<Vector> result = new ArrayList<>();
        int kinks = steps(from, to, 1.2);
        Vector last = from;
        for (int i = 1; i <= kinks; i++) {
            Vector next = between(from, to, (double) i / kinks);
            if (i < kinks) {
                next.add(new Vector(random.getAsDouble() - 0.5, random.getAsDouble() - 0.5,
                        random.getAsDouble() - 0.5).multiply(2 * jitter));
            }
            result.addAll(line(last, next, 0.25));
            last = next;
        }
        return result;
    }

    /** The path of a blade: an arc from right to left in front of the origin. Both directions must have length 1. */
    static List<Vector> slash(Vector forward, Vector right, double radius, double halfAngle, int points) {
        List<Vector> result = new ArrayList<>(points);
        for (int i = 0; i < points; i++) {
            double angle = halfAngle * (1 - 2.0 * i / (points - 1));
            result.add(forward.clone().multiply(Math.cos(angle) * radius)
                    .add(right.clone().multiply(Math.sin(angle) * radius)));
        }
        return result;
    }

    private static int steps(Vector from, Vector to, double gap) {
        return (int) Math.clamp(Math.ceil(from.distance(to) / gap), 1, 80);
    }

    private static Vector between(Vector from, Vector to, double share) {
        return from.clone().multiply(1 - share).add(to.clone().multiply(share));
    }

    private static Vector flat(double radius, double angle) {
        return new Vector(Math.cos(angle) * radius, 0, Math.sin(angle) * radius);
    }
}
