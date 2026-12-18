package com.aerodynamics4mc.client;

import com.aerodynamics4mc.vehicle.SailingPhysics;
import net.minecraft.world.phys.Vec3;

import java.io.IOException;
import java.io.PrintWriter;
import java.nio.file.Files;
import java.nio.file.Path;

/** Replay a new boat on a straight channel. Use only the starting wind meter to choose departures. */
public final class SailingWindReplay {
    private static final int STEP = 64, DAY = 24000 / STEP, LENGTH = 64;
    private static final int LIMIT = (int) (LENGTH * 20 / 2.3);

    private static int compass(Vec3 vector) {
        return Math.floorMod((int) Math.round(Math.toDegrees(Math.atan2(vector.x, -vector.z)) / 45), 8);
    }

    private static boolean depart(Vec3 meter, Vec3 bow) {
        int angle = Math.floorMod(compass(meter) - compass(bow), 8);
        return Math.round(meter.horizontalDistance() * 100) >= 70 && (angle <= 2 || angle >= 6);
    }

    // Follow SailboatEntity.tick with automatic trim, fixed heading, no oars, no brake.
    // Flat water only. Wind sampled on the channel centreline, no steering corrections.
    private static final class Passage {
        boolean becameWeak, recovered;
    }

    private static int crossing(Vec3[][] samples, int start, boolean reverse, float yaw, Passage change) {
        Vec3 bow = SailingPhysics.forward(yaw);
        Vec3 port = new Vec3(bow.z, 0, -bow.x);
        Vec3 wind = Vec3.ZERO, sent = Vec3.ZERO, velocity = Vec3.ZERO;
        float hoist = 0, boom = 0;
        double travel = 0, slip = 0;
        for (int tick = 0; tick < LIMIT; ++tick) {
            int block = Math.clamp(Math.round(travel), 0, LENGTH);
            int position = reverse ? LENGTH - block : block;
            Vec3 local = samples[start + tick / STEP][position];
            // Did the same point cross the threshold between departure and the boat reaching it?
            boolean weak = samples[start][position].horizontalDistance() < CourseWind.LULL;
            boolean now = local.horizontalDistance() < CourseWind.LULL;
            change.becameWeak |= !weak && now;
            change.recovered |= weak && !now;
            wind = SailingPhysics.sailingWind(wind, local, Vec3.ZERO, 1);
            if (wind == Vec3.ZERO || sent.distanceToSqr(wind) >= 0.003 * 0.003) {
                sent = new Vec3((float) wind.x, 0, (float) wind.z);
            }
            var air = SailingPhysics.air(velocity, sent, yaw);
            hoist = Math.min(1, hoist + 0.055F);
            boom += Math.clamp((float) air.boom(SailingPhysics.AUTO, boom) - boom, -7.5F, 7.5F);
            velocity = SailingPhysics.step(velocity, yaw, air, SailingPhysics.AUTO, boom, hoist, false, false)
                    .scale(0.9);
            travel += velocity.dot(bow);
            slip += velocity.dot(port);
            if (Math.abs(slip) > 1.5) return -1;
            if (travel >= LENGTH) return tick + 1;
        }
        return 0;
    }

    private static Vec3[][] chart(Path dir) throws IOException {
        Path path = dir.resolve("chart.csv");
        if (!Files.isRegularFile(path)) return null;
        var cells = new Vec3[DAY * 3][2];
        for (String line : Files.readAllLines(path)) {
            if (line.startsWith("tick,")) continue;
            String[] row = line.split(",");
            int tick = Integer.parseInt(row[0]) / STEP;
            int column = switch (row[1]) {
                case "r0" -> 0;
                case "r64" -> 1;
                default -> throw new IOException("Unknown map sample " + row[1]);
            };
            cells[tick][column] = new Vec3(Float.parseFloat(row[2]), 0, Float.parseFloat(row[3]));
        }
        for (int i = DAY; i < cells.length; i++) {
            if (cells[i][0] == null || cells[i][1] == null) throw new IOException("Missing chart in " + dir);
        }
        return cells;
    }

