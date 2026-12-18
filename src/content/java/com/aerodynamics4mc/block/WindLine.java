package com.aerodynamics4mc.block;

import com.aerodynamics4mc.api.SamplePolicy;
import com.aerodynamics4mc.runtime.AeroBlockBehaviors;
import com.aerodynamics4mc.runtime.AeroServerRuntime;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.Vec3;

/** A one-block passage with a roof-mounted windcatcher above each terminal cell. */
public final class WindLine {
    private static final int MAX_LENGTH = 17;
    private WindLine() {}

    public record Reading(double pressurePa, double windSpeed, Vec3 velocity, String problem) {
        public int capacity() {
            return WindPressure.signal(velocity.horizontalDistance());
        }

        // Compare the passive component only. A standby fan must not switch itself off.
        public int receivingSignal() {
            return WindPressure.signal(-windSpeed);
        }
    }

    public record Line(BlockPos first, BlockPos last, Direction axis, int length, int lining) {
        AABB bore() {
            return new AABB(first.below()).minmax(new AABB(last.below()));
        }

        public Vec3 velocity(double speed) {
            return new Vec3(axis.getStepX() * speed, 0, axis.getStepZ() * speed);
        }

        public Reading read(ServerLevel world) {
            var a = mouth(world, first);
            var b = mouth(world, last);
            String problem = a.problem != null ? a.problem : b.problem;
            double pressure = problem == null ? a.pressure - b.pressure : 0;
            double fan = fanHead(world, first, axis) - fanHead(world, last, axis.getOpposite());
            double passive = WindPressure.speed(pressure, length, lining);
            double speed = WindPressure.speed(pressure + fan, length, lining);
            return new Reading(pressure, passive, velocity(speed), problem);
        }
    }

    public record Inspection(Line line, String problem) {
        private static Inspection fail(String problem) { return new Inspection(null, problem); }
    }

    private record Port(double pressure, String problem) {}

    private static BlockState loaded(ServerLevel world, BlockPos pos) {
        if (world.isOutsideBuildHeight(pos)) return null;
        var chunk = world.getChunkSource().getChunkNow(pos.getX() >> 4, pos.getZ() >> 4);
        return chunk == null ? null : chunk.getBlockState(pos);
    }

    private static boolean clear(ServerLevel world, BlockPos pos) {
        var state = loaded(world, pos);
        return state != null && state.isAir();
    }

    private static Port mouth(ServerLevel world, BlockPos pos) {
        var state = loaded(world, pos);
        if (state == null || !(state.getBlock() instanceof WindCatcherBlock)) return new Port(0,"incomplete");
        Direction facing = state.getValue(WindCatcherBlock.FACING);
        // Measure just over the lip so the hood cannot cast a shadow on its own sample.
        if (!clear(world, pos.above()) || !clear(world, pos.relative(facing))) return new Port(0,"blocked");
        var wind = AeroServerRuntime.sampleGameplay(world, pos.above(), SamplePolicy.SERVER_COARSE_ONLY);
        if (!wind.hasFlow()) return new Port(0,"waiting");
        double inward = -(wind.meanX() * facing.getStepX() + wind.meanZ() * facing.getStepZ());
        return new Port(WindPressure.port(inward), null);
    }

    private static double fanHead(ServerLevel world, BlockPos hood, Direction intoLine) {
        var cap = loaded(world, hood.below().relative(intoLine.getOpposite()));
        return AeroBlockBehaviors.isFan(cap) && AeroBlockBehaviors.fanFacing(cap) == intoLine
                ? WindPressure.fan(AeroServerRuntime.runtimeFanSpeedMetersPerSecond()) : 0;
    }

    private static boolean solid(ServerLevel world, BlockPos pos, BlockState state) {
        return state != null && state.getFluidState().isEmpty() && state.isCollisionShapeFullBlock(world, pos);
    }

    private static int lining(ServerLevel world, BlockPos pos, boolean floor) {
        var state = loaded(world, pos);
        if (floor && state != null && state.is(Blocks.HOPPER)) return 0;
        if (!solid(world, pos, state)) return -1;
        return AeroBlockBehaviors.isDuct(state) ? 1 : 0;
    }

    /** Only an unbranched, sealed passage has a well-defined two-port pressure balance. */
    public static Inspection inspect(ServerLevel world, BlockPos hood) {
        if (!world.getServer().isSameThread()) return Inspection.fail("waiting");
        var start = loaded(world, hood);
        if (start == null || !(start.getBlock() instanceof WindCatcherBlock)) return Inspection.fail("incomplete");
        BlockPos cell = hood.below();
        if (!clear(world, cell)) return Inspection.fail("bore");
        Direction axis = null;
        for (var side : Direction.Plane.HORIZONTAL) {
            var pos = cell.relative(side);
            var wall = loaded(world, pos);
            if (wall == null) return Inspection.fail("incomplete");
            if (wall.isAir() && axis == null) axis = side;
            else if (!solid(world, pos, wall)) return Inspection.fail("leak");
        }
        if (axis == null) return Inspection.fail("bore");
        Direction side = axis.getClockWise();
        int lined = 0;
        for (int length = 1; length <= MAX_LENGTH; length++, cell = cell.relative(axis)) {
            if (!clear(world, cell)) return Inspection.fail("bore");
            int floor = lining(world, cell.below(), true);
            int left = lining(world, cell.relative(side), false);
            int right = lining(world, cell.relative(side.getOpposite()), false);
            if (floor < 0 || left < 0 || right < 0) return Inspection.fail("leak");
            lined += floor + left + right;
            if (length == 1) continue;
            var roof = cell.above();
            var state = loaded(world, roof);
            if (state != null && state.getBlock() instanceof WindCatcherBlock) {
                if (length < 3) return Inspection.fail("length");
                var cap = cell.relative(axis);
                if (!solid(world, cap, loaded(world, cap))) return Inspection.fail("leak");
                return new Inspection(new Line(hood.immutable(), roof, axis, length, lined), null);
            }
            int ceiling = lining(world, roof, false);
            if (ceiling < 0) return Inspection.fail("leak");
            lined += ceiling;
        }
        return Inspection.fail("length");
    }

    /** Inverse lookup for handheld meters, tunnel probes and powered end caps. */
    public static Line at(ServerLevel world, BlockPos cell) {
        if (!world.getServer().isSameThread() || !clear(world, cell)) return null;
        var roof = loaded(world, cell.above());
        if (roof == null) return null;
        if (roof.getBlock() instanceof WindCatcherBlock) return inspect(world, cell.above()).line();
        if (roof.isAir()) return null;
        // A nonterminal cell has air to both sides along its axis. Search only
        // toward the negative end. Never borrow a line across a solid divider.
        for (Direction dir : NEGATIVE) {
            if (!clear(world, cell.relative(dir)) || !clear(world, cell.relative(dir.getOpposite()))) continue;
            var cursor = cell;
            for (int i = 1; i<MAX_LENGTH; i++) {
                cursor = cursor.relative(dir);
                if (!clear(world, cursor)) break;
                var top = loaded(world, cursor.above());
                if (top == null || top.isAir()) break;
                if (top.getBlock() instanceof WindCatcherBlock) {
                    var line = inspect(world, cursor.above()).line();
                    if (line != null && line.axis() == dir.getOpposite() && line.length() > i) return line;
                    break;
                }
            }
        }
        return null;
    }

    private static final Direction[] NEGATIVE = {Direction.WEST, Direction.NORTH};
}
