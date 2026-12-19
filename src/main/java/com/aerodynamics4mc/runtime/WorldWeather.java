package com.aerodynamics4mc.runtime;

import net.minecraft.core.BlockPos;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.level.storage.LevelResource;

import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.StandardCopyOption;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;

import static com.aerodynamics4mc.runtime.AeroServerRuntime.*;

/** Per-dimension selection on the game thread. The worker owns thermal state. */
final class WorldWeather {
    enum Mode { CLASSIC, OBSERVE, NATURAL }
    private final Path path, checkpoint;
    private final String dimension;
    private final long seed;
    private Mode mode;
    static final int MAX_WINDOWS = 4;
    private final List<SurfaceSurvey> surveys = new ArrayList<>();
    private List<BlockPos> remote = List.of(), requested = List.of(), surveyCenters = List.of();
    private Engine engine;

    WorldWeather(ServerLevel world) {
        path = world.getServer().getWorldPath(LevelResource.ROOT).resolve("aerodynamics4mc/weather")
                .resolve("mode_" + AeroCommands.storageSafeWorldId(world.dimension()) + ".txt");
        checkpoint = path.resolveSibling("atmosphere_" + AeroCommands.storageSafeWorldId(world.dimension()) + ".bin");
        dimension = world.dimension().identifier().toString();
        seed = world.getSeed();
        Mode initialMode = Mode.NATURAL;
        if (Files.isRegularFile(path)) {
            try {
                initialMode = Mode.valueOf(Files.readString(path).strip().toUpperCase(Locale.ROOT));
            } catch (IOException | IllegalArgumentException ignored) {
                // A malformed optional setting must not keep an existing save from loading.
            }
        }
        activate(initialMode);
    }

    Mode mode() { return mode; }

    private void activate(Mode next) {
        mode = next;
        if (next!=Mode.NATURAL) {
            remote = requested = surveyCenters = List.of();
            while (surveys.size()>1) surveys.removeLast();
        }
        if (mode == Mode.CLASSIC) {
            close();
        } else if (engine == null) {
            surveys.add(new SurfaceSurvey());
            engine = new Engine(new WeatherCheckpoint(checkpoint,dimension,seed));
        }
    }

    void close() {
        if (engine!=null) engine.close();
        surveys.clear();
        remote = requested = surveyCenters = List.of();
        engine=null;
    }

    String checkpointStatus() { return engine == null ? "inactive" : engine.store.status(); }

    void select(Mode next) throws IOException {
        Files.createDirectories(path.getParent());
        Path tmp = Files.createTempFile(path.getParent(),"mode-", ".tmp");
        try {
            Files.writeString(tmp,next.name().toLowerCase(Locale.ROOT)+"\n");
            Files.move(tmp,path,StandardCopyOption.REPLACE_EXISTING);
        } finally {
            Files.deleteIfExists(tmp);
        }
        activate(next);
    }

    // Game thread. Keep nearby crews together. For widely separated players
    // the midpoint can be empty ocean, so use actual positions as anchors.
    BlockPos focus(List<ServerPlayer> players, BlockPos mean, int period) {
        if (mode!=Mode.NATURAL || players.size()<2) {
            remote = surveyCenters = List.of();
            return mean;
        }
        int reach = (MESOSCALE_MET_RADIUS_CELLS-4)*MESOSCALE_MET_CELL_SIZE_BLOCKS;
        var positions = new ArrayList<BlockPos>();
        for (var p : players) {
            var pos = WorldWrap.nearest(p.blockPosition(),mean.getX(),mean.getZ(),period);
            positions.add(new BlockPos(pos.getX(),mean.getY(),pos.getZ()));
        }
        var areas = new ArrayList<BlockPos>();
        if (positions.stream().allMatch(p -> distance(p,mean)<=reach)) areas.add(mean);
        else for (var pos : positions) {
            if (areas.stream().noneMatch(p -> distance(pos,p)<=reach)) areas.add(pos);
            if (areas.size()==MAX_WINDOWS) break;
        }
        remote = List.copyOf(areas.subList(1,areas.size()));
        var centers = areas.size()>1 ? new ArrayList<>(areas) : new ArrayList<BlockPos>();
        for (var pos : positions) {
            if (centers.size()==MAX_WINDOWS) break;
            if (centers.stream().noneMatch(p -> distance(pos,p)<128)) centers.add(pos);
        }
        surveyCenters = List.copyOf(centers);
        return areas.getFirst();
    }

