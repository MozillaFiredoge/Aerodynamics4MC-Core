package com.aerodynamics4mc.windworks.client;

import com.aerodynamics4mc.windworks.WindFlywheelBlockEntity;
import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.blaze3d.vertex.VertexConsumer;
import com.mojang.math.Axis;
import com.simibubi.create.content.kinetics.base.ShaftRenderer;
import net.minecraft.client.renderer.MultiBufferSource;
import net.minecraft.client.renderer.RenderType;
import net.minecraft.client.renderer.blockentity.BlockEntityRendererProvider;
import net.minecraft.client.renderer.texture.OverlayTexture;
import net.minecraft.core.Direction;
import net.minecraft.resources.ResourceLocation;

/** The shaft uses Create rendering and the rim integrates RPM to avoid angle jumps. The fixed gauges cost six quads per machine. */
public final class WindFlywheelRenderer extends ShaftRenderer<WindFlywheelBlockEntity> {
    private static final int BARS = 8;
    private static final ResourceLocation GAUGE = ResourceLocation.fromNamespaceAndPath(
            "aerodynamics4mc", "textures/block/wind_flywheel_gauge.png");

    public WindFlywheelRenderer(BlockEntityRendererProvider.Context context) {
        super(context);
    }

    @Override
    protected void renderSafe(WindFlywheelBlockEntity wheel, float partial, PoseStack stack,
                              MultiBufferSource buffers, int light, int overlay) {
        super.renderSafe(wheel, partial, stack, buffers, light, overlay);
        Direction.Axis axis = getRotationAxisOf(wheel);
        var rotor = getRotatedModel(wheel, wheel.getBlockState());
        kineticRotationTransform(rotor, wheel, axis, (float) Math.toRadians(wheel.visualAngle(partial)), light)
                .renderInto(stack, buffers.getBuffer(RenderType.solid()));

        // Each column contains nine 64x80 cells, a dial followed by a 64x16 strip.
        // Reserve the last segment for a full wheel, just like comparator level 15.
        int stored = wheel.storedTicks();
        int bars = stored == 0 ? 0 : 1 + stored * (BARS - 1) / WindFlywheelBlockEntity.CAPACITY;
        float u = wheel.releasing() ? 0.5f : 0;
        float v = bars / 9f;
        stack.pushPose();
        stack.translate(0.5, 0.5, 0.5);
        if (axis == Direction.Axis.X) stack.mulPose(Axis.ZP.rotationDegrees(-90));
        if (axis == Direction.Axis.Z) stack.mulPose(Axis.XP.rotationDegrees(90));
        stack.scale(1 / 16f, 1 / 16f, 1 / 16f);
        PoseStack.Pose pose = stack.last();
        VertexConsumer out = buffers.getBuffer(RenderType.entityCutout(GAUGE));
        face(pose, out, u, v, 1);
        face(pose, out, u, v, -1);
        // Vertical strips fill from the bottom on either side of a horizontal shaft.
        strip(pose, out, u, v, 0, 1, axis == Direction.Axis.X);
        strip(pose, out, u, v, 0, -1, false);
        strip(pose, out, u, v, 1, 0, false);
        strip(pose, out, u, v, -1, 0, axis == Direction.Axis.Z);
        stack.popPose();
    }

    private static void face(PoseStack.Pose pose, VertexConsumer out, float u, float v, int side) {
        float y = side * 4.16f;
        float far = v + 64 / 720f;
        vertex(pose, out, -8, y,  8 * side, u, far);
        vertex(pose, out,  8, y,  8 * side, u + 0.5f, far);
        vertex(pose, out,  8, y, -8 * side, u + 0.5f, v);
        vertex(pose, out, -8, y, -8 * side, u, v);
    }

    private static void strip(PoseStack.Pose pose, VertexConsumer out, float u, float v, int nx, int nz, boolean flip) {
        float x = nx * 7.78f, z = nz * 7.78f;
        float dx = nz * 4.5f, dz = -nx * 4.5f;
        float left = flip ? u + 0.5f : u;
        float right = flip ? u : u + 0.5f;
        float top = v + 64 / 720f, bottom = v + 80 / 720f;
        vertex(pose, out, x - dx, -1.3f, z - dz, left, bottom);
        vertex(pose, out, x + dx, -1.3f, z + dz, right, bottom);
        vertex(pose, out, x + dx,  1.3f, z + dz, right, top);
        vertex(pose, out, x - dx,  1.3f, z - dz, left, top);
    }

    private static void vertex(PoseStack.Pose pose, VertexConsumer out, float x, float y, float z,
                               float u, float v) {
        out.addVertex(pose, x, y, z).setColor(-1).setUv(u, v)
                .setOverlay(OverlayTexture.NO_OVERLAY).setLight(0xf000f0).setNormal(0, 1, 0);
    }
}
