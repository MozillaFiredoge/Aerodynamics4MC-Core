package com.aerodynamics4mc.client;

import java.util.BitSet;

/** A section of the current near-surface wind, sampled once for both headings. */
final class CourseWind {
    static final double LULL = 0.50;
    // Match the true-wind no-go angle in SailingPhysics.air. The chart also ships
    // with Core alone and cannot import the optional Content module.
    private static final double NO_GO = Math.cos(Math.toRadians(32));
    private final int steps;
    private final BitSet weak;
    private final double minimum;
    private final String outward, returning;

    @FunctionalInterface
    interface Field {
        double at(int x, int z);
    }

    private CourseWind(int steps, BitSet weak, double minimum, String outward, String returning) {
        this.steps = steps;
        this.weak = weak;
        this.minimum = minimum;
        this.outward = outward;
        this.returning = returning;
    }

    static CourseWind read(int x, int z, int toX, int toZ, Field east, Field south) {
        int dx = toX - x, dz = toZ - z;
        int steps = 4 * Math.max(Math.abs(dx), Math.abs(dz));
        if (steps == 0) throw new IllegalArgumentException("A route needs two distinct points");
        double distance = Math.hypot(dx, dz);
        double minimum = Double.POSITIVE_INFINITY;
        double along = 0, strength = 0;
        double worstOut = 0, worstBack = 0;
        BitSet weak = new BitSet(steps + 1);
        for (int i = 0; i <= steps; i++) {
            double px = x + dx * (i / (double) steps), pz = z + dz * (i / (double) steps);
            double u = sample(east, px, pz), v = sample(south, px, pz);
            double speed = Math.hypot(u, v);
            if (!Double.isFinite(speed)) throw new IllegalArgumentException("Missing wind sample");
            minimum = Math.min(minimum, speed);
            if (speed < LULL) {
                weak.set(i);
                continue;
            }
            // The reverse heading negates projection, but keeps exactly the same lulls.
            double forward = (dx * u + dz * v) / distance;
            worstOut = Math.max(worstOut, -forward / speed);
            worstBack = Math.max(worstBack, forward / speed);
            along += forward;
            strength += speed;
        }
        return new CourseWind(steps, weak, minimum,
                heading(worstOut, along, strength), heading(worstBack, -along, strength));
    }

    private static String heading(double against, double along, double strength) {
        if (strength == 0) return "paddle";
        if (against > NO_GO) return "head";
        if (against > 0.5) return "close";
        return along > 0.5 * strength ? "tail" : "beam";
    }

    String outward() { return outward; }
    String returning() { return returning; }
    double minimum() { return minimum; }
    boolean hasLull() { return !weak.isEmpty(); }

    boolean weakAt(double fraction) {
        return weak.get((int) Math.round(Math.max(0, Math.min(1, fraction)) * steps));
    }

    /** Relative to the gold origin. Distinct lulls must not be merged into a single long gap. */
    String lullLocation() {
        int first = weak.nextSetBit(0);
        if (first < 0) return "none";
        int last = weak.length() - 1;
        if (weak.nextClearBit(first) <= last) return "several";
        if (first == 0 && last == steps) return "all";
        if (last * 2 <= steps && first * 2 < steps) return "start";
        if (first * 2 >= steps && last * 2 > steps) return "end";
        if (first == 0 || last == steps) return "most";
        return "middle";
    }

    private static double sample(Field field, double x, double z) {
        int x0 = (int) Math.floor(x), z0 = (int) Math.floor(z);
        int x1 = (int) Math.ceil(x), z1 = (int) Math.ceil(z);
        double a = field.at(x0, z0), b = field.at(x1, z0);
        double c = field.at(x0, z1), d = field.at(x1, z1);
        return (a + (b - a) * (x - x0)) * (1 - (z - z0)) + (c + (d - c) * (x - x0)) * (z - z0);
    }
}
