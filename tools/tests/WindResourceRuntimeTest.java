package com.aerodynamics4mc.runtime;

import com.aerodynamics4mc.api.GameplayWindSample;
import com.aerodynamics4mc.api.SamplePolicy;
import com.aerodynamics4mc.block.WindTurbineProbeBlockEntity;
import com.aerodynamics4mc.network.packet.AeroMesoscaleMapPacket;
import net.minecraft.core.BlockPos;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.levelgen.Heightmap;

import java.io.PrintWriter;
import java.lang.reflect.Method;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.List;

/** Fixed-site natural-mode field trial. All terrain reads precede the workshop tests. */
public final class WindResourceRuntimeTest {
    private static final int DAY = 24000, STEP = AeroServerRuntime.MESOSCALE_REFRESH_TICKS;
    private static final int SIDE = 320;
    private record Site(String id, BlockPos pos) {}
    private record Run(int x, int z, int dx, int dz, int distance) {}

    public static void run(ServerLevel world) throws Exception {
        var spawn = world.getSharedSpawnPos();
        int cx = Math.floorDiv(spawn.getX(), 64), cz = Math.floorDiv(spawn.getZ(), 64);
        int x0 = (cx - 2) * 64, z0 = (cz - 2) * 64;
        // This test fixture, never the weather simulation, loads the 20x20 chunks.
        for (int i = 0; i < 20; i++) for (int j = 0; j < 20; j++) world.getChunk(x0 / 16 + i, z0 / 16 + j);
        var survey = new SurfaceSurvey();
        for (int k = 0; k < 50; k++) survey.tick(world, spawn);
        var tiles = survey.tiles();
        if (tiles.size() != 400) throw new AssertionError("Incomplete terrain survey " + tiles.size());
        List<Site> sites = new ArrayList<>();
        sites.add(site(world, "spawn", spawn.getX(), spawn.getZ()));
        for (int i = -2; i <= 2; i++) for (int j = -2; j <= 2; j++)
            sites.add(site(world, "g" + i + "_" + j, (cx + i) * 64 + 32, (cz + j) * 64 + 32));
        int stationary = sites.size();
        var route = findRoute(world, spawn, x0, z0);
        if (route != null) {
            for (int i = 0; i <= route.distance; i++) {
                int x = route.x + i * route.dx, z = route.z + i * route.dz;
                sites.add(new Site("r" + i, new BlockPos(x, world.getSeaLevel() + 2, z)));
            }
        }
        System.out.println("RESOURCE seed=" + world.getSeed() + " spawn=" + spawn + " route=" + route);
        try (var stations = new PrintWriter("sites.csv"); var samples = new PrintWriter("wind.csv")) {
            stations.println("seed,case,site,x,y,z,height,water,observed");
            samples.println("case,tick,site,east,south,up,rain,signal");
            measure(world, spawn, tiles.values(), sites, 3, "base", stations, samples);
            if (Boolean.getBoolean("a4mc.test.windOnly")) {
                if (stations.checkError() || samples.checkError()) throw new AssertionError("Report write");
                System.out.println("RESOURCE base only");
                return;
            }
            // Matched counterfactual: give the cell directly north of spawn a
            // full water surface. Retain its measured elevation and every other tile.
            var lake = new ArrayList<SurfaceSurvey.Tile>();
            for (var t : tiles.values()) {
                if (Math.floorDiv(t.x(), 4) == cx && Math.floorDiv(t.z(), 4) == cz - 1)
                    t = new SurfaceSurvey.Tile(t.x(), t.z(), t.count(), t.height(), t.count(), 0, 0);
                lake.add(t);
            }
            measure(world, spawn, lake, sites.subList(0, stationary), 2, "lake", stations, samples);
            if (stations.checkError() || samples.checkError()) throw new AssertionError("Report write");
        }
    }

    private static Site site(ServerLevel w, String id, int x, int z) {
        int y = w.getHeight(Heightmap.Types.MOTION_BLOCKING_NO_LEAVES, x, z);
        return new Site(id, new BlockPos(x, y + 2, z));
    }

