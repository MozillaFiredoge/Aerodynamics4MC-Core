package com.aerodynamics4mc.officialcontent.client;

import com.aerodynamics4mc.client.WindMesh;
import com.aerodynamics4mc.vehicle.SailboatEntity;
import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.math.Axis;
import net.minecraft.client.renderer.entity.BoatRenderer;
import net.minecraft.client.renderer.entity.EntityRendererProvider;
//? >=1.21.11 {
import net.minecraft.client.model.geom.ModelLayers;
import net.minecraft.client.renderer.SubmitNodeCollector;
import net.minecraft.client.renderer.entity.state.BoatRenderState;
import net.minecraft.client.renderer.state.CameraRenderState;
import net.minecraft.world.entity.vehicle.boat.AbstractBoat;
import net.minecraft.world.phys.AABB;
//?} else {
/*import net.minecraft.client.renderer.MultiBufferSource;
import net.minecraft.world.entity.vehicle.Boat;
*///?}

/** Keep vanilla hull, water mask, oars and passenger seating. Add the rig in boat space. */
public final class SailboatRenderer extends BoatRenderer {
    public SailboatRenderer(EntityRendererProvider.Context context) {
        //? >=1.21.11 {
        super(context, ModelLayers.OAK_BOAT);
        //?} else {
        /*super(context, false);
        *///?}
    }

    //? >=1.21.11 {
    private static final class State extends BoatRenderState {
        SailRig rig;
    }

    @Override
    public BoatRenderState createRenderState() {
        return new State();
    }

    @Override
    protected AABB getBoundingBoxForCulling(AbstractBoat boat) {
        return super.getBoundingBoxForCulling(boat).inflate(1.6, 0, 1.6).expandTowards(0, 3.8, 0);
    }

    @Override
    public void extractRenderState(AbstractBoat boat, BoatRenderState state, float partial) {
        super.extractRenderState(boat, state, partial);
        ((State) state).rig = SailRig.snapshot((SailboatEntity) boat, partial);
    }

    @Override
    public void submit(BoatRenderState state, PoseStack stack, SubmitNodeCollector buffers, CameraRenderState camera) {
        super.submit(state, stack, buffers, camera);
        SailRig rig = ((State) state).rig;
        int light = state.lightCoords;
        stack.pushPose();
        stack.mulPose(Axis.YP.rotationDegrees(-state.yRot));
        buffers.submitCustomGeometry(stack, WindMesh.layer("white_wool", false),
                (pose, out) -> rig.draw(pose, out, light));
        stack.popPose();
    }
    //?} else {
    /*@Override
    public void render(Boat boat, float yaw, float partial, PoseStack stack, MultiBufferSource buffers, int light) {
        super.render(boat, yaw, partial, stack, buffers, light);
        stack.pushPose();
        stack.mulPose(Axis.YP.rotationDegrees(-yaw));
        SailRig.snapshot((SailboatEntity) boat, partial).draw(stack.last(),
                buffers.getBuffer(WindMesh.layer("white_wool", false)), light);
        stack.popPose();
    }
    *///?}
}
