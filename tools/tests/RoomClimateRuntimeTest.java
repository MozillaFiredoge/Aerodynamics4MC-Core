package com.aerodynamics4mc.runtime;

import com.aerodynamics4mc.block.ModBlocks;
import com.aerodynamics4mc.block.RoomClimate;
import com.aerodynamics4mc.block.RoomGaugeBlock;
import com.aerodynamics4mc.block.WindCatcherBlock;
import com.aerodynamics4mc.block.WindTurbineProbeBlock;
import com.aerodynamics4mc.block.WindTurbineProbeBlockEntity;
import java.util.Locale;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.network.chat.contents.TranslatableContents;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.entity.BlockEntityType;
import net.minecraft.world.level.block.state.properties.BlockStateProperties;

/** Tick vanilla fires and gauges in a 5 × 5 × 4 cabin, with a controlled L1 field. */
public final class RoomClimateRuntimeTest {
    private static void check(boolean condition, String message) {
        if (!condition) throw new AssertionError(message);
    }

    public static void run(ServerLevel world) {
        var center = WindTunnelRuntimeTest.fixture(world, 8, 120, 8);
        var grid = WindLineRuntimeTest.grid();
        var previous = AeroServerRuntime.mesoscaleMetGrids.put(world.dimension(), grid);
        long start = world.getGameTime();
        try {
            test(world, center, grid);
        } finally {
            world.getServer().getWorldData().overworldData().setGameTime(start);
            if (previous == null) AeroServerRuntime.mesoscaleMetGrids.remove(world.dimension());
            else AeroServerRuntime.mesoscaleMetGrids.put(world.dimension(), previous);
            grid.close();
        }
    }

    private static void tick(ServerLevel level, BlockPos fire, BlockPos gauge, int seconds) {
        var clock = level.getServer().getWorldData().overworldData();
        var type = ModBlocks.ROOM_GAUGE_BLOCK_ENTITY.get();
        for (int k = 0; k < seconds * 20; k++) {
            clock.setGameTime(level.getGameTime() + 1);
            var camp = level.getBlockState(fire);
            if (camp.getValue(BlockStateProperties.LIT)) {
                camp.getTicker(level, BlockEntityType.CAMPFIRE).tick(level, fire, camp, BlockEntityType.CAMPFIRE.getBlockEntity(level, fire));
            }
            var dial = level.getBlockState(gauge);
            dial.getTicker(level, type).tick(level, gauge, dial, type.getBlockEntity(level, gauge));
        }
    }

