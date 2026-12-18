package com.aerodynamics4mc.runtime;

import com.aerodynamics4mc.block.ModBlocks;
import com.aerodynamics4mc.block.RoomClimate;
import com.aerodynamics4mc.block.RoomGaugeBlock;
import com.aerodynamics4mc.block.RoomGaugeBlockEntity;
import com.sun.management.ThreadMXBean;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.state.properties.BlockStateProperties;

import java.lang.management.ManagementFactory;
import java.util.Arrays;
import java.util.Locale;

/** Opt-in timings for the room callbacks on an isolated 1.21.1 server. No fixed hardware thresholds. */
public final class RoomCostBenchmark {
    private record Site(BlockPos fire, BlockPos dial) {}

    private static Site cabin(ServerLevel level, BlockPos p, int openings) {
        for (int x = -3; x <= 3; x++) for (int z = -3; z <= 3; z++) for (int y = -1; y <= 4; y++) {
            if (Math.abs(x) == 3 || Math.abs(z) == 3 || y == -1 || y == 4) {
                level.setBlock(p.offset(x, y, z), Blocks.SPRUCE_PLANKS.defaultBlockState(), 2);
            }
        }
        level.setBlock(p, Blocks.CAMPFIRE.defaultBlockState(), 2);
        var face = p.south(3).above(2);
        level.setBlock(face, ModBlocks.ROOM_GAUGE_BLOCK.get().defaultBlockState()
                .setValue(RoomGaugeBlock.FACING, Direction.SOUTH), 2);
        if (openings != 0) {
            var gate = Blocks.OAK_FENCE_GATE.defaultBlockState().setValue(BlockStateProperties.OPEN, true);
            var hatch = Blocks.OAK_TRAPDOOR.defaultBlockState().setValue(BlockStateProperties.OPEN, true);
            for (int x : new int[]{-1, 1}) {
                level.setBlock(face.east(x).below(), gate, 2);
                if (openings == 1) level.setBlock(p.north(3).above().east(x), gate, 2);
                else level.setBlock(p.above(4).east(x), hatch, 2);
            }
        }
        var room = RoomClimate.measure(level, p);
        if (room == null || room.volume() != 100 || room.vents().size() != (openings == 0 ? 0 : 4)) {
            throw new AssertionError("Bad cabin at " + p);
        }
        return new Site(p, face);
    }

    private static void time(ServerLevel level, String name, Site[] sites, int n) {
        var clock = level.getServer().getWorldData().overworldData();
        var type = ModBlocks.ROOM_GAUGE_BLOCK_ENTITY.get();
        var heap = (ThreadMXBean) ManagementFactory.getThreadMXBean();
        long[] nanos = new long[n];
        long initial = 0;
        for (int i = -400; i < n; i++) {
            clock.setGameTime(level.getGameTime() + 1);
            if (i == 0) initial = heap.getCurrentThreadAllocatedBytes();
            long start = System.nanoTime();
            for (var site : sites) {
                RoomClimate.tick(level, site.fire);
                var dial = site.dial;
                if (dial != null) RoomGaugeBlockEntity.tick(level, dial, level.getBlockState(dial), type.getBlockEntity(level, dial));
            }
            if (i >= 0) nanos[i] = System.nanoTime() - start;
        }
        long bytes = heap.getCurrentThreadAllocatedBytes() - initial;
        Arrays.sort(nanos);
        System.out.printf(Locale.ROOT, "COST tick %s n=%d avg_US=%.3f p95_US=%.3f allocated_Bytes=%.0f%n",
                name, n, Arrays.stream(nanos).average().orElseThrow() / 1e3, nanos[n * 95 / 100] / 1e3, bytes / (double) n);
    }

    public static void run(ServerLevel level) {
        var center = WindTunnelRuntimeTest.fixture(level, 8, 120, 8);
        var grid = WindLineRuntimeTest.grid();
        var previous = AeroServerRuntime.mesoscaleMetGrids.put(level.dimension(), grid);
        var clock = level.getServer().getWorldData().overworldData();
        long initial = level.getGameTime();
        try {
            WindLineRuntimeTest.wind(level, center, grid, -2f);
            var cabins = new Site[100];
            var aligned = new Site[100];
            var outdoor = new Site[100];
            var shed = new Site[100];
            // Only the fixture loads chunks. Room detection must never request its own tickets.
            for (int x = -6; x <= 6; x++) for (int z = -5; z <= 12; z++) {
                level.getChunk((center.getX() >> 4) + x, (center.getZ() >> 4) + z);
            }
            var roof = center.east(75);
            for (int x = -20; x <= 20; x++) for (int z = -20; z <= 20; z++) {
                level.setBlock(roof.offset(x, 4, z), Blocks.SPRUCE_PLANKS.defaultBlockState(), 2);
                level.setBlock(roof.offset(x, -1, z), Blocks.SPRUCE_PLANKS.defaultBlockState(), 2);
            }
            for (int i = 0; i < 100; i++) {
                int x = i % 10 - 5, z = i / 10 - 5;
                cabins[i] = cabin(level, center.offset(11 * x, 0, 11 * z), Math.min(i, 2));
                aligned[i] = cabin(level, center.offset(10 * x, 0, 10 * z + 125), 2);
                outdoor[i] = new Site(center.offset(2 * x, 0, 2 * z - 68), null);
                shed[i] = new Site(roof.offset(x, 0, z), null);
                level.setBlock(outdoor[i].fire.below(), Blocks.SPRUCE_PLANKS.defaultBlockState(), 2);
                level.setBlock(outdoor[i].fire, Blocks.CAMPFIRE.defaultBlockState(), 2);
                level.setBlock(shed[i].fire, Blocks.CAMPFIRE.defaultBlockState(), 2);
            }
            for (int pass = 0; pass < 2; pass++) {
                time(level, "outdoor100", outdoor, 2000);
                time(level, "cabins3", Arrays.copyOf(cabins, 3), 3000);
                time(level, "cabins100", cabins, 1000);
                time(level, "aligned100", aligned, 1000);
                time(level, "shed100", shed, 800);
            }
        } finally {
            clock.setGameTime(initial);
            if (previous == null) AeroServerRuntime.mesoscaleMetGrids.remove(level.dimension());
            else AeroServerRuntime.mesoscaleMetGrids.put(level.dimension(), previous);
            grid.close();
        }
    }
}
