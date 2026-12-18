package com.aerodynamics4mc.runtime;

import com.aerodynamics4mc.block.FanBlock;
import com.aerodynamics4mc.block.ModBlocks;
import com.aerodynamics4mc.block.WindCatcherBlock;
import com.aerodynamics4mc.block.WindLine;
import com.aerodynamics4mc.block.WindTurbineProbeBlock;
import com.aerodynamics4mc.block.WindTurbineProbeBlockEntity;
import java.util.Arrays;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.network.chat.contents.TranslatableContents;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.entity.item.ItemEntity;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.entity.BlockEntity;
import net.minecraft.world.level.block.entity.BlockEntityType;
import net.minecraft.world.level.block.entity.HopperBlockEntity;
import net.minecraft.world.phys.Vec3;

/** Drive the real block tickers, item physics and hoppers against a known, uniform L1 field. */
public final class WindLineRuntimeTest {
    private static void check(boolean value, String message) {
        if (!value) throw new AssertionError(message);
    }

    static MesoscaleGrid grid() {
        return new MesoscaleGrid(AeroServerRuntime.MESOSCALE_MET_CELL_SIZE_BLOCKS,
                AeroServerRuntime.MESOSCALE_MET_RADIUS_CELLS, AeroServerRuntime.MESOSCALE_MET_LAYER_HEIGHT_BLOCKS,
                AeroServerRuntime.MESOSCALE_MET_MAX_LAYERS, AeroServerRuntime.MESOSCALE_STEP_SECONDS,
                AeroServerRuntime.MESOSCALE_FORCING_REBUILD_TICKS);
    }

    static void wind(ServerLevel world, BlockPos origin, MesoscaleGrid grid, float south) {
        int width = AeroServerRuntime.MESOSCALE_MET_RADIUS_CELLS * 2 + 1;
        int spacing = AeroServerRuntime.MESOSCALE_MET_CELL_SIZE_BLOCKS;
        var terrain = new SeedTerrainProvider.TerrainSample(origin.getY() - 4, .7f, .01f, (byte) 0);
        var columns = new ThermalDomain.Column[width * width];
        Arrays.fill(columns, new ThermalDomain.Column(terrain, 295, 295, .5f, 0, 0, 0, 0, 0, south, true, 0, 0, 0));
        grid.refreshThermal(world, new ThermalDomain.Frame(Math.floorDiv(origin.getX(), spacing),
                Math.floorDiv(origin.getZ(), spacing), width, spacing, 0, world.getGameTime(), 0, null, null, columns));
    }

    public static void run(ServerLevel world) {
        var center = WindTunnelRuntimeTest.fixture(world, 8, 218, 8);
        var grid = grid();
        var old = AeroServerRuntime.mesoscaleMetGrids.put(world.dimension(), grid);
        long now = world.getGameTime();
        try {
            exercise(world, center, grid);
        } finally {
            world.getServer().getWorldData().overworldData().setGameTime(now);
            if (old == null) AeroServerRuntime.mesoscaleMetGrids.remove(world.dimension());
            else AeroServerRuntime.mesoscaleMetGrids.put(world.dimension(), old);
            grid.close();
        }
    }

