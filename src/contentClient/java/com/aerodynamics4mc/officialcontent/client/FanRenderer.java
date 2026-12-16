package com.aerodynamics4mc.officialcontent.client;

import com.aerodynamics4mc.block.FanBlock;
import com.aerodynamics4mc.block.FanBlockEntity;
import com.aerodynamics4mc.client.WindMesh;
import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.blaze3d.vertex.VertexConsumer;
import net.minecraft.client.renderer.LevelRenderer;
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

/** A rotating impeller on the outlet. The two corner lights follow actual power. */
public final class FanRenderer implements
        //? >=1.21.11 {
        BlockEntityRenderer<FanBlockEntity, FanRenderer.State> {
    public static final class State extends BlockEntityRenderState {
        Rotor rotor;
    }

    @Override
    public State createRenderState() {
        return new State();
    }

    @Override
    public void extractRenderState(FanBlockEntity fan, State state, float partial, Vec3 camera,
                                   ModelFeatureRenderer.CrumblingOverlay overlay) {
        BlockEntityRenderer.super.extractRenderState(fan, state, partial, camera, overlay);
        state.rotor = snapshot(fan, partial);
    }

    @Override
    public void submit(State state, PoseStack stack, SubmitNodeCollector buffers, CameraRenderState camera) {
        Rotor rotor = state.rotor;
        if (rotor == null) return;
        stack.pushPose();
        rotor.orient(stack);
        buffers.submitCustomGeometry(stack, WindMesh.layer("white_concrete", false), rotor::draw);
        stack.popPose();
    }
    //?} else {
    /*BlockEntityRenderer<FanBlockEntity> {
    @Override
    public void render(FanBlockEntity fan, float partial, PoseStack stack, MultiBufferSource buffers, int light, int overlay) {
        Rotor rotor = snapshot(fan, partial);
        if (rotor == null) return;
        stack.pushPose();
        rotor.orient(stack);
        rotor.draw(stack.last(), buffers.getBuffer(WindMesh.layer("white_concrete", false)));
        stack.popPose();
    }
    *///?}

    public FanRenderer(BlockEntityRendererProvider.Context context) {}

    @Override
    public int getViewDistance() {
        return 32;
    }

    private static Rotor snapshot(FanBlockEntity fan, float partial) {
        var state = fan.getBlockState();
        var world = fan.getLevel();
        if (world == null || !(state.getBlock() instanceof FanBlock)) return null;
        Direction facing = state.getValue(FanBlock.FACING);
        var outlet = fan.getBlockPos().relative(facing);
        if (!world.hasChunkAt(outlet) || world.getBlockState(outlet).isSolidRender(
                //? <1.21.11 {
                /*world, outlet
                *///?}
        )) return null;
        return new Rotor(facing, fan.rotorAngle(partial), state.getValue(FanBlock.ENABLED),
                LevelRenderer.getLightColor(world, outlet));
    }

    private record Rotor(Direction facing, double angle, boolean running, int light) {
        void orient(PoseStack stack) {
            stack.translate(0.5, 0.5, 0.5);
            stack.mulPose(facing.getRotation());
        }

        void draw(PoseStack.Pose pose, VertexConsumer out) {
            plate(pose, out, light, 0xff525258, 0, 0, 0.46, 0.502);
            plate(pose, out, light, 0xff232a32, 0, 0, 0.41, 0.505);
            for (int i = 0; i < 4; i++) {
                double a = angle + i * Math.PI / 2;
                Vec3 axis = new Vec3(Math.sin(a), 0, Math.cos(a));
                Vec3 across = new Vec3(axis.z, 0, -axis.x);
                Vec3 root = axis.scale(0.06).add(0, 0.513, 0);
                Vec3 tip = axis.scale(0.37).add(0, 0.522, 0);
                Vec3 left = tip.subtract(across.scale(0.14));
                Vec3 right = tip.add(across.scale(0.065));
                WindMesh.quad(pose, out, light, 0xffdf9457, root.subtract(across.scale(0.05)), left,
                        right, root.add(across.scale(0.074)));
                WindMesh.quad(pose, out, light, 0xfff6cb89, left, left.add(axis.scale(0.031)),
                        right.add(axis.scale(0.031)), right);
            }
            plate(pose, out, light, 0xffa75b3c, 0, 0, 0.106, 0.526);
            plate(pose, out, light, 0xfff6d48f, 0, 0, 0.0625, 0.531);
            for (int side = -1; side <= 1; side += 2) {
                plate(pose, out, running ? 0xf000f0 : light, running ? 0xff79ffdc : 0xffa24834,
                        0.41 * side, 0.41, 0.035, 0.509);
            }
        }

        private static void plate(PoseStack.Pose pose, VertexConsumer out, int light, int color,
                                  double x, double z, double radius, double y) {
            WindMesh.quad(pose, out, light, color, new Vec3(x - radius, y, z - radius),
                    new Vec3(x - radius, y, z + radius), new Vec3(x + radius, y, z + radius),
                    new Vec3(x + radius, y, z - radius));
        }
    }
}
