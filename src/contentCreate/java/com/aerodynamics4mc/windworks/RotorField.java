package com.aerodynamics4mc.windworks;

import java.util.HashMap;
import java.util.Map;

/**
 * Gameplay model of velocity loss across a rotor disk. Coordinates are hubs,
 * not bearings. All inputs are from the ambient wind, never a neighbour's
 * already reduced reading. The index contains no references to levels or BEs.
 */
final class RotorField {
    static final int RANGE = 48;
    private static final int MAX_AGE = 40;
    private static final double EXPANSION = .14;
    private static final double MAX_LOSS = .60;
    private final Map<Cell, Map<Hub, Source>> cells = new HashMap<>();

    record Hub(int x, int y, int z) {
        Cell cell() {
            return new Cell(Math.floorDiv(x, RANGE), Math.floorDiv(y, RANGE), Math.floorDiv(z, RANGE));
        }
    }

    private record Cell(int x, int y, int z) {}

    record Wind(double east, double south, float axial, boolean crosswind) {
        double speed() {
            return Math.hypot(east, south);
        }
    }

    record Reading(float loss, int distance, boolean crowded) {
        static final Reading CLEAR = new Reading(0, 0, false);
    }

    private record Source(long sampled, double east, double south, double radius, double incidence) {}

    private static double radius(int sails) {
        return .83 * Math.sqrt(Math.min(RotorPower.MAX_SAILS, Math.max(1, sails)));
    }

    void put(Hub hub, long now, int sails, Wind wind) {
        double speed = wind.speed();
        if (sails <= 0 || !(speed > 0) || !Double.isFinite(speed) || !(wind.axial > 0)) {
            remove(hub);
            return;
        }
        cells.computeIfAbsent(hub.cell(), k -> new HashMap<>()).put(hub,
                new Source(now, wind.east / speed, wind.south / speed, radius(sails), Math.min(1, wind.axial / speed)));
    }

    void remove(Hub hub) {
        Cell cell = hub.cell();
        var group = cells.get(cell);
        if (group == null) return;
        group.remove(hub);
        if (group.isEmpty()) cells.remove(cell);
    }

    Reading sample(Hub site, Hub self, long now, int sails, Wind wind) {
        double speed = wind.speed();
        if (cells.isEmpty() || !(speed > 0) || !Double.isFinite(speed)) return Reading.CLEAR;
        double east = wind.east / speed, south = wind.south / speed;
        double radius = radius(sails);
        double squares = 0, strongest = 0;
        int distance = 0;
        boolean crowded = false;
        Cell center = site.cell();
        // At most 27 buckets, irrespective of loaded area or total turbine count.
        for (int i = -1; i <= 1; i++) for (int j = -1; j <= 1; j++) for (int k = -1; k <= 1; k++) {
            var group = cells.get(new Cell(center.x + i, center.y + j, center.z + k));
            if (group == null) continue;
            for (var entry : group.entrySet()) {
                Hub hub = entry.getKey();
                Source source = entry.getValue();
                if (hub.equals(self) || now - source.sampled > MAX_AGE || now < source.sampled) continue;
                double dx = site.x - hub.x, dy = site.y - hub.y, dz = site.z - hub.z;
                double d2 = dx * dx + dy * dy + dz * dz;
                if (d2 >= RANGE * RANGE) continue;
                double spacing = radius + source.radius + 1;
                if (d2 < spacing * spacing) crowded = true;

                // Both endpoints must agree about which end is downwind.
                double along = dx * source.east + dz * source.south;
                double alignment = source.east * east + source.south * south;
                if (along <= 0 || dx * east + dz * south <= 0 || alignment <= 0) continue;
                double off = Math.sqrt(Math.max(0, d2 - along * along));
                double width = source.radius + EXPANSION * along;
                if (off >= width + radius) continue;
                // A small wake can only cover part of a large disk. Feather its
                // edge, then fade out the last 12 blocks before the query limit.
                double outer = Math.max(width, radius);
                double overlap = smooth((width + radius - off) / (2 * Math.min(width, radius)));
                double recovery = smooth((RANGE - Math.sqrt(d2)) / 12);
                double loss = .58 * source.incidence * alignment * overlap * recovery
                        * source.radius * source.radius / (outer * outer);
                squares += loss * loss;
                if (loss > strongest) {
                    strongest = loss;
                    distance = (int) Math.round(Math.sqrt(d2));
                }
            }
        }
        float loss = (float) Math.min(MAX_LOSS, Math.sqrt(squares));
        return loss < .005f ? (crowded ? new Reading(0, 0, true) : Reading.CLEAR)
                : new Reading(loss, distance, crowded);
    }

    private static double smooth(double fraction) {
        double t = Math.min(1, Math.max(0, fraction));
        return t * t * (3 - 2 * t);
    }
}