    private static void test(ServerLevel world, BlockPos fire, MesoscaleGrid grid) {
        var wood = Blocks.SPRUCE_PLANKS.defaultBlockState();
        var air = Blocks.AIR.defaultBlockState();
        var camp = Blocks.CAMPFIRE.defaultBlockState().setValue(BlockStateProperties.LIT, true);
        var window = Blocks.OAK_FENCE_GATE.defaultBlockState().setValue(BlockStateProperties.OPEN, true);
        var hatch = Blocks.OAK_TRAPDOOR.defaultBlockState().setValue(BlockStateProperties.OPEN, true);
        var low = fire.south(3).east().above();
        var rear = fire.north(3).east().above();
        var top = fire.above(4).west();
        var face = fire.south(3).above(2);
        for (int i = -3; i <= 3; i++) for (int j = -3; j <= 3; j++) for (int h = -1; h <= 4; h++) {
            var wall = Math.abs(i) == 3 || Math.abs(j) == 3 || h == -1 || h == 4;
            world.setBlockAndUpdate(fire.offset(i, h, j), wall ? wood : air);
        }
        WindLineRuntimeTest.wind(world, fire, grid, 0);
        world.setBlockAndUpdate(fire, camp);
        var dial = ModBlocks.ROOM_GAUGE_BLOCK.get().defaultBlockState().setValue(RoomGaugeBlock.FACING, Direction.SOUTH);
        world.setBlockAndUpdate(face, dial);
        var cold = RoomClimate.measure(world, fire);
        check(cold != null && cold.volume() == 100 && cold.fires() == 1 && cold.rise() == 0, "cold start " + cold);
        tick(world, fire, face, 60);
        var sealed = RoomClimate.measure(world, fire);
        check(sealed.vents().isEmpty() && Math.abs(sealed.rise() - 22.05) < .1, "heat budget " + sealed);
        var state = world.getBlockState(face);
        check(state.getAnalogOutputSignal(world, face) == sealed.signal(), "comparator");
        world.setBlockAndUpdate(face.west(), dial);
        var other = RoomClimate.measure(world, face.west().north());
        check(Math.abs(other.rise() - sealed.rise()) < 1e-7, "extra gauge added heat");
        world.setBlockAndUpdate(low, window);
        world.setBlockAndUpdate(rear, window);
        var still = RoomClimate.measure(world, fire);
        check(still.vents().size() == 2 && still.exchange() == 0, "wind invented " + still);
        WindLineRuntimeTest.wind(world, fire, grid, -2);
        var cross = RoomClimate.measure(world, fire);
        check(cross.vent(low).inward() > .5 && cross.vent(rear).inward() < -.5, "crossflow " + cross);
        WindLineRuntimeTest.wind(world, fire, grid, 2);
        check(RoomClimate.measure(world, fire).vent(low).inward() < 0, "wind reversal");
        world.setBlockAndUpdate(rear, window.setValue(BlockStateProperties.OPEN, false));
        WindLineRuntimeTest.wind(world, fire, grid, 0);
        world.setBlockAndUpdate(top, hatch);
        var stack = RoomClimate.measure(world, fire);
        check(stack.vent(low).inward() > .5 && stack.vent(top).inward() < -.5, "no calm stack " + stack);
        tick(world, fire, face, 60);
        world.setBlockAndUpdate(low.below(), ModBlocks.WIND_TURBINE_PROBE_BLOCK.get().defaultBlockState()
                .setValue(WindTurbineProbeBlock.TUNNEL_MODE, true));
        var warm = RoomClimate.measure(world, fire);
        var probe = (WindTurbineProbeBlockEntity) world.getBlockEntity(low.below());
        probe.sampleNow(world, probe.getBlockState());
        check(Math.abs(probe.lastFanSpeed() - warm.exchange()) < 1e-6 && probe.redstonePower() > 0, "vent probe");
        check(warm.rise() < sealed.rise() - 7 && warm.rise() > 12, "heat did not respond " + warm);
        var player = new WindTunnelRuntimeTest.TestPlayer(world);
        player.setPos(face.getX(), face.getY(), face.getZ() + 2);
        WindTunnelRuntimeTest.use(world, player, face, Direction.SOUTH, new ItemStack(ModBlocks.WIND_METER_ITEM.get()));
        check(player.overlay != null && player.overlay.getContents() instanceof TranslatableContents text
                && text.getKey().endsWith("room_gauge.reading"), "meter missed room");
        player.setPos(fire.getX() + 1.5, fire.getY(), fire.getZ() + 1.5);
        player.overlay = null;
        var held = player.getMainHandItem();
        for (int i = 0; i < 20; i++) {
            held.getItem().inventoryTick(held, world, player, 0, true);
            world.getServer().getWorldData().overworldData().setGameTime(world.getGameTime() + 1);
        }
        check(player.overlay != null, "held wind meter missed room");
        var goal = world.getServer().getAdvancements().get(ModBlocks.WIND_METER_ID.withPath("wind_tunnel/room_air"));
        check(goal != null && player.getAdvancements().getOrStartProgress(goal).isDone(), "missing goal");
        world.setBlockAndUpdate(top, hatch.setValue(BlockStateProperties.OPEN, false));
        check(RoomClimate.measure(world, fire).exchange() == 0, "closed hatch leaked");
        world.setBlockAndUpdate(top, air);
        world.setBlockAndUpdate(low, air);
        check(RoomClimate.measure(world, fire).exchange() > .5, "plain roof/window openings");
        // Raise the hood above the roof so its mouth is clear. Leave only the leeward window open.
        var hood = top.above();
        world.setBlockAndUpdate(low, wood);
        world.setBlockAndUpdate(rear, window);
        world.setBlockAndUpdate(hood, ModBlocks.WIND_CATCHER_BLOCK.get().defaultBlockState()
                .setValue(WindCatcherBlock.FACING, Direction.SOUTH));
        WindLineRuntimeTest.wind(world, fire, grid, -4);
        var ram = RoomClimate.measure(world, fire);
        check(ram.vent(hood) != null && ram.vent(hood).inward() > 0, "hood didn't overcome buoyancy " + ram);
        world.setBlockAndUpdate(hood.south(), wood);
        check(RoomClimate.measure(world, fire).exchange() == 0, "blocked hood");
        world.setBlockAndUpdate(hood.south(), air);
        world.setBlockAndUpdate(hood, air);
        world.setBlockAndUpdate(top, hatch);
        WindLineRuntimeTest.wind(world, fire, grid, 0);
        world.setBlockAndUpdate(fire.east(), camp);
        check(RoomClimate.measure(world, fire).fires() == 2, "fire count");
        world.setBlockAndUpdate(fire.east(), air);
        world.setBlockAndUpdate(fire, camp.setValue(BlockStateProperties.LIT, false));
        tick(world, fire, face, 20);
        var cool = RoomClimate.measure(world, fire);
        check(cool.rise() > 0 && cool.rise() < warm.rise() / 2, "residual heat " + cool);
        for (int i = -2; i <= 2; i++) for (int j = -2; j <= 2; j++) {
            world.removeBlock(fire.offset(i, 4, j), false);
        }
        // Exercise the scheduled path without a manual scan hiding a stale survey.
        tick(world, fire, face, 1);
        check(world.getBlockState(face).getValue(RoomGaugeBlock.READING) == 0, "stale reading after roof removal");
        for (int i = -2; i <= 2; i++) for (int j = -2; j <= 2; j++) {
            world.setBlock(fire.offset(i, 4, j), wood, 2);
        }
        tick(world, fire, face, 1);
        check(world.getBlockState(face).getValue(RoomGaugeBlock.READING) > 0, "failed survey survived roof repair");
        world.setBlock(fire, air, 2);
        world.setBlock(face, wood, 2);
        world.setBlock(face.west(), wood, 2);
        var odd = fire.above();
        world.setBlock(odd, camp, 2);
        var clock = world.getServer().getWorldData().overworldData();
        clock.setGameTime(world.getGameTime() + 2500); // drop the previous heat history
        for (int k = 0; k < 60; k++) {
            clock.setGameTime(world.getGameTime() + 1);
            AeroBlockBehaviors.campfireTick(world, odd);
        }
        check(RoomClimate.measure(world, odd).rise() > 0, "unmonitored odd-height campfire never warmed the room");
        for (int i = -2; i <= 2; i++) for (int j = -2; j <= 2; j++) {
            world.setBlock(fire.offset(i, 4, j), air, 2);
        }
        check(RoomClimate.measure(world, fire) == null, "open sky classified as room");
        var far = fire.offset(8192, 0, 8192);
        check(RoomClimate.measure(world, far) == null
                && world.getChunkSource().getChunkNow(far.getX() >> 4, far.getZ() >> 4) == null, "chunk loaded");
        System.out.printf(Locale.ROOT, "ROOM_CLIMATE_PASS sealed +%.2f K, cross %.3f m3/s, calm +%.2f K at %.3f m3/s, cooled +%.2f K%n",
                sealed.rise(), cross.exchange(), warm.rise(), warm.exchange(), cool.rise());
    }
}
