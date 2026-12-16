package com.aerodynamics4mc.client;

import net.minecraft.client.multiplayer.ClientLevel;
import net.minecraft.util.Mth;
import net.minecraft.world.phys.Vec3;

public final class ParticleWindController {
    private static final double MIN_WIND_SPEED = 0.01;
    private static final double METERS_PER_SECOND_TO_BLOCKS_PER_TICK = 1.0 / 20.0;

    private ParticleWindController() {}

    public static Vec3 applyLeaves(ClientLevel world, double x, double y, double z, Vec3 velocity) {
        Vec3 wind = sampleWind(world, x, y, z);
        if (wind.lengthSqr() < MIN_WIND_SPEED * MIN_WIND_SPEED) {
            return velocity;
        }
        return applyHorizontalResponse(velocity, wind, 0.92, 0.21, 0.18);
    }

    public static Vec3 applyCampfireSmoke(ClientLevel world, double x, double y, double z, Vec3 velocity) {
        return applyCampfireSmoke(world, x, y, z, 30, velocity);
    }

    public static Vec3 applyCampfireSmoke(ClientLevel world, double x, double y, double z, int age, Vec3 velocity) {
        Vec3 wind = sampleWind(world, x, y + 0.35, z);
        if (wind.lengthSqr() < MIN_WIND_SPEED * MIN_WIND_SPEED) {
            // Vanilla smoke has almost no horizontal drag. Let an old plume lose its drift after a lull.
            return velocity.horizontalDistanceSqr() > 0.000025
                    ? new Vec3(velocity.x * 0.93, velocity.y, velocity.z * 0.93) : velocity;
        }
        double phase = (world.getGameTime() % 36000) * (Math.PI / 18) - y * 0.78 + x * 0.21 + z * 0.17;
        return smokeResponse(velocity, wind, age, phase);
    }

    static Vec3 smokeResponse(Vec3 velocity, Vec3 wind, int age, double phase) {
        // Buoyancy dominates the first metre. Higher puffs entrain the air and curl together.
        double rise = Mth.clamp((age - 2) / 22.0, 0, 1);
        double entrained = rise * rise * (3 - 2 * rise);
        double curl = 0.13 * entrained * Math.sin(phase);
        Vec3 eddy = new Vec3(wind.x - wind.z * curl, 0, wind.z + wind.x * curl);
        Vec3 next = applyHorizontalResponse(velocity, eddy, 0.13 + 0.77 * entrained, 0.24, 0.13);
        double lift = Mth.clamp(wind.y, -1.0, 2.5) * 0.0025 + curl * 0.002;
        return new Vec3(next.x, Mth.clamp(velocity.y + lift, 0.0, 0.19), next.z);
    }

    public static Vec3 applyTorchSmoke(ClientLevel world, double x, double y, double z, Vec3 velocity) {
        Vec3 wind = sampleWind(world, x, y + 0.25, z);
        if (wind.lengthSqr() < MIN_WIND_SPEED * MIN_WIND_SPEED) {
            return velocity;
        }
        Vec3 next = applyHorizontalResponse(velocity, wind, 0.55, 0.10, 0.24);
        return new Vec3(next.x, next.y + Math.max(0.0, wind.y) * 0.006, next.z);
    }

    public static Vec3 applyTorchFlame(ClientLevel world, double x, double y, double z, Vec3 velocity) {
        Vec3 wind = sampleWind(world, x, y + 0.12, z);
        if (wind.lengthSqr() < MIN_WIND_SPEED * MIN_WIND_SPEED) {
            return velocity;
        }
        Vec3 next = applyHorizontalResponse(velocity, wind, 0.24, 0.050, 0.32);
        double vertical = Mth.clamp(velocity.y + wind.y * 0.003, -0.02, 0.12);
        return new Vec3(next.x, vertical, next.z);
    }

    public static Vec3 groundDustTargetVelocity(
            ClientLevel world,
            double x,
            double y,
            double z,
            double windCoupling,
            double maxHorizontalSpeed
    ) {
        Vec3 wind = sampleWind(world, x, y + 0.08, z);
        if (wind.lengthSqr() < MIN_WIND_SPEED * MIN_WIND_SPEED) {
            return Vec3.ZERO;
        }
        return horizontalWindVelocity(wind, windCoupling, maxHorizontalSpeed);
    }

    private static Vec3 sampleWind(ClientLevel world, double x, double y, double z) {
        return AeroClientMod.getInstance().getWindEnvironment().localWindAt(world, new Vec3(x, y, z));
    }

    // Relax toward a velocity rather than accelerating even a sheltered particle to the speed cap.
    private static Vec3 applyHorizontalResponse(Vec3 velocity, Vec3 wind, double coupling, double cap, double response) {
        Vec3 target = horizontalWindVelocity(wind, coupling, cap);
        return new Vec3(Mth.lerp(response, velocity.x, target.x), velocity.y,
                Mth.lerp(response, velocity.z, target.z));
    }

    private static Vec3 horizontalWindVelocity(Vec3 wind, double windCoupling, double maxHorizontalSpeed) {
        double targetX = wind.x * METERS_PER_SECOND_TO_BLOCKS_PER_TICK * windCoupling;
        double targetZ = wind.z * METERS_PER_SECOND_TO_BLOCKS_PER_TICK * windCoupling;
        double horizontalSpeed = Math.sqrt(targetX * targetX + targetZ * targetZ);
        if (horizontalSpeed > maxHorizontalSpeed && horizontalSpeed > 1.0e-6) {
            double scale = maxHorizontalSpeed / horizontalSpeed;
            targetX *= scale;
            targetZ *= scale;
        }
        return new Vec3(targetX, 0.0, targetZ);
    }
}
