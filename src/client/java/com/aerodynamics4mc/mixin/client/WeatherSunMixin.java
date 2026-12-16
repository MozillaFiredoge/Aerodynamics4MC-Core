package com.aerodynamics4mc.mixin.client;

import com.aerodynamics4mc.client.AeroClientMod;
import net.minecraft.client.multiplayer.ClientLevel;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Redirect;

//? >=1.21.11 {
@Mixin(net.minecraft.client.renderer.SkyRenderer.class)
//?} else {
/*@Mixin(net.minecraft.client.renderer.LevelRenderer.class)
*///?}
abstract class WeatherSunMixin {
    //? >=1.21.11 {
    @Redirect(method = "extractRenderState", at = @At(value = "INVOKE",
    //?} else {
    /*@Redirect(method = "renderSky", at = @At(value = "INVOKE",
    *///?}
            target = "Lnet/minecraft/client/multiplayer/ClientLevel;getRainLevel(F)F"))
    private float a4mc$shadeSun(ClientLevel level, float partial) {
        return Math.max(level.getRainLevel(partial), AeroClientMod.getInstance().getLocalWeatherData().cloudCover(level));
    }
}
