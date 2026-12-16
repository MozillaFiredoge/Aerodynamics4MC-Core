package com.aerodynamics4mc.vehicle;

import net.minecraft.world.phys.Vec3;

/** Horizontal, tick-based sailing model. Local axes are forward and port (+X at zero yaw). */
public final class SailingPhysics {
    // Minecraft travel is accelerated relative to weather in m/s. Use the same scale for apparent wind.
    public static final double DEFAULT_SPEED_SCALE = 6.0;
    public static final double SPEED_LIMIT = 12.5; // blocks/s
    public static final int LOWERED = -1, AUTO = 0, CLOSE = 8, OPEN = 82;
    private static final double WATER_RETENTION = 0.9;
    private static final double TICKS = 20.0;
    private static final double WIND_TURN_PER_SECOND = Math.toRadians(1.5);
    private static final double HEADING_RESPONSE_SECONDS = 16;
    private static final double SPEED_RESPONSE_SECONDS = 2;

    public enum Course { CALM, HEAD, CLOSE_HAULED, BEAM, BROAD, RUN }

    /** Apparent air (along, across) trims the sail. True wind in boat axes sets the course and tack. */
    public record Air(Course course, double along, double across, double ideal, double potential,
                      double windAlong, double windAcross) {
        public double pressure() {
            return Math.sqrt(Math.min(1, Math.hypot(along, across) / 1.9));
        }

        private boolean holdTack() {
            // The apparent wind can almost vanish on a run. Keep the sheet on
            // its current side until the true wind crosses by about ten degrees.
            return Math.abs(windAcross) < Math.max(0.11, Math.abs(windAlong) * 0.18);
        }

        public double boom(int setting, double previous) {
            if (setting == LOWERED) return 0;
            double sign = holdTack() && previous != 0 ? previous : windAcross;
            return Math.copySign(setting == AUTO ? ideal : setting, sign);
        }

        public double trim(double angle) {
            double error = (Math.abs(angle) - ideal) / 28.0;
            double match = 1 / (1 + error * error);
            if (angle * windAcross < 0 && !holdTack()) match *= 0.28;
            return match;
        }

        public double drive(int setting, double angle) {
            if (setting == LOWERED) return 0;
            // Automatic trim leaves a small safety margin, including at the hull speed limit.
            double sheet = setting == AUTO ? 0.92 : 1;
            return Math.min(SPEED_LIMIT, potential) * trim(angle) * sheet;
        }
    }

    private SailingPhysics() {}

    public static boolean validSetting(int setting) {
        return setting == LOWERED || setting == AUTO || (setting >= CLOSE && setting <= OPEN);
    }

    public static Vec3 forward(float yaw) {
        double radians = Math.toRadians(yaw);
        return new Vec3(-Math.sin(radians), 0, Math.cos(radians));
    }

    public static Air air(Vec3 velocity, Vec3 wind, float yaw) {
        Vec3 bow = forward(yaw);
        Vec3 port = new Vec3(bow.z, 0, -bow.x);
        double speed = wind.horizontalDistance();
        double along = wind.dot(bow);
        double across = wind.dot(port);
        double trueAngle = Math.toDegrees(Math.atan2(Math.abs(across), -along));
        double apparentAlong = along - velocity.dot(bow) * TICKS / DEFAULT_SPEED_SCALE;
        double apparentAcross = across - velocity.dot(port) * TICKS / DEFAULT_SPEED_SCALE;
        double apparentAngle = Math.toDegrees(Math.atan2(Math.abs(apparentAcross), -apparentAlong));
        double ideal = speed < 0.20 ? CLOSE : Math.clamp(apparentAngle * 0.5 - 3, CLOSE, OPEN);
        Course course = speed < 0.20 ? Course.CALM : trueAngle < 32 ? Course.HEAD :
                trueAngle < 68 ? Course.CLOSE_HAULED : trueAngle < 112 ? Course.BEAM :
                trueAngle < 153 ? Course.BROAD : Course.RUN;

        // A continuous speed polar. Broad reaches are fastest, close reaches can make upwind progress.
        double reach = Math.sin(Math.toRadians(trueAngle));
        double polar = smooth(30, 65, trueAngle) * (0.82 + 0.24 * reach - 0.22 * Math.max(0, -along / Math.max(0.01, speed)));
        double potential = SPEED_LIMIT * Math.tanh(speed * DEFAULT_SPEED_SCALE / SPEED_LIMIT) * polar;
        // A sail with the air coming over the bow luffs, even if the hull still carries speed.
        potential *= smooth(9, 27, apparentAngle) * smooth(0.20, 0.55, speed);
        return new Air(course, apparentAlong, apparentAcross, ideal, potential, along, across);
    }