    private static void exercise(ServerLevel world, BlockPos center, MesoscaleGrid grid) {
        var left = center.west(3).above();
        var right = center.east(3).above();
        var cap = center.west(4);
        var duct = ModBlocks.DUCT_BLOCK.get().defaultBlockState();
        var glass = Blocks.GLASS.defaultBlockState();
        for (int dx = -3; dx <= 3; dx++) {
            var p = center.east(dx);
            world.setBlockAndUpdate(p.north(), duct);
            world.setBlockAndUpdate(p.south(), glass);
            world.setBlockAndUpdate(p.above(), duct);
            world.setBlockAndUpdate(p.below(), Math.abs(dx) == 3 ? Blocks.HOPPER.defaultBlockState() : glass);
        }
        world.setBlockAndUpdate(center.below(), ModBlocks.WIND_TURBINE_PROBE_BLOCK.get().defaultBlockState()
                .setValue(WindTurbineProbeBlock.TUNNEL_MODE, true));
        world.setBlockAndUpdate(center.east(4), duct);
        world.setBlockAndUpdate(cap, duct);
        var player = new WindTunnelRuntimeTest.TestPlayer(world);
        var pair = new ItemStack(ModBlocks.WIND_CATCHER_BLOCK.get(), 2);
        world.removeBlock(left, false);
        world.removeBlock(right, false);
        player.setPos(left.getX(), left.getY(), left.getZ() + 2);
        player.setYRot(180);
        WindTunnelRuntimeTest.use(world, player, left.east(), Direction.WEST, pair);
        player.setPos(right.getX(), right.getY(), right.getZ() - 2);
        player.setYRot(0);
        WindTunnelRuntimeTest.use(world, player, right.west(), Direction.EAST, pair);
        check(pair.isEmpty() && world.getBlockState(left).getValue(WindCatcherBlock.FACING) == Direction.SOUTH
                && world.getBlockState(right).getValue(WindCatcherBlock.FACING) == Direction.NORTH, "hood placement");
        var line = WindLine.at(world, center);
        check(line != null && line.length() == 7 && line.lining() == 12, "wrong pressure path " + line);
        wind(world, center, grid, -1);
        var breeze = line.read(world);
        check(breeze.velocity().x > 0 && breeze.capacity() == 7, "light breeze " + breeze);
        player.setPos(left.getX(), left.getY(), left.getZ() + 2);
        var meter = new ItemStack(ModBlocks.WIND_METER_ITEM.get());
        WindTunnelRuntimeTest.use(world, player, left, Direction.UP, meter);
        check(player.overlay != null && player.overlay.getContents() instanceof TranslatableContents text
                && text.getKey().endsWith("wind_catcher.flow"), "meter missed hood");
        var goal = world.getServer().getAdvancements().get(ModBlocks.WIND_METER_ID.withPath("wind_tunnel/wind_mail"));
        check(goal != null && player.getAdvancements().getOrStartProgress(goal).isDone(), "mail goal");
        int east = send(world, center, Items.PAPER, 3);
        check(signal(world, left) == 0 && signal(world, right) == 7, "light receiving signal");
        send(world, center, Items.IRON_INGOT, 0);
        WindTunnelRuntimeTest.use(world, player, left, Direction.UP, ItemStack.EMPTY);
        check(line.read(world).capacity() == 0, "co-facing hoods manufactured pressure");
        WindTunnelRuntimeTest.use(world, player, right, Direction.UP, ItemStack.EMPTY);
        int west = send(world, center, Items.FEATHER, -3);
        check(signal(world, left) == 7 && signal(world, right) == 0, "comparator did not reverse");
        wind(world, center, grid, 3);
        send(world, center, Items.IRON_INGOT, 3);
        check(signal(world, right) == 15, "heavy receiving signal");
        world.setBlockAndUpdate(left.north(), glass);
        check("blocked".equals(line.read(world).problem()) && line.read(world).capacity() == 0, "blocked mouth");
        world.removeBlock(left.north(), false);
        world.removeBlock(center.south(), false);
        check(WindLine.at(world, center) == null, "open side leaked pressure");
        world.setBlockAndUpdate(center.south(), glass);
        wind(world, center, grid, 0);
        send(world, center, Items.PAPER, 0);
        world.setBlockAndUpdate(cap, ModBlocks.FAN_BLOCK.get().defaultBlockState()
                .setValue(FanBlock.FACING, Direction.EAST).setValue(FanBlock.ENABLED, true));
        var boosted = line.read(world);
        check(boosted.capacity() == 15 && boosted.windSpeed() == 0, "standby fan " + boosted);
        var probe = (WindTurbineProbeBlockEntity) world.getBlockEntity(center.below());
        probe.sampleNow(world, world.getBlockState(center.below()));
        check(Math.abs(probe.lastFanSpeed() - boosted.velocity().x) < 1e-6, "probe did not measure combined wind");
        send(world, center, Items.GOLD_INGOT, 3);
        check(signal(world, left) == 0 && signal(world, right) == 0, "standby fan fed its own comparator");
        world.setBlockAndUpdate(center.east(4), ModBlocks.FAN_BLOCK.get().defaultBlockState()
                .setValue(FanBlock.FACING, Direction.WEST).setValue(FanBlock.ENABLED, true));
        check(line.read(world).velocity().length() == 0, "equal opposing fan heads");
        send(world, center, Items.PAPER, 0);
        player.setShiftKeyDown(true);
        WindTunnelRuntimeTest.use(world, player, left, Direction.UP, ItemStack.EMPTY);
        check(world.getBlockState(left).getValue(WindCatcherBlock.FACING) == Direction.EAST, "sneak quarter turn");
        player.setShiftKeyDown(false);
        validateLengths(world, center.above(12));
        var unloaded = center.offset(8192, 0, 8192);
        var chunks = world.getChunkSource();
        int x = unloaded.getX() >> 4, z = unloaded.getZ() >> 4;
        check(chunks.getChunkNow(x, z) == null, "fixture outside loaded area expected");
        check(WindLine.inspect(world, unloaded).line() == null && WindLine.at(world, unloaded) == null
                && chunks.getChunkNow(x, z) == null, "wind line requested a new chunk");
        System.out.println("WIND_LINE_PASS: paper east " + east + " ticks, feather west " + west
                + " ticks, placement, leak, obstruction, standby, comparators, length bounds and unloaded chunks");
    }

