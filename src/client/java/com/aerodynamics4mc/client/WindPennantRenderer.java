package com.aerodynamics4mc.client;

import com.aerodynamics4mc.runtime.MovingAir;
import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.blaze3d.vertex.VertexConsumer;
import net.minecraft.client.Minecraft;
import net.minecraft.client.multiplayer.ClientLevel;
//? >=1.21.11 {
import net.minecraft.client.renderer.SubmitNodeCollector;
//?} else {
/*import net.minecraft.client.renderer.MultiBufferSource;
*///?}
import net.minecraft.core.BlockPos;
import net.minecraft.tags.BlockTags;
import net.minecraft.world.item.DyeColor;
import net.minecraft.world.level.block.entity.BannerPatternLayers;
import net.minecraft.world.level.block.entity.BannerPatterns;
import net.minecraft.world.phys.Vec3;

import java.util.HashMap;
import java.util.Map;

public final class WindPennantRenderer {
    private static final int MAX_VISIBLE = 128;
    private final Map<BlockPos, PennantMotion> flags = new HashMap<>();
    private final ClientWindEnvironment environment;
    private long cleanupTick;
    private ClientLevel level;

    WindPennantRenderer(ClientWindEnvironment environment) {
        this.environment = environment;
    }

    public void clear() {
        flags.clear();
        level = null;
        cleanupTick = 0;
    }

    /** A plain banner makes a pennant. A single white horizontal stripe on orange makes a windsock. */
    public boolean render(BlockPos pos, DyeColor dye, BannerPatternLayers patterns, PoseStack stack, int light,
                          //? >=1.21.11 {
                          SubmitNodeCollector buffers
                          //?} else {
                          /*MultiBufferSource buffers
                          *///?}
    ) {
        var layers = patterns.layers();
        boolean sock = dye == DyeColor.ORANGE && layers.size() == 1 && layers.getFirst().color() == DyeColor.WHITE
                && layers.getFirst().pattern().is(BannerPatterns.STRIPE_MIDDLE);
        if (!sock && !layers.isEmpty()) return false;
        Minecraft client = Minecraft.getInstance();
        var world = client.level;
        if (world == null || !world.isLoaded(pos) || !world.getBlockState(pos.below()).is(BlockTags.FENCES)) {
            return false;
        }
        if (world != level) {
            clear();
            level = world;
        }
        long tick = world.getGameTime();
        if (tick < cleanupTick || tick - cleanupTick >= 20) {
            cleanupTick = tick;
            flags.values().removeIf(f -> tick < f.lastTick() || tick - f.lastTick() > 40);
        }
        PennantMotion motion = flags.get(pos);
        if (motion == null || motion.windsock != sock) {
            if (motion == null && flags.size() >= MAX_VISIBLE) return false;
            motion = new PennantMotion(pos.asLong() ^ (pos.getX() * 73L + pos.getY() * 37L), sock);
            flags.put(pos.immutable(), motion);
        }
        if (motion.lastTick() != tick) {
            int fences = 1;
            while (fences < 3 && world.getBlockState(pos.below(fences + 1)).is(BlockTags.FENCES)) fences++;
            Vec3 point = Vec3.atBottomCenterOf(pos).add(0, 1.25, 0);
            var frame = MovingAir.at(world, point, null);
            Vec3 wind = environment.decorationWindAt(world, frame == null ? point : frame.worldPoint());
            if (frame != null) wind = frame.toDeck().apply(frame.apparent(wind));
            motion.advance(tick, wind, sock ? Math.min(3.3, 1.25 + 0.80 * fences) : 0.77 + 0.93 * fences);
        }
        float partial = client.getDeltaTracker().getGameTimeDeltaPartialTick(false);
        Vec3[] points = new Vec3[PennantMotion.LINKS + 1];
        for (int i = 0; i < points.length; i++) points[i] = motion.point(i, partial);
        int color = dye.getTextureDiffuseColor();
        int trim = dye == DyeColor.WHITE || dye == DyeColor.YELLOW ? 0xff254364 : 0xffffefd0;
        var layer = WindMesh.layer("white_wool", false);
        //? >=1.21.11 {
        buffers.submitCustomGeometry(stack, layer, (pose, out) -> draw(pose, out, points, light, color, trim, sock));
        //?} else {
        /*draw(stack.last(), buffers.getBuffer(layer), points, light, color, trim, sock);
        *///?}
        return true;
    }

