package com.aerodynamics4mc.runtime;

import java.util.Locale;

/** Single-domain flat grass control. Compare a square pond at a grid centre and at a four-cell corner. */
public final class PondWindTest {
    private static final int WIDTH = 13, CELL = 64, STEP = 64, DAY = 24000;

    public static void main(String[] args) {
        System.out.println("side,placement,day,south_day,south_night,max_horizontal,over_half_fraction");
        for (int side : new int[]{0, 8, 16, 32, 48, 64}) {
            measure(side, 32);
            measure(side, 0);
        }
    }

    private static void measure(int side, int centre) {
        var air = new MoistAtmosphere(WIDTH, CELL);
        double humidity = .68 + .12 * side * side / (WIDTH * WIDTH * CELL * CELL);
        int origin = WIDTH / 2;
        for (int x = 0; x < WIDTH; x++) {
            for (int z = 0; z < WIDTH; z++) {
                // All edges are multiples of four so SurfaceSurvey's point samples give the exact fraction.
                double wet = overlap((x - origin) * CELL, side, centre)
                        * overlap((z - origin) * CELL, side, centre) / (double) (CELL * CELL);
                air.surface(x * WIDTH + z, 288.15, wet, 115000, wet * .0003 + (1 - wet) * .05, humidity);
            }
        }
        // At both alignments the instrument sits 64 m south of the pond centre.
        int pier = origin * WIDTH + origin + 1;
        double day = 0, night = 0, max = 0;
        int light = 0, dark = 0, windy = 0;
        for (int tick = 0; tick < 3 * DAY; tick += STEP) {
            int hour = tick % DAY;
            air.advance(tick == 0 ? 0 : STEP * .05f * 48.0, MoistAtmosphere.clearSkyFlux(hour, true));
            if (!(air.budget().cfl() <= .75 && air.budget().error() < 1e-7 && Math.abs(air.heatBudget().residual()) < 1e-4))
                throw new AssertionError("CFL or budget at " + tick);
            if (tick < DAY) continue;
            double south = air.south(pier);
            double speed = Math.hypot(south, air.east(pier));
            max = Math.max(max, speed);
            if (speed >= .5) windy++;
            if (hour >= 4000 && hour < 10000) { day += south; light++; }
            if (hour >= 16000 && hour < 22000) { night += south; dark++; }
            if (hour + STEP == DAY) {
                if (side == 0 && max != 0) throw new AssertionError("Uniform flat land moved the air");
                System.out.printf(Locale.ROOT, "%d,%s,%d,%.5f,%.5f,%.5f,%.5f%n", side,
                        centre == 0 ? "corner" : "centre", tick / DAY + 1,
                        day / light, night / dark, max, windy * STEP / (double) DAY);
                day = night = max = 0;
                light = dark = windy = 0;
            }
        }
    }

    private static int overlap(int lo, int side, int centre) {
        return Math.max(0, Math.min(lo + CELL, centre + side / 2) - Math.max(lo, centre - side / 2));
    }
}
