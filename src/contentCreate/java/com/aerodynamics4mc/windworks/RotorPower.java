package com.aerodynamics4mc.windworks;

/** Gameplay curve in Create units. Wind selects the shaft speed, sail area sets the available torque. */
final class RotorPower {
    static final int MAX_SAILS = 128;
    static final int MAX_RPM = 32;
    private static final int RPM_PER_MPS = 16;

    private RotorPower() {}

    static int rpm(float axial, int previous) {
        // Separate cut-in / cut-out and a deadband prevent network churn in a marginal breeze.
        if (!Float.isFinite(axial) || axial < (previous == 0 ? .25f : .20f)) return 0;
        float target = Math.min(MAX_RPM, axial * RPM_PER_MPS);
        return Math.abs(target - previous) < .8f ? previous : Math.round(target);
    }

    static float capacityPerRpm(int sails, int rpm) {
        // Create multiplies torque by generated RPM. Eight sails give 512 SU at 1 m/s.
        float speed = rpm / (float) RPM_PER_MPS;
        return Math.min(sails, MAX_SAILS) * Math.min(8, 4 * speed * speed);
    }

    static int signal(int rpm) {
        return (rpm * 15 + MAX_RPM - 1) / MAX_RPM;
    }
}
