package com.aerodynamics4mc.block;

/** Quasi-steady pressure balance for two hoods and a single constant-area passage. */
public final class WindPressure {
    public static final double SLIDE = 1.25;
    public static final double LIGHT_SLIDE = 0.35;
    private static final double HALF_DENSITY = 0.60; // kg/m³ divided by two

    private WindPressure() {}

    // Signed velocity into a hood. The reverse side acts as a weaker suction port.
    public static double port(double inward) {
        return HALF_DENSITY * inward * inward * (inward < 0 ? -0.45 : 1);
    }

    public static double fan(double speed) {
        return HALF_DENSITY * speed * speed;
    }

    // Two bends and an exit, plus wall friction. The coefficients and item
    // thresholds are gameplay parameters. Copper duct lining reduces losses.
    public static double speed(double deltaPa, int length, int linedFaces) {
        double loss = 1.8 + 0.16 * length - 0.03 * linedFaces;
        return Math.copySign(Math.sqrt(Math.abs(deltaPa) / (HALF_DENSITY * loss)), deltaPa);
    }

    public static int signal(double speed) {
        if (speed >= SLIDE) return 15;
        if (speed >= LIGHT_SLIDE) return 7;
        return 0;
    }
}
