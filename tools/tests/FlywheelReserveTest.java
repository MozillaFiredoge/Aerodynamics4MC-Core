package com.aerodynamics4mc.windworks;

import static com.aerodynamics4mc.windworks.FlywheelReserve.*;

public final class FlywheelReserveTest {
    public static void main(String[] args) {
        check(chargeTorque(0, 512) == 0 && chargeTorque(16, -1) == 0, "no supply");
        check(chargeTorque(Float.NaN, 32) == 0 && chargeTorque(16, Float.POSITIVE_INFINITY) == 0, "invalid supply");
        check(chargeTorque(16, 31.99f) == 1 && chargeTorque(8, 512) == 32, "torque limit");
        check(chargeTorque(32, 1024) == 16 && gain(0, 1024) == 409, "input limit");
        check(gain(CAPACITY - 2, 512) == 2 && gain(CAPACITY, 512) == 0, "full");
        for (int rpm = 1; rpm <= 256; rpm++) {
            for (int surplus = 0; surplus <= 600; surplus++) {
                int draw = rpm * chargeTorque(rpm, surplus);
                check(draw <= surplus && draw <= MAX_POWER, "overdraw");
                check(gain(0, draw) == draw * 4 / 5 && gain(0, draw) < cost(draw, false), "round trip");
            }
        }
        check(cost(0, false) == 32 && cost(.01f, false) == 33, "friction and rounding");
        check(cost(513, true) == 32 && cost(512, false) == START, "stalled drive");
        int ticks = 0;
        for (int stock = CAPACITY; stock >= START; stock -= cost(256, false)) ticks++;
        check(ticks == 1665, "two crushing wheels at 16 RPM");
        int previous = 0;
        for (int stock = 1; stock < CAPACITY; stock++) {
            int next = signal(stock);
            check(next > 0 && next < 15 && next >= previous && next <= previous + 1, "comparator");
            previous = next;
        }
        check(signal(0) == 0 && previous == 14 && signal(CAPACITY) == 15, "empty and full");
        System.out.println("FLYWHEEL_RESERVE_PASS surplus, losses, capacity, runtime and comparator");
    }

    private static void check(boolean ok, String reason) {
        if (!ok) throw new AssertionError(reason);
    }
}
