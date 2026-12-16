package com.aerodynamics4mc.client;

import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.blaze3d.vertex.VertexConsumer;
import net.minecraft.client.Minecraft;
import net.minecraft.client.multiplayer.ClientLevel;
import net.minecraft.client.renderer.MultiBufferSource;
import net.minecraft.core.BlockPos;
import net.minecraft.util.Mth;
import net.minecraft.world.phys.Vec3;
import net.minecraft.world.level.levelgen.Heightmap;

import java.util.Arrays;

/** Wind-swept spray and falling streaks beyond vanilla's short precipitation radius. */
final class RainCurtain {
    private static final int STEP = 5;
    private static final int SIDE = 33;
    private static final int BUDGET = 110;
    private static final int SKY_LIGHT = 0x00f00000;
    private final Column[] columns = new Column[SIDE * SIDE];
    private int cursor;
    private Vec3 wind = Vec3.ZERO;
    private boolean visible;

    private record Column(Vec3 foot, float amount, int seed) {}

    void clear() {
        if (visible) Arrays.fill(columns, null);
        visible = false;
    }

    void tick(Minecraft client, ClientWindEnvironment.Listener listener, ClientLocalWeatherData weather) {
        ClientLevel level = client.level;
        if (weather.downpour(level) == null && weather.localRainLevel(level, level.getRainLevel(1)) < 0.1f) {
            clear();
            return;
        }
        Vec3 eye = listener.position();
        wind = visible ? wind.lerp(listener.outdoorWind(), 0.14) : listener.outdoorWind();
        visible = true;
        int cx = Mth.floor(eye.x / STEP), cz = Mth.floor(eye.z / STEP);
        // A sliding world-aligned grid. Only visit already loaded columns, never fetch chunks to render rain.
        for (int i = 0; i < BUDGET; i++) {
            cursor = (cursor + 197) % columns.length;
            int gx = cx + cursor % SIDE - SIDE / 2, gz = cz + cursor / SIDE - SIDE / 2;
            int slot = Math.floorMod(gx, SIDE) + SIDE * Math.floorMod(gz, SIDE);
            columns[slot] = null;
            int seed = (int) Mth.getSeed(gx, 0, gz) & Integer.MAX_VALUE;
            int x = gx * STEP + seed % STEP, z = gz * STEP + (seed >> 5) % STEP;
            if (!level.isLoaded(new BlockPos(x, Mth.floor(eye.y), z))) continue;
            int y = level.getHeight(Heightmap.Types.MOTION_BLOCKING, x, z);
            if (y - eye.y > 52 || eye.y - y > 70) continue;
            float amount = weather.rainAt(level, new BlockPos(x, y, z));
            if (amount > 0.06f) columns[slot] = new Column(new Vec3(x + 0.5, y, z + 0.5), amount, seed);
        }
    }

    void render(PoseStack.Pose pose, MultiBufferSource buffers, Vec3 camera, double time) {
        if (!visible) return;
        var layer = WindMesh.layer("white_wool", true);
        VertexConsumer out = buffers.getBuffer(layer);
        Vec3 slope = new Vec3(Math.clamp(-wind.x * 0.015, -0.4, 0.4), 1,
                Math.clamp(-wind.z * 0.015, -0.4, 0.4));
        for (Column column : columns) {
            if (column == null) continue;
            Vec3 base = column.foot.subtract(camera);
            double distance = base.horizontalDistance();
            if (distance < 10 || distance > 80) continue;
            double fade = Math.min(1, Math.min((distance - 10) / 12, (80 - distance) / 17));
            int seed = column.seed;
            double phase = (seed & 255) * 0.02455;
            double strength = fade * column.amount * (0.83 + 0.17 * Math.sin(phase + time * 0.034));
            Vec3 right = new Vec3(-base.z / distance, 0, base.x / distance);
            Vec3 edge = right.scale(2.9 + (seed >> 12 & 7) * 0.13);
            Vec3 mid = base.add(slope.scale(3.5 + 1.5 * Math.sin(phase)));
            Vec3 top = base.add(slope.scale(25 + (seed >> 8 & 15)));
            // Relatively dense near the surface. Fade both edges so adjacent columns blend together.
            int veil = (int) (strength * 22) << 24 | 0xADC7DD;
            int fringe = (int) (strength * 9) << 24 | 0xADC7DD;
            stripe(pose, out, base, mid, edge, fringe, veil);
            stripe(pose, out, mid, top, edge, veil, 0xADC7DD);
            if (distance > 53) continue;
            Vec3 width = right.scale(0.012 + distance * 0.00052);
            for (int i = 0; i < 5; i++) {
                double cycle = (time * (0.037 + (seed >> 11 & 7) * 0.0015) + phase + i * 0.383) % 1;
                Vec3 end = base.add(right.scale(((seed >> (3 * i) & 31) - 15) * 0.14))
                        .add(slope.scale((1 - cycle) * 17));
                int alpha = (int) (strength * Math.min(1, cycle * 6) * 96);
                stripe(pose, out, end, end.add(slope.scale(1.1 + i * 0.18)), width, alpha << 24 | 0xBCD9F2, 0xBCD9F2);
            }
        }
        if (buffers instanceof MultiBufferSource.BufferSource source) source.endBatch(layer);
    }

    private static void stripe(PoseStack.Pose pose, VertexConsumer out, Vec3 a, Vec3 b, Vec3 edge, int low, int high) {
        WindMesh.vertex(pose, out, SKY_LIGHT, high, b.subtract(edge), 0, 0);
        WindMesh.vertex(pose, out, SKY_LIGHT, low, a.subtract(edge), 0, 1);
        WindMesh.vertex(pose, out, SKY_LIGHT, low, a.add(edge), 1, 1);
        WindMesh.vertex(pose, out, SKY_LIGHT, high, b.add(edge), 1, 0);
    }
}
