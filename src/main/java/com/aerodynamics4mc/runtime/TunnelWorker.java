package com.aerodynamics4mc.runtime;

import java.io.BufferedOutputStream;
import java.io.IOException;
import java.nio.ByteBuffer;
import java.nio.ByteOrder;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.zip.GZIPOutputStream;

/** No game dependencies. One process owns exactly one native grid. */
public final class TunnelWorker {
    public static final int NX = 128, NY = 64, NZ = 64, CELLS = NX * NY * NZ;
    public static final int FRAMES = 24, STEPS = 160, PRECISION = 128;
    public static final float SPEED = 10f, LATTICE_SPEED = 0.05f;

    private TunnelWorker() {}

    public static void main(String[] args) throws IOException {
        if (args.length != 1) throw new IllegalArgumentException("Expected cells per block");
        int scale = Integer.parseInt(args[0]);
        if (scale < 1 || scale > 4) throw new IllegalArgumentException("Invalid resolution");
        byte[] mask = Files.readAllBytes(Path.of("solid.bin"));
        if (mask.length != CELLS) throw new IOException("Invalid obstacle grid");
        float dx = 1f / scale;
        float dt = dx * LATTICE_SPEED / SPEED;
        NativeSimulationBridge bridge = new NativeSimulationBridge();
        if (!bridge.isLoaded()) throw new IllegalStateException(bridge.getLoadError());
        try (AerodynamicSolver solver = new AerodynamicSolver(bridge, NX, NY, NZ, dx, dt);
             GZIPOutputStream file = new GZIPOutputStream(
                     new BufferedOutputStream(Files.newOutputStream(Path.of("flow.gz"))), 65536)) {
            System.out.println(bridge.runtimeInfo());
            solver.enableOfflineMode();
            solver.setSolidMask(mask);
            float[] atlas = new float[solver.flowAtlasValueCount(1)];
            ByteBuffer packed = ByteBuffer.allocate(CELLS * 6).order(ByteOrder.LITTLE_ENDIAN);
            for (int i = 0; i < FRAMES; i++) {
                solver.advance(STEPS, SPEED, 0, 0);
                solver.extractFlowAtlas(1, atlas);
                pack(mask, atlas, packed);
                file.write(packed.array());
                System.out.println("frame " + (i + 1));
            }
        }
    }

    static void pack(byte[] mask, float[] atlas, ByteBuffer packed) throws IOException {
        packed.clear();
        for (int cell = 0; cell < CELLS; cell++) {
            int p = cell * 4;
            // The atlas is in lattice units. Store U/Uin, preserving all three
            // components. One reserved triplet marks the solid independently of speed.
            if (mask[cell] != 0) {
                packed.putShort(Short.MIN_VALUE).putInt(0);
                continue;
            }
            float x = atlas[p], y = atlas[p+1], z = atlas[p+2];
            float speed2 = x*x + y*y + z*z;
            if (!Float.isFinite(speed2) || !Float.isFinite(atlas[p+3]) || speed2 > 0.25f * 0.25f) {
                throw new IOException("Unstable field at cell " + cell);
            }
            packed.putShort((short) Math.round(x * (PRECISION / LATTICE_SPEED)));
            packed.putShort((short) Math.round(y * (PRECISION / LATTICE_SPEED)));
            packed.putShort((short) Math.round(z * (PRECISION / LATTICE_SPEED)));
        }
    }
}
