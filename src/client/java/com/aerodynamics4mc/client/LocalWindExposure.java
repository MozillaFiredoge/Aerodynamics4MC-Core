package com.aerodynamics4mc.client;

import net.minecraft.client.multiplayer.ClientLevel;
import net.minecraft.core.BlockPos;
import net.minecraft.tags.BlockTags;
import net.minecraft.world.level.BlockGetter;
import net.minecraft.world.phys.BlockHitResult;
import net.minecraft.world.phys.Vec3;

import java.util.HashMap;
import java.util.Map;

/** Short upwind sight lines for presentation only. Never request chunks or feed back into L1/L2. */
final class LocalWindExposure {
    private static final double REACH = 12.0;
    private static final int PARTICLE_PROBES_PER_TICK = 96;

    private record Cell(long position, int direction) {}
    private record Probe(long tick, float openness) {}

    private final Map<Cell, Probe> particles = new HashMap<>();
    private long tick = Long.MIN_VALUE;
    private int remaining;

    void clear() {
        particles.clear();
        tick = Long.MIN_VALUE;
    }

    record Opening(float exposure, Vec3 upwind) {}

    // Give the listener its own rays every tick, even if a large smoke cloud exhausted the particle budget.
    static Opening listener(ClientLevel world, Vec3 position, Vec3 wind) {
        Vec3 upwind = upwind(wind);
        if (upwind.lengthSqr() < 0.5) {
            return new Opening(1.0f, Vec3.ZERO);
        }
        Vec3 side = new Vec3(-upwind.z, 0, upwind.x);
        float center = trace(world, position, upwind);
        float left = trace(world, position, upwind.add(side.scale(0.38)));
        float right = trace(world, position, upwind.subtract(side.scale(0.38)));
        float high = trace(world, position, upwind.add(0, 0.22, 0));
        float low = trace(world, position, upwind.add(0, -0.12, 0));
        float openness = (4 * center + 2 * left + 2 * right + high + low) / 10;
        // Bias the sound toward whichever side of the window actually admits wind.
        Vec3 direction = upwind.add(side.scale(0.38 * (left - right))).normalize();
        return new Opening(openness, direction);
    }

    float particle(ClientLevel world, Vec3 position, Vec3 wind) {
        if (wind.horizontalDistanceSqr() < 1.0e-4) {
            return 1.0f;
        }
        long now = world.getGameTime();
        if (tick != now) {
            tick = now;
            remaining = PARTICLE_PROBES_PER_TICK;
            particles.values().removeIf(probe -> now < probe.tick() || now - probe.tick() >= 3);
        }
        Vec3 direction = upwind(wind);
        // Half-block cells keep smoke above and below a sill separate. Include heading for reversals.
        long key = BlockPos.containing(position.scale(2)).asLong();
        Cell cell = new Cell(key, (int) Math.round(direction.x * 4) * 10 + (int) Math.round(direction.z * 4));
        Probe cached = particles.get(cell);
        if (cached != null) {
            return cached.openness();
        }
        if (remaining == 0) {
            return 0.0f;
        }
        remaining--;
        float openness = trace(world, position, direction);
        particles.put(cell, new Probe(now, openness));
        return openness;
    }

    private static Vec3 upwind(Vec3 wind) {
        return new Vec3(-wind.x, 0.0, -wind.z).normalize();
    }

    private static float trace(ClientLevel world, Vec3 start, Vec3 direction) {
        Vec3 end = start.add(direction.scale(REACH));
        Ray ray = new Ray(world, start, end);
        return BlockGetter.traverseBlocks(start, end, ray, Ray::visit, r -> r.transmission);
    }

    private static final class Ray {
        private final ClientLevel world;
        private final Vec3 start;
        private final Vec3 end;
        private float transmission = 1.0f;

        private Ray(ClientLevel world, Vec3 start, Vec3 end) {
            this.world = world;
            this.start = start;
            this.end = end;
        }

        private Float visit(BlockPos pos) {
            if (!world.isLoaded(pos)) {
                return transmission;
            }
            var state = world.getBlockState(pos);
            if (state.isAir()) {
                return null;
            }
            if (state.is(BlockTags.LEAVES)) {
                transmission *= 0.84f;
                return null;
            }
            BlockHitResult hit = state.getCollisionShape(world, pos).clip(start, end, pos);
            if (hit == null) {
                return null;
            }
            // A solid wall shadows nearby air. Its influence tapers away at the probe boundary.
            double distance = Math.min(1, hit.getLocation().distanceTo(start) / REACH);
            return transmission * (float) (0.025 + 0.975 * distance * distance * distance * distance);
        }
    }
}