    private static void validateLengths(ServerLevel world, BlockPos center) {
        var hood = ModBlocks.WIND_CATCHER_BLOCK.get().defaultBlockState();
        var wall = Blocks.STONE.defaultBlockState();
        var start = center.north(8);
        for (int length : new int[]{2, 3, 17, 18}) {
            world.setBlockAndUpdate(start.north(), wall);
            for (int i = 0; i < length; i++) {
                BlockPos cell = start.south(i);
                world.removeBlock(cell, false);
                world.setBlockAndUpdate(cell.above(), i == 0 || i == length - 1 ? hood : wall);
                world.setBlockAndUpdate(cell.below(), wall);
                world.setBlockAndUpdate(cell.east(), wall);
                world.setBlockAndUpdate(cell.west(), wall);
            }
            world.setBlockAndUpdate(start.south(length), wall);
            var line = WindLine.at(world, start.south(length / 2));
            if (length < 3 || length > 17) {
                check(line == null, "out-of-range line " + length);
            } else {
                check(line != null && line.length() == length && line.axis() == Direction.SOUTH, "bad Z line " + length);
                world.setBlockAndUpdate(start.south(), wall);
                check(WindLine.at(world, start) == null, "blocked bore");
            }
        }
    }

    private static int signal(ServerLevel world, BlockPos hood) {
        return world.getBlockState(hood).getAnalogOutputSignal(world, hood);
    }

    private static <T extends BlockEntity> void tick(ServerLevel world, BlockPos pos, BlockEntityType<T> type) {
        var state = world.getBlockState(pos);
        state.getTicker(world, type).tick(world, pos, state, type.getBlockEntity(world, pos));
    }

    private static int send(ServerLevel world, BlockPos center, Item cargo, int target) {
        var parcel = new ItemEntity(world, center.getX() + .5, center.getY(), center.getZ() + .5, new ItemStack(cargo, 3));
        parcel.setDeltaMovement(Vec3.ZERO);
        parcel.setOnGround(true);
        world.addFreshEntity(parcel);
        int elapsed = 0;
        for (; elapsed < 240 && parcel.isAlive(); elapsed++) {
            world.getServer().getWorldData().overworldData().setGameTime(world.getGameTime() + 1);
            if (world.getBlockState(center.west(4)).getBlock() instanceof FanBlock) {
                tick(world, center.west(4), ModBlocks.FAN_BLOCK_ENTITY.get());
            }
            for (int dx : new int[]{-3, 3}) {
                tick(world, center.east(dx).above(), ModBlocks.WIND_CATCHER_BLOCK_ENTITY.get());
            }
            parcel.tick();
            for (int dx : new int[]{-3, 3}) tick(world, center.east(dx).below(), BlockEntityType.HOPPER);
        }
        if (target == 0) {
            check(parcel.isAlive() && parcel.blockPosition().equals(center), "moved below threshold " + parcel.position());
            parcel.discard();
        } else {
            var hopper = (HopperBlockEntity) world.getBlockEntity(center.east(target).below());
            check(!parcel.isAlive() && hopper.countItem(cargo) == 3, "delivery " + cargo + " failed at " + parcel.position());
            hopper.clearContent();
        }
        return elapsed;
    }
}
