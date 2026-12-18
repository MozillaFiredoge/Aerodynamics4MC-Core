package com.aerodynamics4mc.runtime;

import java.io.BufferedOutputStream;
import java.io.IOException;
import java.io.InputStream;
import java.io.OutputStream;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.Base64;
import java.util.Comparator;
import java.util.Locale;
import java.util.concurrent.TimeUnit;
import java.util.function.IntConsumer;

/** Runs off the render thread. No solver handles, world references or network access. */
public final class TunnelExperiment {
    private TunnelExperiment() {}

    public record Result(Path directory, int scale, String direction) {
        public Path viewer() { return directory.resolve("wind.html"); }
    }

    public static Result run(Path root, byte[] mask, int scale, String direction,
                             Result reference, IntConsumer progress) throws IOException, InterruptedException {
        if (scale < 1 || scale > 4 || mask.length != TunnelWorker.CELLS ||
                !direction.matches("east|west|north|south")) {
            throw new IllegalArgumentException("Invalid wind tunnel selection");
        }
        if (reference != null && (reference.scale != scale || !reference.direction.equals(direction))) {
            throw new IllegalArgumentException("Incompatible wind tunnel");
        }
        Files.createDirectories(root);
        Path dir = Files.createTempDirectory(root, "run-").toAbsolutePath();
        Path classes = Files.createDirectory(dir.resolve("worker"));
        Process process = null;
        try {
            Files.write(dir.resolve("solid.bin"), mask);
            // The game can load classes from a nested mod jar. Export only the
            // dependency-free worker and its bundled library to the child JVM.
            for (Class<?> type : new Class<?>[]{TunnelWorker.class, NativeSimulationBridge.class,
                    NativeLibraryLoader.class, AerodynamicSolver.class}) {
                copyClass(classes, type);
            }
            copyResource(classes, NativeLibraryLoader.resourcePath("aero_lbm"));
            boolean windows = System.getProperty("os.name").toLowerCase(Locale.ROOT).startsWith("windows");
            Path java = Path.of(System.getProperty("java.home"), "bin", windows ? "java.exe" : "java");
            ProcessBuilder builder = new ProcessBuilder(java.toString(), "-Xmx192m", "-Dfile.encoding=UTF-8", "-cp", classes.toString(),
                    TunnelWorker.class.getName(), Integer.toString(scale));
            builder.directory(dir.toFile()).redirectErrorStream(true).redirectOutput(dir.resolve("log.txt").toFile());
            builder.environment().put("AERO_LBM_REQUIRE_OPENCL", "1");
            builder.environment().put("AERO_LBM_CPU_ONLY", "0");
            builder.environment().put("AERO_LBM_COMPACT_REALTIME", "0");
            builder.environment().put("AERO_LBM_D3Q27_FP16_INPLACE", "0");
            if (Thread.interrupted()) throw new InterruptedException();
            process = builder.start();
            int completed = 0;
            while (!process.waitFor(500, TimeUnit.MILLISECONDS)) {
                try (var lines = Files.lines(dir.resolve("log.txt"))) {
                    int count = (int) lines.filter(line -> line.startsWith("frame ")).count();
                    if (count > completed) {
                        completed = count;
                        progress.accept(completed);
                    }
                }
            }
            if (process.exitValue() != 0) {
                throw new IOException("OpenCL solver failed. See " + dir.resolve("log.txt"));
            }
            if (Thread.interrupted()) throw new InterruptedException();
            progress.accept(TunnelWorker.FRAMES);
            Result result = new Result(dir, scale, direction);
            exportViewer(result, reference);
            return result;
        } finally {
            if (process != null && process.isAlive()) {
                process.destroyForcibly().waitFor();
            }
            try (var paths = Files.walk(classes)) {
                for (Path path : paths.sorted(Comparator.reverseOrder()).toList()) Files.deleteIfExists(path);
            }
            if (!Files.exists(dir.resolve("wind.html"))) {
                Files.deleteIfExists(dir.resolve("flow.gz"));
                Files.deleteIfExists(dir.resolve("wind.tmp"));
            }
        }
    }

    private static void copyClass(Path root, Class<?> type) throws IOException {
        copyResource(root, "/" + type.getName().replace('.', '/') + ".class");
        for (Class<?> nested : type.getDeclaredClasses()) copyClass(root, nested);
    }

    private static InputStream resource(String path) throws IOException {
        InputStream in = TunnelExperiment.class.getResourceAsStream(path);
        if (in == null) throw new IOException("Missing wind tunnel resource " + path);
        return in;
    }

    private static void copyResource(Path root, String path) throws IOException {
        Path out = root.resolve(path.substring(1));
        Files.createDirectories(out.getParent());
        try (InputStream in = resource(path)) { Files.copy(in, out); }
    }

    static void exportViewer(Result current, Result reference) throws IOException {
        Path tmp = current.directory.resolve("wind.tmp");
        try (OutputStream out = new BufferedOutputStream(Files.newOutputStream(tmp));
             InputStream template = resource("/aerodynamics4mc/tunnel.html")) {
            String html = new String(template.readAllBytes(), StandardCharsets.UTF_8);
            try (InputStream mesh = resource("/aerodynamics4mc/tunnel-mesh.js");
                 InputStream ui = resource("/aerodynamics4mc/tunnel.js")) {
                html = html.replace("/*MESH*/", new String(mesh.readAllBytes(), StandardCharsets.UTF_8))
                        .replace("/*UI*/", new String(ui.readAllBytes(), StandardCharsets.UTF_8));
            }
            int at = html.indexOf("/*DATA*/");
            if (at < 0) throw new IOException("Damaged wind tunnel template");
            out.write(html.substring(0, at).getBytes(StandardCharsets.UTF_8));
            String header = String.format(Locale.ROOT,
                    "const config={nx:%d,ny:%d,nz:%d,frames:%d,precision:%d,speed:%f,dt:%f,scale:%d,direction:'%s'};const data=[",
                    TunnelWorker.NX, TunnelWorker.NY, TunnelWorker.NZ, TunnelWorker.FRAMES, TunnelWorker.PRECISION,
                    TunnelWorker.SPEED, TunnelWorker.STEPS * TunnelWorker.LATTICE_SPEED / (current.scale * TunnelWorker.SPEED),
                    current.scale, current.direction);
            out.write(header.getBytes(StandardCharsets.US_ASCII));
            if (reference != null) {
                appendFrames(out, reference);
                out.write(',');
            }
            appendFrames(out, current);
            out.write("];".getBytes(StandardCharsets.US_ASCII));
            out.write(html.substring(at + "/*DATA*/".length()).getBytes(StandardCharsets.UTF_8));
        }
        Files.move(tmp, current.viewer());
    }

    private static void appendFrames(OutputStream out, Result result) throws IOException {
        out.write('"');
        try (OutputStream encoder = Base64.getEncoder().wrap(new java.io.FilterOutputStream(out) {
            @Override public void write(byte[] b, int off, int len) throws IOException { out.write(b, off, len); }
            @Override public void close() throws IOException { flush(); }
        })) {
            Files.copy(result.directory.resolve("flow.gz"), encoder);
        }
        out.write('"');
    }
}
