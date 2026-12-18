package com.aerodynamics4mc.runtime;

import net.minecraft.core.BlockPos;

/** A vane reports its column and its eight neighbours, even if the ground is sheltered. */
public record StormWatch(float cloudMm, float rainMmHour, float nearbyMmHour) {
    public enum Stage { CLEAR, CLOUD, NEARBY, LOCAL }

    public Stage stage() {
        if (rainMmHour >= 0.085f) return Stage.LOCAL;
        if (nearbyMmHour >= 0.01f) return Stage.NEARBY;
        if (cloudMm >= MoistAtmosphere.WATCH_MM) return Stage.CLOUD;
        return Stage.CLEAR;
    }

    public int signal() {
        return switch (stage()) {
            case CLEAR -> 0;
            case CLOUD -> 5;
            case NEARBY -> 10;
            case LOCAL -> 15;
        };
    }

    static StormWatch read(ThermalDomain.Frame frame, BlockPos pos) {
        var local = frame == null ? null : frame.at(pos);
        if (local == null) return null;
        float nearby = 0;
        for (int x = -1; x <= 1; x++) for (int z = -1; z <= 1; z++) {
            if (x == 0 && z == 0) continue;
            var neighbour = frame.at(pos.offset(x * frame.spacing(), 0, z * frame.spacing()));
            if (neighbour != null) nearby = Math.max(nearby, neighbour.rainMmHour());
        }
        return new StormWatch(local.cloudMm(), local.rainMmHour(), nearby);
    }
}
