package com.aerodynamics4mc.runtime;

import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.StainedGlassBlock;
import net.minecraft.world.level.block.entity.BlockEntity;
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

    /** The footprint always extends in the facing direction, including on suction. */
    public record Outlet(Direction facing, double speed, double range, boolean create) {
        public double speedAt(double distance) {
            if (distance < 0.5 || distance > Math.min(AeroServerRuntime.DUCT_JET_RANGE, range + 0.5)) return 0;
            double travel = Math.max(0, distance - 1);
            return create ? speed * (1 - 0.65 * travel / range) : speed / (1 + OPEN_LOSS_PER_BLOCK * travel);
        }
    }

    public static boolean isFanEntity(BlockEntity entity) {
        return AeroBlockBehaviors.isFanBlockEntity(entity) || CreateFanAirflow.isFan(entity.getBlockState());
    }

    public static Outlet outlet(ServerLevel world, BlockPos pos, BlockState state) {
        if (CreateFanAirflow.isFan(state)) return CreateFanAirflow.outlet(world, pos);
        return freeJet(state);
    }

    public static Outlet freeJet(BlockState state) {
        if (!AeroBlockBehaviors.isFan(state)) return null;
        return new Outlet(AeroBlockBehaviors.fanFacing(state), AeroServerRuntime.runtimeFanSpeedMetersPerSecond(),
                AeroServerRuntime.DUCT_JET_RANGE, false);
    }

    public record Reading(Vec3 velocity, int nearestFanDistance) {
        private static final Reading STILL = new Reading(Vec3.ZERO, 0);

        public double speed() {
            return velocity.length();
        }
    }

    public static Reading sample(ServerLevel world, BlockPos point) {
        return sample(world, point, null, false).nativeFan();
    }

    /** Only instruments and free structures opt into external currents. */
    public record Measurement(Reading nativeFan, Vec3 velocity, boolean blowing, boolean sucking) {
        public static final Measurement STILL = new Measurement(Reading.STILL, Vec3.ZERO, false, false);

        public static Measurement external(Vec3 velocity, boolean blowing, boolean sucking) {
            return new Measurement(Reading.STILL, velocity, blowing, sucking);
        }

        Measurement withIncoming(Measurement current, MovingAir.Frame frame) {
            if (current == STILL) return this;
            Vec3 incoming = frame == null ? current.velocity : frame.toDeck().apply(current.velocity);
            return new Measurement(nativeFan, velocity.add(incoming),
                    blowing || current.blowing, sucking || current.sucking);
        }

        public boolean hasFan() {
            return nativeFan.nearestFanDistance() > 0 || blowing || sucking || velocity.lengthSqr() > 0;
        }
    }

    public static Measurement measure(ServerLevel world, BlockPos point) {
        Measurement local = measureFixed(world, point);
        if (!MovingAir.hasJets() || !isOpen(world, point)) return local;
        Vec3 center = Vec3.atCenterOf(point);
        var frame = MovingAir.at(world, center, null);
        // On a plot, project the sample out to the bay and rotate the incoming air back to deck axes.
        var incoming = frame == null ? MovingAir.jets(world, center, null) : frame.externalJets(world);
        return local.withIncoming(incoming, frame);
    }

    public static Measurement measureFixed(ServerLevel world, BlockPos point) {
        return sample(world, point, null, CreateFanAirflow.available());
    }

    /**
     * Each fan only visits items along its own axis. At crossings the first
     * visible fan in direction order applies the entire vector exactly once.
     */
    public static Vec3 transportVelocity(ServerLevel world, BlockPos point, BlockPos emitter) {
        return sample(world, point, emitter, false).velocity();
    }

    private static Measurement sample(ServerLevel world, BlockPos point, BlockPos emitter, boolean create) {
        if (!isOpen(world, point)) {
            return Measurement.STILL;
        }
        Vec3 velocity = Vec3.ZERO;
        Vec3 external = Vec3.ZERO;
        boolean blowing = false, sucking = false;
        int nearest = Integer.MAX_VALUE;
        BlockPos.MutableBlockPos cursor = new BlockPos.MutableBlockPos();
        for (Direction towardFan : DIRECTIONS) {
            cursor.set(point);
            boolean nativePath = true;
            for (int distance = 1; distance <= AeroServerRuntime.DUCT_JET_RANGE; distance++) {
                cursor.move(towardFan);
                if (!isLoaded(world, cursor)) {
                    break;
                }
                BlockState state = world.getBlockState(cursor);
                if (state.isAir()) {
                    continue;
                }
                if (create && CreateFanAirflow.isFan(state)) {
                    Direction outward = towardFan.getOpposite();
                    Outlet outlet = CreateFanAirflow.outlet(world, cursor);
                    if (outlet == null || outlet.facing != outward) break;
                    double speed = outlet.speedAt(distance);
                    blowing |= speed > 0;
                    sucking |= speed < 0;
                    external = external.add(outward.getStepX() * speed, outward.getStepY() * speed, outward.getStepZ() * speed);
                    break;
                }
                if (nativePath && AeroBlockBehaviors.isFan(state)) {
                    Direction facing = AeroBlockBehaviors.fanFacing(state);
                    if (facing == towardFan.getOpposite()) {
                        if (emitter != null && nearest == Integer.MAX_VALUE && !cursor.equals(emitter)) {
                            return Measurement.STILL;
                        }
                        double speed = centrelineSpeed(world, cursor, facing, distance);
                        velocity = velocity.add(facing.getStepX() * speed, facing.getStepY() * speed, facing.getStepZ() * speed);
                        nearest = Math.min(nearest, distance);
                    }
                    break;
                }
                if (!isOpen(world, cursor, state)) {
                    if (!create || state.isCollisionShapeFullBlock(world, cursor)) break;
                    // Create can send a current through water, fire and partial blocks.
                    nativePath = false;
                }
            }
        }
        if (nearest == Integer.MAX_VALUE && !blowing && !sucking) return Measurement.STILL;
        Reading own = nearest == Integer.MAX_VALUE ? Reading.STILL : new Reading(velocity, nearest);
        return new Measurement(own, blowing || sucking ? velocity.add(external) : velocity, blowing, sucking);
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
