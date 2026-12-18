package com.aerodynamics4mc.runtime;

import com.aerodynamics4mc.block.Greenhouse;
import com.aerodynamics4mc.block.ModBlocks;
import com.aerodynamics4mc.block.RoomClimate;
import com.aerodynamics4mc.block.WindLine;
import com.aerodynamics4mc.vehicle.SailingPhysics;
import com.aerodynamics4mc.vehicle.FlightAir;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.entity.projectile.Arrow;
import net.neoforged.neoforge.common.util.FakePlayerFactory;
import net.minecraft.core.BlockPos;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.level.GameRules;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.LeverBlock;
import net.minecraft.world.level.block.state.properties.BlockStateProperties;
import net.minecraft.world.phys.Vec3;

import java.io.PrintWriter;
import java.nio.file.Path;
import java.util.Arrays;
import java.util.Locale;

/** Accelerated integration run on a disposable copy. Only this fixture loads the test surface. */
public final class WeatherDaysRuntimeTest {
    private static final BlockPos PIER = new BlockPos(-4,64,32);
    private static final int STEPS = 24000 / AeroServerRuntime.MESOSCALE_REFRESH_TICKS;

    // Reuse the actual morning field for all three structures. Advance their heat
    // budgets only on this disposable server, never in the packaged save.
    private static void verifyCabins(ServerLevel world, ThermalDomain.Frame morning) {
        var wind = new MesoscaleGrid(AeroServerRuntime.MESOSCALE_MET_CELL_SIZE_BLOCKS,
                AeroServerRuntime.MESOSCALE_MET_RADIUS_CELLS, AeroServerRuntime.MESOSCALE_MET_LAYER_HEIGHT_BLOCKS,
                AeroServerRuntime.MESOSCALE_MET_MAX_LAYERS, AeroServerRuntime.MESOSCALE_STEP_SECONDS,
                AeroServerRuntime.MESOSCALE_FORCING_REBUILD_TICKS);
        long start = world.getGameTime();
        var previous = AeroServerRuntime.mesoscaleMetGrids.put(world.dimension(), wind);
        try {
            wind.refreshThermal(world, morning);
            var rooms = new RoomClimate.Reading[3];
            for (int seconds = 0; seconds <= 60; seconds++) {
                world.getServer().getWorldData().overworldData().setGameTime(start + 20L * seconds);
                for (int i = 0; i < rooms.length; i++) {
                    BlockPos probe = new BlockPos(-42 + 10 * i, 66, 32);
                    var room = RoomClimate.measure(world, probe);
                    if (room == null || room.volume() != 100 || room.fires() != 1 || room.vents().size() != (i == 0 ? 0 : 4)) {
                        throw new AssertionError("Cabin " + i + " envelope " + room);
                    }
                    rooms[i] = room;
                }
            }
            for (var room : rooms) System.out.println("THERMAL CABIN " + room);
            if (rooms[0].exchange() != 0 || rooms[1].exchange() < .1 || rooms[2].exchange() < .1
                    || rooms[0].rise() < Math.max(rooms[1].rise(), rooms[2].rise()) + 2) {
                throw new AssertionError("Cabins did not separate under the morning weather");
            }
            // Now hold terrain and temperature fixed and remove only the exterior wind.
            // This control never reaches the morning snapshot or the player's world.
            var columns = Arrays.stream(morning.columns()).map(c -> new ThermalDomain.Column(c.terrain(),
                    c.airK(), c.surfaceK(), c.humidity(), c.pressurePa(), c.gradientX(), c.gradientZ(),
                    0, 0, 0, c.external(), c.cloudMm(), c.rainMmHour(), c.soilMm())).toArray(ThermalDomain.Column[]::new);
            wind.refreshThermal(world, new ThermalDomain.Frame(morning.centerX(), morning.centerZ(),
                    morning.width(), morning.spacing(), morning.period(), morning.tick(), morning.radiation(),
                    morning.budget(), morning.heat(), columns));
            var sameHeight = RoomClimate.measure(world, new BlockPos(-32, 66, 32));
            var differentHeights = RoomClimate.measure(world, new BlockPos(-22, 66, 32));
            System.out.printf(Locale.ROOT, "THERMAL CABINS CALM sameHeight=%.3f stack=%.3f m3/s%n",
                    sameHeight.exchange(), differentHeights.exchange());
            if (sameHeight.exchange() > 1e-5 || differentHeights.exchange() < .2)
                throw new AssertionError("Calm control " + sameHeight + " " + differentHeights);
        } finally {
            world.getServer().getWorldData().overworldData().setGameTime(start);
            if (previous == null) AeroServerRuntime.mesoscaleMetGrids.remove(world.dimension());
            else AeroServerRuntime.mesoscaleMetGrids.put(world.dimension(), previous);
            wind.close();
        }
    }