    private static void measure(ServerLevel world, BlockPos focus, Iterable<SurfaceSurvey.Tile> tiles,
                                List<Site> sites, int days, String label, PrintWriter metadata,
                                PrintWriter data) throws Exception {
        var outer = SurfaceSurvey.reduce(tiles, 256);
        var inner = SurfaceSurvey.reduce(tiles, 64);
        var state = new WeatherCheckpoint.Domains();
        Path voyages = Path.of("voyages");
        WeatherCheckpoint recorder = null;
        if (label.equals("base") && Boolean.getBoolean("a4mc.test.sailing")) {
            Files.createDirectories(voyages);
            recorder = new WeatherCheckpoint(voyages.resolve("atmosphere.bin"),
                    world.dimension().location().toString(), world.getSeed());
        }
        var provider = new WorldgenSeedTerrainProvider();
        var grid = new MesoscaleGrid(AeroServerRuntime.MESOSCALE_MET_CELL_SIZE_BLOCKS,
                AeroServerRuntime.MESOSCALE_MET_RADIUS_CELLS, AeroServerRuntime.MESOSCALE_MET_LAYER_HEIGHT_BLOCKS,
                AeroServerRuntime.MESOSCALE_MET_MAX_LAYERS, AeroServerRuntime.MESOSCALE_STEP_SECONDS,
                AeroServerRuntime.MESOSCALE_FORCING_REBUILD_TICKS);
        Method power = WindTurbineProbeBlockEntity.class.getDeclaredMethod("estimatePowerWatts", GameplayWindSample.class);
        Method signal = WindTurbineProbeBlockEntity.class.getDeclaredMethod("redstoneFromPower", double.class);
        power.setAccessible(true);
        signal.setAccessible(true);
        var previous = AeroServerRuntime.mesoscaleMetGrids.put(world.dimension(), grid);
        double error = 0, heat = 0, cfl = 0;
        long started = System.nanoTime();
        double worstSeam = 0, channelPeak = 0;
        boolean seam = world.getSeed() == 6 && label.equals("base");
        try (PrintWriter chart = recorder == null ? null : new PrintWriter("chart.csv")) {
            Method pack = null;
            if (chart != null) {
                chart.println("tick,site,east,south");
                pack = AeroServerRuntime.class.getDeclaredMethod("buildMeteorologicalMapLayer",
                        MesoscaleGrid.Snapshot.class, int.class);
                pack.setAccessible(true);
            }
            for (int tick = 0; tick < DAY * days; tick += STEP) {
                double flux = WorldWeather.Engine.radiation(tick, true);
                var coarse = state.coarse().refresh(world, focus, tick, .05f, flux, provider, outer);
                var frame = state.local().refresh(world, focus, tick, .05f, flux, provider, inner, state.coarse());
                grid.refreshThermal(world, frame);
                if (chart != null && tick >= DAY && sites.getLast().id.equals("r64")) {
                    // Record the two actual map cells independently of the 65 water samples.
                    // The land survey at each cell centre may sit on a different vertical layer.
                    var snap = grid.snapshotAt(focus);
                    int layer = Math.clamp(Math.floorDiv(world.getSeaLevel() - snap.verticalBaseY(),
                            snap.layerHeightBlocks()), 0, snap.activeLayers() - 1);
                    var packed = (short[]) pack.invoke(AeroServerRuntime.getInstance(), snap, layer);
                    for (int index : new int[]{sites.size() - 65, sites.size() - 1}) {
                        var site = sites.get(index);
                        int x = Math.floorDiv(site.pos.getX(), snap.cellSizeBlocks()) - snap.centerCellX() + snap.radiusCells();
                        int z = Math.floorDiv(site.pos.getZ(), snap.cellSizeBlocks()) - snap.centerCellZ() + snap.radiusCells();
                        int base = (x * snap.gridWidth() + z) * AeroMesoscaleMapPacket.CHANNEL_COUNT;
                        float range = AeroMesoscaleMapPacket.HORIZONTAL_WIND_RANGE_MPS;
                        chart.println(tick + "," + site.id + ","
                                + packed[base + AeroMesoscaleMapPacket.CH_WIND_X] / 32767f * range + ","
                                + packed[base + AeroMesoscaleMapPacket.CH_WIND_Z] / 32767f * range);
                    }
                }
                if (recorder != null && tick >= DAY && tick % (8 * STEP) == 0) {
                    Files.write(voyages.resolve(tick + ".bin"), recorder.encode(state));
                }
                for (var field : List.of(coarse, frame)) {
                    error = Math.max(error, field.budget().error());
                    heat = Math.max(heat, Math.abs(field.heat().residual()));
                    cfl = Math.max(cfl, field.budget().cfl());
                }
                if (!(error < 1e-7 && heat < 1e-4 && cfl <= .75)) throw new AssertionError("Heat, water or CFL at " + tick);
                if (seam && tick >= DAY) {
                    var a = grid.sample(new BlockPos(-65, 65, -207));
                    var b = grid.sample(new BlockPos(-64, 65, -207));
                    worstSeam = Math.max(worstSeam, Math.hypot(a.windX()-b.windX(), a.windZ()-b.windZ()));
                    channelPeak = Math.max(channelPeak, Math.hypot(a.windX(), a.windZ()));
                }
                for (var site : sites) {
                    var p = site.pos;
                    var column = frame.at(p);
                    var t = column.terrain();
                    if (tick == 0) {
                        if (t.observedColumns() != 256) throw new AssertionError("Incomplete weather cell at " + p);
                        metadata.println(world.getSeed() + "," + label + "," + site.id + "," + p.getX() + "," + p.getY() + ","
                                + p.getZ() + "," + t.terrainHeightBlocks() + "," + t.waterFraction() + "," + t.observedColumns());
                    }
                    var wind = AeroServerRuntime.sampleGameplay(world, p, SamplePolicy.SERVER_COARSE_ONLY);
                    if (!Float.isFinite(wind.meanX() + wind.meanZ() + wind.meanY())) throw new AssertionError("Bad sample");
                    int output = wind.hasFlow() ? (int) signal.invoke(null, power.invoke(null, wind)) : 0;
                    data.println(label + "," + tick + "," + site.id + "," + wind.meanX() + "," + wind.meanZ() + ","
                            + wind.meanY() + "," + column.rainMmHour() + "," + output);
                }
                if (tick == 0 || (tick + STEP) % DAY == 0) {
                    metadata.flush();
                    data.flush();
                    System.out.println("RESOURCE " + label + " tick=" + tick + " ledger=" + error + " heat=" + heat + " CFL=" + cfl);
                }
            }
            System.out.printf(java.util.Locale.ROOT, "RESOURCE %s ms/frame=%.3f%n", label,
                    (System.nanoTime()-started)*1e-6*STEP/(days*DAY));
            if (chart != null && chart.checkError()) throw new AssertionError("Chart write");
            if (seam) {
                System.out.println("RESOURCE seed6 maxJump=" + worstSeam + " peakAtWater=" + channelPeak);
                if (!(worstSeam < 0.15 && channelPeak > 0.2)) throw new AssertionError("Open river seam");
            }
        } finally {
            if (previous == null) AeroServerRuntime.mesoscaleMetGrids.remove(world.dimension());
            else AeroServerRuntime.mesoscaleMetGrids.put(world.dimension(), previous);
            grid.close();
        }
    }