    private static void draw(PoseStack.Pose pose, VertexConsumer out, Vec3[] points, int light, int color, int trim,
                             boolean sock) {
        post(pose, out, light, 0.00, 1.79, 0.0625, 0xff66422a);
        post(pose, out, light, 1.79, 1.93, 0.09, 0xffe6ad53);
        post(pose, out, light, 0.57, 0.68, 0.072, 0xffd79345);
        if (sock) {
            windsock(pose, out, points, light);
            return;
        }
        Vec3 lastTop = points[0].add(0, 0.53, 0);
        Vec3 lastBottom = points[0].add(0, -0.53, 0);
        for (int i = 1; i < points.length; i++) {
            Vec3 along = points[i].subtract(points[i - 1]).normalize();
            double u = (double) i / PennantMotion.LINKS;
            // Under low tension the hanging fabric folds around the pole, keeping its width visible.
            double fold = Math.min(1, u * 4) * Math.pow(Math.abs(along.y), 4);
            Vec3 drape = new Vec3(0.73, 0, 0.68).scale(fold);
            Vec3 width = drape.add(0, 1 - fold, 0).normalize()
                    .scale((0.53 - 0.115 * u) * (1 - 0.19 * fold));
            Vec3 top = points[i].add(width);
            Vec3 bottom = points[i].subtract(width);
            int dye = i == 1 || i == 5 || i == 6 ? trim : color;
            double shade = 0.99 + (along.x - along.z) * 0.14 - 0.11 * Math.abs(along.y);
            int tint = WindMesh.shade(dye, shade);
            // Two diverging hems form the forked tail. All strips share the same edge vertices.
            if (i <= 13) {
                strip(pose, out, light, tint, i, lastTop, lastBottom, bottom, top);
            } else {
                double a = (17 - i) / 6.0;
                double b = (16 - i) / 6.0;
                strip(pose, out, light, tint, i, lastTop, lastTop.lerp(lastBottom, a), top.lerp(bottom, b), top);
                strip(pose, out, light, tint, i, lastBottom.lerp(lastTop, a), lastBottom, bottom, bottom.lerp(top, b));
            }
            lastTop = top;
            lastBottom = bottom;
        }
    }

    private static void strip(PoseStack.Pose pose, VertexConsumer out, int light, int tint, int i,
                              Vec3 a, Vec3 b, Vec3 c, Vec3 d) {
        float u = ((i - 1) % 4) * 0.25f;
        WindMesh.vertex(pose, out, light, tint, a, u, 0);
        WindMesh.vertex(pose, out, light, tint, b, u, 1);
        WindMesh.vertex(pose, out, light, tint, c, u + 0.25f, 1);
        WindMesh.vertex(pose, out, light, tint, d, u + 0.25f, 0);
    }

    private static void windsock(PoseStack.Pose pose, VertexConsumer out, Vec3[] path, int light) {
        Vec3 pivot = new Vec3(0.5, path[0].y, 0.5);
        Vec3 forward = path[0].subtract(pivot).normalize();
        Vec3 across = new Vec3(-forward.z, 0, forward.x);
        Vec3 strap = across.scale(0.035);
        for (int end : new int[]{-1, 1}) {
            Vec3 rim = path[0].add(0, end * 0.42, 0);
            WindMesh.quad(pose, out, light, 0xff524535, pivot.add(strap), pivot.subtract(strap),
                    rim.subtract(strap), rim.add(strap));
        }
        // Eight-sided open rings. The frame stays aligned with the swivel even in a vertical lull.
        Vec3[] previous = new Vec3[8], ring = new Vec3[8];
        for (int i = 0; i < path.length; i += 2) {
            double radius = 0.42 - 0.24 * i / (path.length - 1);
            Vec3 tangent = i == 0 ? forward : path[i].subtract(path[i - 2]);
            Vec3 up = across.cross(tangent).normalize();
            for (int j = 0; j < 8; j++) {
                double angle = j * Math.PI / 4;
                ring[j] = path[i].add(up.scale(radius * Math.cos(angle))).add(across.scale(radius * Math.sin(angle)));
            }
            if (i > 0) {
                int tint = i == 4 || i == 6 || i == 12 || i == 14 ? 0xfffff4db : 0xffff551c;
                for (int j = 0; j < 8; j++) {
                    int next = (j + 1) % 8;
                    int shade = WindMesh.shade(tint, 0.84 + 0.16 * Math.cos((j + 0.5) * Math.PI / 4));
                    WindMesh.quad(pose, out, light, shade, previous[j], previous[next], ring[next], ring[j]);
                }
            }
            Vec3[] swap = previous;
            previous = ring;
            ring = swap;
        }
    }

    private static void post(PoseStack.Pose pose, VertexConsumer out, int light, double minY, double maxY,
                             double r, int tint) {
        Vec3 a = new Vec3(0.5 - r, maxY, 0.5 - r);
        Vec3 b = new Vec3(0.5 + r, maxY, 0.5 - r);
        Vec3 c = new Vec3(0.5 + r, maxY, 0.5 + r);
        Vec3 d = new Vec3(0.5 - r, maxY, 0.5 + r);
        Vec3[] corners = {a, b, c, d, a};
        WindMesh.quad(pose, out, light, tint, a, b, c, d);
        for (int i = 0; i < 4; i++) {
            Vec3 left = corners[i], right = corners[i + 1];
            WindMesh.quad(pose, out, light, WindMesh.shade(tint, i % 2 == 0 ? 1 : 0.76),
                    left, left.add(0, minY - maxY, 0), right.add(0, minY - maxY, 0), right);
        }
    }
}