    private static long distance(BlockPos a, BlockPos b) {
        return Math.max(Math.abs((long)a.getX()-b.getX()),Math.abs((long)a.getZ()-b.getZ()));
    }

    boolean remoteMoved(int threshold) {
        if (requested.size()!=remote.size()) return true;
        for (int i=0;i<remote.size();i++) if (distance(requested.get(i),remote.get(i))>=threshold) return true;
        return false;
    }

    void survey(ServerLevel world, BlockPos focus) {
        if (engine==null) return;
        var centers = surveyCenters.isEmpty() ? List.of(focus) : surveyCenters;
        int count = centers.size();
        while (surveys.size()<count) surveys.add(new SurfaceSurvey());
        while (surveys.size()>count) surveys.removeLast();
        for (int i=0;i<count;i++) {
            int budget = SurfaceSurvey.CHUNKS_PER_TICK/count + (i<SurfaceSurvey.CHUNKS_PER_TICK%count ? 1 : 0);
            surveys.get(i).tick(world,centers.get(i),budget);
        }
    }

    Input capture() { return capture(0); }

    Input capture(long gameTime) {
        requested = remote;
        if (surveys.isEmpty()) return new Input(mode,engine,Map.of(),gameTime,remote);
        if (surveys.size()==1) return new Input(mode,engine,surveys.getFirst().tiles(),gameTime,remote);
        var tiles = new HashMap<Long,SurfaceSurvey.Tile>();
        for (var survey : surveys) tiles.putAll(survey.tiles());
        return new Input(mode,engine,Map.copyOf(tiles),gameTime,remote);
    }

    ThermalDomain.Frame latest() { return engine == null ? null : engine.latest; }

    int activeCount() { return engine==null ? 0 : engine.activeCount; }
    WeatherRegions.Stats regionStats() { return engine==null ? null : engine.stats; }

    record Input(Mode mode, Engine engine, Map<Long, SurfaceSurvey.Tile> tiles, long gameTime, List<BlockPos> remote) {
        Map<Long,SurfaceSurvey.Observation> coarse() {
            return SurfaceSurvey.reduce(tiles.values(),BACKGROUND_MET_CELL_SIZE_BLOCKS);
        }
        Map<Long,SurfaceSurvey.Observation> local() {
            return SurfaceSurvey.reduce(tiles.values(),MESOSCALE_MET_CELL_SIZE_BLOCKS);
        }
        boolean natural() { return mode == Mode.NATURAL; }
    }

    // Owned exclusively by the coordinator after construction. Changing between
    // observation and active weather preserves all thermal and moisture history.
    static final class Engine {
        private final WeatherCheckpoint store;
        private final WeatherRegions regions;
        private volatile WeatherRegions.Stats stats;
        private List<WeatherCheckpoint.Domains> windows;
        private volatile int activeCount;
        private volatile ThermalDomain.Frame latest;
        private volatile boolean closed;
        private long lastSun = Long.MIN_VALUE, lastClock;

        // Recognise a forward jump from dusk/night to dawn. Frozen time,
        // rewinds, normal midnight and loading an old save must not cool twice.
        static long skippedNight(long last, long now, long elapsed) {
            if (last==Long.MIN_VALUE || now<=last || elapsed<0 || now-last>13000) return 0;
            long evening = Math.floorMod(last,24000L);
            long dawn = Math.floorMod(now,24000L);
            if (evening<12000 || dawn>1000) return 0;
            return Math.max(0, Math.min(24000-evening, now-last-elapsed));
        }

