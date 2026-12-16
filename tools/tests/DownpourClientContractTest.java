package com.aerodynamics4mc.client;

import com.aerodynamics4mc.network.packet.AeroLocalWeatherPacket;
import net.minecraft.core.BlockPos;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.level.biome.Biome;

public final class DownpourClientContractTest {
    private static void check(boolean ok, String message) {
        if (!ok) throw new AssertionError(message);
    }

    public static void main(String[] args) {
        long start = 42133;
        double z = -14.5;
        var band = new Downpour(start, z);
        check(!band.active(start - 1) && band.active(start), "start bound");
        check(band.active(start + 1499) && !band.active(start + 1500), "end bound");
        check(band.rain(start + 200, z + 45) > 0.98f && band.rain(start + 200, z) == 0,
                "the lighthouse disappears before the porch gets wet");
        check(band.wind(start + 180, z) > 0.9f && band.cloud(start + 180, z) > 0.5f,
                "gust and shadow precede shore rain");
        check(band.rain(start + 600, z) == 1 && band.rain(start + 600, z - 30) > 0.95f,
                "band crosses land");
        check(band.rain(start + 1030, z + 45) == 0 && band.rain(start + 1030, z) > 0.6f,
                "sea clears first");
        for (int dz : new int[]{-1200, -100, 0, 100, 1200}) {
            float prev = 0;
            for (int i = 0; i <= Downpour.TICKS; i++) {
                float rain = band.rain(start + i, z + dz);
                check(rain >= 0 && rain <= 1 && Math.abs(rain - prev) < 0.03, "bounded continuous rain");
                prev = rain;
            }
            check(prev == 0 && band.cloud(start + Downpour.TICKS, z + dz) == 0
                    && band.wind(start + Downpour.TICKS, z + dz) == 0, "clean exit after travelling");
        }
        var packet = new AeroLocalWeatherPacket(ResourceLocation.parse("test:bay"),
                3, 16, -2, -1, 0, 0, 1L, new short[27]);
        check(ClientLocalWeatherData.contains(packet, -32, -16) && ClientLocalWeatherData.contains(packet, 15, 31),
                "edge cells included");
        check(!ClientLocalWeatherData.contains(packet, -33, 0) && !ClientLocalWeatherData.contains(packet, 0, 32),
                "no edge values extended outside the packet");
        var p = new BlockPos(9, 67, -1);
        check(ClientLocalWeatherData.precipitationType(p, 0.01f, 0, 0) == Biome.Precipitation.NONE, "dry");
        check(ClientLocalWeatherData.precipitationType(p, 1, 0.2f, 0) == Biome.Precipitation.RAIN, "rain");
        check(ClientLocalWeatherData.precipitationType(p, 1, 0.9f, 0) == Biome.Precipitation.SNOW, "snow");
        check(ClientWindAmbienceManager.roofVolume(1, 4) > 0.45f, "roof within earshot");
        check(ClientWindAmbienceManager.roofVolume(1, 18) == 0
                && ClientWindAmbienceManager.roofVolume(0, 3) == 0
                && ClientWindAmbienceManager.roofVolume(1, 0) == 0, "cave, dry roof and open water");
        System.out.println("Downpour client contracts passed");
    }
}
