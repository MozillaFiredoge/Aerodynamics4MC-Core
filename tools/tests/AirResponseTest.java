package com.aerodynamics4mc.vehicle;

public final class AirResponseTest {
    private static void check(boolean ok, String message) {
        if (!ok) throw new AssertionError(message);
    }

    private static double shot(int ticks, double air) {
        double z = 0, speed = 0;
        for (int i = 0; i < ticks; i++) {
            speed += AirResponse.arrowStep(speed, air);
            z += speed;
            speed *= .99;
        }
        return z;
    }

    public static void main(String[] args) {
        check(AirResponse.crosswind(-1, 0, 0, -2) == 2, "Right of a westbound bow is north");
        check(AirResponse.crosswind(1, 0, 0, -2) == -2, "Mirror the bow");
        check(AirResponse.crosswind(0, 0, 1, 1) == 0, "Vertical shot");
        check(AirResponse.crosswind(1, 1, -3, -3) == 0, "Headwind has no sideways component");
        check(shot(20, 0) == 0 && shot(20, 1) == -shot(20, -1), "Symmetric drift");
        check(shot(3, 40) < .05 && shot(20, 1.5) > .65 && shot(20, 40) < 1.2, "Range and cap");
        check(AirResponse.ridgeLift(2, -8, 1) == 0 && AirResponse.ridgeLift(2, 4, 14) == 0, "Lee and altitude");
        check(AirResponse.ridgeLift(2, 10, 1) > AirResponse.ridgeLift(2, 10, 9), "Ridge decay");
        check(AirResponse.recentLift(3, 3) == 3 && AirResponse.recentLift(3, 4) == 2
                && AirResponse.recentLift(3, 5) == 1 && AirResponse.recentLift(3, 6) == 0
                && AirResponse.recentLift(3, -1) == 0, "Dropped lift packet or client clock reset");
        check(AirResponse.glideStep(3, -.15, 1) == .035 && AirResponse.glideStep(4, .2, 1) == 0, "Lift cap");
        check(AirResponse.glideStep(3, -.3, 0) == 0 && AirResponse.glideStep(-2, -.2, 1) == 0, "No hover or sink");
        check(AirResponse.glideStep(Double.NaN, 0, 1) == 0 && AirResponse.arrowStep(0, Double.NaN) == 0, "NaN");
        check(AirResponse.exposure(17, 1, true) == AirResponse.Exposure.DRAFT
                && AirResponse.exposure(17, 1, false) == AirResponse.Exposure.MILD
                && AirResponse.exposure(17, 0, true) == AirResponse.Exposure.MILD
                && AirResponse.exposure(33, 0, false) == AirResponse.Exposure.HOT, "Exposure hints");
        System.out.printf(java.util.Locale.ROOT, "AIR_RESPONSE_PASS side shift 3t=%.3f 20t=%.3f%n", shot(3, 1.5), shot(20, 1.5));
    }
}
