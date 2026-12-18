package com.aerodynamics4mc.runtime;

/** Pure Java controls, independent of the renderer, Minecraft clock and weather API. */
public final class MoistAtmosphereTest {
    private static final int SIDE = 16;
    private static final int CENTER = (SIDE/2)*SIDE + SIDE/2;

    public static void main(String[] args) throws Exception {
        slopeControls();
        var evening = coast(0,0,.65,0);
        evening.advance(240,450);
        double dusk = evening.surface(CENTER);
        evening.advance(153.6,MoistAtmosphere.clearSkyFlux(64,true),11000*.05*48);
        verify(evening);
        check(evening.surface(CENTER)<dusk-2 && evening.east(CENTER)==0 && evening.south(CENTER)==0,
                "Night skip did not cool uniform terrain at rest");
        var flat = coast(0,0,.97,0);
        var dark = coast(1,0,.95,0);
        var wet = coast(1,0,.96,0);
        var mirrored = coast(0,1,.96,0);
        var dry = coast(1,0,.45,0);
        var heated = coast(0,0,.78,6);
        heated.advance(5,0);
        check(heated.pressure(CENTER)<heated.pressure(CENTER-SIDE) && heated.east(CENTER)>0,
                "Thermal pressure response without prescribed wind");
        MoistAtmosphere resumed = null;
        for (int step=0; step<40; step++) {
            flat.advance(120,680);
            dark.advance(120,0);
            wet.advance(120,680);
            // A shower may evaporate before the last sample. Restart when
            // the soil is actually wet, then check every remaining step.
            if (resumed!=null) {
                resumed.advance(120,680);
                check(java.util.Arrays.equals(snapshot(wet),snapshot(resumed)),"Restart trajectory changed");
            } else if (wet.budget().soil()>0 && wet.rainRate(CENTER)>0 && step<39) {
                resumed = new MoistAtmosphere(SIDE,64);
                resumed.read(new java.io.DataInputStream(new java.io.ByteArrayInputStream(snapshot(wet))));
                for (int i=0;i<SIDE*SIDE;i++) resumed.surface(i,288.15,i/SIDE<SIDE/2?1:0,115000,.05,.96);
                resumed.advance(0,680);
                check(resumed.rainRate(CENTER)==wet.rainRate(CENTER),"Discarded resumed precipitation");
                check(resumed.budget().soil()==wet.budget().soil(),"Lost soil water on reload");
            }
            mirrored.advance(120,680);
            dry.advance(120,680);
            for (var air : new MoistAtmosphere[]{flat,dark,wet,mirrored,dry}) verify(air);
            check(flat.east(CENTER)==0 && flat.south(CENTER)==0 && dark.east(CENTER)==0
                    && dark.south(CENTER)==0,"Uniform/dark grid drift");
            near(wet.east(CENTER),-mirrored.east(CENTER-SIDE),1e-6,"Mirror wind");
            near(wet.surfaceEast(CENTER), -mirrored.surfaceEast(CENTER-SIDE), 1e-6,
                    "Surface gust must reverse when the shower is mirrored");
            near(dry.surfaceEast(CENTER), dry.east(CENTER), 1e-9, "Dry flat terrain has no shower outflow");
            near(wet.pressure(CENTER),mirrored.pressure(CENTER-SIDE),1e-5,"Mirror pressure");
            near(wet.budget().fallen(),mirrored.budget().fallen(),1e-6,"Mirror rain");
        }
        check(wet.east(CENTER)>0 && wet.budget().fallen()>0,"Moist coast circulation and fallout");
        check(dry.east(CENTER)>0 && dry.budget().fallen()==0,"Wind without rain");
        check(flat.budget().fallen()==0 && dark.budget().fallen()==0,"No spurious rain");
        check(resumed!=null && wet.budget().ocean()>0 && wet.budget().returned()>0,
                "Rain must reach the land and water reservoirs");
        check(wet.budget().evaporated()>wet.budget().ocean(),"Land water must evaporate again");

        var child = coast(0,0,.43,0);
        var parent = new MoistAtmosphere(SIDE,256);
        for(int i=0;i<SIDE*SIDE;i++) parent.surface(i,288.15,1,115000,.05,.93);
        double interior = child.humidity(CENTER);
        child.couple(parent,0,0,120);
        verify(child);
        check(child.humidity(0)>interior && child.humidity(CENTER)==interior && child.budget().lateral()>0,
                "Parent exchange must supply edge cells only");
        double temperature = wet.air(CENTER);
        wet.shift(1,-1);
        near(wet.air(CENTER-SIDE+1),temperature,1e-9,"Window shifts retain overlapping air");
        wet.advance(120,680);
        verify(wet);
        wet.shift(SIDE,0);
        for (int i=0;i<SIDE*SIDE;i++) wet.surface(i,288.15,0,115000,.05,.78);
        wet.advance(0,680);
        for (int i=0;i<SIDE*SIDE;i++) {
            check(wet.up(i)==0 && wet.rainRate(i)==0,"No stale lift or precipitation on teleport");
        }
        wet.advance(120,680);
        verify(wet);
        check(wet.east(CENTER)==0 && wet.budget().fallen()==0,"No weather carried across teleport");
        var stress = coast(1,0,.95,18);
        for (int i=0;i<35;i++) {
            stress.advance(120,900);
            verify(stress);
        }
        check(stress.budget().cfl()>.68,"High flux exercised adaptive stepping");
        // One Minecraft day at the production clock, spanning sunshine and cooling.
        for (int k=0;k<240;k++) {
            wet.advance(240,MoistAtmosphere.clearSkyFlux(100L*k,true));
            verify(wet);
            check(wet.east(CENTER)==0 && wet.south(CENTER)==0,"Diurnal uniform surface drift");
        }
        System.out.println("THERMAL_MODEL_PASS uniform, dark, heat, mirror, vapour, recenter, CFL and water budget");
    }

