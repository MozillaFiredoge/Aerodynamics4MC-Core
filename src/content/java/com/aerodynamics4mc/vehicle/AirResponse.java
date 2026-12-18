package com.aerodynamics4mc.vehicle;

/** Game-scale response to measured m/s. Vanilla velocities use blocks per tick. */
public final class AirResponse {
    private AirResponse() {}

    public static double crosswind(double forwardX, double forwardZ, double east, double south) {
        double length = Math.hypot(forwardX, forwardZ);
        if (!(length > 1e-5)) return 0;
        double wind = (forwardX * south - forwardZ * east) / length;
        return Double.isFinite(wind) ? wind : 0;
    }

    // Relax only the lateral component towards the air speed. Limit both the
    // impulse and the total correction. Never steer toward a target.
    public static double arrowStep(double lateral, double wind) {
        if (!Double.isFinite(wind + lateral)) return 0;
        double relative = Math.max(-0.09, Math.min(0.09, wind / 20)) - lateral;
        return Math.max(-0.010, Math.min(0.010, 0.09 * relative));
    }

    // Wind deflected up an exposed slope. The height samples are 12 blocks apart.
    public static double ridgeLift(double horizontal, double rise, double clearance) {
        if (!(horizontal > 0 && rise > 1 && clearance >= 0 && clearance < 14)) return 0;
        return Math.min(2.5, horizontal * rise / Math.hypot(12, rise)) * (1 - clearance / 14);
    }

    // Two ticks between samples. Tolerate a delayed packet, then fade the
    // measurement to zero even if the server stops sending altogether.
    public static double recentLift(double up, int age) {
        if (age < 0 || age >= 6 || !Double.isFinite(up)) return 0;
        return Math.max(0, Math.min(5, up)) * Math.min(1, (6 - age) / 3.0);
    }

    public static double glideStep(double up, double vertical, double horizontal) {
        if (!Double.isFinite(up + vertical + horizontal) || up <= 0.15 || horizontal <= 0.15) return 0;
        double target = Math.min(0.15, up / 20);
        // Fade out near the top of the climb. Never cancel a dive or cut rocket speed.
        return Math.min(Math.max(0, target - vertical) * 0.35, Math.min(0.035, 0.016 * (up - 0.15)))
                * Math.min(1, (horizontal - 0.15) / 0.35);
    }

    public enum Exposure { HOT, DRAFT, COLD, MILD }

    /** Qualitative field hint. No body-temperature simulation or damage. */
    public static Exposure exposure(double celsius, double wind, boolean wet) {
        if (celsius >= 30) return Exposure.HOT;
        if ((celsius <= 12 && wind >= 1) || (celsius <= 20 && wet && wind >= 0.7)) return Exposure.DRAFT;
        return celsius <= 5 ? Exposure.COLD : Exposure.MILD;
    }
}
