package com.aerodynamics4mc.runtime;

import com.aerodynamics4mc.api.A4mcId;
import com.aerodynamics4mc.api.A4mcWorldRef;
import com.aerodynamics4mc.api.AeroTerrainApi;
import com.aerodynamics4mc.api.AeroTerrainSample;
import net.minecraft.core.Holder;
import net.minecraft.server.level.ServerChunkCache;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.tags.BiomeTags;
import net.minecraft.tags.FluidTags;
import net.minecraft.world.level.levelgen.FlatLevelSource;
import net.minecraft.world.level.levelgen.DensityFunction;
import net.minecraft.world.level.levelgen.NoiseBasedChunkGenerator;
import net.minecraft.world.level.levelgen.NoiseGeneratorSettings;
import net.minecraft.util.Mth;
import net.minecraft.world.level.biome.Biome;
import net.minecraft.world.level.chunk.ChunkGenerator;
import net.minecraft.world.level.levelgen.Heightmap;
import net.minecraft.world.level.levelgen.RandomState;

final class WorldgenSeedTerrainProvider implements SeedTerrainProvider {
    private static final float WATER_ROUGHNESS_LENGTH_METERS = 0.0003f;
    private static final float PLAINS_ROUGHNESS_LENGTH_METERS = 0.05f;
    private static final float FOREST_ROUGHNESS_LENGTH_METERS = 0.90f;
    private static final float ROCK_ROUGHNESS_LENGTH_METERS = 0.08f;
    private static final float SNOW_ROUGHNESS_LENGTH_METERS = 0.003f;

    private final SeedTerrainProvider fallback = new HashedSeedTerrainProvider();

    @Override
    public TerrainSample sample(ServerLevel world, int blockX, int blockZ) {
        return sample(world,blockX,blockZ,false);
    }

    // Do not invent mountains or oceans in thermal mode when a custom
    // generator cannot answer a height query. Actual measurements still apply.
    @Override
    public TerrainSample sampleForWeather(ServerLevel world, int x, int z) {
        return sample(world,x,z,true);
    }

    private TerrainSample missing(ServerLevel world, int x, int z, boolean thermal) {
        return thermal ? new TerrainSample(world.getSeaLevel(),0.8f,
                PLAINS_ROUGHNESS_LENGTH_METERS,HashedSeedTerrainProvider.SURFACE_CLASS_PLAINS)
                : fallback.sample(world,x,z);
    }

