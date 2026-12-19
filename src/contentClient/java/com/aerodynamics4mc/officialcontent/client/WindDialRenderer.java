package com.aerodynamics4mc.officialcontent.client;

import com.aerodynamics4mc.block.WindDialBlock;
import com.aerodynamics4mc.block.WindDialBlockEntity;
import com.aerodynamics4mc.client.WindMesh;
import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.blaze3d.vertex.VertexConsumer;
import com.mojang.math.Axis;
import net.minecraft.client.renderer.blockentity.BlockEntityRenderer;
import net.minecraft.client.renderer.blockentity.BlockEntityRendererProvider;
//? >=1.21.11 {
import net.minecraft.client.renderer.SubmitNodeCollector;
import net.minecraft.client.renderer.blockentity.state.BlockEntityRenderState;
import net.minecraft.client.renderer.feature.ModelFeatureRenderer;
import net.minecraft.client.renderer.state.CameraRenderState;
//?} else {
/*import net.minecraft.client.renderer.MultiBufferSource;
*///?}
import net.minecraft.core.Direction;
import net.minecraft.world.phys.Vec3;

/** Compact, powered instrument. The fixed scale is baked into the casing texture. */
public final class WindDialRenderer implements
        //? >=1.21.11 {
        BlockEntityRenderer<WindDialBlockEntity, WindDialRenderer.State> {
    public static final class State extends BlockEntityRenderState {
        Face face;
    }

    @Override
    public State createRenderState() { return new State(); }

    @Override
    public void extractRenderState(WindDialBlockEntity dial, State state, float partial, Vec3 camera,
                                   ModelFeatureRenderer.CrumblingOverlay overlay) {
        BlockEntityRenderer.super.extractRenderState(dial, state, partial, camera, overlay);
        state.face = snapshot(dial, partial);
    }

    @Override
    public void submit(State state, PoseStack stack, SubmitNodeCollector buffers, CameraRenderState camera) {
        Face face = state.face;
        if (face == null) return;
        stack.pushPose();
        face.orient(stack);
        buffers.submitCustomGeometry(stack, WindMesh.layer("white_concrete", false), face::draw);
        stack.popPose();
    }
    //?} else {
    /*BlockEntityRenderer<WindDialBlockEntity> {
    @Override
    public void render(WindDialBlockEntity dial, float partial, PoseStack stack, MultiBufferSource buffers, int light, int overlay) {
        Face face = snapshot(dial, partial);
        if (face == null) return;
        stack.pushPose();
        face.orient(stack);
        face.draw(stack.last(), buffers.getBuffer(WindMesh.layer("white_concrete", false)));
        stack.popPose();
    }
    *///?}

    public WindDialRenderer(BlockEntityRendererProvider.Context context) {}

    @Override
    public int getViewDistance() { return 32; }

    private static Face snapshot(WindDialBlockEntity dial, float partial) {
        var state = dial.getBlockState();
        if (!(state.getBlock() instanceof WindDialBlock)) return null;
        return new Face(state.getValue(WindDialBlock.FACING), dial.angle(partial),
                Math.min(999, (int) Math.round(dial.localWind().horizontalDistance() * 10)),
                state.getValue(WindDialBlock.APPARENT), state.getValue(WindDialBlock.PULSE), dial.muted());
    }

    private record Face(Direction facing, double angle, int tenths, boolean apparent, boolean pulse, boolean muted) {
        private static final int FULL = 0xf000f0;
        private static final int WHITE = 0xfffff3cf;
        private static final int[] DIGITS = {0x3f, 0x06, 0x5b, 0x4f, 0x66, 0x6d, 0x7d, 0x07, 0x7f, 0x6f};

        void orient(PoseStack stack) {
            stack.translate(0.5, 0.5, 0.5);
            stack.mulPose(Axis.YP.rotationDegrees(-facing.toYRot()));
            stack.translate(-0.5, -0.5, 0.505);
            stack.scale(1 / 64f, 1 / 64f, 1 / 64f);
        }

        void draw(PoseStack.Pose pose, VertexConsumer out) {
            int ink = apparent ? 0xff71ffea : 0xffffbc54;
            if (tenths > 0) {
                Vec3 along = new Vec3(Math.sin(angle), Math.cos(angle), 0);
                Vec3 across = new Vec3(along.y, -along.x, 0);
                Vec3 pivot = new Vec3(32, 38, 0);
                Vec3 base = pivot.subtract(along.scale(6));
                Vec3 neck = pivot.add(along.scale(10));
                Vec3 tip = pivot.add(along.scale(16));
                WindMesh.quad(pose, out, FULL, ink, base.subtract(across), base.add(across),
                        neck.add(across), neck.subtract(across));
                WindMesh.quad(pose, out, FULL, ink, neck.subtract(across.scale(4)), neck.add(across.scale(4)),
                        tip.add(across.scale(0.5)), tip.subtract(across.scale(0.5)));
                Vec3 cap = pivot.add(0, 0, 0.25);
                WindMesh.quad(pose, out, FULL, WHITE, cap.add(along.scale(2)), cap.add(across.scale(2)),
                        cap.subtract(along.scale(2)), cap.subtract(across.scale(2)));
            }

            // Amber G for ground, cyan A for apparent. The left lamp shows the output mode.
            digit(pose, out, ink, 6, apparent ? 0x77 : 0x3d);
            if (!apparent) rect(pose, out, ink, 9, 9, 3, 1);
            if (muted) {
                rect(pose, out, 0xfffc5538, 4, 37, 6, 2);
            } else if (pulse) {
                rect(pose, out, ink, 4, 36, 2, 4);
                rect(pose, out, ink, 7, 36, 2, 4);
            } else {
                rect(pose, out, ink, 4, 37, 6, 2);
            }
            if (tenths >= 100) digit(pose, out, WHITE, 17, DIGITS[tenths / 100]);
            digit(pose, out, WHITE, 25, DIGITS[tenths / 10 % 10]);
            rect(pose, out, WHITE, 32, 5, 2, 2);
            digit(pose, out, WHITE, 36, DIGITS[tenths % 10]);
        }

        private static void digit(PoseStack.Pose pose, VertexConsumer out, int color, int x, int mask) {
            if ((mask & 1) != 0) rect(pose, out, color, x, 13, 6, 1);
            if ((mask & 2) != 0) rect(pose, out, color, x+5, 9, 1, 4);
            if ((mask & 4) != 0) rect(pose, out, color, x+5, 5, 1, 4);
            if ((mask & 8) != 0) rect(pose, out, color, x, 5, 6, 1);
            if ((mask & 16) != 0) rect(pose, out, color, x, 5, 1, 4);
            if ((mask & 32) != 0) rect(pose, out, color, x, 9, 1, 4);
            if ((mask & 64) != 0) rect(pose, out, color, x, 9, 6, 1);
        }

        private static void rect(PoseStack.Pose pose, VertexConsumer out, int color, int x, int y, int w, int h) {
            WindMesh.quad(pose, out, FULL, color, new Vec3(x, y, 0), new Vec3(x+w, y, 0),
                    new Vec3(x+w, y+h, 0), new Vec3(x, y+h, 0));
        }
    }
}