    private static void tickGreenhouse(ServerLevel world, long gameTick) {
        world.getServer().getWorldData().overworldData().setGameTime(gameTick);
        world.getBlockTicks().tick(gameTick, 65536, (pos, block) -> {
            var state = world.getBlockState(pos);
            if (state.is(block)) state.tick(world, pos, world.getRandom());
        });
        var type = ModBlocks.ROOM_GAUGE_BLOCK_ENTITY.get();
        for (int x : new int[]{-39, -25}) {
            for (var pos : new BlockPos[]{new BlockPos(x - 2, 66, 35), new BlockPos(x + 3, 65, 35)}) {
                var state = world.getBlockState(pos);
                state.getTicker(world, type).tick(world, pos, state, type.getBlockEntity(world, pos));
            }
        }
    }

    private static int ageSum(ServerLevel world, int x) {
        int ages = 0;
        for (int dx = -3; dx <= 3; dx++) if (dx != 0) {
            for (int z = 30; z <= 34; z++) {
                var crop = world.getBlockState(new BlockPos(x + dx, 65, z));
                if (!crop.is(Blocks.WHEAT)) throw new AssertionError("Missing wheat");
                ages += crop.getValue(BlockStateProperties.AGE_7);
            }
        }
        return ages;
    }

    private static RoomClimate.Reading garden(ServerLevel world, int x, int seconds, int initial) {
        var room = RoomClimate.measure(world, new BlockPos(x, 66, 32));
        if (room == null || room.fires() != 0 || room.volume() != 105 || room.greenhouse() == null
                || room.greenhouse().exposed() != 30 || room.greenhouse().planted() != 30)
            throw new AssertionError("Greenhouse envelope " + room);
        var gate = world.getBlockState(new BlockPos(x + 1, 65, 35)).getValue(BlockStateProperties.OPEN);
        var lamp = world.getBlockState(new BlockPos(x + 2, 66, 35)).getValue(BlockStateProperties.LIT);
        System.out.printf(Locale.ROOT, "THERMAL GARDEN t=%d x=%d air=%.2fC ambient=%.2fC Q=%.3f gate=%b lamp=%b %s growth=%d%n",
                seconds, x, room.insideK() - 273.15, room.outsideK() - 273.15, room.exchange(),
                gate, lamp, room.greenhouse().status(), ageSum(world, x) - initial);
        if (gate != lamp || room.vents().size() != (gate ? 3 : 2)) throw new AssertionError("Vent wiring");
        return room;
    }

    // Disposable controls for two matched beds. Keep the morning temperature, sun angle
    // and soil identical. No intervention is made in the packaged weather checkpoint.
    private static ThermalDomain.Frame trialWeather(ThermalDomain.Frame f, boolean calm, float cloud, int second) {
        var cells = f.columns().clone();
        for (int i = 0; i < cells.length; ++i) {
            var c = cells[i];
            cells[i] = new ThermalDomain.Column(c.terrain(), c.airK(), c.surfaceK(), c.humidity(), c.pressurePa(),
                    calm ? 0 : c.gradientX(), calm ? 0 : c.gradientZ(), calm ? 0 : c.east(), calm ? 0 : c.up(),
                    calm ? 0 : c.south(), c.external(), cloud, 0, c.soilMm());
        }
        return new ThermalDomain.Frame(f.centerX(), f.centerZ(), f.width(), f.spacing(), f.period(),
                f.tick() + 20L * second, f.radiation(), f.budget(), f.heat(), cells);
    }

