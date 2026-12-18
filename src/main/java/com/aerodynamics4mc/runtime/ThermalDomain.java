package com.aerodynamics4mc.runtime;

import com.aerodynamics4mc.api.AeroTerrainApi;
import com.aerodynamics4mc.api.AeroWindLimits;
import net.minecraft.core.BlockPos;
import net.minecraft.server.level.ServerLevel;

import java.io.DataInput;
import java.io.DataOutput;
import java.io.IOException;
import java.util.HashMap;
import java.util.Map;
import java.util.List;

/** Coordinator-owned window. Only a completed frame is shared with readers. */
final class ThermalDomain {
    // A Minecraft day takes 1200 wall seconds. Do not pass this time scale to LBM.
    private static final double WEATHER_SECONDS_PER_SECOND = 48;
    private final int spacing, radius, width;
    private final MoistAtmosphere air;
    private final Map<Long, SeedTerrainProvider.TerrainSample> terrain = new HashMap<>();
    private long revision = Long.MIN_VALUE, lastTick = Long.MIN_VALUE;
    private int centerX, centerZ;
    private double initialHumidity;
    private boolean restored;
    private Map<Long, SurfaceSurvey.Observation> previous = Map.of();

    ThermalDomain(int spacing, int radius) {
        this.spacing = spacing;
        this.radius = radius;
        width = 2*radius+1;
        air = new MoistAtmosphere(width, spacing);
    }

    Frame refresh(ServerLevel world, BlockPos focus, long tick, float dt, double radiation,
                  SeedTerrainProvider provider, Map<Long, SurfaceSurvey.Observation> observations) {
        return refresh(world,focus,tick,dt,radiation,provider,observations,null);
    }

    Frame refresh(ServerLevel world, BlockPos focus, long tick, float dt, double radiation,
                  SeedTerrainProvider provider, Map<Long, SurfaceSurvey.Observation> observations,
                  ThermalDomain parent) {
        return refresh(world,focus,tick,dt,radiation,provider,observations,parent,null);
    }

    // Four ordinary refresh intervals bound the cost of waking a distant site.
    private static final int REPLAY_TICKS = 256;
    private long lastGameTime = -1;
    private boolean rebuilt;

    private boolean outside(int cx, int cz, int x, int z) {
        return Math.abs(cx-x)>radius || Math.abs(cz-z)>radius;
    }

    private int cellCoordinate(int center, int coordinate) {
        return center-radius+coordinate;
    }

    long distance(BlockPos focus) {
        if (lastTick==Long.MIN_VALUE && !restored) return Long.MAX_VALUE;
        return Math.max(Math.abs((long)Math.floorDiv(focus.getX(),spacing)-centerX),
                Math.abs((long)Math.floorDiv(focus.getZ(),spacing)-centerZ));
    }

    void parkAll(WeatherRegions regions) {
        if (lastTick!=Long.MIN_VALUE || restored) park(regions,centerX+width,centerZ);
    }

    private void park(WeatherRegions regions, int x, int z) {
        long stamp = lastGameTime>=0 ? lastGameTime : regions.now();
        for (int i=0;i<width*width;i++) {
            int cx=cellCoordinate(centerX,i/width), cz=cellCoordinate(centerZ,i%width);
            if (outside(cx,cz,x,z)) regions.put(cx,cz,spacing,air.sleep(i,stamp));
        }
    }

    Frame refresh(ServerLevel world, BlockPos focus, long tick, float dt, double radiation,
                  SeedTerrainProvider provider, Map<Long, SurfaceSurvey.Observation> observations,
                  ThermalDomain parent, WeatherRegions regions) {
        return refresh(world,focus,tick,dt,radiation,provider,observations,parent,regions,0);
    }

