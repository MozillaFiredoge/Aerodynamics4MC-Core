package com.aerodynamics4mc.runtime;

import java.io.BufferedInputStream;
import java.io.BufferedOutputStream;
import java.io.DataInputStream;
import java.io.DataOutputStream;
import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.HashMap;
import java.util.LinkedHashMap;
import java.util.Map;
import java.util.zip.GZIPInputStream;
import java.util.zip.GZIPOutputStream;

import static com.aerodynamics4mc.runtime.AeroServerRuntime.BACKGROUND_MET_CELL_SIZE_BLOCKS;
import static com.aerodynamics4mc.runtime.AeroServerRuntime.MESOSCALE_MET_CELL_SIZE_BLOCKS;
import static com.aerodynamics4mc.runtime.SurfaceSurvey.key;

/**
 * Sparse world-coordinate history. Accessed exclusively by the simulation
 * coordinator. No Level, chunk handles, region-file scans or server tickets.
 */
final class WeatherRegions {
    private static final int MAGIC = 0x41345247; // A4RG
    private static final int VERSION = 2;
    private static final int SIDE = 2048;
    static final int MAX_PAGES = 64;
    private final Path directory;
    private final String dimension;
    private final long seed;
    private final LinkedHashMap<Long,Page> pages = new LinkedHashMap<>(64,0.75f,true);
    private int capacity = MAX_PAGES;
    private int period;
    private long now;
    private int restored;
    private int failures;

    WeatherRegions(Path directory, String dimension, long seed) {
        this.directory = directory;
        this.dimension = dimension;
        this.seed = seed;
    }

    // Tile coordinates, unlike the observer's moving frame, are canonical.
    void begin(int periodBlocks, long gameTime, Map<Long,SurfaceSurvey.Tile> measured) {
        period = periodBlocks;
        now = Math.max(0,gameTime);
        restored = 0;
        for (var tile : measured.values()) {
            int x = canonical(tile.x(),16), z = canonical(tile.z(),16);
            Page page = page(x,z,16);
            var updated = tile.at(x,z);
            if (!updated.equals(page.tiles.put(key(x,z),updated))) {
                page.fine = page.coarse = null;
                page.dirty = true;
            }
        }
    }

    void windows(int count) {
        capacity = MAX_PAGES*count;
        while (pages.size()>capacity) save(pages.pollFirstEntry().getValue());
    }

    long now() { return now; }

    SurfaceSurvey.Observation observation(int x, int z, int spacing) {
        x = canonical(x,spacing);
        z = canonical(z,spacing);
        var page = page(x,z,spacing);
        if (page.tiles.isEmpty()) return null;
        boolean fine = spacing==MESOSCALE_MET_CELL_SIZE_BLOCKS;
        var summary = fine ? page.fine : page.coarse;
        if (summary==null) {
            summary = SurfaceSurvey.reduce(page.tiles.values(),spacing);
            if (fine) page.fine = summary;
            else page.coarse = summary;
        }
        return summary.get(key(x,z));
    }

    void put(int x, int z, int spacing, MoistAtmosphere.ColumnState state) {
        x = canonical(x,spacing);
        z = canonical(z,spacing);
        Page page = page(x,z,spacing);
        page.air(spacing).put(key(x,z),state);
        page.dirty = true;
    }

    MoistAtmosphere.ColumnState get(int x, int z, int spacing) {
        x = canonical(x,spacing);
        z = canonical(z,spacing);
        var state = page(x,z,spacing).air(spacing).get(key(x,z));
        // A restored older world backup must not inherit a future storm.
        if (state==null || state.tick()>now) return null;
        restored++;
        return state;
    }

    private int canonical(int coordinate, int spacing) {
        return WorldWrap.nearest(coordinate,0,period/spacing);
    }

    private Page page(int x, int z, int spacing) {
        int rx = Math.floorDiv(x,SIDE/spacing), rz = Math.floorDiv(z,SIDE/spacing);
        long id = key(rx,rz);
        Page page = pages.get(id);
        if (page==null) {
            if (pages.size()>=capacity) save(pages.pollFirstEntry().getValue());
            page = load(rx,rz);
            pages.put(id,page);
        }
        return page;
    }

    record Stats(int pages, int restored, int failures) {}

    Stats flush() {
        for (var page : pages.values()) save(page);
        return new Stats(pages.size(),restored,failures);
    }

    private static final class Page {
        final int rx, rz;
        final Map<Long,SurfaceSurvey.Tile> tiles = new HashMap<>();
        final Map<Long,MoistAtmosphere.ColumnState> localAir = new HashMap<>();
        final Map<Long,MoistAtmosphere.ColumnState> outerAir = new HashMap<>();
        Map<Long,SurfaceSurvey.Observation> fine, coarse;
        boolean dirty;