    private static void trip(ServerLevel world, ThermalDomain.Frame morning, MesoscaleGrid wind, long time,
                             int initial, String trial) {
        if (trial.endsWith("-open")) {
            var lever = new BlockPos(-37, 65, 36);
            ((LeverBlock) Blocks.LEVER).pull(world.getBlockState(lever), world, lever, null);
        }
        int[] beds = {-39, -25}, growing = new int[2], opened = new int[2];
        for (int second = 0; second < 60; ++second) {
            // Cover builds over twenty seconds. Daytime and all other inputs stay fixed.
            if (second == 0 || trial.startsWith("cloud-") && second <= 20) {
                float cloud = trial.startsWith("cloud-") ? .03f * second : 0;
                wind.refreshThermal(world, trialWeather(morning, trial.startsWith("calm-"), cloud, second));
            }
            for (int k = 1; k <= 20; ++k) tickGreenhouse(world, time + 20L * second + k);
            for (int i = 0; i < beds.length; ++i) {
                var room = RoomClimate.measure(world, new BlockPos(beds[i], 66, 32));
                if (room == null || room.volume() != 105 || room.greenhouse().planted() != 30)
                    throw new AssertionError("Missing bed " + beds[i]);
                if (room.greenhouse().status() == Greenhouse.Status.GROWING) growing[i]++;
                if (room.vents().size() == 3) opened[i]++;
            }
        }
        for (int i = 0; i < beds.length; ++i) {
            var room = garden(world, beds[i], 60, initial);
            System.out.printf(Locale.ROOT, "GARDEN_TRIP %s %s growing=%d open=%d ages=%d progress=%d air=%.2f light=%.3f%n",
                    trial, i == 0 ? "manual" : "auto", growing[i], opened[i], ageSum(world, beds[i]) - initial,
                    room.greenhouse().progress(), room.insideK() - 273.15, room.greenhouse().light());
        }
        if (opened[0] != (trial.endsWith("-open") ? 60 : 0)) throw new AssertionError("Manual window");
    }

    // Drive only the original dial callbacks and scheduled redstone ticks. No random crop ticks.
    private static void verifyGreenhouse(ServerLevel world, ThermalDomain.Frame morning) {
        var wind = new MesoscaleGrid(AeroServerRuntime.MESOSCALE_MET_CELL_SIZE_BLOCKS,
                AeroServerRuntime.MESOSCALE_MET_RADIUS_CELLS, AeroServerRuntime.MESOSCALE_MET_LAYER_HEIGHT_BLOCKS,
                AeroServerRuntime.MESOSCALE_MET_MAX_LAYERS, AeroServerRuntime.MESOSCALE_STEP_SECONDS,
                AeroServerRuntime.MESOSCALE_FORCING_REBUILD_TICKS);
        // At ServerStarted, entity loads have not been published yet. Vanilla holds
        // scheduled comparator ticks until those chunks have joined the simulation.
        long day = world.getDayTime();
        var random = world.getGameRules().getRule(GameRules.RULE_RANDOMTICKING);
        int speed = random.get();
        random.set(0, world.getServer());
        try {
            world.tick(() -> false);
            world.tick(() -> false);
        } finally {
            random.set(speed, world.getServer());
            world.setDayTime(day);
        }
        long time = world.getGameTime();
        var previous = AeroServerRuntime.mesoscaleMetGrids.put(world.dimension(), wind);
        try {
            wind.refreshThermal(world, morning);
            int initial = ageSum(world, -39);
            if (initial != ageSum(world, -25)) throw new AssertionError("Unequal starting crops");
            String control = System.getProperty("a4mc.test.trip");
            if (control != null) {
                trip(world, morning, wind, time, initial, control);
                return;
            }
            for (int tick = 1; tick <= 1200; tick++) tickGreenhouse(world, time + tick);
            var shut = garden(world, -39, 60, initial);
            var auto = garden(world, -25, 60, initial);
            if (shut.greenhouse().status() != Greenhouse.Status.HOT || auto.greenhouse().status() != Greenhouse.Status.GROWING
                    || auto.exchange() < .2 || ageSum(world, -25) <= ageSum(world, -39))
                throw new AssertionError("Expected a hot manual bed and a thriving automatic bed");
            var lever = new BlockPos(-37, 65, 36);
            ((LeverBlock) Blocks.LEVER).pull(world.getBlockState(lever), world, lever, null);
            int before = ageSum(world, -39);
            for (int tick = 1201; tick <= 1800; tick++) tickGreenhouse(world, time + tick);
            var cool = garden(world, -39, 90, initial);
            if (cool.greenhouse().status() != Greenhouse.Status.GROWING || cool.exchange() < .2
                    || ageSum(world, -39) <= before) throw new AssertionError("Manual ventilation failed");
            world.setDayTime(18000);
            int last = ageSum(world, -25);
            for (int tick = 1801; tick <= 2600; tick++) tickGreenhouse(world, time + tick);
            var dark = garden(world, -25, 130, initial);
            if (dark.greenhouse().watts() != 0 || dark.vents().size() != 2 || ageSum(world, -25) != last)
                throw new AssertionError("Night shutdown failed");
        } finally {
            world.setDayTime(day);
            world.getServer().getWorldData().overworldData().setGameTime(time);
            if (previous == null) AeroServerRuntime.mesoscaleMetGrids.remove(world.dimension());
            else AeroServerRuntime.mesoscaleMetGrids.put(world.dimension(), previous);
            wind.close();
        }
    }

