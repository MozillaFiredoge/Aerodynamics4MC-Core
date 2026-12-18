package com.aerodynamics4mc.runtime;

import java.io.IOException;
import java.nio.ByteBuffer;
import java.nio.ByteOrder;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.Arrays;
import java.util.zip.GZIPInputStream;

public final class OfflineTunnelTest {
    private static void check(boolean condition) {
        if (!condition) throw new AssertionError();
    }

    private static TunnelGrid wall(boolean open) {
        TunnelGrid grid = new TunnelGrid(1, 6, 8, "east");
        grid.fill(0, 0, 0, 1, 6, 3);
        grid.fill(0, 0, 5, 1, 6, 8);
        grid.fill(0, 0, 3, 1, 2, 5);
        grid.fill(0, 4, 3, 1, 6, 5);
        if (!open) grid.fill(0, 2, 3, 1, 4, 5);
        return grid;
    }

    private static void testGrid() {
        TunnelGrid closed = wall(false);
        for (String direction : new String[]{"east", "west", "north", "south"}) {
            boolean flip = direction.equals("north") || direction.equals("south");
            TunnelGrid grid = new TunnelGrid(flip ? 8 : 1, 6, flip ? 1 : 8, direction);
            check(grid.isEmpty());
            grid.fill(0, 0, 0, flip ? 8 : 1, 6, flip ? 1 : 8);
            check(Arrays.equals(grid.solid, closed.solid));
        }
        check(!Arrays.equals(closed.solid, wall(true).solid));
        // The same half-height corner, upstream and to the left of the wind.
        byte[] expectedCorner = new byte[TunnelWorker.CELLS];
        for (int x = 28; x < 32; x++) for (int y = 30; y < 32; y++) {
            int start = (x * 64 + y) * 64 + 28;
            Arrays.fill(expectedCorner, start, start + 4, (byte) 1);
        }
        for (String direction : new String[]{"east", "west", "north", "south"}) {
            TunnelGrid grid = new TunnelGrid(2, 1, 2, direction);
            int x = direction.equals("west") || direction.equals("south") ? 1 : 0;
            int z = direction.equals("west") || direction.equals("north") ? 1 : 0;
            grid.fill(x, 0, z, x + 1, 0.5, z + 1);
            check(Arrays.equals(grid.solid, expectedCorner));
        }
        check(new TunnelGrid(1, 32, 2, "east").scale == 1);
        try {
            new TunnelGrid(33, 1, 1, "east");
            throw new AssertionError("oversized grid accepted");
        } catch (IllegalArgumentException expected) { }
    }

    private static void testPacking() throws IOException {
        byte[] mask = new byte[TunnelWorker.CELLS];
        mask[1] = 1;
        float[] v = new float[TunnelWorker.CELLS * 4];
        v[0] = -TunnelWorker.LATTICE_SPEED;
        v[1] = TunnelWorker.LATTICE_SPEED / 2;
        ByteBuffer packed = ByteBuffer.allocate(TunnelWorker.CELLS * 6).order(ByteOrder.LITTLE_ENDIAN);
        TunnelWorker.pack(mask, v, packed);
        check(packed.getShort(0) == -TunnelWorker.PRECISION);
        check(packed.getShort(2) == TunnelWorker.PRECISION / 2);
        check(packed.getShort(6) == Short.MIN_VALUE && packed.getInt(8) == 0);
        for (float invalid : new float[]{Float.NaN, Float.POSITIVE_INFINITY, 0.3f}) {
            v[0] = invalid;
            try {
                TunnelWorker.pack(mask, v, packed);
                throw new AssertionError("invalid velocity accepted");
            } catch (IOException expected) { }
        }
    }

    private static double probe(TunnelExperiment.Result run) throws IOException {
        try (var in = new GZIPInputStream(Files.newInputStream(run.directory().resolve("flow.gz")), 65536)) {
            int bytes = TunnelWorker.CELLS * 6;
            in.skipNBytes((long)(TunnelWorker.FRAMES - 1) * bytes);
            ByteBuffer f = ByteBuffer.wrap(in.readNBytes(bytes)).order(ByteOrder.LITTLE_ENDIAN);
            check(f.capacity() == bytes && in.read() < 0);
            int row = (32 * 64 + 32) * 64;
            check(f.getShort((row + 20) * 6) == Short.MIN_VALUE);
            for (int i = 0; i < 64 * 64; i++) {
                check(Math.abs(f.getShort(6 * i) - TunnelWorker.PRECISION) <= 1);
            }
            return f.getShort(((38 * 64 + 32) * 64 + 32) * 6) * 10.0 / TunnelWorker.PRECISION;
        }
    }

    public static void main(String[] args) throws Exception {
        testGrid();
        testPacking();
        System.out.println("WIND_LAB_PASS orientation, half blocks, velocity encoding, stability checks");
        if (args.length == 0) return;
        Path root = Path.of(args[0]);
        TunnelExperiment.Result a = null;
        for (boolean open : new boolean[]{false, true}) {
            TunnelGrid grid = wall(open);
            var run = TunnelExperiment.run(root, grid.solid, grid.scale, grid.direction, a, i -> {});
            System.out.println(run.viewer() + " downstream vx=" + probe(run));
            check(Files.isRegularFile(run.viewer()));
            if (!open) a = run;
            else check(probe(run) > probe(a) + 1.0);
        }
    }
}
