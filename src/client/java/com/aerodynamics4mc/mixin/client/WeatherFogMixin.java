package com.aerodynamics4mc.mixin.client;

import com.aerodynamics4mc.client.AeroClientMod;
import net.minecraft.client.multiplayer.ClientLevel;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Redirect;

//? >=1.21.11 {
@Mixin(net.minecraft.client.renderer.fog.environment.AtmosphericFogEnvironment.class)
//?} else {
/*@Mixin(net.minecraft.client.renderer.FogRenderer.class)
*///?}
abstract class WeatherFogMixin {
    //? >=1.21.11 {
    @Redirect(method = {"getBaseColor", "updateRainFogState"}, at = @At(value = "INVOKE",
            target = "Lnet/minecraft/client/multiplayer/ClientLevel;getRainLevel(F)F"))
    private float a4mc$rainFog(ClientLevel level, float partial) {
    //?} else {
    /*@Redirect(method = "setupColor", at = @At(value = "INVOKE",
            target = "Lnet/minecraft/client/multiplayer/ClientLevel;getRainLevel(F)F"))
    private static float a4mc$rainFog(ClientLevel level, float partial) {
    *///?}
        return Math.max(level.getRainLevel(partial), AeroClientMod.getInstance().getLocalWeatherData().cloudCover(level));
    }

    //? >=1.21.11 {
    @Redirect(method = "getBaseColor", at = @At(value = "INVOKE",
            target = "Lnet/minecraft/client/multiplayer/ClientLevel;getThunderLevel(F)F"))
    private float a4mc$stormFog(ClientLevel level, float partial) {
    //?} else {
    /*@Redirect(method = "setupColor", at = @At(value = "INVOKE",
            target = "Lnet/minecraft/client/multiplayer/ClientLevel;getThunderLevel(F)F"))
    private static float a4mc$stormFog(ClientLevel level, float partial) {
    *///?}
        return Math.max(level.getThunderLevel(partial), 0.78f * AeroClientMod.getInstance().getLocalWeatherData().cloudCover(level));
    }
}
