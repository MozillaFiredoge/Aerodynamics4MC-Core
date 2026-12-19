package com.aerodynamics4mc.block;

import com.aerodynamics4mc.api.GameplayWindSample;
import com.aerodynamics4mc.api.SamplePolicy;
import com.aerodynamics4mc.api.minecraft.AeroMinecraftWindApi;
import com.aerodynamics4mc.runtime.AeroServerRuntime;
import com.aerodynamics4mc.runtime.FanAirflow;
import net.minecraft.core.BlockPos;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.entity.BlockEntity;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.phys.Vec3;


public class WindTurbineProbeBlockEntity extends BlockEntity {
    private static final long SAMPLE_INTERVAL_TICKS = 20L;
    private static final double AIR_DENSITY_KG_PER_M3 = 1.225;
    // Virtual large rotor keeps the v0.1 API demo observable even under gentle L1 wind.
    private static final double ROTOR_AREA_M2 = 64.0;
    private static final double POWER_COEFFICIENT = 0.35;
    private static final double CUT_IN_SPEED_MPS = 0.1;
    private static final double RATED_POWER_WATTS = 60.0;

    private GameplayWindSample lastSample = GameplayWindSample.ZERO;
    private double lastPowerWatts;
    private double lastFanSpeed;
    private long lastSampleTick = -1L;

    public WindTurbineProbeBlockEntity(BlockPos pos, BlockState state) {
        super(ModBlocks.WIND_TURBINE_PROBE_BLOCK_ENTITY/*? neoforge{ */.get()/*?} */, pos, state);
    }

    public static void tick(Level world, BlockPos pos, BlockState state, WindTurbineProbeBlockEntity blockEntity) {
        if (!(world instanceof ServerLevel serverWorld)) {
            return;
        }
        long time = serverWorld.getGameTime();
        if (Math.floorMod(time + pos.asLong(), SAMPLE_INTERVAL_TICKS) != 0L) {
            return;
        }
        blockEntity.sampleNow(serverWorld, state);
    }

    public void sampleNow(ServerLevel world, BlockState state) {
        BlockPos samplePos = worldPosition.above();
        lastSampleTick = world.getGameTime();
        int power;
        if (state.getValue(WindTurbineProbeBlock.TUNNEL_MODE)) {
            var line = WindLine.at(world, samplePos);
            if (line != null) {
                lastFanSpeed = line.read(world).velocity().length();
            } else {
                var jet = FanAirflow.measure(world, samplePos);
                var draft = ChimneyDraft.sample(world, samplePos);
                lastFanSpeed = jet.velocity().add(draft.velocity()).length();
                if (lastFanSpeed == 0) lastFanSpeed = RoomClimate.speedAtOpening(world, samplePos);
            }
            lastSample = GameplayWindSample.ZERO;
            lastPowerWatts = 0.0;
            power = (int) Math.round(15.0 * Math.min(1.0, lastFanSpeed / AeroServerRuntime.runtimeFanSpeedMetersPerSecond()));
        } else {
            lastSample = AeroMinecraftWindApi.sampleGameplay(world, Vec3.atCenterOf(samplePos), SamplePolicy.SERVER_COARSE_ONLY);
            lastFanSpeed = 0.0;
            lastPowerWatts = lastSample.hasFlow() ? estimatePowerWatts(lastSample) : 0.0;
            power = redstoneFromPower(lastPowerWatts);
        }
        if (power != state.getValue(WindTurbineProbeBlock.POWER)) {
            world.setBlockAndUpdate(worldPosition, state.setValue(WindTurbineProbeBlock.POWER, power));
        }
    }

    public GameplayWindSample lastSample() {
        return lastSample;
    }

    public double lastPowerWatts() {
        return lastPowerWatts;
    }

    public int redstonePower() {
        return getBlockState().getValue(WindTurbineProbeBlock.POWER);
    }

    public double lastFanSpeed() {
        return lastFanSpeed;
    }

    public long lastSampleTick() {
        return lastSampleTick;
    }

    public boolean hasSample() {
        return lastSampleTick >= 0L && lastSample.hasFlow();
    }

    private static double estimatePowerWatts(GameplayWindSample sample) {
        double speed = Math.max(0.0, sample.effectiveSpeedMetersPerSecond() - CUT_IN_SPEED_MPS);
        double rawPower = 0.5 * AIR_DENSITY_KG_PER_M3 * ROTOR_AREA_M2 * POWER_COEFFICIENT * speed * speed * speed;
        double shelterDerate = 1.0 - clamp01(sample.shelterFactor()) * 0.65;
        double turbulenceDerate = 1.0 / (1.0 + Math.max(0.0, sample.turbulenceIntensity()) * 0.18);
        double confidenceDerate = clamp01(sample.confidence());
        return Math.max(0.0, rawPower * shelterDerate * turbulenceDerate * confidenceDerate);
    }

    private static int redstoneFromPower(double powerWatts) {
        if (!(powerWatts > 0.0) || !Double.isFinite(powerWatts)) {
            return 0;
        }
        return (int) Math.round(clamp01(powerWatts / RATED_POWER_WATTS) * 15.0);
    }

    private static double clamp01(double value) {
        if (!Double.isFinite(value)) {
            return 0.0;
        }
        return Math.max(0.0, Math.min(1.0, value));
    }
}
