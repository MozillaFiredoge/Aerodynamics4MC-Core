package com.aerodynamics4mc.mixin.client;

import com.aerodynamics4mc.client.AeroClientMod;
import net.minecraft.client.multiplayer.ClientLevel;
import org.spongepowered.asm.mixin.Mixin;
//? >=1.21.11 {
import net.minecraft.world.attribute.EnvironmentAttribute;
import net.minecraft.world.attribute.EnvironmentAttributeSystem;
import net.minecraft.world.attribute.EnvironmentAttributes;
import net.minecraft.world.attribute.WeatherAttributes;
import org.spongepowered.asm.mixin.Unique;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;
//?} else {
/*import org.spongepowered.asm.mixin.injection.Redirect;
*///?}
import org.spongepowered.asm.mixin.injection.At;

/** Only the colour and lighting layers see cinematic cloud cover. */
@Mixin(ClientLevel.class)
abstract class WeatherSkyMixin {
    //? >=1.21.11 {
    @Inject(method = "addEnvironmentAttributeLayers", at = @At("RETURN"))
    private void a4mc$weatherLayers(EnvironmentAttributeSystem.Builder builder,
                                   CallbackInfoReturnable<EnvironmentAttributeSystem.Builder> cir) {
        a4mc$cloudLayer(builder, EnvironmentAttributes.SKY_COLOR);
        a4mc$cloudLayer(builder, EnvironmentAttributes.CLOUD_COLOR);
        a4mc$cloudLayer(builder, EnvironmentAttributes.FOG_COLOR);
        a4mc$cloudLayer(builder, EnvironmentAttributes.SKY_LIGHT_COLOR);
        a4mc$cloudLayer(builder, EnvironmentAttributes.SKY_LIGHT_FACTOR);
        a4mc$cloudLayer(builder, EnvironmentAttributes.SUNRISE_SUNSET_COLOR);
        a4mc$cloudLayer(builder, EnvironmentAttributes.STAR_BRIGHTNESS);
    }

    @Unique
    private <T> void a4mc$cloudLayer(EnvironmentAttributeSystem.Builder builder, EnvironmentAttribute<T> attribute) {
        ClientLevel level = (ClientLevel) (Object) this;
        builder.addTimeBasedLayer(attribute, (value, time) -> {
            float cover = AeroClientMod.getInstance().getLocalWeatherData().cloudCover(level);
            if (cover <= 0) return value;
            T storm = WeatherAttributes.THUNDER.applyModifier(attribute, value);
            return attribute.type().stateChangeLerp().apply(0.88f * cover, value, storm);
        });
    }
    //?} else {
    /*@Redirect(method = {"getSkyDarken", "getSkyColor", "getCloudColor"}, at = @At(value = "INVOKE",
            target = "Lnet/minecraft/client/multiplayer/ClientLevel;getRainLevel(F)F"))
    private float a4mc$cloudRain(ClientLevel level, float partial) {
        return Math.max(level.getRainLevel(partial), AeroClientMod.getInstance().getLocalWeatherData().cloudCover(level));
    }

    @Redirect(method = {"getSkyDarken", "getSkyColor", "getCloudColor"}, at = @At(value = "INVOKE",
            target = "Lnet/minecraft/client/multiplayer/ClientLevel;getThunderLevel(F)F"))
    private float a4mc$cloudShadow(ClientLevel level, float partial) {
        return Math.max(level.getThunderLevel(partial), 0.78f * AeroClientMod.getInstance().getLocalWeatherData().cloudCover(level));
    }
    *///?}
}
