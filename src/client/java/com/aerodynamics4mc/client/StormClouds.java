package com.aerodynamics4mc.client;

import com.aerodynamics4mc.network.packet.AeroLocalWeatherPacket;
import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.blaze3d.vertex.VertexConsumer;
import net.minecraft.client.Minecraft;
import net.minecraft.client.multiplayer.ClientLevel;
import net.minecraft.client.renderer.MultiBufferSource;
import net.minecraft.core.BlockPos;
import net.minecraft.util.Mth;
import net.minecraft.world.level.levelgen.Heightmap;
import net.minecraft.world.phys.Vec3;

/** Two scales of block relief below the high vanilla clouds. The water
 * footprint is sampled in world space. Only the relief travels with the air. */
final class StormClouds {
    private static final int SKY = 0x00f00000;
    private final CloudFunnel funnel = new CloudFunnel();
    private final Deck bank = new Deck(16, 15, false);
    private final Deck shelf = new Deck(10, 18, true);
    private double ground = Double.NaN;
    private Vec3 velocity = Vec3.ZERO;
    private Vec3 previousEye;

    void clear() {
        funnel.clear();
        bank.clear();
        shelf.clear();
        previousEye = null;
        ground = Double.NaN;
        velocity = Vec3.ZERO;
    }

    void tick(ClientLevel level, ClientWindEnvironment environment, ClientWindEnvironment.Listener listener,
              ClientLocalWeatherData weather) {
        Vec3 eye = listener.position();
        BlockPos pos = BlockPos.containing(eye);
        if (weather.downpour(level) != null || weather.activePacket(level) == null
                || weather.stormVisualOverrideIntensity(level) > 0 || !level.isLoaded(pos)) {
            clear();
            return;
        }
        if (previousEye != null && eye.distanceToSqr(previousEye) > 64 * 64) clear();
        previousEye = eye;
        funnel.tick(level, environment, weather, eye);
        velocity = velocity.lerp(listener.outdoorWind(), 0.08);
        bank.move(velocity, 0.55);
        shelf.move(velocity, 1);
        if (level.getGameTime() % 4 != 0 && Double.isFinite(ground)) return;
        int height = level.getHeight(Heightmap.Types.MOTION_BLOCKING, pos.getX(), pos.getZ());
        if (!Double.isFinite(ground)) ground = height;
        ground += Mth.clamp((height - ground) * 0.04, -0.35, 0.35);
        int range = WeatherView.horizon(Minecraft.getInstance().options.getEffectiveRenderDistance());
        bank.update(level, weather, eye, ground, range);
        shelf.update(level, weather, eye, ground, range);
    }

    double ceiling(Vec3 foot) {
        double low = shelf.bottomAt(foot);
        if (!Double.isFinite(low)) low = bank.bottomAt(foot);
        return Double.isFinite(low) ? Math.clamp(low - foot.y + 2, 8, 74) : 42;
    }

    void render(PoseStack.Pose pose, MultiBufferSource buffers, Vec3 camera, Vec3 look, float partial) {
        if (!bank.active && !shelf.active) return;
        var layer = WindMesh.layer("white_concrete", true);
        var out = buffers.getBuffer(layer);
        bank.render(pose, out, camera, look, partial);
        shelf.render(pose, out, camera, look, partial);
        funnel.render(pose, out, camera, partial, ground + 38);
        if (buffers instanceof MultiBufferSource.BufferSource source) source.endBatch(layer);
    }

    static float density(boolean lower, float cloud, float precipitation, double detail) {
        // Falling water can maintain the underside while suspended water is depleted.
        double supply = Math.min(1, cloud + (lower ? 0.82 : 0.64) * precipitation);
        double shape = supply * (1 + (lower ? 0.43 : 0.22) * detail);
        return lower ? WeatherView.ramp(0.61, 0.99, shape) : WeatherView.ramp(0.33, 0.85, shape);
    }

    private static final class Deck {
        final int step, side, half;
        final boolean lower;
        final float[] opacity, floor, top, light;
        int left, back, radius;
        boolean active;
        double shiftX, shiftZ, vx, vz;

        Deck(int step, int half, boolean lower) {
            this.step = step;
            this.half = half;
            this.side = 2 * half + 1;
            this.lower = lower;
            opacity = new float[side * side];
            floor = new float[side * side];
            top = new float[side * side];
            light = new float[side * side];
        }

        void clear() {
            active = false;
            shiftX = shiftZ = vx = vz = 0;
        }

        void move(Vec3 flow, double factor) {
            vx = flow.x * factor / 20;
            vz = flow.z * factor / 20;
            shiftX += vx;
            shiftZ += vz;
        }

