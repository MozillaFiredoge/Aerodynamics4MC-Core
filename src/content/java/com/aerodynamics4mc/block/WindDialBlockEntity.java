package com.aerodynamics4mc.block;

import com.aerodynamics4mc.runtime.AeroServerRuntime;
import com.aerodynamics4mc.runtime.FanAirflow;
import com.aerodynamics4mc.runtime.MovingAir;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.core.HolderLookup;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.network.protocol.game.ClientboundBlockEntityDataPacket;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.entity.BlockEntity;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.phys.Vec3;

/** Measures local horizontal flow. Only the two mode switches are persistent (in block state). */
public final class WindDialBlockEntity extends BlockEntity {
    private static final int PULSE_PERIOD = 40;
    private static final int SAMPLE_PERIOD = 5;
    private static final double LEVELS_PER_MPS = 5;
    private Vec3 localWind = Vec3.ZERO;
    private boolean sampled, muted;
    private int eastPower, southPower;
    private double lastAngle, angle;

    public WindDialBlockEntity(BlockPos pos, BlockState state) {
        super(ModBlocks.WIND_DIAL_BLOCK_ENTITY/*? neoforge{ */.get()/*?} */, pos, state);
    }

    public static void tick(Level level, BlockPos pos, BlockState state, WindDialBlockEntity dial) {
        if (level.isClientSide()) {
            dial.animate();
        } else if (level instanceof ServerLevel world) {
            if (!dial.sampled || Math.floorMod(world.getGameTime() + pos.asLong(), SAMPLE_PERIOD) == 0) {
                dial.sampleNow(world, state);
            } else if (state.getValue(WindDialBlock.PULSE)) {
                dial.outputs(world, state);
            }
        }
    }

    public void sampleNow(ServerLevel world, BlockState state) {
        BlockPos above = worldPosition.above();
        var frame = MovingAir.at(world, Vec3.atCenterOf(above), null);
        Vec3 wind;
        if (frame != null) {
            var reading = frame.read(world);
            wind = state.getValue(WindDialBlock.APPARENT) ? reading.local() : frame.toDeck().apply(reading.ground());
        } else {
            var weather = AeroServerRuntime.sampleExposedWind(world, above);
            var jet = FanAirflow.measure(world, above).velocity();
            wind = new Vec3(weather.meanX() + jet.x, 0, weather.meanZ() + jet.z);
        }

        // The display and the relay use the same centimetre-per-second reading.
        int oldSpeed = speedSignal();
        var next = new Vec3(Math.round(wind.x * 100) / 100.0, 0, Math.round(wind.z * 100) / 100.0);
        boolean disable = world.getDirectSignal(above, Direction.UP) > 0
                || world.getDirectSignal(worldPosition.below(), Direction.DOWN) > 0;
        boolean changed = !sampled || !localWind.equals(next) || muted != disable;
        localWind = next;
        muted = disable;
        outputs(world, state);
        if (!sampled || oldSpeed != speedSignal()) {
            world.updateNeighbourForOutputSignal(worldPosition, state.getBlock());
        }
        if (changed) world.sendBlockUpdated(worldPosition, state, state, Block.UPDATE_CLIENTS);
        sampled = true;
    }

    private void outputs(ServerLevel world, BlockState state) {
        long phase = state.getValue(WindDialBlock.PULSE) ? Math.floorMod(world.getGameTime(), PULSE_PERIOD) : 0;
        int x = output(localWind.x, phase);
        int z = output(localWind.z, phase);
        if (sampled && x == eastPower && z == southPower) return;
        eastPower = x;
        southPower = z;
        world.updateNeighborsAt(worldPosition, state.getBlock());
    }

    private static int strength(double speed) {
        return Math.min(15, (int) Math.round(speed * LEVELS_PER_MPS));
    }

    // Each level is four ticks of a two-second cycle. A steady signal is sampled at phase zero.
    private int output(double component, long phase) {
        int power = strength(Math.abs(component));
        if (muted || phase >= 4L * power) return 0;
        return component < 0 ? -power : power;
    }

    public int signal(Direction side) {
        return Math.max(0, side.getStepX() * eastPower + side.getStepZ() * southPower);
    }

    public int speedSignal() { return strength(localWind.horizontalDistance()); }
    public Vec3 localWind() { return localWind; }
    public boolean muted() { return muted; }

    private double along(Direction axis) {
        return axis.getStepX() * localWind.x + axis.getStepZ() * localWind.z;
    }

    public double forward() { return along(getBlockState().getValue(WindDialBlock.FACING).getOpposite()); }
    public double right() { return along(getBlockState().getValue(WindDialBlock.FACING).getCounterClockWise()); }

    // Smooth only the needle, never the transmitted wind or the server's relay.
    private void animate() {
        lastAngle = angle;
        if (localWind.horizontalDistanceSqr() < 0.0025) return;
        double delta = Math.atan2(right(), forward()) - angle;
        angle += Math.atan2(Math.sin(delta), Math.cos(delta)) * 0.33;
    }

    public double angle(float partial) { return lastAngle + partial * (angle - lastAngle); }

    @Override
    public ClientboundBlockEntityDataPacket getUpdatePacket() {
        return ClientboundBlockEntityDataPacket.create(this);
    }

    @Override
    public CompoundTag getUpdateTag(HolderLookup.Provider registries) {
        CompoundTag tag = new CompoundTag();
        tag.putInt("WindX", (int) Math.round(localWind.x * 100));
        tag.putInt("WindZ", (int) Math.round(localWind.z * 100));
        tag.putBoolean("Muted", muted);
        return tag;
    }

    @Override
    //? >=1.21.11 {
    protected void loadAdditional(net.minecraft.world.level.storage.ValueInput tag) {
        super.loadAdditional(tag);
        localWind = new Vec3(tag.getIntOr("WindX", 0) / 100.0, 0, tag.getIntOr("WindZ", 0) / 100.0);
        muted = tag.getBooleanOr("Muted", false);
    //?} else {
    /*protected void loadAdditional(CompoundTag tag, HolderLookup.Provider registries) {
        super.loadAdditional(tag, registries);
        localWind = new Vec3(tag.getInt("WindX") / 100.0, 0, tag.getInt("WindZ") / 100.0);
        muted = tag.getBoolean("Muted");
    *///?}
    }
}
