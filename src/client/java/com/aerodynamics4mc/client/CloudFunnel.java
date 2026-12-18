package com.aerodynamics4mc.client;

import com.aerodynamics4mc.api.SamplePolicy;
import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.blaze3d.vertex.VertexConsumer;
import net.minecraft.client.multiplayer.ClientLevel;
import net.minecraft.core.BlockPos;
import net.minecraft.util.Mth;
import net.minecraft.world.level.levelgen.Heightmap;
import net.minecraft.world.phys.Vec3;

/** Condensation beneath a rotating updraft. The coarse grid cannot diagnose a touchdown. */
final class CloudFunnel {
    private Vec3 centre;
    private double target, spin, angle;
    private int observations;

    void clear() {
        centre = null;
        spin = target = angle = observations = 0;
    }

    // Remove translation by differencing opposite points. Require circulation
    // on both axes so a fast straight front or a single shear line cannot qualify.
    static double circulation(Vec3 east, Vec3 west, Vec3 south, Vec3 north) {
        double acrossX = (east.z - west.z) / 2;
        double acrossZ = (north.x - south.x) / 2;
        double inflow = (west.x - east.x + north.z - south.z) / 4;
        double lift = (east.y + west.y + south.y + north.y) / 4;
        if (acrossX * acrossZ <= 0 || inflow < 0.35 || lift < 0.25) return 0;
        double speed = Math.min(Math.abs(acrossX), Math.abs(acrossZ));
        return speed >= 2 ? Math.copySign(Math.min(8, speed), acrossX) : 0;
    }

    void tick(ClientLevel level, ClientWindEnvironment environment, ClientLocalWeatherData weather, Vec3 eye) {
        spin = Mth.lerp(0.055, spin, target);
        angle += spin * 0.016;
        if (level.getGameTime() % 20 != 0) return;
        var packet = weather.activePacket(level);
        if (packet == null) {
            clear();
            return;
        }
        int size = Math.max(32, packet.getCellSizeBlocks());
        int cx = Math.floorDiv(Mth.floor(eye.x), size), cz = Math.floorDiv(Mth.floor(eye.z), size);
        Vec3 best = null;
        double strongest = 0;
        for (int ix = -1; ix <= 1; ix++) for (int iz = -1; iz <= 1; iz++) {
            int x = (cx + ix) * size + size / 2, z = (cz + iz) * size + size / 2;
            if (Math.hypot(eye.x - x, eye.z - z) > 84 || weather.cloudAt(level, x, z) < 0.8f) continue;
            var pos = new BlockPos(x, Mth.floor(eye.y), z);
            if (!level.isLoaded(pos) || weather.rainAt(level, pos) < 0.55f) continue;
            int y = level.getHeight(Heightmap.Types.MOTION_BLOCKING, x, z);
            Vec3 probe = new Vec3(x, y + 10, z);
            double s = circulation(flow(level, environment, probe.add(32, 0, 0)),
                    flow(level, environment, probe.add(-32, 0, 0)),
                    flow(level, environment, probe.add(0, 0, 32)),
                    flow(level, environment, probe.add(0, 0, -32)));
            if (Math.abs(s) > Math.abs(strongest)) {
                strongest = s;
                best = new Vec3(x, y, z);
            }
        }
        if (best == null || centre == null || centre.distanceToSqr(best) > 16 || strongest * target < 0) {
            target = 0;
            observations = 0;
            if (Math.abs(spin) > 0.05) return;
            centre = best;
        }
        if (best != null && ++observations >= 4) target = strongest;
    }

    private static Vec3 flow(ClientLevel level, ClientWindEnvironment environment, Vec3 pos) {
        return environment.outdoorFlow(level, pos, SamplePolicy.SERVER_COARSE_ONLY).velocity();
    }

    void render(PoseStack.Pose pose, VertexConsumer out, Vec3 camera, float partial, double ceiling) {
        if (centre == null || Math.abs(spin) < 0.1) return;
        Vec3 origin = centre.subtract(camera);
        double strength = Math.min(1, Math.abs(spin) / 5);
        double height = ceiling - centre.y;
        if (height < 8 || origin.horizontalDistance() < 4) return;
        // Discontinuous rising wisps reveal the measured sense of rotation.
        for (int i = 0; i < 80; i++) {
            double t = (i + 0.5) / 80;
            double radius = 0.8 + 6 * t * t;
            double phase = angle + partial * spin * 0.016 + i * 2.4;
            double y = height * (1 - (0.42 + strength * 0.38) * (1 - t));
            Vec3 p = origin.add(radius * Math.cos(phase), y, radius * Math.sin(phase));
            Vec3 u = new Vec3(-Math.sin(phase), 0, Math.cos(phase)).scale(0.5 + radius * 0.5);
            Vec3 v = new Vec3(0, 0.75 + t, 0);
            int alpha = (int) (strength * Math.min(1, 6 * t) * 94);
            WindMesh.quad(pose, out, 0x00f00000, alpha << 24 | 0x657489,
                    p.subtract(u), p.add(u), p.add(u).add(v), p.subtract(u).add(v));
        }
    }
}
