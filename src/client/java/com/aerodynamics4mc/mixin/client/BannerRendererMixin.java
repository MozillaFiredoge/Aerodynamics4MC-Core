package com.aerodynamics4mc.mixin.client;

import com.aerodynamics4mc.client.AeroClientMod;
import com.mojang.blaze3d.vertex.PoseStack;
import net.minecraft.client.renderer.blockentity.BannerRenderer;
//? >=1.21.11 {
import net.minecraft.client.renderer.SubmitNodeCollector;
import net.minecraft.client.renderer.blockentity.state.BannerRenderState;
import net.minecraft.client.renderer.state.CameraRenderState;
//?} else {
/*import net.minecraft.client.Minecraft;
import net.minecraft.client.renderer.MultiBufferSource;
import net.minecraft.world.level.block.BannerBlock;
import net.minecraft.world.level.block.entity.BannerBlockEntity;
*///?}
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

@Mixin(BannerRenderer.class)
abstract class BannerRendererMixin {
    //? >=1.21.11 {
    @Inject(method = "submit(Lnet/minecraft/client/renderer/blockentity/state/BannerRenderState;Lcom/mojang/blaze3d/vertex/PoseStack;Lnet/minecraft/client/renderer/SubmitNodeCollector;Lnet/minecraft/client/renderer/state/CameraRenderState;)V",
            at = @At("HEAD"), cancellable = true)
    private void a4mc$windPennant(BannerRenderState state, PoseStack pose, SubmitNodeCollector buffers,
                                  CameraRenderState camera, CallbackInfo ci) {
        if (state.standing && state.patterns.layers().isEmpty() && state.breakProgress == null
                && AeroClientMod.getInstance().getWindPennantRenderer().render(
                        state.blockPos, state.baseColor, pose, state.lightCoords, buffers)) {
            ci.cancel();
        }
    }
    //?} else {
    /*@Inject(method = "render(Lnet/minecraft/world/level/block/entity/BannerBlockEntity;FLcom/mojang/blaze3d/vertex/PoseStack;Lnet/minecraft/client/renderer/MultiBufferSource;II)V",
            at = @At("HEAD"), cancellable = true)
    private void a4mc$windPennant(BannerBlockEntity banner, float partial, PoseStack pose, MultiBufferSource buffers,
                                  int light, int overlay, CallbackInfo ci) {
        if (banner.getLevel() != null && banner.getLevel() == Minecraft.getInstance().level
                && banner.getBlockState().getBlock() instanceof BannerBlock && banner.getPatterns().layers().isEmpty()
                && AeroClientMod.getInstance().getWindPennantRenderer().render(
                        banner.getBlockPos(), banner.getBaseColor(), pose, light, buffers)) {
            ci.cancel();
        }
    }
    *///?}
}