    private static void verifyMail(ServerLevel world, long morning, WeatherCheckpoint.Domains domains,
                                   ThermalDomain.Frame grid, SeedTerrainProvider provider,
                                   java.util.Map<Long, SurfaceSurvey.Observation> outer,
                                   java.util.Map<Long, SurfaceSurvey.Observation> observations) {
        var line = WindLine.at(world, new BlockPos(-9, 67, 32));
        if (line == null) throw new AssertionError("Missing Crosswind mail line");
        var wind = new MesoscaleGrid(AeroServerRuntime.MESOSCALE_MET_CELL_SIZE_BLOCKS,
                AeroServerRuntime.MESOSCALE_MET_RADIUS_CELLS, AeroServerRuntime.MESOSCALE_MET_LAYER_HEIGHT_BLOCKS,
                AeroServerRuntime.MESOSCALE_MET_MAX_LAYERS, AeroServerRuntime.MESOSCALE_STEP_SECONDS,
                AeroServerRuntime.MESOSCALE_FORCING_REBUILD_TICKS);
        var previous = AeroServerRuntime.mesoscaleMetGrids.put(world.dimension(), wind);
        try {
            int initial = 0, reverse = 0, bestReverse = 0;
            int step = AeroServerRuntime.MESOSCALE_REFRESH_TICKS;
            for (int i = 0; i < STEPS; i++) {
                if (i > 0) {
                    long time = morning + (long) i * step;
                    double sun = WorldWeather.Engine.radiation(time, true);
                    domains.coarse().refresh(world, PIER, time, .05f, sun, provider, outer);
                    grid = domains.local().refresh(world, PIER, time, .05f, sun, provider, observations, domains.coarse());
                }
                wind.refreshThermal(world, grid);
                var result = line.read(world);
                if (i == 0) System.out.println("THERMAL MAIL start " + result);
                if (result.problem() != null || Math.abs(result.velocity().x - result.windSpeed()) > 1e-6)
                    throw new AssertionError("Windcatchers are obstructed or assisted " + result);
                if (i == initial && result.windSpeed() > 0 && result.capacity() > 0) initial++;
                reverse = result.windSpeed() < 0 && result.capacity() > 0 ? reverse + 1 : 0;
                bestReverse = Math.max(bestReverse, reverse);
            }
            System.out.printf("THERMAL MAIL initial=%d ticks, longest reverse=%d ticks%n",
                    (initial - 1) * step, (bestReverse - 1) * step);
            if (initial < 20 || bestReverse < 6) throw new AssertionError("Insufficient natural delivery windows");
        } finally {
            if (previous == null) AeroServerRuntime.mesoscaleMetGrids.remove(world.dimension());
            else AeroServerRuntime.mesoscaleMetGrids.put(world.dimension(), previous);
            wind.close();
        }
    }

