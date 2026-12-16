package com.aerodynamics4mc.runtime;

import java.util.Locale;

/** Long, inexpensive controls for the same clock and air columns used in game. */
public final class ThermalClimateTest {
    private static final int DAY = 24_000, STEP = 64;
    private static final double ELAPSED = STEP * .05f * 48.0;
    private static final double BASE = 288.15;

    public static void main(String[] args) {
        double mean = 0;
        for (int tick=0; tick<DAY; tick+=STEP) {
            double flux = MoistAtmosphere.clearSkyFlux(tick,true);
            mean += flux*STEP/DAY;
            check(flux == MoistAtmosphere.clearSkyFlux(tick-DAY,true), "Day boundary");
            check(MoistAtmosphere.clearSkyFlux(tick,false)==0, "Skyless dimension received solar input");
        }
        check(Math.abs(mean)<.01, "Clear-sky daily heat imbalance "+mean);
        check(MoistAtmosphere.clearSkyFlux(6000,true)>0 && MoistAtmosphere.clearSkyFlux(18000,true)<0,
                "Missing day/night forcing");
        uniform(false);
        uniform(true);
        reversingCoast();
        System.out.println("THERMAL_CLIMATE_PASS daily heat balance, uniform land and ocean, reversing breeze");
    }

    private static void uniform(boolean ocean) {
        var a = new MoistAtmosphere(2,64);
        for (int i=0; i<4; ++i) {
            a.surface(i,BASE,ocean ? 1 : 0,115000,ocean ? .0003 : .05,ocean ? .80 : .68);
        }
        double previous = 0, maxError = 0;
        for (int day=1; day<=60; day++) {
            double dailyAir = 0, dailySurface = 0;
            for (int tick=0; tick<DAY; tick+=STEP) {
                a.advance(ELAPSED,MoistAtmosphere.clearSkyFlux(tick,true));
                dailyAir += (a.air(0)-BASE)*STEP/DAY;
                dailySurface += (a.surface(0)-BASE)*STEP/DAY;
                for (int i=0; i<4; ++i) {
                    check(a.east(i)==0 && a.south(i)==0 && a.up(i)==0, "Wind over uniform terrain");
                }
                maxError = Math.max(maxError,Math.abs(a.heatBudget().residual()));
                check(maxError<1e-4 && a.budget().error()<1e-7 && a.budget().cfl()<=.75,
                        "Uniform-column heat, water or CFL");
            }
            if (day==60) {
                System.out.printf(Locale.ROOT,
                        "THERMAL CLIMATE %s day=%d airOffset=%.4f surfaceOffset=%.4f drift=%.5f K maxHeatError=%.3g J/m2%n",
                        ocean ? "ocean" : "land",day,dailyAir,dailySurface,dailyAir-previous,maxError);
                // The sea can export latent heat and water through the upper boundary.
                double tolerance = ocean ? 3 : 1;
                check(Math.abs(dailyAir)<tolerance && Math.abs(dailySurface)<tolerance,"Climate drift");
                check(Math.abs(dailyAir-previous)<.02,"Failure to approach equilibrium");
                if (ocean) {
                    check(a.budget().ocean()>0 && a.budget().ventilation()<0,"Missing moisture exchange");
                } else {
                    check(a.budget().fallen()==0,"Rain over initially dry uniform grass");
                }
            }
            previous=dailyAir;
        }
    }

    private static void reversingCoast() {
        int side=8, pier=(side/2)*side+side/2;
        var a = new MoistAtmosphere(side,64);
        for (int i=0; i<side*side; ++i) {
            boolean water=i/side<side/2;
            a.surface(i,BASE,water ? 1 : 0,115000,water ? .0003 : .05,.6);
        }
        double daytime=0, night=0;
        int lightCount=0, darkCount=0;
        for (int tick=0; tick<DAY; tick+=STEP) {
            a.advance(ELAPSED,MoistAtmosphere.clearSkyFlux(tick,true));
            if (tick>=4_000 && tick<10_000) { daytime += a.east(pier); lightCount++; }
            if (tick>=16_000 && tick<22_000) { night += a.east(pier); darkCount++; }
            check(Math.abs(a.heatBudget().residual())<1e-4 && a.budget().error()<1e-7 && a.budget().cfl()<=.75,
                    "Coastal heat, water or CFL");
        }
        System.out.printf(Locale.ROOT,"THERMAL COAST mean east day=%+.3f night=%+.3f m/s%n",daytime/lightCount,night/darkCount);
        check(daytime>0 && night<0,"Coast should heat and cool enough to reverse wind");
    }

    private static void check(boolean ok,String why) {
        if (!ok) throw new AssertionError(why);
    }
}