        Page(int x, int z) { rx=x; rz=z; }

        Map<Long,MoistAtmosphere.ColumnState> air(int spacing) {
            return spacing==MESOSCALE_MET_CELL_SIZE_BLOCKS ? localAir : outerAir;
        }
    }

    private Path file(int x, int z) {
        return directory.resolve("r."+x+"."+z+".gz");
    }

    private static int count(DataInputStream in, int spacing) throws IOException {
        int count = in.readInt(), width = SIDE/spacing;
        if (count<0 || count>width*width) throw new IOException("Invalid region length");
        return count;
    }

    private static long coordinate(DataInputStream in, Page page, int spacing) throws IOException {
        long id = in.readLong();
        if (Math.floorDiv((int)(id>>32),SIDE/spacing)!=page.rx
                || Math.floorDiv((int)id,SIDE/spacing)!=page.rz) throw new IOException("Wrong region");
        return id;
    }

    private Page load(int x, int z) {
        Path path = file(x,z);
        Page page = new Page(x,z);
        if (!Files.isRegularFile(path)) return page;
        // Counts are bounded before allocation. Reading through EOF also
        // verifies the gzip checksum before exposing any part of this page.
        try (var stream = Files.newInputStream(path);
             var in = new DataInputStream(new BufferedInputStream(new GZIPInputStream(stream)))) {
            int magic = in.readInt(), version = in.readInt();
            if (magic!=MAGIC || version<1 || version>VERSION || in.readLong()!=seed || !dimension.equals(in.readUTF())
                    || in.readInt()!=x || in.readInt()!=z) throw new IOException("Invalid region header");
            int n = count(in,16);
            for (int i=0;i<n;i++) {
                long id = coordinate(in,page,16);
                int samples = in.readUnsignedByte(), height = in.readInt(), wet = in.readUnsignedByte();
                int snow = in.readUnsignedByte(), rock = in.readUnsignedByte();
                if (samples==0 || samples>16 || Math.abs((long)height)>65536L*samples || wet+snow+rock>samples)
                    throw new IOException("Invalid surface measurement");
                var tile = new SurfaceSurvey.Tile((int)(id>>32),(int)id,samples,height,wet,snow,rock);
                if (page.tiles.put(id,tile)!=null) throw new IOException("Duplicate measurement");
            }
            readAir(in,page,MESOSCALE_MET_CELL_SIZE_BLOCKS,version>=2);
            readAir(in,page,BACKGROUND_MET_CELL_SIZE_BLOCKS,version>=2);
            if (in.read()!=-1) throw new IOException("Unexpected region data");
            return page;
        } catch (IOException ex) {
            failures++;
            WeatherCheckpoint.warn("Ignoring invalid weather region "+path.getFileName(),ex);
            return new Page(x,z);
        }
    }

    private static void readAir(DataInputStream in, Page page, int spacing, boolean withPool) throws IOException {
        int n = count(in,spacing);
        for (int i=0;i<n;i++) {
            long id = coordinate(in,page,spacing);
            if (page.air(spacing).put(id,MoistAtmosphere.ColumnState.read(in,withPool))!=null)
                throw new IOException("Duplicate weather column");
        }
    }

    private void save(Page page) {
        if (!page.dirty) return;
        try {
            Files.createDirectories(directory);
            Path tmp = Files.createTempFile(directory,"region-", ".tmp");
            try {
                try (var stream = Files.newOutputStream(tmp);
                     var out = new DataOutputStream(new BufferedOutputStream(new GZIPOutputStream(stream)))) {
                    out.writeInt(MAGIC);
                    out.writeInt(VERSION);
                    out.writeLong(seed);
                    out.writeUTF(dimension);
                    out.writeInt(page.rx);
                    out.writeInt(page.rz);
                    out.writeInt(page.tiles.size());
                    for (var entry : page.tiles.entrySet()) {
                        var t = entry.getValue();
                        out.writeLong(entry.getKey());
                        out.writeByte(t.count());
                        out.writeInt(t.height());
                        out.writeByte(t.wet());
                        out.writeByte(t.snow());
                        out.writeByte(t.rock());
                    }
                    for (var columns : java.util.List.of(page.localAir,page.outerAir)) {
                        out.writeInt(columns.size());
                        for (var entry : columns.entrySet()) {
                            out.writeLong(entry.getKey());
                            entry.getValue().write(out);
                        }
                    }
                }
                WeatherCheckpoint.move(tmp,file(page.rx,page.rz));
                page.dirty = false;
            } finally {
                Files.deleteIfExists(tmp);
            }
        } catch (IOException ex) {
            failures++;
            WeatherCheckpoint.warn("Could not store weather region "+page.rx+","+page.rz,ex);
        }
    }
}