    private static void replay(Path dir, PrintWriter out, PrintWriter checks) throws IOException {
        String seed = null;
        Vec3 start = null, end = null;
        for (String line : Files.readAllLines(dir.resolve("sites.csv"))) {
            String[] row = line.split(",");
            if (!row[1].equals("base")) continue;
            seed = row[0];
            var pos = new Vec3(Integer.parseInt(row[3]), 0, Integer.parseInt(row[5]));
            if (row[2].equals("r0")) start = pos;
            if (row[2].equals("r" + LENGTH)) end = pos;
        }
        if (start == null && end == null) return;
        if (start == null || end == null || end.distanceTo(start) != LENGTH) {
            throw new IOException("Incomplete channel in " + dir);
        }
        var samples = new Vec3[DAY * 3][LENGTH + 1];
        try (var rows = Files.newBufferedReader(dir.resolve("wind.csv"))) {
            String line;
            while ((line = rows.readLine()) != null) {
                String[] row = line.split(",");
                if (!row[0].equals("base") || !row[2].startsWith("r")) continue;
                int i = Integer.parseInt(row[1]) / STEP;
                int d = Integer.parseInt(row[2].substring(1));
                samples[i][d] = new Vec3(Float.parseFloat(row[3]), 0, Float.parseFloat(row[4]));
            }
        }
        for (var row : samples) {
            for (var wind : row) if (wind == null) throw new IOException("Missing sample in " + dir);
        }
        Vec3[][] chart = chart(dir);
        int dx = (int) (end.x - start.x) / LENGTH, dz = (int) (end.z - start.z) / LENGTH;
        for (boolean reverse : new boolean[]{false, true}) {
            Vec3 bow = reverse ? start.subtract(end) : end.subtract(start);
            float yaw = (float) Math.toDegrees(Math.atan2(-bow.x, bow.z));
            char direction = "NESW".charAt(compass(bow) / 2);
            for (int i = DAY; i + (LIMIT - 1) / STEP < samples.length; ++i) {
                boolean go = depart(samples[i][reverse ? LENGTH : 0], bow);
                var change = new Passage();
                int ticks = crossing(samples, i, reverse, yaw, change);
                if (chart != null) {
                    Vec3[] cells = chart[i];
                    var course = CourseWind.read(reverse ? dx : 0, reverse ? dz : 0,
                            reverse ? 0 : dx, reverse ? 0 : dz,
                            (x, z) -> cells[x * dx + z * dz].x, (x, z) -> cells[x * dx + z * dz].z);
                    double lowest = Double.POSITIVE_INFINITY;
                    for (var value : samples[i]) lowest = Math.min(lowest, value.horizontalDistance());
                    checks.println(seed + "," + i * STEP + "," + direction + "," + course.outward() + ","
                            + course.returning() + "," + course.lullLocation() + "," + (lowest < CourseWind.LULL)
                            + "," + change.becameWeak + "," + change.recovered + "," + ticks);
                }
                out.println(seed + "," + i * STEP + "," + direction + "," + (go ? 1 : 0) + "," + ticks);
            }
        }
    }

    public static void main(String[] args) throws IOException {
        try (var out = new PrintWriter(Files.newBufferedWriter(Path.of(args[0])));
             var checks = new PrintWriter(Files.newBufferedWriter(Path.of(args[0]).resolveSibling("course.csv")))) {
            checks.println("seed,tick,direction,outward,returning,lull,water_lull,became_weak,recovered,crossing_ticks");
            out.println("seed,tick,direction,depart,crossing_ticks");
            for (int i = 1; i < args.length; ++i) replay(Path.of(args[i]), out, checks);
            if (out.checkError() || checks.checkError()) throw new IOException("Writing " + args[0]);
        }
    }
}