    // Choose the nearest 64-block straight reach *before* solving. Require five
    // blocks of width, an open sky and two water layers, with no ice or plants.
    private static Run findRoute(ServerLevel world, BlockPos spawn, int x0, int z0) {
        // A summed-area table tests every candidate rectangle without rescanning water blocks.
        int[][] blocked = new int[SIDE + 1][SIDE + 1];
        int y = world.getSeaLevel() - 1;
        for (int x = 0; x < SIDE; x++) for (int z = 0; z < SIDE; z++) {
            var p = new BlockPos(x0 + x, y, z0 + z);
            boolean open = world.getHeight(Heightmap.Types.WORLD_SURFACE, p.getX(), p.getZ()) == y + 1
                    && world.getBlockState(p).is(Blocks.WATER) && world.getBlockState(p.below()).is(Blocks.WATER);
            blocked[x + 1][z + 1] = blocked[x][z + 1] + blocked[x + 1][z] - blocked[x][z] + (open ? 0 : 1);
        }
        Run best = null;
        long distance = Long.MAX_VALUE;
        for (int axis = 0; axis < 2; axis++) {
            int width = axis == 0 ? 65 : 5, height = axis == 0 ? 5 : 65;
            for (int x = 0; x + width <= SIDE; x++) for (int z = 0; z + height <= SIDE; z++) {
                if (blocked[x + width][z + height] - blocked[x][z + height] - blocked[x + width][z] + blocked[x][z] != 0)
                    continue;
                int dx = x0 + x + width / 2 - spawn.getX(), dz = z0 + z + height / 2 - spawn.getZ();
                long d = dx * dx + dz * dz;
                if (d < distance) {
                    distance = d;
                    best = new Run(x0 + x + (axis == 1 ? 2 : 0), z0 + z + (axis == 0 ? 2 : 0), 1 - axis, axis, 64);
                }
            }
        }
        return best;
    }
}
