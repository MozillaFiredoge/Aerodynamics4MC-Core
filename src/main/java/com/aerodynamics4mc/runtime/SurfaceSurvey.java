package com.aerodynamics4mc.runtime;

import net.minecraft.core.BlockPos;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.tags.FluidTags;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.chunk.LevelChunk;
import net.minecraft.world.level.levelgen.Heightmap;
import java.util.HashMap;
import java.util.Map;

/** Server-thread only. Scan 8 existing chunks per tick, at most 128 heightmap queries.
 * The worker receives frozen reductions, never a chunk, heightmap, or mutable block position.
 */
final class SurfaceSurvey {
    private static final int CHUNKS_PER_CELL = AeroServerRuntime.MESOSCALE_MET_CELL_SIZE_BLOCKS / 16;
    private static final int WIDTH = 5 * CHUNKS_PER_CELL;
    static final int CHUNKS_PER_TICK = 8;
    private final Map<Long, Tile> chunks = new HashMap<>();
    private int cursor, originX, originZ;
    private boolean started;

    void tick(ServerLevel world, BlockPos focus) {
        tick(world,focus,CHUNKS_PER_TICK);
    }

    void tick(ServerLevel world, BlockPos focus, int budget) {
        if (!world.getServer().isSameThread()) throw new IllegalStateException("Surface survey must run on server");
        int x0 = (Math.floorDiv(focus.getX(), 16*CHUNKS_PER_CELL)-2)*CHUNKS_PER_CELL;
        int z0 = (Math.floorDiv(focus.getZ(), 16*CHUNKS_PER_CELL)-2)*CHUNKS_PER_CELL;
        if (!started || originX != x0 || originZ != z0) {
            started = true;
            originX = x0;
            originZ = z0;
            chunks.values().removeIf(t -> t.x < x0 || t.x >= x0+WIDTH || t.z < z0 || t.z >= z0+WIDTH);
        }
        int period = WorldWrap.periodBlocks(world);
        BlockPos.MutableBlockPos pos = new BlockPos.MutableBlockPos();
        for (int k=0; k<budget; ++k) {
            // Start at the focus, stride through both axes before revisiting a chunk.
            int index = (cursor*37 + WIDTH*(WIDTH/2)+WIDTH/2) % (WIDTH*WIDTH);
            cursor = (cursor+1) % (WIDTH*WIDTH);
            int x = x0 + index/WIDTH, z = z0 + index%WIDTH;
            int bx = WorldWrap.nearest(x*16,0,period), bz = WorldWrap.nearest(z*16,0,period);
            LevelChunk chunk = world.getChunkSource().getChunkNow(Math.floorDiv(bx,16),Math.floorDiv(bz,16));
            // An unloaded chunk says nothing about its surface. Keep the
            // last measurement and only replace it after a real resurvey.
            if (chunk == null) continue;
            int wet = 0, count = 0, height = 0, snow = 0, rock = 0;
            for (int i=2; i<16; i+=4) for (int j=2; j<16; j+=4) {
                int y = chunk.getHeight(Heightmap.Types.MOTION_BLOCKING_NO_LEAVES,bx+i,bz+j);
                if (y < world.getMinY()) continue;
                var state = chunk.getBlockState(pos.set(bx+i,y,bz+j));
                if (state.getFluidState().is(FluidTags.WATER)) wet++;
                else if (state.is(Blocks.SNOW_BLOCK) || state.is(Blocks.SNOW) || state.is(Blocks.ICE)) snow++;
                else if (state.is(Blocks.STONE) || state.is(Blocks.COBBLESTONE) || state.is(Blocks.DEEPSLATE)
                        || state.is(Blocks.STONE_BRICKS) || state.is(Blocks.BRICKS)) rock++;
                height += y+1;
                count++;
            }
            if (count > 0) chunks.put(key(x,z),new Tile(x,z,count,height,wet,snow,rock));
            else chunks.remove(key(x,z));
        }
    }

    Map<Long, Tile> tiles() { return Map.copyOf(chunks); }

    Map<Long, Observation> snapshot(int cellBlocks) {
        return reduce(chunks.values(),cellBlocks);
    }

    static Map<Long, Observation> reduce(Iterable<Tile> tiles, int cellBlocks) {
        Map<Long, int[]> sums = new HashMap<>();
        for (Tile t : tiles) {
            long id = key(Math.floorDiv(16*t.x,cellBlocks),Math.floorDiv(16*t.z,cellBlocks));
            int[] a = sums.computeIfAbsent(id, k -> new int[5]);
            a[0] += t.count;
            a[1] += t.height;
            a[2] += t.wet;
            a[3] += t.snow;
            a[4] += t.rock;
        }
        Map<Long, Observation> result = new HashMap<>();
        sums.forEach((id,a) -> result.put(id,new Observation(a[0],(float)a[1]/a[0],
                (float)a[2]/a[0],(float)a[3]/a[0],(float)a[4]/a[0])));
        return Map.copyOf(result);
    }

    static long key(int x, int z) {
        return ((long)x << 32) | (z & 0xffffffffL);
    }

    record Tile(int x,int z,int count,int height,int wet,int snow,int rock) {
        Tile at(int cx, int cz) {
            return x==cx && z==cz ? this : new Tile(cx,cz,count,height,wet,snow,rock);
        }
    }

    record Observation(int count, float height, float water, float snow, float rock) {
        SeedTerrainProvider.TerrainSample apply(SeedTerrainProvider.TerrainSample base, int spacing) {
            if (base.observedColumns() < 0) return base; // external terrain API owns this column
            float weight = Math.min(1,16f*count/(spacing*spacing));
            float wet = base.waterFraction() + weight*(water-base.waterFraction());
            float elevation = base.terrainHeightBlocks() + weight*(height-base.terrainHeightBlocks());
            byte material = wet >= .5f ? HashedSeedTerrainProvider.SURFACE_CLASS_WATER
                    : snow*weight >= .5f ? HashedSeedTerrainProvider.SURFACE_CLASS_SNOW
                    : rock*weight >= .5f ? HashedSeedTerrainProvider.SURFACE_CLASS_ROCK
                    : base.surfaceClass() == HashedSeedTerrainProvider.SURFACE_CLASS_FOREST
                        ? base.surfaceClass() : HashedSeedTerrainProvider.SURFACE_CLASS_PLAINS;
            float dryDrag = material == HashedSeedTerrainProvider.SURFACE_CLASS_FOREST ? .9f : .05f + .03f*rock;
            return new SeedTerrainProvider.TerrainSample(elevation, base.biomeTemperature(),
                    wet*.0003f + (1-wet)*dryDrag, material,wet,count);
        }
    }
}
