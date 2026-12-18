package com.aerodynamics4mc.client;

import com.aerodynamics4mc.api.SamplePolicy;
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
    private static final int BUDGET = 88;
    private static final int FAR_STEP = 12, FAR_SIDE = 39, FAR_BUDGET = 84;
    private static final int SKY_LIGHT = 0x00f00000;
    private final Column[] columns = new Column[SIDE * SIDE];
    private final Column[] shafts = new Column[FAR_SIDE * FAR_SIDE];
    private int cursor, horizonCursor;
    private int range;
    private Vec3 wind = Vec3.ZERO;
    private boolean visible;

    private record Column(Vec3 foot, float amount, int seed, Vec3 slope) {}

    void clear() {
        if (visible) {
            Arrays.fill(columns, null);
            Arrays.fill(shafts, null);
        }
        visible = false;
    }

    void tick(Minecraft client, ClientWindEnvironment.Listener listener,
              ClientLocalWeatherData weather, ClientWindEnvironment environment) {
        ClientLevel level = client.level;
        if (weather.downpour(level) == null && weather.localRainLevel(level, level.getRainLevel(1)) < 0.055f
                && weather.rainFront(level, listener.position()).intensity() < 0.006f) {
            clear();
            return;
        }
        Vec3 eye = listener.position();
        wind = visible ? wind.lerp(listener.outdoorWind(), 0.14) : listener.outdoorWind();
        visible = true;
        range = WeatherView.horizon(client.options.getEffectiveRenderDistance());
        cursor = sample(level, weather, environment, eye, columns, cursor, SIDE, STEP, BUDGET, false);
        if (range > 60) {
            horizonCursor = sample(level, weather, environment, eye, shafts, horizonCursor,
                    FAR_SIDE, FAR_STEP, FAR_BUDGET, true);
        }
    }

    private int sample(ClientLevel level, ClientLocalWeatherData weather, ClientWindEnvironment environment,
                       Vec3 eye, Column[] cache, int index, int side, int step, int budget, boolean far) {
        int cx = Mth.floor(eye.x / step), cz = Mth.floor(eye.z / step);
        // A sliding world-aligned grid. Only visit already loaded columns, never fetch chunks to render rain.
        for (int i = 0; i < budget; i++) {
            index = (index + 197) % cache.length;
            int gx = cx + index % side - side / 2, gz = cz + index / side - side / 2;
            int slot = Math.floorMod(gx, side) + side * Math.floorMod(gz, side);
            cache[slot] = null;
            int seed = (int) Mth.getSeed(gx, far ? 37 : 0, gz) & Integer.MAX_VALUE;
            int x = gx * step + seed % step, z = gz * step + (seed >> 5) % step;
            double distance = Math.hypot(x - eye.x, z - eye.z);
            if (distance > range || (far && distance < 46)) continue;
            if (!level.isLoaded(new BlockPos(x, Mth.floor(eye.y), z))) continue;
            int y = level.getHeight(Heightmap.Types.MOTION_BLOCKING, x, z);
            if (!far && (y - eye.y > 52 || eye.y - y > 70)) continue;
            float amount = weather.rainAt(level, new BlockPos(x, y, z));
            if (amount <= (far ? 0.006f : 0.055f)) continue;
            Vec3 foot = new Vec3(x + 0.5, y, z + 0.5);
            Vec3 flow = environment.outdoorFlow(level, foot.add(0, 5, 0), SamplePolicy.SERVER_COARSE_ONLY).velocity();
            // Beyond the coarse wind footprint, taper toward the local drift.
            double blend = WeatherView.ramp(96, 128, distance);
            Vec3 slope = new Vec3(Math.clamp(-Mth.lerp(blend, flow.x, wind.x) * 0.022, -0.4, 0.4), 1,
                    Math.clamp(-Mth.lerp(blend, flow.z, wind.z) * 0.022, -0.4, 0.4));
            cache[slot] = new Column(foot, amount, seed, slope);
        }
        return index;
    }

    void render(PoseStack.Pose pose, MultiBufferSource buffers, Vec3 camera, Vec3 look, double time, StormClouds clouds) {
        if (!visible) return;
        var layer = WindMesh.layer("white_wool", true);
        VertexConsumer out = buffers.getBuffer(layer);
        if (range > 60) for (Column column : shafts) {
            if (column != null) shaft(pose, out, camera, look, time, clouds, column);
        }
        for (Column column : columns) {
            if (column == null) continue;
            Vec3 base = column.foot.subtract(camera);
            if (!WeatherView.facesCamera(look, base.x, base.z, base.y, base.y + 74, 6 + 74 * column.slope.horizontalDistance())) continue;
            double distance = base.horizontalDistance();
            if (distance < 10 || distance > Math.min(range, 80)) continue;
            Vec3 slope = column.slope;
            double fade = Math.min(1, Math.min((distance - 10) / 12, (80 - distance) / 17));
            int seed = column.seed;
            double phase = (seed & 255) * 0.02455;
            double strength = fade * column.amount * (0.83 + 0.17 * Math.sin(phase + time * 0.034));
            Vec3 right = new Vec3(-base.z / distance, 0, base.x / distance);
            Vec3 edge = right.scale(2.9 + (seed >> 12 & 7) * 0.13);
            Vec3 mid = base.add(slope.scale(3.5 + 1.5 * Math.sin(phase)));
            Vec3 top = base.add(slope.scale(clouds.ceiling(column.foot)));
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

    static double farStrength(double distance, double range, float amount) {
        return WeatherView.ramp(46, 80, distance) * (1 - WeatherView.ramp(range * 0.78, range, distance))
                * Math.sqrt(Math.max(0, amount - 0.006));
    }

    // Taper the edges of each shaft into its neighbours. The low spray is
    // bright, the column above it is in the shadow of the lower cloud deck.
    private void shaft(PoseStack.Pose pose, VertexConsumer out, Vec3 camera, Vec3 look, double time, StormClouds clouds,
                       Column column) {
        Vec3 base = column.foot.subtract(camera);
        double distance = base.horizontalDistance();
        if (!WeatherView.facesCamera(look, base.x, base.z, base.y, base.y + 74, 12 + 74 * column.slope.horizontalDistance())) return;
        double strength = farStrength(distance, range, column.amount);
        if (strength < 0.025) return;
        int seed = column.seed;
        double height = clouds.ceiling(column.foot);
        Vec3 top = base.add(column.slope.scale(height));
        Vec3 spray = base.add(column.slope.scale(height * 0.19));
        Vec3 right = new Vec3(-base.z / distance, 0, base.x / distance);
        Vec3 edge = right.scale(7 + (seed >> 10 & 7) * 0.65);
        double veil = strength * (0.87 + 0.13 * Math.sin(time * 0.041 + seed % 128));
        int ground = (int) (veil * 25) << 24 | 0xd5e5ec;
        int middle = (int) (veil * 44) << 24 | 0xb6ccdf;
        int high = (int) (veil * 52) << 24 | 0x536782;
        feather(pose, out, base, spray, edge, ground, middle);
        feather(pose, out, spray, top, edge, middle, high);
        double streak = (time * 0.021 + seed * 0.00025) % 1;
        Vec3 trail = base.add(column.slope.scale((1 - streak) * height * 0.62));
        int tint = (int) (strength * Math.sin(Math.PI * streak) * 42) << 24 | 0xd2e4ee;
        stripe(pose, out, trail, trail.add(column.slope.scale(height * 0.33)),
                right.scale(distance * 0.0045), tint, 0x9eafcc);
    }

    private static void feather(PoseStack.Pose pose, VertexConsumer out, Vec3 a, Vec3 b, Vec3 edge, int low, int high) {
        for (int sign = -1; sign <= 1; sign += 2) {
            Vec3 side = edge.scale(sign);
            WindMesh.vertex(pose, out, SKY_LIGHT, high, b, 0, 0);
            WindMesh.vertex(pose, out, SKY_LIGHT, low, a, 0, 1);
            WindMesh.vertex(pose, out, SKY_LIGHT, low & 0xffffff, a.add(side), 1, 1);
            WindMesh.vertex(pose, out, SKY_LIGHT, high & 0xffffff, b.add(side), 1, 0);
        }
    }

    private static void stripe(PoseStack.Pose pose, VertexConsumer out, Vec3 a, Vec3 b, Vec3 edge, int low, int high) {
        WindMesh.vertex(pose, out, SKY_LIGHT, high, b.subtract(edge), 0, 0);
        WindMesh.vertex(pose, out, SKY_LIGHT, low, a.subtract(edge), 0, 1);
        WindMesh.vertex(pose, out, SKY_LIGHT, low, a.add(edge), 1, 1);
        WindMesh.vertex(pose, out, SKY_LIGHT, high, b.add(edge), 1, 0);
    }
}
