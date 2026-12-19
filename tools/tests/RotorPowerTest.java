package com.aerodynamics4mc.windworks;

import static com.aerodynamics4mc.windworks.RotorPower.*;

public final class RotorPowerTest {
    public static void main(String[] args) {
        check(rpm(0, MAX_RPM) == 0 && rpm(.249f, 0) == 0 && rpm(.25f, 0) == 4, "start");
        check(rpm(.2f, 4) > 0 && rpm(.199f, 4) == 0, "stop");
        check(rpm(1.04f, 16) == 16 && rpm(.96f, 16) == 16 && rpm(1.06f, 16) == 17, "deadband");
        check(rpm(Float.NaN, 4) == 0 && rpm(Float.POSITIVE_INFINITY, 16) == 0, "invalid wind");
        check(rpm(100, 0) == 32 && signal(32) == 15 && signal(0) == 0, "limits");
        check(power(8, 1) == 512 && power(16, 1) == 1024 && power(8, .5f) == 64, "power scaling");
        check(power(128, 2) == 32768 && power(129, 3) == power(128, 2), "rated output");
        int previous = 0;
        for (int i = 0; i <= 300; i++) {
            int next = rpm(i / 100f, previous);
            check(next >= previous && signal(next) >= signal(previous), "monotonic ramp");
            check(capacityPerRpm(32, next) * next >= capacityPerRpm(32, previous) * previous, "capacity");
            previous = next;
        }
        System.out.println("ROTOR_POWER_PASS wind thresholds, stable RPM, sail area, saturation and comparator");
    }

    private static float power(int sails, float wind) {
        int speed = rpm(wind, 0);
        return speed * capacityPerRpm(sails, speed);
    }

    private static void check(boolean ok, String reason) {
        if (!ok) throw new AssertionError(reason);
    }
}
