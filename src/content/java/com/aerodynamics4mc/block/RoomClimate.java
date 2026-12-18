package com.aerodynamics4mc.block;

import com.aerodynamics4mc.api.SamplePolicy;
import com.aerodynamics4mc.runtime.AeroServerRuntime;
import it.unimi.dsi.fastutil.HashCommon;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.core.particles.ParticleTypes;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.phys.Vec3;

import java.util.ArrayList;
import java.util.IdentityHashMap;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.WeakHashMap;

/** Server-thread local rooms. Lit campfires and installed instruments supply the clock. */
public final class RoomClimate {
    private static final int PERIOD = 10;
    private static final int RECHECK = 200;
    private static final int MAX_SCANS_PER_TICK = 12;
    private static final Map<ServerLevel, Cache> LEVELS = new WeakHashMap<>();

    private RoomClimate() {}

    public record Vent(BlockPos pos, Direction out, double inward) {}
    public record Reading(double insideK, double outsideK, int volume, int fires, double exchange, List<Vent> vents,
                          Greenhouse.Reading greenhouse) {
        public double rise() { return insideK - outsideK; }
        public int signal() { return Math.clamp((int) Math.round(rise() / 1.5), 0, 15); }

        public Vent vent(BlockPos pos) {
            for (var v : vents) if (v.pos.equals(pos)) return v;
            return null;
        }
    }

    // A completed survey may find no room. A null Snapshot means the scheduled poll was deferred.
    record Snapshot(long tick, long revision, Reading reading) {}
    private record Survey(long tick, long revision, RoomEnvelope room) {}

    // No level references in the values. Index by occupied air cells to share one heat budget
    // between gauges, fires and players, even when a partition splits or joins two rooms.
    private static final class Cache {
        private long revision;
        private long budgetTick = Long.MIN_VALUE;
        private int scans;
        private final long[] changes = new long[64 * 64];
        private final Map<BlockPos, Survey> surveys = new LinkedHashMap<>(128, .75f, true) {
            @Override protected boolean removeEldestEntry(Map.Entry<BlockPos, Survey> eldest) {
                return size() > 1024;
            }
        };
        private final Map<BlockPos, Snapshot> air = new LinkedHashMap<>(512, .75f, true) {
            @Override protected boolean removeEldestEntry(Map.Entry<BlockPos, Snapshot> eldest) {
                return size() > 65536;
            }
        };

        // Reusing a slot for a distant chunk can only cause an extra scan, never hide an edit.
        private static int slot(int x, int z) {
            return (x & 63) | ((z & 63) << 6);
        }

        boolean changed(BlockPos pos, long since) {
            if (since == revision) return false;
            // At most 11 cells to the far wall, one wall and three outside the opening.
            int x = pos.getX() >> 4, z = pos.getZ() >> 4;
            for (int i = x - 1; i <= x + 1; i++) {
                for (int j = z - 1; j <= z + 1; j++) {
                    if (changes[slot(i, j)] > since) return true;
                }
            }
            return false;
        }

        boolean takeScan(long now) {
            if (budgetTick != now) {
                budgetTick = now;
                scans = 0;
            }
            if (scans >= MAX_SCANS_PER_TICK) return false;
            scans++;
            return true;
        }
    }

    public static synchronized void chunkChanged(ServerLevel world, int x, int z) {
        var cache = LEVELS.get(world);
        if (cache != null) cache.changes[Cache.slot(x, z)] = ++cache.revision;
    }

    public static void blockChanged(ServerLevel world, BlockPos pos, BlockState previous, BlockState state) {
        if (previous.getBlock() == state.getBlock()) {
            // The dial's own output must not invalidate its room. Age and moisture are sampled live.
            if (state.getBlock() instanceof RoomGaugeBlock
                    && previous.getValue(RoomGaugeBlock.FACING) == state.getValue(RoomGaugeBlock.FACING)) return;
            if (state.getBlock() instanceof WindTurbineProbeBlock || Greenhouse.crop(state)
                    || state.is(net.minecraft.world.level.block.Blocks.FARMLAND)) return;
        }
        chunkChanged(world, pos.getX() >> 4, pos.getZ() >> 4);
    }

