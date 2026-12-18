package com.aerodynamics4mc.block;

import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.level.block.CampfireBlock;
import net.minecraft.world.level.block.DoorBlock;
import net.minecraft.world.level.block.FenceGateBlock;
import net.minecraft.world.level.block.LanternBlock;
import net.minecraft.world.level.block.TrapDoorBlock;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.block.state.properties.BlockStateProperties;
import net.minecraft.world.level.levelgen.Heightmap;

import java.util.ArrayDeque;
import java.util.ArrayList;
import java.util.HashSet;
import java.util.List;
import java.util.Set;

/** One connected volume of air with single-block openings to the outdoors. */
record RoomEnvelope(Set<BlockPos> cells, int walls, int fires, List<Opening> openings,
                    List<BlockPos> gauges, BlockPos origin, int glass, int exposed, List<BlockPos> crops) {
    private static final int MAX_VOLUME = 384;
    private static final int MAX_WIDTH = 12;
    static final int MAX_HEIGHT = 8;
    private static final int MAX_OPENINGS = 24;
    private static final Direction[] SIDES = Direction.values();

    record Opening(BlockPos pos, Direction out, Direction hood) {}

    static BlockState loaded(ServerLevel world, BlockPos pos) {
        if (world.isOutsideBuildHeight(pos)) return null;
        var chunk = world.getChunkSource().getChunkNow(pos.getX() >> 4, pos.getZ() >> 4);
        return chunk == null ? null : chunk.getBlockState(pos);
    }

    private static boolean air(ServerLevel world, BlockPos pos) {
        var state = loaded(world, pos);
        return state != null && state.isAir();
    }

    private static boolean solid(ServerLevel world, BlockPos pos) {
        var state = loaded(world, pos);
        return state != null && state.isCollisionShapeFullBlock(world, pos);
    }

    private static boolean permeable(ServerLevel world, BlockPos pos, BlockState state) {
        return state.isAir() || state.getBlock() instanceof CampfireBlock
                || (state.getFluidState().isEmpty() && (state.getBlock() instanceof LanternBlock
                    || state.getCollisionShape(world, pos).isEmpty()));
    }

    private static boolean framed(ServerLevel world, BlockPos pos, Direction normal) {
        if (normal == Direction.UP) {
            return (solid(world, pos.north()) && solid(world, pos.south()))
                    || (solid(world, pos.east()) && solid(world, pos.west()));
        }
        return (solid(world, pos.above()) && solid(world, pos.below()))
                || (solid(world, pos.relative(normal.getClockWise()))
                    && solid(world, pos.relative(normal.getCounterClockWise())));
    }

    // Permit a short overhang outside the window. A shaft through the roof must reach open sky.
    private static boolean outdoors(ServerLevel world, BlockPos pos, Direction out) {
        for (int n = 1; n <= (out == Direction.UP ? 1 : 3); n++) {
            var p = pos.relative(out, n);
            if (!air(world, p)) return false;
            var chunk = world.getChunkSource().getChunkNow(p.getX() >> 4, p.getZ() >> 4);
            if (chunk.getHeight(Heightmap.Types.MOTION_BLOCKING_NO_LEAVES, p.getX(), p.getZ()) < p.getY()) return true;
        }
        return false;
    }

    private static boolean covered(ServerLevel world, BlockPos start) {
        for (int i = 1; i <= MAX_HEIGHT; i++) {
            var pos = start.above(i);
            BlockState roof = loaded(world, pos);
            if (roof == null) return false;
            if (!permeable(world, pos, roof) || roof.getBlock() instanceof TrapDoorBlock
                    || framed(world, pos, Direction.UP)) return true;
        }
        return false;
    }

    static RoomEnvelope find(ServerLevel world, BlockPos start) {
        var first = loaded(world, start);
        if (first == null || !permeable(world, start, first) || !covered(world, start)) return null;
        var pending = new ArrayDeque<BlockPos>();
        var cells = new HashSet<BlockPos>();
        var openings = new ArrayList<Opening>();
        var gauges = new ArrayList<BlockPos>();
        var crops = new ArrayList<BlockPos>();
        int glass = 0, exposed = 0;
        pending.add(start.immutable());
        cells.add(start.immutable());
        BlockPos origin = start.immutable();
        int fires = 0, walls = 0;
        int minX = start.getX(), maxX = minX, minY = start.getY(), maxY = minY, minZ = start.getZ(), maxZ = minZ;
        while (!pending.isEmpty()) {
            var pos = pending.removeFirst();
            if (pos.compareTo(origin) < 0) origin = pos;
            minX = Math.min(minX, pos.getX());
            maxX = Math.max(maxX, pos.getX());
            minY = Math.min(minY, pos.getY());
            maxY = Math.max(maxY, pos.getY());
            minZ = Math.min(minZ, pos.getZ());
            maxZ = Math.max(maxZ, pos.getZ());
            if (maxX - minX >= MAX_WIDTH || maxZ - minZ >= MAX_WIDTH || maxY - minY >= MAX_HEIGHT) return null;
            var here = loaded(world, pos);
            if (here.getBlock() instanceof CampfireBlock && here.getValue(BlockStateProperties.LIT)) fires++;
            if (Greenhouse.crop(here)) crops.add(pos);
            for (var side : SIDES) {
                var next = pos.relative(side);
                if (cells.contains(next)) continue;
                var state = loaded(world, next);
                if (state == null) return null;
                var block = state.getBlock();
                boolean hatch = block instanceof TrapDoorBlock;
                boolean gate = block instanceof DoorBlock || block instanceof FenceGateBlock;
                boolean catcher = block instanceof WindCatcherBlock;
                if (block instanceof RoomGaugeBlock && state.getValue(RoomGaugeBlock.FACING) == side) {
                    gauges.add(next);
                }
                if (gate || hatch || catcher) {
                    boolean aligned = gate ? state.getValue(BlockStateProperties.HORIZONTAL_FACING).getAxis() == side.getAxis()
                            : side == Direction.UP;
                    Direction hood = catcher ? state.getValue(WindCatcherBlock.FACING) : null;
                    if (aligned && (catcher ? air(world, next.relative(hood)) : state.getValue(BlockStateProperties.OPEN))
                            && state.getFluidState().isEmpty() && outdoors(world, next, side)) {
                        openings.add(new Opening(next, side, hood));
                    } else walls++;
                } else if (!permeable(world, next, state)) {
                    walls++;
                    if (side == Direction.UP && Greenhouse.glass(state)) {
                        glass++;
                        if (Greenhouse.exposed(world, next)) exposed++;
                    }
                } else if (side != Direction.DOWN && state.isAir() && framed(world, next, side) && outdoors(world, next, side)) {
                    openings.add(new Opening(next, side, null));
                } else {
                    cells.add(next);
                    pending.add(next);
                }
                if (cells.size() > MAX_VOLUME || openings.size() > MAX_OPENINGS) return null;
            }
        }
        if (cells.size() < 8 || minX == maxX || minZ == maxZ || minY == maxY || walls < 12) return null;
        return new RoomEnvelope(cells, walls, fires, openings, gauges, origin, glass, exposed, crops);
    }
}
