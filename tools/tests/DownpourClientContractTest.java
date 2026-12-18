package com.aerodynamics4mc.client;

import com.aerodynamics4mc.network.packet.AeroLocalWeatherPacket;
import net.minecraft.core.BlockPos;
import net.minecraft.world.phys.Vec3;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.level.biome.Biome;

public final class DownpourClientContractTest {
    private static void check(boolean ok, String message) {
        if (!ok) throw new AssertionError(message);
    }

    public static void main(String[] args) {
        var east = new Vec3(4, 0.7, 4);
        var west = new Vec3(6, 0.7, -4);
        var south = new Vec3(1, 0.7, -1);
        var north = new Vec3(9, 0.7, 1);
        check(CloudFunnel.circulation(east, west, south, north) == 4, "translating rotating updraft");
        check(CloudFunnel.circulation(east, east, east, east) == 0, "uniform wind");
        check(CloudFunnel.circulation(east, west, north, north) == 0, "straight shear front");
        check(CloudFunnel.circulation(east, west, north, south) == 0, "opposed circulation");
        check(CloudFunnel.circulation(east, west, south.add(0,-4,0), north) == 0, "downdraft");
        float last = 0;
        for (int i = 0; i <= 1000; i++) {
            float raw = i / 1000f;
            float value = ClientLocalWeatherData.visibleRain(raw);
            check(value >= last && value <= 1 && (raw > .055f || value == raw), "rain contrast and dry cutoff");
            last = value;
        }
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
        horizon();
        System.out.println("Downpour client contracts passed");
    }

    private static void horizon() {
        for (boolean shelf : new boolean[]{false, true}) {
            for (int i = -20; i <= 20; i++) {
                double detail = i / 20.0;
                check(StormClouds.density(shelf, 0, 0, detail) == 0, "detail seeded cloud over clear sky");
                float low = StormClouds.density(shelf, .4f, 0, detail);
                float high = StormClouds.density(shelf, .4f, .8f, detail);
                check(low >= 0 && low <= high && high <= 1, "cloud saturation");
            }
        }
        check(StormClouds.density(false, .6f, 0, 0) > StormClouds.density(true, .6f, 0, 0), "separate decks");
        check(WeatherView.horizon(32) == 224 && WeatherView.horizon(6) == 96, "horizon budget");
        check(RainCurtain.farStrength(120, 160, 0.7f) > 0.5, "rain beyond the old 80 block limit");
        check(RainCurtain.farStrength(120, 160, 0) == 0 && RainCurtain.farStrength(20, 160, 1) == 0
                && RainCurtain.farStrength(162, 160, 1) == 0, "dry, near and out of range");
        var bearing = new WeatherView.RainBearing();
        check(bearing.result().intensity() == 0, "silent horizon");
        bearing.add(100, 0, 0.6f);
        var band = bearing.result();
        check(band.direction().x > .9 && band.wash() < band.intensity(), "eastward sound attenuates");
        bearing.add(-100, 0, 0.6f);
        check(bearing.result().direction().horizontalDistance() == 0, "balanced rainfall");
        float wash = ClientWindAmbienceManager.distantVolume(band.wash(), 0, 1, false);
        check(wash > 0 && ClientWindAmbienceManager.distantVolume(band.wash(), .75f, 1, false) < .25 * wash,
                "handoff to local rain");
        check(ClientWindAmbienceManager.distantVolume(band.wash(), 0, 0, true) < .1 * wash, "indoor attenuation");
        var look = new Vec3(0, 0.6, 0.8);
        check(WeatherView.facesCamera(look, 0, -20, 0, 42, 5)
                && !WeatherView.facesCamera(look, 0, -120, 0, 42, 5), "retain visible column tops");
    }
}