    private static synchronized Cache cache(ServerLevel level) {
        return LEVELS.computeIfAbsent(level, ignored -> new Cache());
    }

    static boolean due(long now, BlockPos pos, int stride) {
        int hash = (int) HashCommon.mix(pos.asLong());
        return Math.floorMod(now, PERIOD) == stride * Math.floorMod(hash, PERIOD / stride);
    }

    public static void tick(ServerLevel world, BlockPos pos) {
        // Campfire callbacks are dispatched only on even ticks, including fires at odd heights.
        if (due(world.getGameTime(), pos, 2)) update(world, pos, false);
    }

    public static Reading measure(ServerLevel world, BlockPos pos) {
        var snapshot = update(world, pos, true);
        return snapshot == null ? null : snapshot.reading;
    }

    static Snapshot monitor(ServerLevel world, BlockPos pos) {
        return update(world, pos, false);
    }

    /** Passive readout only. A held meter or probe must never start a room scan on every tick. */
    static Reading recent(ServerLevel world, BlockPos pos) {
        if (!world.getServer().isSameThread()) return null;
        var cache = cache(world);
        var sample = cache.air.get(pos);
        if (sample == null || cache.changed(pos, sample.revision)) return null;
        long age = world.getGameTime() - sample.tick;
        return age >= 0 && age < PERIOD * 2 ? sample.reading : null;
    }

    static double speedAtOpening(ServerLevel world, BlockPos pos) {
        for (var side : Direction.values()) {
            var room = recent(world, pos.relative(side));
            if (room == null) continue;
            var vent = room.vent(pos);
            if (vent != null) return Math.abs(vent.inward);
        }
        return 0;
    }

    /** Look in from a window, hatch or cowl. Never start a scan in an unloaded chunk. */
    static Reading fromOpening(ServerLevel world, BlockPos pos) {
        for (var side : Direction.values()) {
            if (side == Direction.DOWN) continue;
            var inside = pos.relative(side.getOpposite());
            var room = measure(world, inside);
            if (room != null && room.vent(pos) != null) return room;
        }
        return null;
    }

