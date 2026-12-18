package com.aerodynamics4mc.block;

import net.minecraft.core.BlockPos;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.entity.BlockEntity;
import net.minecraft.world.level.block.state.BlockState;

public final class RoomGaugeBlockEntity extends BlockEntity {
    private static final String TEMPERATURE = "InsideK";
    private static final String GROWTH = "CropSeconds";
    private double insideK;
    private double cropSeconds;

    double cropSeconds() { return cropSeconds; }

    public RoomGaugeBlockEntity(BlockPos pos, BlockState state) {
        super(ModBlocks.ROOM_GAUGE_BLOCK_ENTITY/*? neoforge{ */.get()/*?} */, pos, state);
    }

    double savedTemperature() { return insideK; }

    void remember(double temperature) {
        if (Math.abs(insideK - temperature) >= .05) {
            insideK = temperature;
            setChanged();
        }
    }

    public static void tick(Level level, BlockPos pos, BlockState state, RoomGaugeBlockEntity gauge) {
        if (!(level instanceof ServerLevel world) || !RoomClimate.due(world.getGameTime(), pos, 1)) return;
        var sample = RoomClimate.monitor(world, RoomGaugeBlock.interior(pos, state));
        if (sample == null) return; // Retry next cycle without clearing the comparator or granting crop time.
        var room = sample.reading();
        int reading = RoomGaugeBlock.reading(state, room);
        if (room == null) gauge.remember(0);
        if (room != null && room.greenhouse() != null) {
            double next = Greenhouse.tend(world, room.greenhouse(), pos, gauge.cropSeconds);
            if (next != gauge.cropSeconds) {
                gauge.cropSeconds = next;
                gauge.setChanged();
            }
        }
        if (reading != state.getValue(RoomGaugeBlock.READING)) {
            world.setBlockAndUpdate(pos, state.setValue(RoomGaugeBlock.READING, reading));
        }
    }

    @Override
    //? >=1.21.11 {
    protected void loadAdditional(net.minecraft.world.level.storage.ValueInput data) {
        super.loadAdditional(data);
        insideK = data.getDoubleOr(TEMPERATURE, 0);
        cropSeconds = data.getDoubleOr(GROWTH, 0);
    //?} else {
    /*protected void loadAdditional(net.minecraft.nbt.CompoundTag data, net.minecraft.core.HolderLookup.Provider provider) {
        super.loadAdditional(data, provider);
        insideK = data.getDouble(TEMPERATURE);
        cropSeconds = data.getDouble(GROWTH);
    *///?}
        if (!(cropSeconds >= 0 && cropSeconds < Greenhouse.STEP)) cropSeconds = 0;
        if (!Double.isFinite(insideK) || insideK < 180 || insideK > 4000) insideK = 0;
    }

    @Override
    //? >=1.21.11 {
    protected void saveAdditional(net.minecraft.world.level.storage.ValueOutput data) {
        super.saveAdditional(data);
    //?} else {
    /*protected void saveAdditional(net.minecraft.nbt.CompoundTag data, net.minecraft.core.HolderLookup.Provider provider) {
        super.saveAdditional(data, provider);
    *///?}
        if (cropSeconds > 0) data.putDouble(GROWTH, cropSeconds);
        if (insideK > 0) data.putDouble(TEMPERATURE, insideK);
    }
}