    // Continue an actual restored atmosphere. Only advance redstone on the test copy.
    private static void verifyStorm(ServerLevel world, long start, WeatherCheckpoint.Domains replay,
                                    SeedTerrainProvider provider, java.util.Map<Long, SurfaceSurvey.Observation> outer,
                                    java.util.Map<Long, SurfaceSurvey.Observation> observations) {
        var vane = new BlockPos(-15, 65, 27);
        var cloudLamp = new BlockPos(-11, 65, 25);
        var rainLamp = new BlockPos(-6, 65, 27);
        if (!world.canSeeSky(PIER) || world.canSeeSky(new BlockPos(-4, 65, 20)))
            throw new AssertionError("Expected an open pier and a sheltered bench");
        // Scheduled block ticks need the loaded entities to have been published.
        world.tick(() -> false);
        world.tick(() -> false);
        world.setDayTime(start);
        long gameTick = world.getGameTime();
        var wind = new MesoscaleGrid(AeroServerRuntime.MESOSCALE_MET_CELL_SIZE_BLOCKS,
                AeroServerRuntime.MESOSCALE_MET_RADIUS_CELLS, AeroServerRuntime.MESOSCALE_MET_LAYER_HEIGHT_BLOCKS,
                AeroServerRuntime.MESOSCALE_MET_MAX_LAYERS, AeroServerRuntime.MESOSCALE_STEP_SECONDS,
                AeroServerRuntime.MESOSCALE_FORCING_REBUILD_TICKS);
        var previous = AeroServerRuntime.mesoscaleMetGrids.put(world.dimension(), wind);
        try {
            var type = ModBlocks.WIND_VANE_BLOCK_ENTITY.get();
            int step = AeroServerRuntime.MESOSCALE_REFRESH_TICKS;
            long cloud = -1, bell = -1, wet = -1, outflow = -1, clear = -1;
            int dryFrames = 0;
            int last = -1;
            float peak = 0;
            for (long t = start; t <= start + 4096; t += step) {
                double sun = WorldWeather.Engine.radiation(t, true);
                replay.coarse().refresh(world, PIER, t, .05f, sun, provider, outer);
                var frame = replay.local().refresh(world, PIER, t, .05f, sun, provider, observations, replay.coarse());
                wind.refreshThermal(world, frame);
                var watch = AeroServerRuntime.stormWatchAt(world, vane);
                for (int i = 0; i < step; i++) {
                    long now = gameTick + t - start + i;
                    world.getServer().getWorldData().overworldData().setGameTime(now);
                    var state = world.getBlockState(vane);
                    state.getTicker(world, type).tick(world, vane, state, type.getBlockEntity(world, vane));
                    world.getBlockTicks().tick(now, 65536, (pos, block) -> {
                        var current = world.getBlockState(pos);
                        if (current.is(block)) current.tick(world, pos, world.getRandom());
                    });
                }
                int signal = world.getBlockState(vane).getAnalogOutputSignal(world, vane);
                boolean first = world.getBlockState(cloudLamp).getValue(BlockStateProperties.LIT);
                boolean second = world.getBlockState(rainLamp).getValue(BlockStateProperties.LIT);
                boolean powered = world.getBlockState(rainLamp.above()).getValue(BlockStateProperties.POWERED);
                if (watch == null || signal != watch.signal() || first != (signal >= 5)
                        || second != (signal >= 10) || powered != second)
                    throw new AssertionError("Storm circuit " + t + " " + watch + " " + signal + " lamps "
                            + first + "/" + second + " bell " + powered);
                // The focus is PIER. Record a change in the relative current
                // even when it cancels the original sea breeze at the surface.
                double speed = replay.local().outflowSpeed(frame.columns().length / 2);
                if (outflow < 0 && speed >= .5) {
                    outflow = t;
                    var pier = frame.at(PIER);
                    System.out.printf(Locale.ROOT, "THERMAL OUTFLOW tick=%d current=%.4f wind=%.4f rain=%.5f%n",
                            t, speed, Math.hypot(pier.east(),pier.south()), pier.rainMmHour());
                }
                if (signal != last) System.out.printf(Locale.ROOT,
                        "THERMAL WATCH tick=%d signal=%d cloud=%.4f local=%.4f nearby=%.4f%n",
                        t, signal, watch.cloudMm(), watch.rainMmHour(), watch.nearbyMmHour());
                last = signal;
                if (signal == 5 && cloud < 0) cloud = t;
                if (signal == 10 && bell < 0) bell = t;
                if (signal == 15 && wet < 0) wet = t;
                // A second shower may arrive before the end of the test.
                // Require a sustained reset after the first wet spell, and
                // keep testing the circuit throughout the remaining frames.
                if (clear < 0) {
                    peak = Math.max(peak, watch.rainMmHour());
                    dryFrames = wet >= 0 && signal == 0 ? dryFrames + 1 : 0;
                    if (dryFrames == 3) clear = t - 2L * step;
                }
            }
            if (cloud != start || bell <= cloud || wet <= bell || outflow < start || outflow >= wet
                    || peak < .5 || clear <= wet)
                throw new AssertionError("Expected cloud, outflow and bell before local rain, then clearing");
            System.out.printf(Locale.ROOT, "THERMAL STORM PASS lead=%d ticks peak=%.4f mm/h reset=%d%n",
                    wet-bell, peak, clear);
        } finally {
            world.getServer().getWorldData().overworldData().setGameTime(gameTick);
            if (previous == null) AeroServerRuntime.mesoscaleMetGrids.remove(world.dimension());
            else AeroServerRuntime.mesoscaleMetGrids.put(world.dimension(), previous);
            wind.close();
        }
    }

