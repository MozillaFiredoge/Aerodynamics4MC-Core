package com.aerodynamics4mc.runtime;

import java.io.ByteArrayInputStream;
import java.io.ByteArrayOutputStream;
import java.io.DataInputStream;
import java.io.DataOutputStream;
import java.io.IOException;
import java.nio.ByteBuffer;
import java.nio.file.AtomicMoveNotSupportedException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.StandardCopyOption;
import java.util.ArrayList;
import java.util.List;
import java.util.zip.CRC32;
import java.util.zip.CheckedOutputStream;

/** One bounded, versioned image of both domains. Only the coordinator encodes mutable state. */
final class WeatherCheckpoint {
    private static final int MAGIC = 0x41345758; // A4WX
    // v1 contained one window. v2 added the count. v3 adds cold-pool state.
    private static final int VERSION = 3;
    private static final int MAX_BYTES = 2_097_152;
    private static final int SAVE_TICKS = 1200;
    private final Path path, backup;
    private final String dimension;
    private final long seed;
    private long lastWrite = Long.MIN_VALUE;
    private byte[] pending;
    private boolean closed, validPrimary;
    private volatile String status = "new";

    WeatherCheckpoint(Path path, String dimension, long seed) {
        this.path = path;
        backup = path.resolveSibling(path.getFileName()+".bak");
        this.dimension = dimension;
        this.seed = seed;
    }

    record Domains(ThermalDomain coarse, ThermalDomain local) {
        Domains() {
            this(new ThermalDomain(AeroServerRuntime.BACKGROUND_MET_CELL_SIZE_BLOCKS,
                            AeroServerRuntime.BACKGROUND_MET_RADIUS_CELLS),
                    new ThermalDomain(AeroServerRuntime.MESOSCALE_MET_CELL_SIZE_BLOCKS,
                            AeroServerRuntime.MESOSCALE_MET_RADIUS_CELLS));
        }
    }

    String status() { return status; }

    WeatherRegions regions() {
        return new WeatherRegions(path.resolveSibling(path.getFileName()+".regions"),dimension,seed);
    }

    Domains load() { return loadWindows().getFirst(); }

    List<Domains> loadWindows() {
        for (Path candidate : new Path[]{path,backup}) {
            if (!Files.isRegularFile(candidate)) continue;
            try {
                var domains = decode(candidate);
                validPrimary = candidate.equals(path);
                status = validPrimary ? "resumed" : "recovered backup";
                return domains;
            } catch (IOException ex) {
                status = "reinitialized";
                warn("Could not restore "+candidate.getFileName(),ex);
            }
        }
        return List.of(new Domains());
    }

    private List<Domains> decode(Path file) throws IOException {
        byte[] bytes;
        try (var stream = Files.newInputStream(file)) {
            bytes = stream.readNBytes(MAX_BYTES+1);
        }
        if (bytes.length<24 || bytes.length>MAX_BYTES) throw new IOException("Invalid checkpoint size");
        int length = bytes.length-4;
        var crc = new CRC32();
        crc.update(bytes,0,length);
        if ((int)crc.getValue()!=ByteBuffer.wrap(bytes,length,4).getInt()) throw new IOException("Checksum mismatch");
        try (var in = new DataInputStream(new ByteArrayInputStream(bytes,0,length))) {
            int magic = in.readInt(), version = in.readInt();
            if (magic!=MAGIC || (version<1 || version>VERSION) || !dimension.equals(in.readUTF()) || in.readLong()!=seed)
                throw new IOException("Different version or world");
            int count = version==1 ? 1 : in.readInt();
            if (count<1 || count>WorldWeather.MAX_WINDOWS) throw new IOException("Invalid weather window count");
            List<Domains> windows = new ArrayList<>(count);
            for (int i=0;i<count;i++) {
                var domains = new Domains();
                domains.coarse().read(in,version>=3);
                domains.local().read(in,version>=3);
                windows.add(domains);
            }
            if (in.read()!=-1) throw new IOException("Unexpected trailing data");
            return windows;
        }
    }

    // Keep an immutable last completed image so an unload never races an in-flight substep.
    byte[] encode(Domains domains) throws IOException {
        return encodeWindows(List.of(domains));
    }

    byte[] encodeWindows(List<Domains> windows) throws IOException {
        int count = windows.size();
        if (count<1 || count>WorldWeather.MAX_WINDOWS) throw new IOException("Invalid weather window count");
        var buffer = new ByteArrayOutputStream(410_000*count);
        var crc = new CRC32();
        try (var out = new DataOutputStream(new CheckedOutputStream(buffer,crc))) {
            out.writeInt(MAGIC);
            out.writeInt(VERSION);
            out.writeUTF(dimension);
            out.writeLong(seed);
            out.writeInt(count);
            for (var domains : windows) {
                domains.coarse().write(out);
                domains.local().write(out);
            }
            out.writeInt((int)crc.getValue());
        }
        if (buffer.size()>MAX_BYTES) throw new IOException("Weather checkpoint too large");
        return buffer.toByteArray();
    }

    synchronized void publish(byte[] image, long tick) {
        if (closed) return;
        pending = image;
        if (lastWrite==Long.MIN_VALUE || tick-lastWrite>=SAVE_TICKS) {
            lastWrite = tick;
            save();
        }
    }

    synchronized void close() {
        closed = true;
        save();
    }

    private void save() {
        if (pending==null) return;
        try {
            Files.createDirectories(path.getParent());
            Path tmp = Files.createTempFile(path.getParent(),"atmosphere-", ".tmp");
            try {
                Files.write(tmp,pending);
                // Never replace a known good backup with a corrupt primary.
                if (validPrimary && Files.isRegularFile(path)) move(path,backup);
                move(tmp,path);
                validPrimary = true;
                pending = null;
            } finally {
                Files.deleteIfExists(tmp);
            }
        } catch (IOException ex) {
            warn("Could not save "+path.getFileName(),ex);
        }
    }

    static void move(Path from, Path to) throws IOException {
        try {
            Files.move(from,to,StandardCopyOption.ATOMIC_MOVE,StandardCopyOption.REPLACE_EXISTING);
        } catch (AtomicMoveNotSupportedException ex) {
            Files.move(from,to,StandardCopyOption.REPLACE_EXISTING);
        }
    }

    static void warn(String operation,IOException ex) {
        AeroServerRuntime.getInstance().log(operation+" ("+ex.getMessage()+")");
    }
}
