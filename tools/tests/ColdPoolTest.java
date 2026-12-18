package com.aerodynamics4mc.runtime;

import java.io.ByteArrayInputStream;
import java.io.ByteArrayOutputStream;
import java.io.DataInputStream;
import java.io.DataOutputStream;
import java.util.Arrays;

/** Controls for dry boundaries, evaporation, motion, CFL and continuation. */
public final class ColdPoolTest {
    private static final int W = 25, N = W*W, CENTER = N/2;

    public static void main(String[] args) throws Exception {
        spreading();
        coupling();
        System.out.println("COLD_POOL_PASS spreading, coupling, restart, transfer and calm controls");
    }

    private static void spreading() {
        var pool = new ColdPool(W,64);
        double[] zero = new double[N], faces = new double[2*N];
        Arrays.fill(pool.b,4);
        pool.refresh();
        pool.advance(3,zero,zero,zero,zero);
        pool.refresh();
        for (int i=0; i<N; i++) {
            check(pool.east(i)==0 && pool.south(i)==0, "Uniform sheet generated wind");
        }
        Arrays.fill(pool.b,0);
        // A symmetric pulse in still air. No wind, advancing radius or
        // prescribed time history is supplied to the integrator.
        for (int x=-2; x<=2; x++) for (int z=-2; z<=2; z++) {
            pool.evaporate(CENTER+x*W+z, .00024, 288, 2500000.0/1004);
        }
        pool.refresh();
        double initial = Arrays.stream(pool.b).sum(), peak = 0;
        int near = -1, far = -1;
        for (int t=0; t<300; t++) {
            check(pool.courantRate(faces)<.75, "Pulse test needs smaller steps");
            pool.advance(1,zero,zero,zero,zero);
            pool.refresh();
            double u = pool.east(CENTER+3*W);
            if (pool.east(CENTER+4*W) > .25 && near<0) near=t+1;
            if (pool.east(CENTER+6*W) > .25 && far<0) far=t+1;
            peak = Math.max(peak,u);
            check(Math.abs(u + pool.east(CENTER-3*W))<1e-8
                    && Math.abs(u - pool.south(CENTER+3))<1e-8,"Asymmetric front");
            for (double head : pool.b) check(head>=0 && Double.isFinite(head), "Invalid head");
        }
        double remaining = Arrays.stream(pool.b).sum();
        check(near>=0 && far>near && peak>1 && remaining<initial && remaining>initial*.5, "No moving front");
        System.out.printf("COLD_POOL_CONTROL first crossing t=%d/%d s, peak %.3f m/s%n",near,far,peak);
    }

    private static MoistAtmosphere flat(int spacing) {
        var air = new MoistAtmosphere(W,spacing);
        for (int i=0; i<N; i++) air.surface(i,288,0,115000,.05,.60);
        return air;
    }

    private static byte[] save(MoistAtmosphere air) throws Exception {
        var bytes = new ByteArrayOutputStream();
        air.write(new DataOutputStream(bytes));
        return bytes.toByteArray();
    }

    private static void coupling() throws Exception {
        var air = flat(64);
        var state = air.sleep(CENTER,0);
        // Only this unit control starts with falling liquid. Field runs
        // always start with dry clouds and motionless air.
        for (int x=-1; x<=1; x++) for (int z=-1; z<=1; z++) {
            air.wake(CENTER+x*W+z, new MoistAtmosphere.ColumnState(0,state.land(),state.sea(),0,0,0,
                    state.t0(),state.t1(),state.q0(),state.q1(),0,0,.0004,0,0,0,0,0),0);
        }
        air.rebaseWindow();
        air.advance(40,0);
        check(air.front(CENTER)>0 && air.strength(CENTER+W)>.1, "Missing evaporative cooling");
        check(air.air(CENTER)<air.sleep(CENTER,0).t0(), "Near-surface cooling missing");
        byte[] snapshot = save(air);
        var restored = flat(64);
        restored.read(new DataInputStream(new ByteArrayInputStream(snapshot)));
        restored.advance(0,0);
        check(Arrays.equals(snapshot,save(restored)), "Changed active checkpoint on load");

        // Pre-front snapshots end with convergence and precipitation only.
        int start = snapshot.length - 5*N*8;
        byte[] legacy = Arrays.copyOf(snapshot,snapshot.length-3*N*8);
        System.arraycopy(snapshot,snapshot.length-2*N*8,legacy,start,2*N*8);
        var without = flat(64);
        without.read(new DataInputStream(new ByteArrayInputStream(legacy)),false);
        check(without.front(CENTER)==0 && without.rainRate(CENTER)==air.rainRate(CENTER), "Legacy state");
        air.advance(4,0);
        restored.advance(4,0);
        without.advance(4,0);
        double lift = 0, water = 0;
        for (int i=0; i<N; i++) {
            lift = Math.max(lift,air.up(i)-without.up(i));
            water = Math.max(water,Math.abs(air.sleep(i,0).q0()-without.sleep(i,0).q0()));
        }
        check(lift>.001 && water>1e-10, "Front failed to advect vapour or lift air");
        check(Arrays.equals(save(air),save(restored)), "Restart changed front trajectory");
        int i = CENTER+W;
        var parked = air.sleep(i,12);
        var resumed = flat(64);
        resumed.wake(i,parked,0);
        resumed.rebaseWindow();
        check(parked.equals(resumed.sleep(i,12)), "Dormant state changed at zero elapsed time");
        resumed.wake(i,parked,6000);
        resumed.rebaseWindow();
        check(resumed.front(i)<parked.head()*.001, "Replayed stale gust");
        var neighbour = flat(64);
        neighbour.copyHalo(i,air,i);
        neighbour.finishHalo();
        check(neighbour.strength(i)==air.strength(i),"Lost halo current");
        var child = flat(16);
        child.inherit(air,0,0);
        check(child.front(CENTER)>0,"Parent did not supply cold air");
        double head = air.front(i);
        air.shift(1,0);
        check(air.front(i-W)==head,"Front moved with observer");
        air.shift(W,0);
        check(air.front(i-W)==0 && air.strength(i-W)==0,"Front teleported");
        for (int j=0; j<20; j++) {
            restored.advance(100,0);
            check(restored.budget().cfl()<=.75 && restored.budget().error()<1e-9
                    && Math.abs(restored.heatBudget().residual())<1e-4,"CFL, heat or water");
        }
        check(restored.front(CENTER)<head*.05,"Missing decay");
    }

    private static void check(boolean ok, String message) {
        if (!ok) throw new AssertionError(message);
    }
}
