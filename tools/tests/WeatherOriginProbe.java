package com.aerodynamics4mc.runtime;

import com.aerodynamics4mc.api.A4mcId;
import com.aerodynamics4mc.api.AeroAtmosphereApi;
import com.aerodynamics4mc.api.AeroBackgroundWindSample;
import com.aerodynamics4mc.network.packet.AeroLocalWeatherPacket;
import net.minecraft.core.BlockPos;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.tags.FluidTags;
import net.minecraft.world.level.levelgen.Heightmap;

import java.util.Arrays;
import java.util.Locale;

import static com.aerodynamics4mc.runtime.HashedSeedTerrainProvider.SURFACE_CLASS_PLAINS;
import static com.aerodynamics4mc.runtime.HashedSeedTerrainProvider.SURFACE_CLASS_WATER;

/** Observations, not golden values: changing the weather model should change the report.
 *  Deliberately loads terrain in a disposable server. Never run on a live player world.
 */
public final class WeatherOriginProbe {
    private static void log(String format, Object... args) {
        System.out.printf(Locale.ROOT, "ORIGIN " + format + "%n", args);
    }

    public static void run(ServerLevel world) throws Exception {
        log("world seed=%d day=%d sea=%d rain=%.2f", world.getSeed(), world.getDayTime(),
                world.getSeaLevel(), world.getRainLevel(1));
        var generator = new WorldgenSeedTerrainProvider();
        sampleSurface(world, generator);
        int y = world.getSeaLevel();
        SeedTerrainProvider uniform = (w, x, z) ->
                new SeedTerrainProvider.TerrainSample(y, 0.8f, 0.05f, SURFACE_CLASS_PLAINS);
        SeedTerrainProvider warmEast = (w, x, z) ->
                new SeedTerrainProvider.TerrainSample(y, x < 0 ? 0.8f : 1.3f, 0.05f, SURFACE_CLASS_PLAINS);
        SeedTerrainProvider coast = (w, x, z) -> new SeedTerrainProvider.TerrainSample(y, 0.8f, 0.05f,
                x < 0 ? SURFACE_CLASS_WATER : SURFACE_CLASS_PLAINS);
        var noon = new AeroServerRuntime.WorldEnvironmentSnapshot(6000L, 0f, 0f, y);
        backgroundResponse(world, noon, uniform, warmEast);

        var id = world.dimension().location();
        var dimension = A4mcId.of(id.getNamespace(), id.getPath());
        long originalTime = world.getDayTime();
        try (var wind = AeroAtmosphereApi.registerBackgroundWindProvider(dimension,
                (w, x, z) -> AeroBackgroundWindSample.available(0, 0))) {
            var calm = new BackgroundMetGrid(256, 3, 256);
            calm.refresh(world, noon, BlockPos.ZERO, 1, 0.05f, uniform, null);
            var sample = calm.sample(BlockPos.ZERO);
            log("L0 prescribed zero + no driver speed=%.6f", Math.hypot(sample.backgroundWindX(), sample.backgroundWindZ()));
            for (long time : new long[]{6000L, 18000L}) {
                world.setDayTime(time);
                coastalTerm(world, calm, uniform, "flat");
                coastalTerm(world, calm, coast, "water-west");
                coastalTerm(world, calm, generator, "worldgen");
            }
        } finally {
            world.setDayTime(originalTime);
        }
    }

    private static void sampleSurface(ServerLevel world, SeedTerrainProvider generator) {
        // Level.getHeight may return the build minimum for an unavailable column.
        // Explicit loading is confined to this disposable test fixture.
        for (int x=-4; x<4; x++) for (int z=-4; z<4; z++) world.getChunk(x,z);
        int wet = 0, predicted = 0, mismatch = 0, count = 0;
        int[] wetByZ = new int[32];
        for (int x = -64; x < 64; x += 4) {
            for (int z = -64; z < 64; z += 4) {
                int firstFree = world.getHeight(Heightmap.Types.MOTION_BLOCKING_NO_LEAVES, x, z);
                var top = world.getBlockState(new BlockPos(x, firstFree - 1, z));
                var sample = generator.sample(world, x, z);
                boolean water = top.getFluidState().is(FluidTags.WATER);
                boolean asWater = sample.surfaceClass() == SURFACE_CLASS_WATER;
                if (water) {
                    wet++;
                    wetByZ[(60-z)/4]++;
                }
                if (asWater) predicted++;
                if (asWater != water) mismatch++;
                count++;
                if (x == 0 && z == 0) {
                    log("centre top=%s first_free_y=%d generatorY=%.1f class=%d", top.getBlock(),
                            firstFree, sample.terrainHeightBlocks(), sample.surfaceClass());
                }
            }
        }
        log("sample n=%d water_at_top=%d classified_water=%d mismatch=%d", count, wet, predicted, mismatch);
        log("wetByZ south-to-north %s", Arrays.toString(wetByZ));
    }

