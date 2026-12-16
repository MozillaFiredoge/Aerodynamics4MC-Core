package com.aerodynamics4mc.runtime;

import net.minecraft.server.level.ServerLevel;

interface SeedTerrainProvider {
    TerrainSample sample(ServerLevel world, int blockX, int blockZ);

    default TerrainSample sampleForWeather(ServerLevel world, int x, int z) {
        return sample(world,x,z);
    }

    record TerrainSample(
        float terrainHeightBlocks,
        float biomeTemperature,
        float roughnessLengthMeters,
        byte surfaceClass,
        float waterFraction,
        int observedColumns
    ) {
        TerrainSample(float height, float temperature, float roughness, byte surfaceClass) {
            this(height, temperature, roughness, surfaceClass,
                    surfaceClass == HashedSeedTerrainProvider.SURFACE_CLASS_WATER ? 1 : 0, 0);
        }
    }
}