    Frame refresh(ServerLevel world, BlockPos focus, long tick, float dt, double radiation,
                  SeedTerrainProvider provider, Map<Long, SurfaceSurvey.Observation> observations,
                  ThermalDomain parent, WeatherRegions regions, long skippedDarkTicks) {
        int x = Math.floorDiv(focus.getX(),spacing), z = Math.floorDiv(focus.getZ(),spacing);
        int oldX = centerX, oldZ = centerZ;
        boolean first = lastTick == Long.MIN_VALUE && !restored;
        if (restored) lastTick = tick;
        boolean moving = oldX!=x || oldZ!=z;
        boolean newWindow = first || Math.abs(x-oldX)>=width || Math.abs(z-oldZ)>=width;
        rebuilt = newWindow;
        long nextRevision = AeroTerrainApi.terrainRevision();
        if (nextRevision != revision) {
            revision = nextRevision;
            terrain.clear();
        }
        if (moving) {
            if (!first) {
                if (regions!=null) park(regions,x,z);
                air.shift(x-oldX,z-oldZ);
            }
            centerX = x;
            centerZ = z;
            terrain.keySet().removeIf(key -> outside((int)(key>>32),key.intValue(),x,z));
        }
        var surfaces = new SeedTerrainProvider.TerrainSample[width*width];
        var observed = new HashMap<Long,SurfaceSurvey.Observation>();
        double wet = 0;
        for (int i=0; i<surfaces.length; ++i) {
            int cx = cellCoordinate(x,i/width), cz = cellCoordinate(z,i%width);
            long key = SurfaceSurvey.key(cx,cz);
            var base = terrain.get(key);
            if (base == null) {
                base = provider.sampleForWeather(world,cx*spacing+spacing/2,cz*spacing+spacing/2);
                terrain.put(key,base);
            }
            var seen = regions==null ? observations.get(key) : regions.observation(cx,cz,spacing);
            if (restored) {
                // A legacy checkpoint can predate the first regional survey.
                var cached = previous.get(key);
                if (cached!=null && (seen==null || seen.count()<cached.count())) seen=cached;
            }
            if (seen!=null) observed.put(key,seen);
            surfaces[i] = seen==null ? base : seen.apply(base,spacing);
            wet += surfaces[i].waterFraction();
        }
        if (newWindow) initialHumidity = 0.68 + 0.12*wet/surfaces.length;
        previous = observed;
        restored = false;
        float lapse = AtmosphereInputs.altitudeLapseRate(world.dimension());
        for (int i=0; i<surfaces.length; ++i) {
            var s = surfaces[i];
            double climate = 288.15 + (s.biomeTemperature()-0.8f)*12
                    - Math.max(0,s.terrainHeightBlocks()-world.getSeaLevel())*lapse;
            double capacity = switch (s.surfaceClass()) {
                case HashedSeedTerrainProvider.SURFACE_CLASS_ROCK -> 170_000;
                case HashedSeedTerrainProvider.SURFACE_CLASS_FOREST -> 145_000;
                case HashedSeedTerrainProvider.SURFACE_CLASS_SNOW -> 210_000;
                default -> 115_000;
            };
            air.elevation(i,s.terrainHeightBlocks());
            air.surface(i,Math.clamp(climate,230,315),s.waterFraction(),capacity,
                    Math.clamp(s.roughnessLengthMeters(),0,8),initialHumidity);
        }
        int ratio = parent==null ? 0 : parent.spacing/spacing;
        int offsetX = parent==null ? 0 : x-parent.centerX*ratio;
        int offsetZ = parent==null ? 0 : z-parent.centerZ*ratio;
        long elapsed = newWindow ? 0 : Math.max(0,tick-lastTick);
        if (regions!=null && (first || moving)) {
            // A move can cross the entire local grid without leaving the
            // coarse grid. Start with its real air, never the previous port's.
            boolean inherit = newWindow && parent!=null && !parent.rebuilt;
            if (inherit) air.inherit(parent.air,offsetX,offsetZ);
            long replay = REPLAY_TICKS;
            boolean found = false;
            for (int i=0;i<surfaces.length;i++) {
                int cx = cellCoordinate(x,i/width), cz = cellCoordinate(z,i%width);
                if (!newWindow && !outside(cx,cz,oldX,oldZ)) continue;
                var past = regions.get(cx,cz,spacing);
                if (past==null) continue;
                long gap = regions.now()-past.tick();
                found = true;
                replay = Math.min(replay,gap);
                air.wake(i,past,Math.max(0,gap-(newWindow ? REPLAY_TICKS : elapsed)));
            }
            // Give a previously unseen destination a short solar spin-up
            // after a teleport. Initial world startup still begins at rest.
            if (newWindow && (found || (!first && !inherit))) elapsed = replay;
            air.rebaseWindow();
        }
        if (regions!=null) lastGameTime=regions.now();
        double seconds = Math.clamp(elapsed*dt*WEATHER_SECONDS_PER_SECOND,0,newWindow
                ? REPLAY_TICKS*dt*WEATHER_SECONDS_PER_SECOND : 240);
        lastTick = tick;
        air.advance(seconds,radiation,newWindow ? 0 : skippedDarkTicks*dt*WEATHER_SECONDS_PER_SECOND);
        if (parent != null) air.couple(parent.air,offsetX,offsetZ,seconds);
        return frame(world,tick,radiation,surfaces);
    }