    private TerrainSample sample(ServerLevel world, int blockX, int blockZ, boolean thermal) {
        // Grids that followed players across the seam of a wrapping world ask for columns a period away.
        int period = WorldWrap.periodBlocks(world);
        blockX = WorldWrap.nearest(blockX, 0, period);
        blockZ = WorldWrap.nearest(blockZ, 0, period);
        // Keep integration errors outside the worldgen fallback catch.
        var id = world.dimension().identifier();
        AeroTerrainSample integration = AeroTerrainApi.sample(
                A4mcWorldRef.server(A4mcId.of(id.getNamespace(), id.getPath()), world), blockX, blockZ);
        if (integration.available()) {
            byte surface = switch (integration.surfaceClass()) {
                case WATER -> HashedSeedTerrainProvider.SURFACE_CLASS_WATER;
                case PLAINS -> HashedSeedTerrainProvider.SURFACE_CLASS_PLAINS;
                case FOREST -> HashedSeedTerrainProvider.SURFACE_CLASS_FOREST;
                case ROCK -> HashedSeedTerrainProvider.SURFACE_CLASS_ROCK;
                case SNOW -> HashedSeedTerrainProvider.SURFACE_CLASS_SNOW;
                case UNKNOWN -> throw new IllegalArgumentException("Claimed terrain has unknown surface class");
            };
            return new TerrainSample(integration.terrainHeightBlocks(), integration.biomeTemperature(),
                    integration.roughnessLengthMeters(), surface,
                    surface == HashedSeedTerrainProvider.SURFACE_CLASS_WATER ? 1 : 0, -1);
        }
        try {
            ServerChunkCache chunkManager = world.getChunkSource();
            ChunkGenerator generator = chunkManager.getGenerator();
            RandomState noiseConfig = chunkManager.randomState();
            if (generator == null || noiseConfig == null) {
                return missing(world,blockX,blockZ,thermal);
            }

            // A full getFirstFreeHeight constructs a NoiseChunk per point.
            // For unobserved Overworld columns use the terrain depth field.
            int terrainHeightBlocks;
            if (thermal && generator instanceof NoiseBasedChunkGenerator noise
                    && (noise.stable(NoiseGeneratorSettings.OVERWORLD)
                    || noise.stable(NoiseGeneratorSettings.LARGE_BIOMES)
                    || noise.stable(NoiseGeneratorSettings.AMPLIFIED))) {
                terrainHeightBlocks = preliminaryHeight(noise,noiseConfig,blockX,blockZ);
            } else {
                terrainHeightBlocks = generator.getFirstFreeHeight(
                        blockX,blockZ,Heightmap.Types.WORLD_SURFACE_WG,world,noiseConfig);
            }
            int biomeY = Mth.clamp(
                    terrainHeightBlocks - 1,
                    world.getMinY(),
                    world.getMinY() + world.getHeight() - 1
            );
            Holder<Biome> biomeEntry = world.getUncachedNoiseBiome(
                    Math.floorDiv(blockX, 4),
                    Math.floorDiv(biomeY, 4),
                    Math.floorDiv(blockZ, 4)
            );
            Biome biome = biomeEntry.value();
            float biomeTemperature = biome.getBaseTemperature();
            int seaLevel = world.getSeaLevel();

            byte surfaceClass;
            float roughnessLengthMeters;
            // Flat dimensions can have dry grass far below sea level, or water in a plains biome.
            boolean water = generator instanceof FlatLevelSource flat ? flatWater(flat)
                    : biomeEntry.is(BiomeTags.IS_OCEAN) || biomeEntry.is(BiomeTags.IS_RIVER)
                        || terrainHeightBlocks < seaLevel - 1;
            if (water) {
                if (thermal && generator instanceof NoiseBasedChunkGenerator)
                    terrainHeightBlocks = Math.max(terrainHeightBlocks,seaLevel);
                surfaceClass = HashedSeedTerrainProvider.SURFACE_CLASS_WATER;
                roughnessLengthMeters = WATER_ROUGHNESS_LENGTH_METERS;
            } else if (biomeTemperature < 0.20f && terrainHeightBlocks > seaLevel + 4) {
                surfaceClass = HashedSeedTerrainProvider.SURFACE_CLASS_SNOW;
                roughnessLengthMeters = SNOW_ROUGHNESS_LENGTH_METERS;
            } else if (biomeEntry.is(BiomeTags.IS_FOREST)
                    || biomeEntry.is(BiomeTags.IS_JUNGLE)
                    || biomeEntry.is(BiomeTags.IS_TAIGA)) {
                surfaceClass = HashedSeedTerrainProvider.SURFACE_CLASS_FOREST;
                roughnessLengthMeters = FOREST_ROUGHNESS_LENGTH_METERS;
            } else if (biomeEntry.is(BiomeTags.IS_BADLANDS)
                    || biomeEntry.is(BiomeTags.IS_MOUNTAIN)
                    || terrainHeightBlocks > seaLevel + 72) {
                surfaceClass = HashedSeedTerrainProvider.SURFACE_CLASS_ROCK;
                roughnessLengthMeters = ROCK_ROUGHNESS_LENGTH_METERS;
            } else {
                surfaceClass = HashedSeedTerrainProvider.SURFACE_CLASS_PLAINS;
                roughnessLengthMeters = PLAINS_ROUGHNESS_LENGTH_METERS;
            }

            return new TerrainSample(terrainHeightBlocks, biomeTemperature, roughnessLengthMeters, surfaceClass);
        } catch (RuntimeException ignored) {
            return missing(world,blockX,blockZ,thermal);
        }
    }

    private static int preliminaryHeight(NoiseBasedChunkGenerator generator, RandomState random, int x, int z) {
        var settings = generator.generatorSettings().value();
        int sea = settings.seaLevel();
        // In Overworld noise settings depth changes linearly with Y. Locate
        // its zero crossing without sampling caves or building a NoiseChunk.
        // The surface of an ocean is at sea level. A low estimated floor by
        // itself is not evidence of water, use the river/ocean tags above.
        var depth = random.router().depth();
        double a = depth.compute(new DensityFunction.SinglePointContext(x,sea,z));
        double b = depth.compute(new DensityFunction.SinglePointContext(x,sea+64,z));
        if (!Double.isFinite(a) || !Double.isFinite(b) || a-b<1e-6) return sea;
        int top = settings.noiseSettings().minY()+settings.noiseSettings().height();
        return Math.clamp(Math.round(sea+64*a/(a-b)),sea,top);
    }

    private static boolean flatWater(FlatLevelSource flat) {
        var layers = flat.settings().getLayersInfo();
        for (int i = layers.size()-1; i >= 0; --i) {
            var state = layers.get(i).getBlockState();
            if (!state.isAir()) return state.getFluidState().is(FluidTags.WATER);
        }
        return false;
    }
}
