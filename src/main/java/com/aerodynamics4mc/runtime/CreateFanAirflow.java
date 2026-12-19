package com.aerodynamics4mc.runtime;

import com.aerodynamics4mc.ModTemplate;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.level.block.state.BlockState;

import java.lang.reflect.Field;
import java.lang.reflect.Method;

/** Read-only Create 6 bridge. No linkage to Sable or the optional aircraft module. */
final class CreateFanAirflow {
    private static final String FAN = "com.simibubi.create.content.kinetics.fan.EncasedFanBlockEntity";
    private static final Access ACCESS = findAccess();
    private static boolean failed;

    private record Access(Class<?> type, Method speed, Method current, Field direction, Field pushing, Field range) {}

    private CreateFanAirflow() {}

    private static Access findAccess() {
        if (!ModTemplate.xplat().isModLoaded("create")) return null;
        try {
            Class<?> type = Class.forName(FAN, false, CreateFanAirflow.class.getClassLoader());
            Method current = type.getMethod("getAirCurrent");
            Class<?> air = current.getReturnType();
            return new Access(type, type.getMethod("getSpeed"), current,
                    air.getField("direction"), air.getField("pushing"), air.getField("maxDistance"));
        } catch (ReflectiveOperationException | LinkageError e) {
            ModTemplate.LOGGER.warn("Cannot read Create fan currents. Disabling the fan bridge.", e);
            return null;
        }
    }

    static boolean available() {
        return ACCESS != null && !failed;
    }

    static boolean isFan(BlockState state) {
        if (!state.hasBlockEntity()) return false;
        var id = BuiltInRegistries.BLOCK.getKey(state.getBlock());
        return "create".equals(id.getNamespace()) && "encased_fan".equals(id.getPath());
    }

    /** Positive out of the face, negative into it. Create owns obstructions and processing media. */
    static FanAirflow.Outlet outlet(ServerLevel world, BlockPos fan) {
        if (!available()) return null;
        Object entity = world.getBlockEntity(fan);
        if (!ACCESS.type.isInstance(entity)) return null;
        try {
            Object current = ACCESS.current.invoke(entity);
            if (current == null || !(ACCESS.direction.get(current) instanceof Direction outward)) return null;
            double range = ACCESS.range.getFloat(current);
            if (!(range >= 0.5) || !Double.isFinite(range)) return null;
            double rpm = Math.abs(((Number) ACCESS.speed.invoke(entity)).doubleValue());
            // Gameplay calibration, not a change to Create's own entity velocity or processing time.
            if (!(rpm > 0) || !Double.isFinite(rpm)) return null;
            double speed = Math.min(8, rpm / 32);
            return new FanAirflow.Outlet(outward, ACCESS.pushing.getBoolean(current) ? speed : -speed, range, true);
        } catch (ReflectiveOperationException | RuntimeException | LinkageError e) {
            failed = true;
            ModTemplate.LOGGER.warn("Cannot sample Create fan currents. Disabling the fan bridge.", e);
            return null;
        }
    }
}