    private static void backgroundResponse(ServerLevel world, AeroServerRuntime.WorldEnvironmentSnapshot env,
                                           SeedTerrainProvider uniform, SeedTerrainProvider warmEast) {
        var base = new BackgroundMetGrid(256, 5, 256);
        var warm = new BackgroundMetGrid(256, 5, 256);
        var fallback = new BackgroundMetGrid(256, 5, 256);
        var driver = WorldScaleDriver.loadOrCreate(null, world);
        for (int i = 0; i <= 94; i++) {
            long tick = i * 256L + 1;
            driver.advance(world, env, tick, 0.05f, null, null, BlockPos.ZERO);
            base.refresh(world, env, BlockPos.ZERO, tick, 0.05f, uniform, driver);
            warm.refresh(world, env, BlockPos.ZERO, tick, 0.05f, warmEast, driver);
            fallback.refresh(world, env, BlockPos.ZERO, tick, 0.05f, uniform, null);
            if (i != 0 && i != 24 && i != 94) continue;

            double dp = 0, du = 0, dt = 0, speed = 0, fallbackSpeed = 0;
            for (int x = -2; x <= 2; x++) {
                for (int z = -2; z <= 2; z++) {
                    var pos = new BlockPos(x * 256 + 128, 80, z * 256 + 128);
                    var a = base.sample(pos);
                    var b = warm.sample(pos);
                    var c = fallback.sample(pos);
                    dp = Math.max(dp, Math.abs(b.pressureAnomalyPa() - a.pressureAnomalyPa()));
                    dt = Math.max(dt, Math.abs(b.ambientAirTemperatureKelvin() - a.ambientAirTemperatureKelvin()));
                    du = Math.max(du, Math.hypot(b.backgroundWindX() - a.backgroundWindX(),
                            b.backgroundWindZ() - a.backgroundWindZ()));
                    speed += Math.hypot(a.backgroundWindX(), a.backgroundWindZ());
                    fallbackSpeed += Math.hypot(c.backgroundWindX(), c.backgroundWindZ());
                }
            }
            log("L0 t=%.2f mean_speed=%.6f mean_fallback=%.6f max_abs_dT=%.7f max_abs_dp=%.9f max_norm_dU=%.9f",
                    tick * .05, speed/25, fallbackSpeed/25, dt, dp, du);
        }
    }

    private static void coastalTerm(ServerLevel world, BackgroundMetGrid calm,
                                    SeedTerrainProvider terrain, String name) {
        try (var grid = new MesoscaleGrid(64, 2, 40, 8, AeroServerRuntime.MESOSCALE_STEP_SECONDS, 1200)) {
            grid.refresh(world, BlockPos.ZERO, 1, .05f, terrain, calm);
            var s = grid.snapshot();
            int k = s.index(2, 0, 2);
            log("L1 time=%d surface=%s coastX=%.6f coastZ=%.6f targetX=%.6f targetZ=%.6f",
                    world.getDayTime(), name, s.terrainCoastBreezeX()[k], s.terrainCoastBreezeZ()[k],
                    s.forcingBackgroundWindX()[k], s.forcingBackgroundWindZ()[k]);
            if (name.equals("flat") && world.getDayTime() == 6000) packetResponse(world, s);
        }
    }

    // A synthetic input to the packet encoder, isolated from the evolving grid.
    private static void packetResponse(ServerLevel world, MesoscaleGrid.Snapshot s) {
        Arrays.fill(s.ambientAirTemperatureKelvin(), 288.15f);
        Arrays.fill(s.moistureConvergence(), 0f);
        Arrays.fill(s.instabilityProxy(), 0f);
        Arrays.fill(s.liftProxy(), 0f);
        Arrays.fill(s.terrainSolidMask(), 0f);
        for (float q : new float[]{.5f, .7f, .8f, .9f, 1f}) {
            Arrays.fill(s.humidity(), q);
            var p = LocalWeatherGrid.buildPacket(world.dimension().location(), s);
            short packed = p.getPackedWeather()[AeroLocalWeatherPacket.CH_PRECIPITATION];
            log("packet no lift q=%.2f intensity=%.6f", q, (packed/32767f + 1f)*.5f);
        }
    }
}
