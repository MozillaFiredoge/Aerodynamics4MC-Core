package com.aerodynamics4mc.client;

import net.minecraft.world.phys.Vec3;

/** Response curves for presentation only. All distances are world blocks. */
final class WeatherView {
    private WeatherView() {}

    static float ramp(double lo, double hi, double v) {
        double t = Math.clamp((v - lo) / (hi - lo), 0, 1);
        return (float) (t * t * (3 - 2 * t));
    }

    static int horizon(int chunks) {
        return Math.clamp(chunks * 16, 32, 224);
    }

    // A conservative half-space rejection. Retain the full vertical span
    // of a column even if its foot is behind a camera looking upward.
    static boolean facesCamera(Vec3 look, double x, double z, double low, double high, double margin) {
        return look.x * x + look.z * z + look.y * (look.y >= 0 ? high : low) >= -margin;
    }

    private static double hash(int x, int z) {
        long h = x * 0x9e3779b97f4a7c15L ^ z * 0xc2b2ae3d27d4eb4fL;
        h = (h ^ (h >>> 30)) * 0xbf58476d1ce4e5b9L;
        h = (h ^ (h >>> 27)) * 0x94d049bb133111ebL;
        return ((h ^ (h >>> 31)) >>> 40) / 8388608.0 - 1;
    }

    // Continuous, world-anchored detail. Only modulates an existing signal.
    static double relief(double x, double z) {
        int ix = (int) Math.floor(x), iz = (int) Math.floor(z);
        double a = ramp(0, 1, x - ix), b = ramp(0, 1, z - iz);
        return (1 - b) * ((1 - a) * hash(ix, iz) + a * hash(ix + 1, iz))
                + b * ((1 - a) * hash(ix, iz + 1) + a * hash(ix + 1, iz + 1));
    }

    // Resolve a change inside the existing interpolation interval. Use the
    // horizontal change vector so an outflow opposing a sea breeze arrives
    // from the correct side. Never add velocity or extrapolate a packet.
    record Passage(Vec3 origin, Vec3 direction, float contrast) {
        static final Passage STILL = new Passage(Vec3.ZERO, Vec3.ZERO, 0);

        static Passage between(Vec3 origin, Vec3 from, Vec3 to) {
            Vec3 delta = new Vec3(to.x - from.x, 0, to.z - from.z);
            float weight = ramp(0.06, 0.46, delta.horizontalDistance());
            return weight == 0 ? STILL : new Passage(origin, delta.normalize(), weight);
        }

        double progress(Vec3 at, double t) {
            if (contrast == 0 || t <= 0 || t >= 1) return t;
            double along = (at.x - origin.x) * direction.x + (at.z - origin.z) * direction.z;
            double delay = 0.31 * Math.tanh(along / 21);
            return t + contrast * (ramp(0.31 + delay, 0.69 + delay, t) - t);
        }
    }

    // A wide sheet sounds diffuse. Opposed patches must not make an
    // arbitrarily small imbalance snap the source from left to right.
    static final class RainBearing {
        private double east, south, weight;
        private float loudest, peak;

        void add(double dx, double dz, float rain) {
            double distance = Math.hypot(dx, dz);
            if (distance < 1 || rain <= 0) return;
            float wash = rain / (1 + (float) distance / 132);
            double w = wash * wash;
            east += w * dx / distance;
            south += w * dz / distance;
            weight += w;
            peak = Math.max(peak, rain);
            loudest = Math.max(loudest, wash);
        }

        ClientLocalWeatherData.RainFront result() {
            if (weight == 0) return ClientLocalWeatherData.RainFront.DRY;
            return new ClientLocalWeatherData.RainFront(peak, loudest,
                    new Vec3(east / weight, 0.28, south / weight).normalize());
        }
    }
}
