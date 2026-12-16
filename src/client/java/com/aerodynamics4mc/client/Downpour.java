package com.aerodynamics4mc.client;

/** A northbound rain band for the single-player preview. Positions stay fixed in world space. */
record Downpour(long start, double shoreZ) {
    static final int SECONDS = 75;
    static final int TICKS = SECONDS * 20;

    boolean active(long tick) {
        return tick >= start && tick - start < TICKS;
    }

    private float localTime(long tick, double z) {
        return (float) ((tick - start) / 20.0 + (z - shoreZ) / 3.5);
    }

    // Crossfade even when the player has moved far from the starting point.
    private float envelope(long tick) {
        float seconds = (tick - start) / 20f;
        return ramp(0, 5, seconds) * (1 - ramp(66, SECONDS, seconds));
    }

    float rain(long tick, double z) {
        float t = localTime(tick, z);
        return envelope(tick) * ramp(13, 22, t) * (1 - ramp(44, 63, t));
    }

    float cloud(long tick, double z) {
        float t = localTime(tick, z);
        return envelope(tick) * ramp(-1, 17, t) * (1 - ramp(49, 70, t));
    }

    float wind(long tick, double z) {
        float t = localTime(tick, z);
        return envelope(tick) * ramp(0, 10, t) * (1 - ramp(51, 70, t));
    }

    private static float ramp(float start, float end, float t) {
        float x = Math.clamp((t - start) / (end - start), 0f, 1f);
        return x * x * (3 - 2 * x);
    }
}
