package com.aerodynamics4mc.client;

import com.aerodynamics4mc.network.packet.AeroMesoscaleMapPacket;
import net.minecraft.resources.ResourceLocation;

/** Exercise the same layer decoder and section sampler used by the chart. */
public final class MapWindClientContractTest {
    private static AeroMesoscaleMapPacket layer(int cell, int level, int radius, short[] packed) {
        return new AeroMesoscaleMapPacket(ResourceLocation.fromNamespaceAndPath("test", "course"),
                3, 2, level, cell, 16, radius, -5, -1, 63, -5, -1, 400L, false, packed);
    }

    public static void main(String[] args) {
        var first = new ClientMeteorologicalMapData();
        var second = new ClientMeteorologicalMapData();
        int count = AeroMesoscaleMapPacket.CHANNEL_COUNT;
        short[] packed = new short[9 * count];
        for (int z = 0; z < 3; z++) {
            packed[(3 + z) * count + AeroMesoscaleMapPacket.CH_WIND_X] = 1600;
        }
        var valid = layer(64, 0, 1, packed);
        first.update(valid);
        second.update(valid);
        var line = CourseWind.read(1, 1, 2, 1,
                (x, z) -> first.windX(first.latest(), x, z),
                (x, z) -> first.windZ(first.latest(), x, z));
        if (!"tail".equals(line.outward()) || !"head".equals(line.returning()) || !"end".equals(line.lullLocation())) {
            throw new AssertionError("Transposed or reversed map field");
        }
        for (var invalid : new AeroMesoscaleMapPacket[]{
                null, layer(0, 0, 1, packed), layer(64, 2, 1, packed), layer(64, 0, 3, packed),
                layer(64, 0, 1, new short[packed.length - 1])}) {
            first.update(valid);
            first.update(invalid);
            if (first.latest() != null || second.latest() != valid) throw new AssertionError("Invalid chart retained");
        }
        System.out.println("CHART_PASS independent receivers, packed route, invalid layers");
    }
}
