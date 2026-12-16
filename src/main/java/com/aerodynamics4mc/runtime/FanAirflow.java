package com.aerodynamics4mc.runtime;

import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.StainedGlassBlock;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.phys.Vec3;

/** Centreline velocity induced by nearby axial fans, independent of the outdoor weather sample. */
public final class FanAirflow {
    private static final Direction[] DIRECTIONS = Direction.values();
    // Free jets entrain surrounding air. A duct limits entrainment but still has wall losses.
    private static final double OPEN_LOSS_PER_BLOCK = 0.45;
    private static final double DUCT_LOSS_PER_BLOCK = 0.05;

    private FanAirflow() {
    }

    public record Reading(Vec3 velocity, int nearestFanDistance) {
        private static final Reading STILL = new Reading(Vec3.ZERO, 0);

        public double speed() {
            return velocity.length();
        }
    }

    public static Reading sample(ServerLevel world, BlockPos point) {
        return sample(world, point, null);
    }

    /**
     * Each fan only visits items along its own axis. At crossings the first
     * visible fan in direction order applies the entire vector exactly once.
     */
    public static Vec3 transportVelocity(ServerLevel world, BlockPos point, BlockPos emitter) {
        return sample(world, point, emitter).velocity();
    }

    private static Reading sample(ServerLevel world, BlockPos point, BlockPos emitter) {
        if (!isOpen(world, point)) {
            return Reading.STILL;
        }
        Vec3 velocity = Vec3.ZERO;
        int nearest = Integer.MAX_VALUE;
        BlockPos.MutableBlockPos cursor = new BlockPos.MutableBlockPos();
        for (Direction towardFan : DIRECTIONS) {
            cursor.set(point);
            for (int distance = 1; distance <= AeroServerRuntime.DUCT_JET_RANGE; distance++) {
                cursor.move(towardFan);
                if (!isLoaded(world, cursor)) {
                    break;
                }
                BlockState state = world.getBlockState(cursor);
                if (state.isAir()) {
                    continue;
                }
                if (AeroBlockBehaviors.isFan(state)) {
                    Direction facing = AeroBlockBehaviors.fanFacing(state);
                    if (facing == towardFan.getOpposite()) {
                        if (emitter != null && nearest == Integer.MAX_VALUE && !cursor.equals(emitter)) {
                            return Reading.STILL;
                        }
                        double speed = centrelineSpeed(world, cursor, facing, distance);
                        velocity = velocity.add(facing.getStepX() * speed, facing.getStepY() * speed, facing.getStepZ() * speed);
                        nearest = Math.min(nearest, distance);
                    }
                    break;
                }
                if (!isOpen(world, cursor, state)) {
                    break;
                }
            }
        }
        return nearest == Integer.MAX_VALUE ? Reading.STILL : new Reading(velocity, nearest);
    }

    private static double centrelineSpeed(ServerLevel world, BlockPos fan, Direction facing, int distance) {
        BlockPos.MutableBlockPos section = fan.mutable();
        double loss = 0.0;
        for (int step = 1; step < distance; step++) {
            section.move(facing);
            double coverage = ductWallCount(world, section, facing.getAxis()) / 8.0;
            loss += OPEN_LOSS_PER_BLOCK - (OPEN_LOSS_PER_BLOCK - DUCT_LOSS_PER_BLOCK) * coverage * coverage;
        }
        return AeroServerRuntime.runtimeFanSpeedMetersPerSecond() / (1.0 + loss);
    }

    /** Count the eight casing positions around a one-block bore, using loaded chunks only. */
    static int ductWallCount(ServerLevel world, BlockPos center, Direction.Axis axis) {
        int walls = 0;
        boolean window = false;
        BlockPos.MutableBlockPos wall = new BlockPos.MutableBlockPos();
        for (int a = -1; a <= 1; a++) {
            for (int b = -1; b <= 1; b++) {
                if (a == 0 && b == 0) {
                    continue;
                }
                switch (axis) {
                    case X -> wall.set(center.getX(), center.getY() + a, center.getZ() + b);
                    case Y -> wall.set(center.getX() + a, center.getY(), center.getZ() + b);
                    case Z -> wall.set(center.getX() + a, center.getY() + b, center.getZ());
                }
                if (!isLoaded(world, wall)) continue;
                BlockState state = world.getBlockState(wall);
                if (AeroBlockBehaviors.isDuct(state)) {
                    walls++;
                } else if ((a == 0 || b == 0) && isWindow(state)) {
                    window = true;
                }
            }
        }
        // One full glass block can seal a viewing port directly beside the bore.
        return walls == 7 && window ? 8 : walls;
    }

    static boolean isWindow(BlockState state) {
        return state != null && (state.is(Blocks.GLASS) || state.getBlock() instanceof StainedGlassBlock);
    }

    static boolean isOpen(ServerLevel world, BlockPos pos) {
        return isLoaded(world, pos) && isOpen(world, pos, world.getBlockState(pos));
    }

    private static boolean isLoaded(ServerLevel world, BlockPos pos) {
        return !world.isOutsideBuildHeight(pos) && world.hasChunkAt(pos);
    }

    private static boolean isOpen(ServerLevel world, BlockPos pos, BlockState state) {
        return state.isAir() || (state.getFluidState().isEmpty() && state.getCollisionShape(world, pos).isEmpty());
    }
}
