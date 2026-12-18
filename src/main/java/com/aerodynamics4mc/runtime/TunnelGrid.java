package com.aerodynamics4mc.runtime;

import java.util.Arrays;

/** Local X points downstream, Y up and Z to the right of the wind. */
public final class TunnelGrid {
    public final int scale;
    public final String direction;
    public final byte[] solid = new byte[TunnelWorker.CELLS];
    private final int width, height, depth;

    public TunnelGrid(int width, int height, int depth, String direction) {
        int largest = Math.max(width, Math.max(height, depth));
        if (Math.min(width, Math.min(height, depth)) < 1 || largest > 32) {
            throw new IllegalArgumentException("Select up to 32 blocks on each axis");
        }
        this.scale = Math.min(4, 32 / largest);
        this.direction = direction;
        this.width = width * scale;
        this.height = height * scale;
        this.depth = depth * scale;
    }

    /** Collision boxes are relative to the minimum corner of the selection. */
    public void fill(double x0, double y0, double z0, double x1, double y1, double z1) {
        int a = Math.max(0, (int)Math.floor(x0 * scale)), b = Math.min(width, (int)Math.ceil(x1 * scale));
        int c = Math.max(0, (int)Math.floor(y0 * scale)), d = Math.min(height, (int)Math.ceil(y1 * scale));
        int e = Math.max(0, (int)Math.floor(z0 * scale)), f = Math.min(depth, (int)Math.ceil(z1 * scale));
        if (a >= b || c >= d || e >= f) return;
        switch (direction) {
            case "east" -> box(a, b, c, d, e, f, width, depth);
            case "west" -> box(width-b, width-a, c, d, depth-f, depth-e, width, depth);
            case "south" -> box(e, f, c, d, width-b, width-a, depth, width);
            case "north" -> box(depth-f, depth-e, c, d, a, b, depth, width);
            default -> throw new IllegalArgumentException("Unknown wind direction");
        }
    }

    private void box(int x0, int x1, int y0, int y1, int z0, int z1, int length, int span) {
        int ox = (TunnelWorker.NX / 2 - length) / 2;
        int oy = (TunnelWorker.NY - height) / 2, oz = (TunnelWorker.NZ - span) / 2;
        for (int x = x0; x < x1; x++) {
            for (int y = y0; y < y1; y++) {
                int p = ((x + ox) * TunnelWorker.NY + y + oy) * TunnelWorker.NZ + oz;
                Arrays.fill(solid, p + z0, p + z1, (byte)1);
            }
        }
    }

    public boolean isEmpty() {
        for (byte value : solid) if (value != 0) return false;
        return true;
    }
}