    // Read on the coordinator, at the same instant as the published frame.
    double coldHead(int i) { return air.front(i); }
    double outflowSpeed(int i) { return air.strength(i); }

    private Frame frame(ServerLevel world, long tick, double radiation, SeedTerrainProvider.TerrainSample[] surfaces) {
        int x = centerX, z = centerZ;
        Column[] columns = new Column[width*width];
        for (int i=0; i<columns.length; ++i) {
            int bx = (x-radius+i/width)*spacing+spacing/2, bz = (z-radius+i%width)*spacing+spacing/2;
            var imposed = AtmosphereInputs.backgroundWind(world,bx,bz);
            float u = imposed.available() ? imposed.windX() : (float)air.surfaceEast(i);
            float w = imposed.available() ? 0 : (float)air.up(i);
            float v = imposed.available() ? imposed.windZ() : (float)air.surfaceSouth(i);
            float scale = AeroWindLimits.scale(u,w,v);
            columns[i] = new Column(surfaces[i],(float)air.air(i),(float)air.surface(i),
                    (float)air.humidity(i),(float)air.pressure(i),(float)air.gradientX(i),(float)air.gradientZ(i),
                    u*scale,w*scale,v*scale,imposed.available(),(float)air.cloudMm(i),(float)air.rainRate(i),(float)air.soilMm(i));
        }
        return new Frame(x,z,width,spacing,WorldWrap.periodBlocks(world)/spacing,tick,
                radiation,air.budget(),air.heatBudget(),columns);
    }

    // Resolve overlapping L0 or L1 footprints by position, not player order.
    // Every shared column has exactly one interior owner. Newly started
    // windows inherit existing air before they may become an owner.
    static void synchronize(ServerLevel world, List<ThermalDomain> domains, List<Frame> frames) {
        if (frames.size()<2) return;
        int width = frames.getFirst().width(), radius = width/2;
        int period = frames.getFirst().period();
        int count = frames.size();
        int[][] owners = new int[count][];
        int[][] indices = new int[count][];
        boolean[] changed = new boolean[count];
        for (int a=0; a<count; a++) {
            var f = frames.get(a);
            for (int b=0; b<count; b++) {
                if (a==b) continue;
                var g = frames.get(b);
                int dx = WorldWrap.nearest(g.centerX,f.centerX,period)-f.centerX;
                int dz = WorldWrap.nearest(g.centerZ,f.centerZ,period)-f.centerZ;
                if (Math.abs(dx)>=width || Math.abs(dz)>=width) continue;
                if (owners[a]==null) {
                    owners[a]=new int[width*width];
                    java.util.Arrays.fill(owners[a],a);
                    indices[a]=new int[width*width];
                }
                for (int x=Math.max(0,dx); x<Math.min(width,width+dx); x++) {
                    for (int z=Math.max(0,dz); z<Math.min(width,width+dz); z++) {
                        int i=x*width+z, j=(x-dx)*width+z-dz;
                        int old = owners[a][i], other = old==a ? i : indices[a][i];
                        int depthOld = Math.max(Math.abs(other/width-radius),Math.abs(other%width-radius));
                        int depthNew = Math.max(Math.abs(j/width-radius),Math.abs(j%width-radius));
                        var h = frames.get(old);
                        boolean winsTie = g.centerX<h.centerX || g.centerX==h.centerX && g.centerZ<h.centerZ;
                        boolean fresh = domains.get(b).rebuilt, priorFresh = domains.get(old).rebuilt;
                        if (fresh!=priorFresh ? !fresh : depthNew<depthOld || depthNew==depthOld && winsTie) {
                            owners[a][i]=b;
                            indices[a][i]=j;
                        }
                    }
                }
            }
        }
        for (int a=0;a<count;a++) {
            if (owners[a]==null) continue;
            for (int i=0;i<width*width;i++) {
                int b=owners[a][i];
                if (b==a) continue;
                domains.get(a).air.copyHalo(i,domains.get(b).air,indices[a][i]);
                changed[a]=true;
            }
        }
        for (int a=0;a<count;a++) {
            if (!changed[a]) continue;
            var domain = domains.get(a);
            domain.air.finishHalo();
            var old = frames.get(a);
            var surfaces = new SeedTerrainProvider.TerrainSample[width*width];
            for (int i=0;i<surfaces.length;i++) surfaces[i]=old.columns[i].terrain();
            frames.set(a,domain.frame(world,old.tick,old.radiation,surfaces));
        }
        // Frames have not escaped the worker yet. Share the complete diagnostic
        // column too: pressure, precipitation, wind and terrain must agree.
        for (int a=0;a<count;a++) {
            if (!changed[a]) continue;
            for (int i=0;i<width*width;i++) {
                int b=owners[a][i];
                if (a!=b) frames.get(a).columns[i]=frames.get(b).columns[indices[a][i]];
            }
        }
    }

