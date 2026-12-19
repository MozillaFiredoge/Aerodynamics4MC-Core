package com.aerodynamics4mc.runtime;

import com.aerodynamics4mc.api.GameplayWindSample;
import net.minecraft.core.BlockPos;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.level.Level;
import net.minecraft.world.phys.Vec3;

import java.util.UUID;
import java.util.function.UnaryOperator;

/** Optional moving reference frame shared by server instruments and client pennants. */
public final class MovingAir {
    private static volatile Locator locator;
    private static volatile JetReader jetReader;

    private MovingAir() {}

    @FunctionalInterface
    public interface Locator {
        Frame locate(Level world, Vec3 point, Entity rider);
    }

    @FunctionalInterface
    public interface JetReader {
        FanAirflow.Measurement sample(ServerLevel world, Vec3 point, UUID exclude);
    }

    public static void register(Locator provider, JetReader jets) {
        locator = provider;
        jetReader = jets;
    }

    static boolean hasJets() {
        return jetReader != null;
    }

    static FanAirflow.Measurement jets(ServerLevel world, Vec3 point, UUID exclude) {
        JetReader provider = jetReader;
        return provider == null ? FanAirflow.Measurement.STILL : provider.sample(world, point, exclude);
    }

    public static Frame at(Level world, Vec3 point, Entity rider) {
        Locator provider = locator;
        return provider == null ? null : provider.locate(world, point, rider);
    }

    /** World axes, m/s. Point velocity includes rotation; ground track uses the body's translation. */
    public record Frame(UUID body, Vec3 worldPoint, Vec3 pointVelocity, UnaryOperator<Vec3> toDeck, Vec3 linearVelocity) {
        public Frame(UUID body, Vec3 worldPoint, Vec3 pointVelocity, UnaryOperator<Vec3> toDeck) {
            this(body, worldPoint, pointVelocity, toDeck, pointVelocity);
        }

        public Vec3 apparent(Vec3 air) {
            return new Vec3(air.x - pointVelocity.x, 0, air.z - pointVelocity.z);
        }

        FanAirflow.Measurement externalJets(ServerLevel world) {
            return FanAirflow.measureFixed(world, BlockPos.containing(worldPoint))
                    .withIncoming(jets(world, worldPoint, body), null);
        }

        public Reading read(ServerLevel world) {
            BlockPos pos = BlockPos.containing(worldPoint);
            var weather = AeroServerRuntime.sampleExposedWind(world, pos);
            Vec3 jet = externalJets(world).velocity();
            Vec3 ground = new Vec3(weather.meanX() + jet.x, 0, weather.meanZ() + jet.z);
            Vec3 relative = apparent(ground);
            return new Reading(pos, weather, ground, relative, toDeck.apply(relative));
        }
    }

    public record Reading(BlockPos position, GameplayWindSample weather, Vec3 ground, Vec3 apparent, Vec3 local) {}
}
