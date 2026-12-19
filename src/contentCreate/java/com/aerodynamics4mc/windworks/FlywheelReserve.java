package com.aerodynamics4mc.windworks;

/** Integer SU-ticks. One tick of charging can never buy a tick of equal output. */
final class FlywheelReserve {
    static final int CAPACITY = 24_000 * 20;
    static final int OUTPUT_RPM = 16;
    static final int MAX_TORQUE = 32;
    static final int MAX_POWER = OUTPUT_RPM * MAX_TORQUE;
    static final int FRICTION = 32;
    static final int START = MAX_POWER + FRICTION;

    private FlywheelReserve() {}

    static int chargeTorque(float rpm, float surplus) {
        if (!Float.isFinite(rpm) || rpm <= 0 || !Float.isFinite(surplus) || surplus <= 0) return 0;
        return Math.min(MAX_TORQUE, (int) (Math.min(MAX_POWER, surplus) / rpm));
    }

    static int gain(int stored, float draw) {
        if (!(draw > 0) || !Float.isFinite(draw)) return 0;
        return Math.min(CAPACITY - stored, (int) (Math.min(draw, MAX_POWER) * 0.8));
    }

    static int cost(float stress, boolean stalled) {
        return FRICTION + (stalled ? 0 : Math.max(0, Math.min((int) Math.ceil(stress), MAX_POWER)));
    }

    static int signal(int stored) {
        if (stored == 0) return 0;
        return stored >= CAPACITY ? 15 : 1 + (int) (14L * stored / CAPACITY);
    }
}