    void write(DataOutput out) throws IOException {
        out.writeInt(width);
        out.writeInt(spacing);
        out.writeInt(centerX);
        out.writeInt(centerZ);
        out.writeDouble(initialHumidity);
        out.writeInt(previous.size());
        // Keep checkpoint bytes deterministic across HashMap insertion orders and JVMs.
        for (long key : previous.keySet().stream().sorted().toList()) {
            var o = previous.get(key);
            out.writeLong(key);
            out.writeInt(o.count());
            out.writeFloat(o.height());
            out.writeFloat(o.water());
            out.writeFloat(o.snow());
            out.writeFloat(o.rock());
        }
        air.write(out);
    }

    void read(DataInput in, boolean withPool) throws IOException {
        if (in.readInt()!=width || in.readInt()!=spacing) throw new IOException("Unexpected weather grid layout");
        centerX=in.readInt();
        centerZ=in.readInt();
        initialHumidity=in.readDouble();
        int size=in.readInt();
        if (Math.abs((long)centerX*spacing)>Integer.MAX_VALUE || Math.abs((long)centerZ*spacing)>Integer.MAX_VALUE
                || !(initialHumidity>=0 && initialHumidity<=1) || size<0 || size>width*width)
            throw new IOException("Invalid weather window");
        Map<Long, SurfaceSurvey.Observation> saved = new HashMap<>();
        for (int i=0;i<size;i++) {
            long key=in.readLong();
            var o=new SurfaceSurvey.Observation(in.readInt(),in.readFloat(),in.readFloat(),in.readFloat(),in.readFloat());
            if (o.count()<1 || o.count()>spacing*spacing/16 || !(Math.abs(o.height())<=65536)
                    || !(o.water()>=0 && o.snow()>=0 && o.rock()>=0 && o.water()+o.snow()+o.rock()<=1.00001))
                throw new IOException("Invalid weather observation");
            saved.put(key,o);
        }
        previous=Map.copyOf(saved);
        air.read(in,withPool);
        restored=true;
    }

    // One immutable lookup table per publication. All consumers choose
    // the same owner where two footprints overlap, including at a wrap seam.
    record Regional<T>(Frame frame, T data) {
        static <T> T nearest(List<Regional<T>> areas, BlockPos pos, T fallback) {
            if (areas.isEmpty() || pos==null) return fallback;
            long best = Long.MAX_VALUE;
            T result = fallback;
            for (int i=0;i<areas.size();i++) {
                var area = areas.get(i);
                long distance = area.frame.distance(pos);
                if (distance<best) {
                    best = distance;
                    result = area.data;
                }
            }
            return result;
        }
    }

    record Column(SeedTerrainProvider.TerrainSample terrain, float airK, float surfaceK, float humidity,
                  float pressurePa, float gradientX, float gradientZ, float east, float up, float south,
                  boolean external, float cloudMm, float rainMmHour, float soilMm) {}

    record Frame(int centerX, int centerZ, int width, int spacing, int period, long tick,
                 double radiation, MoistAtmosphere.Budget budget, MoistAtmosphere.HeatBudget heat, Column[] columns) {
        long distance(BlockPos pos) {
            int x = WorldWrap.nearest(Math.floorDiv(pos.getX(),spacing),centerX,period);
            int z = WorldWrap.nearest(Math.floorDiv(pos.getZ(),spacing),centerZ,period);
            return Math.max(Math.abs((long)x-centerX),Math.abs((long)z-centerZ));
        }

        Column at(BlockPos pos) {
            int x = WorldWrap.nearest(Math.floorDiv(pos.getX(),spacing),centerX,period)-centerX+width/2;
            int z = WorldWrap.nearest(Math.floorDiv(pos.getZ(),spacing),centerZ,period)-centerZ+width/2;
            return x < 0 || x >= width || z < 0 || z >= width ? null : columns[x*width+z];
        }
    }
}
