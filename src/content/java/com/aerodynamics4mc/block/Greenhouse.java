package com.aerodynamics4mc.block;

import net.minecraft.core.BlockPos;
import net.minecraft.core.particles.ParticleTypes;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.CropBlock;
import net.minecraft.world.level.block.FarmBlock;
import net.minecraft.world.level.block.StainedGlassBlock;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.levelgen.Heightmap;

import java.util.ArrayList;
import java.util.List;

/** A glass roof admits heat. A wall gauge opts the room into supplementary crop growth. */
public final class Greenhouse {
    private Greenhouse() {}

    // In-game crop seconds under clear noon light for one extra age step shared by the bed.
    static final double STEP = 120;
    private static final double MIN_LIGHT = .20;
    private static final double MIN_K = 273.15 + 18;
    private static final double MAX_K = 273.15 + 28;

    public enum Status { GAUGE, ROOF, SHADE, NIGHT, COLD, HOT, EMPTY, RIPE, DRY, PAUSED, GROWING }

    public record Reading(int glass, int exposed, double light, int planted, List<BlockPos> eligible,
                          Status status, BlockPos controller, int progress) {
        public double watts() { return RoomHeat.solarWatts(exposed, light); }
    }

    static boolean crop(BlockState state) {
        return state.is(Blocks.WHEAT) || state.is(Blocks.CARROTS) || state.is(Blocks.POTATOES)
                || state.is(Blocks.BEETROOTS);
    }

    static boolean glass(BlockState state) {
        return state.is(Blocks.GLASS) || state.getBlock() instanceof StainedGlassBlock;
    }

    static boolean exposed(ServerLevel world, BlockPos pos) {
        var chunk = world.getChunkSource().getChunkNow(pos.getX() >> 4, pos.getZ() >> 4);
        return chunk != null && chunk.getHeight(Heightmap.Types.WORLD_SURFACE, pos.getX(), pos.getZ()) == pos.getY();
    }

    private static boolean watered(ServerLevel world, BlockPos pos) {
        var soil = RoomEnvelope.loaded(world, pos.below());
        return soil != null && soil.is(Blocks.FARMLAND) && soil.getValue(FarmBlock.MOISTURE) > 0;
    }

    // A lamp or a glass wall cannot substitute for a clear vertical path to the sun.
    private static boolean underGlass(ServerLevel world, BlockPos pos) {
        for (int y = 1; y <= RoomEnvelope.MAX_HEIGHT; y++) {
            var above = pos.above(y);
            var state = RoomEnvelope.loaded(world, above);
            if (state == null) return false;
            if (!state.isAir()) return glass(state) && exposed(world, above);
        }
        return false;
    }

    private static boolean enabled(ServerLevel world) {
        //? >=1.21.11 {
        return world.getGameRules().get(net.minecraft.world.level.gamerules.GameRules.RANDOM_TICK_SPEED) > 0;
        //?} else {
        /*return world.getGameRules().getInt(net.minecraft.world.level.GameRules.RULE_RANDOMTICKING) > 0;
        *///?}
    }

    static Reading inspect(ServerLevel world, RoomEnvelope room, List<RoomGaugeBlockEntity> meters,
                           double light, double insideK) {
        if (room.glass() == 0 && room.crops().isEmpty()) return null;
        // Traversal order depends on which player, fire or dial requested this reading.
        RoomGaugeBlockEntity owner = null;
        for (var meter : meters) {
            if (owner == null || meter.getBlockPos().compareTo(owner.getBlockPos()) < 0) owner = meter;
        }
        var eligible = new ArrayList<BlockPos>();
        int young = 0, wet = 0;
        for (var pos : room.crops()) {
            var state = RoomEnvelope.loaded(world, pos);
            if (state == null || !(state.getBlock() instanceof CropBlock crop) || crop.isMaxAge(state)) continue;
            young++;
            if (!watered(world, pos)) continue;
            wet++;
            if (room.exposed() > 0 && underGlass(world, pos)) eligible.add(pos);
        }
        Status status;
        if (owner == null) status = Status.GAUGE;
        else if (room.glass() == 0) status = Status.ROOF;
        else if (room.exposed() == 0) status = Status.SHADE;
        else if (room.crops().isEmpty()) status = Status.EMPTY;
        else if (young == 0) status = Status.RIPE;
        else if (wet == 0) status = Status.DRY;
        else if (eligible.isEmpty()) status = Status.SHADE;
        else if (!enabled(world)) status = Status.PAUSED;
        else if (light < MIN_LIGHT) status = Status.NIGHT;
        else if (insideK < MIN_K) status = Status.COLD;
        else if (insideK > MAX_K) status = Status.HOT;
        else status = Status.GROWING;
        return new Reading(room.glass(), room.exposed(), light, room.crops().size(), List.copyOf(eligible), status,
                owner == null ? null : owner.getBlockPos(), owner == null ? 0 : (int) (100 * owner.cropSeconds() / STEP));
    }

    // Only the elected dial's scheduled callback spends light. A meter click cannot advance crops.
    static double tend(ServerLevel world, Reading bed, BlockPos dial, double credit) {
        if (!dial.equals(bed.controller()) || bed.status() != Status.GROWING) return credit;
        double earned = .5 * bed.light() * bed.eligible().size();
        if (credit + earned < STEP) return credit + earned;
        var pos = bed.eligible().get(world.getRandom().nextInt(bed.eligible().size()));
        var state = RoomEnvelope.loaded(world, pos);
        if (state == null || !crop(state) || !enabled(world) || !watered(world, pos)
                || !underGlass(world, pos) || world.getRawBrightness(pos, 0) < 9) return credit;
        CropBlock crop = (CropBlock) state.getBlock();
        if (crop.isMaxAge(state) || !world.setBlock(pos, crop.getStateForAge(crop.getAge(state) + 1), 2)) return credit;
        world.sendParticles(ParticleTypes.HAPPY_VILLAGER, pos.getX() + .5, pos.getY() + .75, pos.getZ() + .5,
                12, .24, .25, .24, .025);
        return credit + earned - STEP;
    }
}