    private static void verifyFlight(ServerLevel world, ThermalDomain.Frame frame) {
        var wind = new MesoscaleGrid(AeroServerRuntime.MESOSCALE_MET_CELL_SIZE_BLOCKS,
                AeroServerRuntime.MESOSCALE_MET_RADIUS_CELLS, AeroServerRuntime.MESOSCALE_MET_LAYER_HEIGHT_BLOCKS,
                AeroServerRuntime.MESOSCALE_MET_MAX_LAYERS, AeroServerRuntime.MESOSCALE_STEP_SECONDS,
                AeroServerRuntime.MESOSCALE_FORCING_REBUILD_TICKS);
        var previous = AeroServerRuntime.mesoscaleMetGrids.put(world.dimension(), wind);
        try {
            wind.refreshThermal(world, frame);
            double ridge = 0, open = 0;
            for (int x = -36; x >= -84; x -= 6) {
                var pos = new BlockPos(x, 73, 45);
                ridge += FlightAir.liftAt(world, pos);
                open += FlightAir.liftAt(world, pos.south(12));
            }
            System.out.printf(Locale.ROOT, "THERMAL FLIGHT average ridge=%.3f clear=%.3f%n", ridge/9, open/9);
            if (ridge/9 < 0.8 || open/9 > 0.3) throw new AssertionError("Missing windward lift band");
            var shooter = FakePlayerFactory.getMinecraft(world);
            shooter.setPos(-20.5, 78, 55.5);
            shooter.setItemInHand(InteractionHand.MAIN_HAND, new ItemStack(Items.BOW));
            var target = new BlockPos(-76, 70, 55);
            shooter.setItemInHand(InteractionHand.OFF_HAND, new ItemStack(ModBlocks.WIND_METER_ITEM.get()));
            Vec3 windShot = rangeShot(world, shooter, 0, Items.ARROW);
            if (world.getBlockState(target).getValue(BlockStateProperties.POWER) != 0)
                throw new AssertionError("Wind did not carry the first shot off target");
            Vec3 corrected = rangeShot(world, shooter, .016, Items.ARROW);
            if (world.getBlockState(target).getValue(BlockStateProperties.POWER) == 0
                    || !world.getBlockState(target.above()).getValue(BlockStateProperties.LIT))
                throw new AssertionError("Corrected shot did not light the target");
            Vec3 excluded = rangeShot(world, shooter, 0, Items.TIPPED_ARROW);
            shooter.setItemInHand(InteractionHand.OFF_HAND, ItemStack.EMPTY);
            Vec3 calm = rangeShot(world, shooter, 0, Items.ARROW);
            System.out.printf(Locale.ROOT, "THERMAL ARCHERY calm=%s cross=%s corrected=%s tipped=%s%n",
                    calm, windShot, corrected, excluded);
            if (Math.abs(calm.z-55.5) > .001 || !calm.equals(excluded) || calm.z-windShot.z < .55
                    || Math.abs(corrected.z - 55.5) > .4 || corrected.y < 70 || corrected.y > 71)
                throw new AssertionError("Archery control failed");
        } finally {
            if (previous == null) AeroServerRuntime.mesoscaleMetGrids.remove(world.dimension());
            else AeroServerRuntime.mesoscaleMetGrids.put(world.dimension(), previous);
            wind.close();
        }
    }

    private static Vec3 rangeShot(ServerLevel world, net.minecraft.server.level.ServerPlayer shooter,
                                  double offset, net.minecraft.world.item.Item ammo) {
        var arrow = new Arrow(world, shooter, new ItemStack(ammo), shooter.getMainHandItem());
        arrow.shoot(-1, 0, offset, 3, 0);
        for (int k = 1; k <= 20; k++) {
            arrow.tickCount = k;
            arrow.tick();
        }
        return arrow.position();
    }

