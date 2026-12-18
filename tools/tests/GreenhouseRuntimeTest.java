package com.aerodynamics4mc.runtime;

import com.aerodynamics4mc.block.Greenhouse;
import com.aerodynamics4mc.block.ModBlocks;
import com.aerodynamics4mc.block.RoomClimate;
import com.aerodynamics4mc.block.RoomGaugeBlock;
import java.util.List;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.GameRules;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.CropBlock;
import net.minecraft.world.level.block.FarmBlock;
import net.minecraft.world.level.block.state.properties.BlockStateProperties;

/** The test clock advances the two meters without advancing ordinary crop random ticks. */
public final class GreenhouseRuntimeTest {
    private static void check(boolean ok, String message) {
        if (!ok) throw new AssertionError(message);
    }

    public static void run(ServerLevel world) {
        var origin = WindTunnelRuntimeTest.fixture(world, 8, 280, 8);
        var grid = WindLineRuntimeTest.grid();
        var old = AeroServerRuntime.mesoscaleMetGrids.put(world.dimension(), grid);
        long time = world.getGameTime(), day = world.getDayTime();
        var random = world.getGameRules().getRule(GameRules.RULE_RANDOMTICKING);
        int speed = random.get();
        try {
            world.setDayTime(6000);
            WindLineRuntimeTest.wind(world, origin, grid, 0);
            exercise(world, origin);
        } finally {
            // Other fixtures use skylights at lower altitudes in the same spawn chunk.
            for (var pos : BlockPos.betweenClosed(origin.offset(-3, -1, -3), origin.offset(3, 5, 3))) {
                world.setBlock(pos, Blocks.AIR.defaultBlockState(), 2);
            }
            random.set(speed, world.getServer());
            world.setDayTime(day);
            world.getServer().getWorldData().overworldData().setGameTime(time);
            if (old == null) AeroServerRuntime.mesoscaleMetGrids.remove(world.dimension());
            else AeroServerRuntime.mesoscaleMetGrids.put(world.dimension(), old);
            grid.close();
        }
    }

    private static void advance(ServerLevel world, BlockPos meter, int ticks) {
        var clock = world.getServer().getWorldData().overworldData();
        var type = ModBlocks.ROOM_GAUGE_BLOCK_ENTITY.get();
        for (int i = 0; i < ticks; i++) {
            clock.setGameTime(world.getGameTime() + 1);
            for (var p : List.of(meter.east(), meter)) {
                var state = world.getBlockState(p);
                state.getTicker(world, type).tick(world, p, state, type.getBlockEntity(world, p));
            }
        }
    }

    private static int age(ServerLevel world, List<BlockPos> plants) {
        int sum = 0;
        for (var p : plants) {
            var state = world.getBlockState(p);
            sum += ((CropBlock) state.getBlock()).getAge(state);
        }
        return sum;
    }