        Engine(WeatherCheckpoint store) {
            this.store = store;
            this.regions = store.regions();
        }

        void close() {
            closed = true;
            store.close();
        }

        static double radiation(long dayTime, boolean sky) {
            return MoistAtmosphere.clearSkyFlux(dayTime,sky);
        }

        // A change in player order must not swap two towns' weather. Match
        // existing windows by location first, then recycle the remaining ones.
        private void align(List<BlockPos> foci) {
            if (windows.size()==1 && foci.size()==1) return;
            var unused = new ArrayList<>(windows);
            var selected = new WeatherCheckpoint.Domains[foci.size()];
            while (!unused.isEmpty()) {
                int bestFocus = -1, bestWindow = -1;
                long shortest = Long.MAX_VALUE;
                for (int i=0;i<foci.size();i++) {
                    if (selected[i]!=null) continue;
                    for (int j=0;j<unused.size();j++) {
                        long distance = unused.get(j).local().distance(foci.get(i));
                        if (distance<shortest) {
                            bestFocus=i;
                            bestWindow=j;
                            shortest=distance;
                        }
                    }
                }
                if (bestFocus<0) break;
                selected[bestFocus]=unused.remove(bestWindow);
            }
            for (int i=0;i<selected.length;i++) {
                if (selected[i]==null) selected[i]=unused.isEmpty() ? new WeatherCheckpoint.Domains() : unused.removeFirst();
            }
            for (var retired : unused) {
                retired.coarse().parkAll(regions);
                retired.local().parkAll(regions);
            }
            windows = List.of(selected);
        }

        void advance(Input input, ServerLevel world, BlockPos focus, long tick, long dayTime,
                     SeedTerrainProvider provider, BackgroundMetGrid background, MesoscaleGrid mesoscale) {
            if (closed) return;
            if (windows==null) windows = store.loadWindows();
            var foci = new ArrayList<BlockPos>();
            foci.add(focus);
            foci.addAll(input.remote());
            regions.windows(foci.size());
            regions.begin(WorldWrap.periodBlocks(world),input.gameTime(),input.tiles());
            align(foci);
            boolean daylight = world.dimensionType().hasSkyLight();
            double radiation = radiation(dayTime,daylight);
            long dark = daylight ? skippedNight(lastSun,dayTime,input.gameTime()-lastClock) : 0;
            lastSun = dayTime;
            lastClock = input.gameTime();
            var outer = new ArrayList<ThermalDomain.Frame>();
            var inner = new ArrayList<ThermalDomain.Frame>();
            for (int i=0;i<foci.size();i++) {
                if (closed) return;
                var domains = windows.get(i);
                outer.add(domains.coarse().refresh(world,foci.get(i),tick,SOLVER_STEP_SECONDS,radiation,
                        provider,Map.of(),null,regions,dark));
            }
            if (windows.size()>1)
                ThermalDomain.synchronize(world,windows.stream().map(WeatherCheckpoint.Domains::coarse).toList(),outer);
            for (int i=0;i<foci.size();i++) {
                if (closed) return;
                var domains = windows.get(i);
                inner.add(domains.local().refresh(world,foci.get(i),tick,SOLVER_STEP_SECONDS,radiation,
                        provider,Map.of(),domains.coarse(),regions,dark));
            }
            if (closed) return;
            if (windows.size()>1)
                ThermalDomain.synchronize(world,windows.stream().map(WeatherCheckpoint.Domains::local).toList(),inner);
            stats = regions.flush();
            if (closed) return;
            if (input.natural()) {
                background.refreshRegions(outer);
                mesoscale.refreshRegions(world,inner);
            }
            latest = inner.getFirst();
            activeCount = foci.size();
            try {
                store.publish(store.encodeWindows(windows),tick);
            } catch (IOException ex) {
                WeatherCheckpoint.warn("Could not serialize atmosphere",ex);
            }
        }
    }
}
