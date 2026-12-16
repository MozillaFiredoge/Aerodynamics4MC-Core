package com.aerodynamics4mc.mixin.client;

import com.aerodynamics4mc.client.AeroClientMod;
import com.aerodynamics4mc.client.WeatherWindController;
import com.mojang.blaze3d.vertex.VertexConsumer;
//? >=1.21.11 {
import net.minecraft.client.renderer.WeatherEffectRenderer;
//?} else {
/*import com.mojang.blaze3d.vertex.BufferBuilder;
import net.minecraft.client.Minecraft;
import net.minecraft.client.renderer.LevelRenderer;
*///?}
import net.minecraft.client.multiplayer.ClientLevel;
import net.minecraft.core.BlockPos;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.biome.Biome;
import net.minecraft.world.phys.Vec3;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.ModifyArgs;
import org.spongepowered.asm.mixin.injection.Redirect;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;
import org.spongepowered.asm.mixin.injection.invoke.arg.Args;

import java.util.List;

//? >=1.21.11 {
@Mixin(WeatherEffectRenderer.class)
//?} else {
/*@Mixin(LevelRenderer.class)
*///?}
abstract class WeatherEffectRendererMixin {
    //? >=1.21.11 {
    @Redirect(
            method = "extractRenderState",
            at = @At(
                    value = "INVOKE",
                    target = "Lnet/minecraft/world/level/Level;getRainLevel(F)F"
            )
    )
    private float a4mc$useLocalWeatherRenderIntensity(Level level, float partialTick) {
        return AeroClientMod.getInstance().getLocalWeatherData().localRainLevel(level, level.getRainLevel(partialTick));
    }

    @Redirect(
            method = "tickRainParticles",
            at = @At(
                    value = "INVOKE",
                    target = "Lnet/minecraft/client/multiplayer/ClientLevel;getRainLevel(F)F"
            )
    )
    private float a4mc$useLocalWeatherParticleIntensity(ClientLevel level, float partialTick) {
        return AeroClientMod.getInstance().getLocalWeatherData().localRainLevel(level, level.getRainLevel(partialTick));
    }

    @Inject(method = "getPrecipitationAt", at = @At("HEAD"), cancellable = true)
    private void a4mc$useLocalWeatherPrecipitation(Level level, BlockPos pos, CallbackInfoReturnable<Biome.Precipitation> cir) {
        Biome.Precipitation precipitation = AeroClientMod.getInstance().getLocalWeatherData().precipitationAt(level, pos);
        if (precipitation != null) {
            cir.setReturnValue(precipitation);
        }
    }

    @Inject(method = "renderInstances", at = @At("HEAD"))
    private void a4mc$beginWeatherWind(
            VertexConsumer vertexConsumer,
            List<?> instances,
            Vec3 cameraPosition,
            float columnAlphaBase,
            int radius,
            float intensity,
            CallbackInfo ci
    ) {
        WeatherWindController.beginRender(cameraPosition, columnAlphaBase < 0.9f, intensity);
    }

    @ModifyArgs(
            method = "renderInstances",
            at = @At(
                    value = "INVOKE",
                    target = "Lcom/mojang/blaze3d/vertex/VertexConsumer;addVertex(FFF)Lcom/mojang/blaze3d/vertex/VertexConsumer;"
            )
    )
    private void a4mc$tiltWeatherVertex(Args args) {
        float x = args.get(0);
        float y = args.get(1);
        float z = args.get(2);
        args.set(0, WeatherWindController.driftedX(x, y));
        args.set(2, WeatherWindController.driftedZ(z, y));
    }
    //?} else {
    /*@Redirect(method = "renderSnowAndRain", at = @At(value = "INVOKE",
            target = "Lnet/minecraft/client/multiplayer/ClientLevel;getRainLevel(F)F"))
    private float a4mc$rainLevel(ClientLevel level, float partial) {
        float intensity = AeroClientMod.getInstance().getLocalWeatherData().localRainLevel(level, level.getRainLevel(partial));
        WeatherWindController.beginRender(Minecraft.getInstance().gameRenderer.getMainCamera().getPosition(), false, intensity);
        return intensity;
    }

    @Redirect(method = "tickRain", at = @At(value = "INVOKE",
            target = "Lnet/minecraft/client/multiplayer/ClientLevel;getRainLevel(F)F"))
    private float a4mc$particleRainLevel(ClientLevel level, float partial) {
        return AeroClientMod.getInstance().getLocalWeatherData().localRainLevel(level, level.getRainLevel(partial));
    }

    @Redirect(method = {"renderSnowAndRain", "tickRain"}, at = @At(value = "INVOKE",
            target = "Lnet/minecraft/world/level/biome/Biome;getPrecipitationAt(Lnet/minecraft/core/BlockPos;)Lnet/minecraft/world/level/biome/Biome$Precipitation;"))
    private Biome.Precipitation a4mc$column(Biome biome, BlockPos pos) {
        var type = AeroClientMod.getInstance().getLocalWeatherData().precipitationAt(Minecraft.getInstance().level, pos);
        if (type == null) type = biome.getPrecipitationAt(pos);
        WeatherWindController.setSnowColumn(type == Biome.Precipitation.SNOW);
        return type;
    }

    @Redirect(method = "renderSnowAndRain", at = @At(value = "INVOKE",
            target = "Lcom/mojang/blaze3d/vertex/BufferBuilder;addVertex(FFF)Lcom/mojang/blaze3d/vertex/VertexConsumer;"))
    private VertexConsumer a4mc$tiltColumn(BufferBuilder buffer, float x, float y, float z) {
        return buffer.addVertex(WeatherWindController.driftedX(x, y), y, WeatherWindController.driftedZ(z, y));
    }
    *///?}
}