    public static void run(ServerLevel world) throws Exception {
        int days = Integer.getInteger("a4mc.test.days", 2);
        var survey = new SurfaceSurvey();
        for (int x=-12;x<=7;x++) for (int z=-8;z<=11;z++) world.getChunk(x,z);
        for (int i=0;i<50;i++) survey.tick(world,PIER);
        var observations = survey.snapshot(64);
        var outer = survey.snapshot(256);
        var provider = new WorldgenSeedTerrainProvider();
        var domains = new WeatherCheckpoint.Domains();
        String id = world.dimension().location().toString();
        // Start the survival map at its actual morning hour. Run the same
        // equations from sunrise, without prescribing a breeze or a storm.
        if (days == 0) {
            long morning = world.getDayTime();
            boolean flight = Boolean.getBoolean("a4mc.test.flight");
            boolean storm = Boolean.getBoolean("a4mc.test.storm");
            boolean mail = Boolean.getBoolean("a4mc.test.crosswind");
            boolean greenhouse = Boolean.getBoolean("a4mc.test.greenhouse");
            boolean cabins = Boolean.getBoolean("a4mc.test.cabins");
            if (morning <= 0 || morning > (storm ? 96000 : 12000) || (!flight && !storm && !mail && !cabins && !greenhouse && !world.getBlockState(new BlockPos(106,64,74))
                    .is(net.minecraft.world.level.block.Blocks.BARREL)))
                throw new AssertionError("Expected a newly generated morning mail route");
            for (long tick=0;;tick=Math.min(morning,tick+AeroServerRuntime.MESOSCALE_REFRESH_TICKS)) {
                double rad = WorldWeather.Engine.radiation(tick,true);
                domains.coarse().refresh(world,PIER,tick,.05f,rad,provider,outer);
                var grid = domains.local().refresh(world,PIER,tick,.05f,rad,provider,observations,domains.coarse());
                if (tick==morning) {
                    var store = new WeatherCheckpoint(Path.of("long-run","morning.bin"),id,world.getSeed());
                    byte[] state = store.encode(domains);
                    store.publish(state,tick);
                    store.close();
                    if (!Arrays.equals(state,store.encode(store.load()))) throw new AssertionError("Morning checkpoint mismatch");
                    var pier = grid.at(PIER);
                    System.out.printf(Locale.ROOT, "THERMAL MORNING tick=%d east=%.3f south=%.3f rain=%.3f%n",
                            tick,pier.east(),pier.south(),pier.rainMmHour());
                    if (flight) verifyFlight(world, grid);
                    if (storm) verifyStorm(world, tick, store.load(), provider, outer, observations);
                    if (greenhouse) verifyGreenhouse(world, grid);
                    if (cabins) verifyCabins(world, grid);
                    if (mail) verifyMail(world, morning, domains, grid, provider, outer, observations);
                    return;
                }
            }
        }
        var path = Path.of("long-run","air.bin");
        double course = Math.toDegrees(Math.atan2(-32,-26));
        int dryPassages=0, wetSamples=0, rainRestarts=0, restarts=0;
        double worst=0, worstHeat=0, peakCfl=0;
        try (var out = new PrintWriter("coast.csv")) {
            out.println("tick,day,sun,water,deltaK,east,south,cloud,rain,cfl,budget,toPier,toBeacon,beam,soil,air,ground,upper,edge,heatChange,radiationJ,surfaceLossJ,upperHeatJ,edgeHeatJ,heatErrorJ");
            for (int day=1;day<=days;day++) {
                int inbound=0, outbound=0, wet=0, overlap=0;
                double maxWind=0, maxRain=0;
                for (int k=0;k<STEPS;k++) {
                    int step=(day-1)*STEPS+k;
                    long tick=step*(long)AeroServerRuntime.MESOSCALE_REFRESH_TICKS;
                    double rad=WorldWeather.Engine.radiation(tick,true);
                    var coarse=domains.coarse().refresh(world,PIER,tick,.05f,rad,provider,outer);
                    var frame=domains.local().refresh(world,PIER,tick,.05f,rad,provider,observations,domains.coarse());
                    var c=frame.at(PIER);
                    var wind=new Vec3(c.east(),0,c.south());
                    double speed=wind.horizontalDistance();
                    double home=drive(wind,course), away=drive(wind,course+180);
                    double beam=drive(new Vec3(speed,0,0),0);
                    if (home>2.3) inbound++;
                    if (away>2.3) outbound++;
                    if (c.rainMmHour()>.1) {
                        wet++;
                        if (home>2.3) overlap++;
                    }
                    maxRain=Math.max(maxRain,c.rainMmHour());
                    maxWind=Math.max(maxWind,speed);
                    for (var grid : new ThermalDomain.Frame[]{frame,coarse}) {
                        worst=Math.max(worst,grid.budget().error());
                        worstHeat=Math.max(worstHeat,Math.abs(grid.heat().residual()));
                        peakCfl=Math.max(peakCfl,grid.budget().cfl());
                        for (var col : grid.columns()) {
                            if (!Float.isFinite(col.airK()+col.surfaceK()+col.east()+col.south()+col.up()+col.pressurePa())
                                    || !(col.cloudMm()>=0 && col.rainMmHour()>=0 && col.soilMm()>=0 && col.soilMm()<=12))
                                throw new AssertionError("Invalid column at step "+step);
                        }
                    }
                    if (!(worst<1e-7 && worstHeat<0.0001 && peakCfl<=.75))
                        throw new AssertionError("Ledger or CFL at step "+step+" water="+worst+" heat="+worstHeat+" CFL="+peakCfl);
                    var b=frame.budget();
                    var h=frame.heat();
                    out.printf(Locale.ROOT,"%d,%d,%.2f,%.4f,%.3f,%.5f,%.5f,%.5f,%.5f,%.5f,%.3g,%.4f,%.4f,%.4f,%.5f,%.4f,%.4f,%.5f,%.5f,%.8f,%.8f,%.8f,%.8f,%.8f,%.4g%n",
                            tick,day,rad,c.terrain().waterFraction(),c.surfaceK()-c.airK(),c.east(),c.south(),
                            c.cloudMm(),c.rainMmHour(),b.cfl(),b.error(),home,away,beam,c.soilMm(),
                            c.airK(),c.surfaceK(),b.ventilation(),b.lateral(),
                            h.change(),h.radiation(),h.surfaceLoss(),h.upper(),h.edge(),h.residual());

                    // Restart while raining too. Replaying the same instant must not accumulate rainfall.
                    if (k==STEPS-1 || (c.rainMmHour()>.1 && rainRestarts==0)) {
                        var store=new WeatherCheckpoint(path,id,world.getSeed());
                        byte[] before=store.encode(domains);
                        store.publish(before,tick);
                        store.close();
                        domains=store.load();
                        domains.coarse().refresh(world,PIER,tick,.05f,rad,provider,outer);
                        var resumed=domains.local().refresh(world,PIER,tick,.05f,rad,provider,observations,domains.coarse());
                        if (resumed.heat().change()!=0 || resumed.heat().residual()!=0)
                            throw new AssertionError("Reload added heat");
                        int byteIndex = Arrays.mismatch(before, store.encode(domains));
                        int columnIndex = Arrays.mismatch(frame.columns(),resumed.columns());
                        if (byteIndex>=0 || columnIndex>=0)
                            throw new AssertionError("Restart changed day "+day+" byte="+byteIndex+" cell="+columnIndex);
                        if (c.rainMmHour()>.1) rainRestarts++;
                        restarts++;
                    }
                }
                // A permanently saturated bay formerly passed the first few days,
                // then lost the dry return window or the outbound breeze.
                if (day>=10 && (inbound==overlap || outbound==0))
                    throw new AssertionError("Lost sailing window on day "+day);
                out.flush();
                dryPassages+=inbound-overlap;
                wetSamples+=wet;
                System.out.printf(Locale.ROOT,"THERMAL DAY %d peakWind=%.3f peakRain=%.3f home=%d away=%d wet=%d wetHome=%d%n",
                        day,maxWind,maxRain,inbound,outbound,wet,overlap);
            }
            if (out.checkError()) throw new AssertionError("Coastal report failed");
        }
        if (dryPassages==0) throw new AssertionError("No dry sailing opportunity");
        if (days>=5 && (wetSamples==0 || rainRestarts==0)) throw new AssertionError("No rain lifecycle or wet restart");
        System.out.printf(Locale.ROOT,"THERMAL DAYS PASS days=%d restarts=%d wetRestarts=%d worst=%.3g CFL=%.6f heat=%.3g J/m2%n",
                days,restarts,rainRestarts,worst,peakCfl,worstHeat);
    }

    // Directional potential at ideal automatic trim, not an actual voyage.
    private static double drive(Vec3 wind,double yaw) {
        var air=SailingPhysics.air(Vec3.ZERO,wind,(float)yaw);
        return air.drive(SailingPhysics.AUTO,air.boom(SailingPhysics.AUTO,0));
    }
}