    /** Apply once immediately before Boat.floatBoat. Vanilla supplies buoyancy, collision and 10% drag. */
    public static Vec3 step(Vec3 velocity, float yaw, Air air, int setting, double angle, double hoist,
                            boolean rowing, boolean braking) {
        Vec3 bow = forward(yaw);
        double along = velocity.dot(bow);
        Vec3 slip = new Vec3(velocity.x, 0, velocity.z).subtract(bow.scale(along));
        double target = air.drive(setting, angle) * hoist / TICKS;
        if (rowing) target = Math.max(target, 0.115);
        double next = along + target * (1.0 / WATER_RETENTION - 1.0);
        if (braking || setting == LOWERED) next = along * (braking ? 0.60 : 0.83);
        double leeway = Math.clamp(air.across() * 0.0016, -0.009, 0.009) * hoist;
        Vec3 horizontal = bow.scale(next).add(slip.scale(0.58)).add(bow.z * leeway, 0, -bow.x * leeway);
        double max = SPEED_LIMIT / TICKS / WATER_RETENTION;
        if (horizontal.horizontalDistance() > max) horizontal = horizontal.normalize().scale(max);
        return new Vec3(horizontal.x, velocity.y, horizontal.z);
    }

    /** Degrees per tick. A tap nudges the bow, holding the key builds up to full helm. */
    public static float turnRate(float rate, float rudder, double speed) {
        float target = rudder * (1.65F + 1.65F * (float) Math.min(1, speed / 0.34));
        float response = rudder == 0 || rate * rudder < 0 ? 0.5F : 0.23F;
        float next = rate + (target - rate) * response;
        return Math.abs(next) < 0.01F ? 0 : next;
    }

    /** Server-side sailing wind. Gusts change drive on a shorter timescale than the prevailing heading. */
    public static Vec3 sailingWind(Vec3 current, Vec3 mean, Vec3 gust, int ticks) {
        double dt = ticks / TICKS;
        double speed = current.horizontalDistance();
        double strength = mean.horizontalDistance();
        double heading = Math.atan2(current.z, current.x);
        double target = 0;
        if (strength > 0.001) {
            // Only the part of a gust along the mean wind loads the sail.
            target = Math.max(0, strength + (gust.x * mean.x + gust.z * mean.z) / strength);
            double delta = Math.atan2(current.x * mean.z - current.z * mean.x,
                    current.x * mean.x + current.z * mean.z);
            if (speed < 0.10) {
                heading = Math.atan2(mean.z, mean.x);
            } else if (Math.abs(delta) > Math.toRadians(120)) {
                // A reversal must pass through a lull, without a fictitious powered beam reach.
                target = 0;
            } else {
                double limit = WIND_TURN_PER_SECOND * dt;
                double follow = 1 - Math.exp(-dt / HEADING_RESPONSE_SECONDS);
                heading += Math.clamp(delta * follow, -limit, limit);
            }
        }
        speed += (target - speed) * (1 - Math.exp(-dt / SPEED_RESPONSE_SECONDS));
        if (speed < 0.01 && target == 0) return Vec3.ZERO;
        return new Vec3(Math.cos(heading) * speed, 0, Math.sin(heading) * speed);
    }

    private static double smooth(double lo, double hi, double value) {
        double x = Math.clamp((value - lo) / (hi - lo), 0, 1);
        return x * x * (3 - 2 * x);
    }
}
