package com.aerodynamics4mc.windworks;

import net.minecraft.ChatFormatting;
import net.minecraft.core.Direction;
import net.minecraft.network.chat.Component;
import net.minecraft.network.chat.MutableComponent;

import java.util.Locale;

import static com.aerodynamics4mc.windworks.WindPowerBearingBlock.TEXT;

final class WindSiteReadout {
    private WindSiteReadout() {}

    /** Axial wind before wake loss, fractional speed loss, upwind rotor distance and suggested move. */
    record Survey(float axial, float loss, int upstreamDistance, Direction offset) {
        Component reading() {
            String speed = String.format(Locale.ROOT, "%.2f", axial);
            int percent = Math.round(100 * loss);
            if (percent <= 0) {
                boolean weak = RotorPower.rpm(axial, 0) == 0;
                return Component.translatable(TEXT + (weak ? "site.weak" : "site.clear"), speed)
                        .withStyle(weak ? ChatFormatting.GOLD : ChatFormatting.AQUA);
            }
            float effective = axial * (1 - loss);
            MutableComponent hint;
            if (percent <= 5 && RotorPower.rpm(effective, 0) > 0) {
                hint = Component.translatable(TEXT + "site.usable");
            } else if (offset == null) {
                hint = Component.translatable(TEXT + "site.other");
            } else {
                hint = Component.translatable(TEXT + "site.move",
                        Component.translatable("message.aerodynamics4mc.wind_meter.direction." + offset.getSerializedName()),
                        WindPowerBearingBlockEntity.SITE_OFFSET);
            }
            return Component.translatable(TEXT + "site.wake", speed,
                    String.format(Locale.ROOT, "%.2f", effective),
                    Component.translatable(TEXT + "wake", percent).withStyle(ChatFormatting.GOLD),
                    upstreamDistance, hint.withStyle(ChatFormatting.AQUA));
        }
    }
}
