package com.aerodynamics4mc.mixin.client;

import com.aerodynamics4mc.content.ItemAir;
import net.minecraft.client.renderer.entity.ItemEntityRenderer;
import net.minecraft.world.entity.item.ItemEntity;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;
//? >=1.21.11 {
import net.minecraft.client.renderer.entity.state.ItemEntityRenderState;
//?} else {
/*import com.mojang.blaze3d.vertex.PoseStack;
import net.minecraft.client.renderer.MultiBufferSource;
*///?}

@Mixin(ItemEntityRenderer.class)
abstract class ItemAirRenderMixin {
    //? >=1.21.11 {
    @Inject(method = "extractRenderState(Lnet/minecraft/world/entity/item/ItemEntity;Lnet/minecraft/client/renderer/entity/state/ItemEntityRenderState;F)V",
            at = @At("TAIL"))
    private void a4mc$blendWindCorrection(ItemEntity item, ItemEntityRenderState state, float partial, CallbackInfo ci) {
        var offset = ItemAir.renderOffset(item, partial);
        state.x += offset.x;
        state.y += offset.y;
        state.z += offset.z;
    }
    //?} else {
    /*@Inject(method = "render(Lnet/minecraft/world/entity/item/ItemEntity;FFLcom/mojang/blaze3d/vertex/PoseStack;Lnet/minecraft/client/renderer/MultiBufferSource;I)V",
            at = @At(value = "INVOKE", target = "Lcom/mojang/blaze3d/vertex/PoseStack;pushPose()V", shift = At.Shift.AFTER))
    private void a4mc$blendWindCorrection(ItemEntity item, float yaw, float partial, PoseStack matrices,
                                          MultiBufferSource buffers, int light, CallbackInfo ci) {
        var offset = ItemAir.renderOffset(item, partial);
        if (offset != net.minecraft.world.phys.Vec3.ZERO) matrices.translate(offset.x, offset.y, offset.z);
    }
    *///?}
}