        void update(ClientLevel level, ClientLocalWeatherData weather, Vec3 eye, double ground, int range) {
            radius = Math.min((half - 1) * step, Math.max(80, range + (lower ? 0 : 24)));
            left = Mth.floor((eye.x - shiftX) / step) - half;
            back = Mth.floor((eye.z - shiftZ) / step) - half;
            active = false;
            for (int ix = 0; ix < side; ix++) for (int iz = 0; iz < side; iz++) {
                int i = ix * side + iz;
                opacity[i] = 0;
                int x = left + ix, z = back + iz;
                int wx = Mth.floor(x * step + shiftX), wz = Mth.floor(z * step + shiftZ);
                double dx = wx - eye.x, dz = wz - eye.z;
                if (dx * dx + dz * dz > (radius + step) * (radius + step)) continue;
                float cloud = weather.skyAt(level, wx, wz, AeroLocalWeatherPacket.CH_CLOUD_WATER);
                float rain = weather.skyAt(level, wx, wz, AeroLocalWeatherPacket.CH_PRECIPITATION);
                if (cloud + rain < 0.24f) continue;
                double broad = WeatherView.relief(x * 0.23 + 7, z * 0.23 - 13);
                double fine = WeatherView.relief(x * 0.64 - 23, z * 0.64 + 2);
                double relief = 0.65 * broad + 0.35 * fine;
                float amount = density(lower, cloud, rain, relief);
                if (amount <= 0.01) continue;
                active = true;
                opacity[i] = amount;
                double depth = lower ? 3 + 8 * amount : 7 + 21 * amount;
                double base = lower ? 50 - 9 * amount - 6 * rain - 8 * relief
                        : 69 - 8 * amount - 4 * rain - 6 * relief;
                floor[i] = (float) (ground + Math.round(base));
                top[i] = (float) (floor[i] + depth + 2 * fine);
                light[i] = (float) (1.10 - 0.30 * amount - 0.20 * rain - 0.20 * relief + 0.04 * fine);
            }
        }

        double bottomAt(Vec3 foot) {
            if (!active) return Double.NaN;
            int x = Mth.floor((foot.x - shiftX) / step + 0.5) - left;
            int z = Mth.floor((foot.z - shiftZ) / step + 0.5) - back;
            if (x < 0 || z < 0 || x >= side || z >= side) return Double.NaN;
            int i = x * side + z;
            return opacity[i] > 0.28 ? floor[i] : Double.NaN;
        }

        void render(PoseStack.Pose pose, VertexConsumer out, Vec3 camera, Vec3 look, float partial) {
            if (!active) return;
            double x0 = left * step + shiftX + vx * partial - camera.x - step * 0.5;
            double z0 = back * step + shiftZ + vz * partial - camera.z - step * 0.5;
            for (int ix = 1; ix < side - 1; ix++) for (int iz = 1; iz < side - 1; iz++) {
                int i = ix * side + iz;
                if (opacity[i] <= 0) continue;
                double x = x0 + ix * step, z = z0 + iz * step;
                double y = floor[i] - camera.y, high = top[i] - camera.y;
                if (!WeatherView.facesCamera(look, x + step * 0.5, z + step * 0.5, y, high, step * 0.72)) continue;
                double dist = Math.hypot(x + step * 0.5, z + step * 0.5);
                double fade = 1 - WeatherView.ramp(radius * 0.68, radius, dist);
                // Fade locally on entering a cloud in flight. Keep distant banks in view.
                fade *= WeatherView.ramp(1, 15, Math.max(dist - step, Math.max(y, -high)));
                int alpha = (int) (fade * opacity[i] * (lower ? 228 : 246));
                if (alpha < 4) continue;
                double brightness = light[i];
                if (y > 0 || high < 0) {
                    double h = y > 0 ? y : high;
                    int tint = y > 0 ? (lower ? 0x8499b3 : 0xabbcd1) : 0xe7eef5;
                    int color = alpha << 24 | (WindMesh.shade(tint, y > 0 ? brightness : 1) & 0xffffff);
                    Vec3 a = new Vec3(x, h, z);
                    WindMesh.quad(pose, out, SKY, color, a, a.add(step, 0, 0), a.add(step, 0, step), a.add(0, 0, step));
                }
                if (x > 0 || x + step < 0) {
                    wall(pose, out, camera.y, i, x > 0 ? i - side : i + side, alpha,
                            x > 0 ? x : x + step, z, 0, step);
                }
                if (z > 0 || z + step < 0) {
                    wall(pose, out, camera.y, i, z > 0 ? i - 1 : i + 1, alpha,
                            x, z > 0 ? z : z + step, step, 0);
                }
            }
        }

        private void wall(PoseStack.Pose pose, VertexConsumer out, double eye, int i, int neighbour,
                          int alpha, double x, double z, int dx, int dz) {
            double bottom = floor[i], end = top[i];
            if (opacity[neighbour] > 0.14) {
                if (eye < bottom) end = Math.min(end, floor[neighbour]);
                else if (eye > end) bottom = Math.max(bottom, top[neighbour]);
                else if (eye >= floor[neighbour] && eye <= top[neighbour]) return;
            }
            if (end <= bottom) return;
            double relief = WeatherView.ramp(0, 9, end - bottom);
            double gain = light[i] * (dx == 0 ? 0.97 : 1.04);
            int baseTint = lower ? 0x879cb7 : 0xaec0d5;
            int low = alpha << 24 | (WindMesh.shade(baseTint, gain) & 0xffffff);
            int high = alpha << 24 | (WindMesh.shade(baseTint, gain + 0.06 + 0.30 * relief) & 0xffffff);
            Vec3 a = new Vec3(x, bottom - eye, z), b = a.add(dx, 0, dz);
            WindMesh.vertex(pose, out, SKY, low, a, 0, 1);
            WindMesh.vertex(pose, out, SKY, low, b, 1, 1);
            WindMesh.vertex(pose, out, SKY, high, b.add(0, end - bottom, 0), 1, 0);
            WindMesh.vertex(pose, out, SKY, high, a.add(0, end - bottom, 0), 0, 0);
        }
    }
}