    private static void exercise(ServerLevel w, BlockPos p) {
        var wood = Blocks.SPRUCE_PLANKS.defaultBlockState();
        var air = Blocks.AIR.defaultBlockState();
        var glass = Blocks.GLASS.defaultBlockState();
        var wet = Blocks.FARMLAND.defaultBlockState().setValue(FarmBlock.MOISTURE, 7);
        var meter = ModBlocks.ROOM_GAUGE_BLOCK.get().defaultBlockState().setValue(RoomGaugeBlock.FACING, Direction.SOUTH);
        var dial = p.south(3).above();
        for (int x = -3; x <= 3; x++) for (int z = -3; z <= 3; z++) for (int y = -1; y <= 3; y++) {
            boolean wall = Math.abs(x) == 3 || Math.abs(z) == 3 || y == -1 || y == 3;
            w.setBlockAndUpdate(p.offset(x, y, z), wall ? wood : air);
        }
        var types = List.of(Blocks.WHEAT, Blocks.CARROTS, Blocks.POTATOES, Blocks.BEETROOTS);
        var plants = List.of(p.north(), p.south(), p.east(), p.west());
        for (int i = 0; i < plants.size(); i++) {
            var pos = plants.get(i);
            w.setBlockAndUpdate(pos.below(), wet);
            w.setBlockAndUpdate(pos, types.get(i).defaultBlockState());
            w.setBlockAndUpdate(pos.above(3), i == 0 ? Blocks.LIME_STAINED_GLASS.defaultBlockState() : glass);
        }
        check(RoomClimate.measure(w, p).greenhouse().status() == Greenhouse.Status.GAUGE, "unmonitored crops");
        w.setBlockAndUpdate(dial, meter);
        w.setBlockAndUpdate(dial.east(), meter);
        var start = RoomClimate.measure(w, p).greenhouse();
        check(start.status() == Greenhouse.Status.GROWING && start.eligible().size() == 4
                && start.exposed() == 4 && start.controller().equals(dial), "first reading " + start);
        for (int i = 0; i < 100; i++) RoomClimate.measure(w, plants.get(i % 4));
        check(RoomClimate.measure(w, p).greenhouse().progress() == 0, "manual use earned growth");
        advance(w, dial, 400);
        var saved = w.getBlockEntity(dial).saveWithoutMetadata(w.registryAccess());
        check(age(w, plants) == 0 && saved.getDouble("CropSeconds") == 80
                && !w.getBlockEntity(dial.east()).saveWithoutMetadata(w.registryAccess()).contains("CropSeconds"),
                "duplicate meters " + saved);
        w.setBlockAndUpdate(dial, wood);
        w.setBlockAndUpdate(dial, meter);
        w.getBlockEntity(dial).loadWithComponents(saved, w.registryAccess());
        check(RoomClimate.measure(w, p).greenhouse().progress() == 66, "lost light on reload");
        advance(w, dial, 200);
        check(age(w, plants) == 1, "expected one extra age at 120 crop seconds");

        var random = w.getGameRules().getRule(GameRules.RULE_RANDOMTICKING);
        random.set(0, w.getServer());
        check(RoomClimate.measure(w, p).greenhouse().status() == Greenhouse.Status.PAUSED, "random tick rule");
        advance(w, dial, 660);
        check(age(w, plants) == 1, "growth with random ticks disabled");
        random.set(3, w.getServer());
        for (var plant : plants) w.setBlockAndUpdate(plant.above(5), wood);
        var shade = RoomClimate.measure(w, p).greenhouse();
        check(shade.watts() == 0 && shade.status() == Greenhouse.Status.SHADE, "overhang " + shade);
        for (var plant : plants) {
            w.setBlockAndUpdate(plant.above(5), air);
            w.setBlockAndUpdate(plant.below(), Blocks.FARMLAND.defaultBlockState());
        }
        check(RoomClimate.measure(w, p).greenhouse().status() == Greenhouse.Status.DRY, "dry crop bonus");
        w.setBlockAndUpdate(p.west().below(), wet);
        w.setBlockAndUpdate(p.west().above(3), Blocks.TINTED_GLASS.defaultBlockState());
        check(RoomClimate.measure(w, p).greenhouse().eligible().isEmpty(), "tinted glass leaked");
        for (var plant : plants) {
            w.setBlockAndUpdate(plant.below(), wet);
            w.setBlockAndUpdate(plant.above(3), glass);
        }
        var user = new WindTunnelRuntimeTest.TestPlayer(w);
        user.setPos(dial.getX(), dial.getY(), dial.getZ() + 2);
        user.setShiftKeyDown(true);
        WindTunnelRuntimeTest.use(w, user, dial, Direction.SOUTH, ItemStack.EMPTY);
        check(w.getBlockState(dial).getValue(RoomGaugeBlock.THERMOSTAT), "mode toggle");
        user.setShiftKeyDown(false);
        var gate = Blocks.OAK_FENCE_GATE.defaultBlockState().setValue(BlockStateProperties.OPEN, true);
        w.setBlockAndUpdate(p.south(3).west(), gate);
        w.setBlockAndUpdate(p.north(3).above(2), gate);
        var flow = RoomClimate.measure(w, p);
        check(flow.exchange() > .2 && flow.greenhouse().status() == Greenhouse.Status.GROWING, "calm breeze " + flow);
        WindTunnelRuntimeTest.use(w, user, dial, Direction.SOUTH, new ItemStack(ModBlocks.WIND_METER_ITEM.get()));
        var goal = w.getServer().getAdvancements().get(ModBlocks.WIND_METER_ID.withPath("wind_tunnel/greenhouse"));
        check(user.getAdvancements().getOrStartProgress(goal).isDone(), "missing greenhouse advancement");
        w.setDayTime(18000);
        check(RoomClimate.measure(w, p).greenhouse().status() == Greenhouse.Status.NIGHT, "night bonus");
        advance(w, dial, 640);
        check(age(w, plants) == 1, "age changed in darkness");
        System.out.println("GREENHOUSE_PASS glass, shade, four crops, water, light, two dials, reload, rules, goal");
    }
}