    // Isolate buoyancy along a slope from altitude/biome temperature differences.
    private static void slopeControls() {
        var hill = coast(0,0,.6,0);
        var reverse = coast(0,0,.6,0);
        for (int i=0;i<SIDE*SIDE;i++) {
            hill.elevation(i,64+8*(i/SIDE));
            reverse.elevation(i,64+8*(SIDE-1-i/SIDE));
        }
        double day=0, night=0;
        for (int k=0;k<375;k++) {
            int tick = k*64;
            for (var air : new MoistAtmosphere[]{hill,reverse}) {
                air.advance(153.6,MoistAtmosphere.clearSkyFlux(tick,true));
                verify(air);
            }
            near(hill.surfaceEast(CENTER),-reverse.surfaceEast(CENTER-SIDE),1e-6,"Slope reflection");
            if (tick>=4000 && tick<10000) day+=hill.surfaceEast(CENTER);
            if (tick>=16000 && tick<22000) night+=hill.surfaceEast(CENTER);
        }
        System.out.printf(java.util.Locale.ROOT,"SLOPE mean east day=%+.5f night=%+.5f%n",day/94,night/94);
        check(day>0 && night<0,"Heated slope must draw air uphill and return it downhill after cooling");
    }

    private static byte[] snapshot(MoistAtmosphere air) throws java.io.IOException {
        var bytes = new java.io.ByteArrayOutputStream();
        air.write(new java.io.DataOutputStream(bytes));
        return bytes.toByteArray();
    }

    private static MoistAtmosphere coast(double west, double east, double moisture, double heating) {
        var air = new MoistAtmosphere(SIDE,64);
        for (int i=0;i<SIDE*SIDE;i++) {
            boolean left = i/SIDE < SIDE/2;
            air.surface(i,288.15+(left?0:heating),left?west:east,115000,.05,moisture);
        }
        return air;
    }

    private static void verify(MoistAtmosphere air) {
        near(air.heatBudget().residual(),0,1e-4,"Heat conservation");
        near(air.budget().residual(),0,1e-9,"Water conservation");
        near(air.budget().combinedResidual(),0,1e-9,"Combined soil + atmospheric water");
        check(air.budget().cfl()<=0.75,"Outflow limit");
        for (int i=0;i<SIDE*SIDE;i++) {
            check(Double.isFinite(air.east(i)+air.south(i)+air.up(i)+air.pressure(i)+air.air(i))
                    && air.soilMm(i)>=0 && air.soilMm(i)<=12 && air.humidity(i)>=0 && air.cloudMm(i)>=0 && air.rainRate(i)>=0,"Finite state with nonnegative water");
        }
    }

    private static void near(double a,double b,double max,String reason) {
        check(Math.abs(a-b)<max,reason+" ("+a+" vs "+b+")");
    }

    private static void check(boolean ok,String reason) {
        if (!ok) throw new AssertionError(reason);
    }
}
