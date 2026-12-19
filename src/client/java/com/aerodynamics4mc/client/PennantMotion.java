package com.aerodynamics4mc.client;

import net.minecraft.world.phys.Vec3;

/** A hanging strip with a fixed hoist and inextensible links. All state advances at game tick rate. */
final class PennantMotion {
    static final int LINKS = 16;
    final boolean windsock;
    private final Vec3[] carried = new Vec3[LINKS];
    private Vec3[] previous = new Vec3[LINKS + 1];
    private Vec3[] current = new Vec3[LINKS + 1];
    private double phase;
    private double headingX = 1;
    private double headingZ;
    private double inflation;
    private long lastTick = Long.MIN_VALUE;

    PennantMotion(long seed) {
        this(seed, false);
    }

    PennantMotion(long seed, boolean windsock) {
        this.windsock = windsock;
        phase = (seed & 1023) * (Math.PI / 512);
    }

    long lastTick() {
        return lastTick;
    }

    void advance(long tick, Vec3 wind, double length) {
        if (tick == lastTick) return;
        boolean reset = tick < lastTick || lastTick == Long.MIN_VALUE || tick - lastTick > 5;
        int steps = reset ? 1 : (int) (tick - lastTick);
        lastTick = tick;
        for (int i = 0; i < steps; i++) {
            step(wind, length, reset);
        }
        if (reset) System.arraycopy(current, 0, previous, 0, current.length);
    }

    private void step(Vec3 wind, double length, boolean reset) {
        Vec3[] swap = previous;
        previous = current;
        current = swap;
        double speed = wind.horizontalDistance();
        if (windsock) {
            sock(wind, length, speed, reset);
            return;
        }
        if (speed > 0.08) {
            headingX = wind.x / speed;
            headingZ = wind.z / speed;
        }
        phase += 0.12 + 0.049 * Math.min(12, speed);
        current[0] = new Vec3(0.5, 1.19, 0.5);
        // The free end responds later. A reversal briefly unloads the cloth and gravity takes over.
        Vec3 inlet = wind.scale(Math.min(1, 14 / Math.max(0.01, speed)));
        for (int i = 0; i < LINKS; i++) {
            Vec3 local = reset ? inlet : carried[i].lerp(inlet, i == 0 ? 0.36 : 0.68);
            carried[i] = inlet = local;
            double u = (i + 0.5) / LINKS;
            double v = local.horizontalDistance();
            double dx = v > 0.08 ? local.x / v : headingX;
            double dz = v > 0.08 ? local.z / v : headingZ;
            double wave = phase - 8.8 * u;
            double ripple = (0.13 + 0.33 * u) * (Math.sin(wave) + 0.38 * Math.sin(1.83 * wave + u));
            double load = v * v / (v + 1.35);
            double lift = Math.clamp(local.y, -2, 2) * 0.30 + u * load * 0.085 * Math.cos(wave);
            // The stiff seam holds the draped cloth clear of the pole even in a lull.
            double pull = 0.055 + 0.49 * Math.exp(-u * 4.8) + load;
            Vec3 tangent = new Vec3(dx * pull - dz * load * ripple, -0.91 + lift,
                    dz * pull + dx * load * ripple).normalize();
            current[i + 1] = current[i].add(tangent.scale(length / LINKS));
        }
    }

    // The hoop turns on a swivel. A flexible, tapered tube hangs below it as the wind dies away.
    private void sock(Vec3 wind, double length, double speed, boolean reset) {
        if (speed > 0.06) {
            double yaw = Math.atan2(headingZ, headingX);
            double delta = Math.atan2(headingX * wind.z - headingZ * wind.x, headingX * wind.x + headingZ * wind.z);
            yaw += reset ? delta : Math.clamp(delta * 0.32, -0.30, 0.30);
            headingX = Math.cos(yaw);
            headingZ = Math.sin(yaw);
        }
        double load = Math.min(10, speed);
        inflation = reset ? load : inflation + (load - inflation) * 0.22;
        phase += 0.10 + 0.06 * inflation;
        current[0] = new Vec3(0.5 + 0.62 * headingX, 1.40, 0.5 + 0.62 * headingZ);
        for (int i = 0; i < LINKS; i++) {
            double u = (i + 0.5) / LINKS;
            double wave = phase - 7 * u;
            double pull = 0.06 + 0.75 * Math.exp(-12 * u) + 1.65 * inflation;
            double ripple = 0.075 * u * inflation;
            Vec3 tangent = new Vec3(headingX * pull - headingZ * ripple * Math.sin(wave),
                    -0.55 - u + ripple * Math.cos(wave), headingZ * pull + headingX * ripple * Math.sin(wave));
            current[i + 1] = current[i].add(tangent.normalize().scale(length / LINKS));
        }
    }

    Vec3 point(int index, float partialTick) {
        return previous[index].lerp(current[index], partialTick);
    }
}