    private static Snapshot update(ServerLevel world, BlockPos pos, boolean immediate) {
        if (!world.getServer().isSameThread()) return null;
        long now = world.getGameTime();
        var cache = cache(world);
        var index = cache.air;
        var old = index.get(pos);
        if (!immediate && old != null && now >= old.tick && now - old.tick < PERIOD
                && !cache.changed(pos, old.revision)) return old;
        var survey = cache.surveys.get(pos);
        if (immediate || survey == null || now < survey.tick || now - survey.tick >= RECHECK
                || cache.changed(pos, survey.revision)) {
            if (!immediate && !cache.takeScan(now)) return null;
            survey = new Survey(now, cache.revision, RoomEnvelope.find(world, pos));
            cache.surveys.put(pos.immutable(), survey);
        }
        var room = survey.room;
        if (room == null) {
            index.remove(pos);
            return new Snapshot(now, cache.revision, null);
        }
        var outside = AeroServerRuntime.surfaceWeatherAt(world, room.origin());
        double ambient = 288.15;
        if (outside != null) {
            ambient = outside.airK();
        } else {
            var sample = AeroServerRuntime.sampleGameplay(world, room.origin(), SamplePolicy.SERVER_COARSE_ONLY);
            if (sample.hasTemperature()) ambient = sample.temperatureKelvin();
        }
        if (!Double.isFinite(ambient) || ambient < 180 || ambient > 360) ambient = 288.15;
        var pressures = new ArrayList<RoomHeat.Port>();
        for (var port : room.openings()) {
            Direction facing = port.hood() == null ? port.out() : port.hood();
            double pressure = 0;
            if (facing != Direction.UP) {
                var wind = AeroServerRuntime.sampleGameplay(world, port.pos().relative(port.out()),
                        SamplePolicy.SERVER_COARSE_ONLY);
                if (wind.hasFlow()) {
                    pressure = WindPressure.port(-wind.meanX() * facing.getStepX() - wind.meanZ() * facing.getStepZ());
                }
            }
            pressures.add(new RoomHeat.Port(port.pos().getY(), pressure));
        }

        var counts = new IdentityHashMap<Snapshot, Integer>();
        int volume = room.cells().size();
        long latest = Long.MIN_VALUE;
        for (var cell : room.cells()) {
            var snapshot = index.get(cell);
            if (snapshot != null && snapshot.tick <= now && now - snapshot.tick <= 2400) {
                counts.merge(snapshot, 1, Integer::sum);
                latest = Math.max(latest, snapshot.tick);
            }
        }
        var meters = new ArrayList<RoomGaugeBlockEntity>();
        for (var face : room.gauges()) {
            var chunk = world.getChunkSource().getChunkNow(face.getX() >> 4, face.getZ() >> 4);
            if (chunk != null && chunk.getBlockEntity(face) instanceof RoomGaugeBlockEntity gauge) meters.add(gauge);
        }
        double inside = ambient;
        if (counts.isEmpty()) {
            for (var gauge : meters) {
                if (gauge.savedTemperature() > 0) {
                    inside = gauge.savedTemperature();
                    break;
                }
            }
        } else {
            for (var group : counts.entrySet()) {
                var snapshot = group.getKey();
                double local = snapshot.reading.insideK;
                // A room without a ticking heat source or gauge can cool between visits.
                if (latest > snapshot.tick) local = RoomHeat.advance(snapshot.reading.volume,
                        room.walls(), 0, pressures, ambient, local, (latest - snapshot.tick) / 20.0).insideK();
                inside += (local - ambient) * group.getValue() / volume;
            }
        }
        double elapsed = counts.isEmpty() ? 0 : (now - latest) / 20.0;
        if (elapsed > 1) {
            inside = RoomHeat.advance(volume, room.walls(), 0, pressures, ambient, inside, elapsed - 1).insideK();
            elapsed = 1;
        }
        double light = room.exposed() == 0 ? 0 : RoomHeat.sunlight(world.getDayTime(),
                world.dimensionType().hasSkyLight(), outside == null ? 0 : outside.cloudMm(),
                outside == null ? world.getRainLevel(1) : 0);
        var result = RoomHeat.advance(volume, room.walls(), room.fires(), pressures, ambient, inside, elapsed,
                RoomHeat.solarWatts(room.exposed(), light));
        var vents = new ArrayList<Vent>();
        for (int i = 0; i < room.openings().size(); i++) {
            var opening = room.openings().get(i);
            var vent = new Vent(opening.pos(), opening.out(), result.fluxes()[i]);
            vents.add(vent);
            if (elapsed >= .5 && Math.abs(vent.inward) >= .05) trace(world, vent, room.fires() > 0);
        }
        var reading = new Reading(result.insideK(), ambient, volume, room.fires(), result.exchange(), List.copyOf(vents),
                Greenhouse.inspect(world, room, meters, light, result.insideK()));
        var snapshot = new Snapshot(now, cache.revision, reading);
        for (var cell : room.cells()) index.put(cell, snapshot);
        for (var gauge : meters) gauge.remember(reading.insideK);
        return snapshot;
    }

    private static void trace(ServerLevel world, Vent vent, boolean burning) {
        var dir = vent.out;
        double speed = -vent.inward;
        var start = Vec3.atCenterOf(vent.pos);
        boolean exhaust = speed > 0 && burning;
        var kind = exhaust && dir == Direction.UP ? ParticleTypes.CAMPFIRE_COSY_SMOKE
                : exhaust ? ParticleTypes.POOF : ParticleTypes.END_ROD;
        world.sendParticles(kind, start.x, start.y, start.z, 0,
                dir.getStepX() * speed, dir.getStepY() * speed, dir.getStepZ() * speed, .085);
    }
}
