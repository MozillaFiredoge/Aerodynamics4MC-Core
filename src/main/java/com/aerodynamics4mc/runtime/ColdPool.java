package com.aerodynamics4mc.runtime;

import java.util.Arrays;

/**
 * Shallow, rain-cooled current relative to the lower slab. The conserved
 * variable b is the vertically integrated negative buoyancy (m²/s²). It
 * labels cooling already paid for in the slab's vapour/heat budget.
 * bx and bz are its horizontal momenta per unit reference density.
 */
final class ColdPool {
    static final double MAX_HEAD = 10_000;
    static final double DEPTH = 40;
    static final double SHARE = DEPTH / MoistAtmosphere.H;
    private static final double MIXING_SECONDS = 600;
    private static final double TRACE = 1e-6;

    final double[] b, bx, bz;
    private final double[] ux, uz, wave, next, nextX, nextZ;
    private final int width, n;
    private final double dx;
    private boolean active;

    ColdPool(int width, double dx) {
        this.width = width;
        this.n = width * width;
        this.dx = dx;
        b = new double[n];
        bx = new double[n];
        bz = new double[n];
        ux = new double[n];
        uz = new double[n];
        wave = new double[n];
        next = new double[n];
        nextX = new double[n];
        nextZ = new double[n];
    }

    // Evaporation cools by Lv/cp but replacing droplets with vapour removes
    // liquid loading and lightens the gas. Only the net density excess sinks.
    void evaporate(int i, double amount, double kelvin, double latentOverCp) {
        b[i] += 9.81 * MoistAtmosphere.H * amount * Math.max(0, latentOverCp / kelvin - 1.61);
        // Even a trace deposit needs a refresh so it cannot linger in
        // an otherwise dry domain until a completely unrelated storm.
        active = true;
    }

    // Convert the virtual temperature deficit back to a near-surface
    // estimate. The slab mean already contains its depth-weighted share.
    double temperature(int i, double slab) {
        return slab / (1 + (1 - SHARE) * b[i] / (9.81 * DEPTH));
    }

    double east(int i) { return ux[i]; }
    double south(int i) { return uz[i]; }
    double faceX(int i) { return 0.5 * SHARE * (ux[i-width] + ux[i]); }
    double faceZ(int i) { return 0.5 * SHARE * (uz[i-1] + uz[i]); }
    boolean active() { return active; }

    // Rebuild face diagnostics only after a committed step, never on a CFL retry.
    void refresh() {
        active = false;
        for (int i=0; i<n; i++) {
            if (b[i] >= TRACE) {
                active = true;
                wave[i] = Math.sqrt(b[i]);
                // A mixed or restored cell can contain a trace of faster air.
                double square = bx[i]*bx[i]+bz[i]*bz[i];
                double inverse = square > 2*b[i]*b[i]*b[i]
                        ? Math.sqrt(2*b[i]/square) : 1/b[i];
                ux[i] = bx[i]*inverse;
                uz[i] = bz[i]*inverse;
            } else {
                b[i] = bx[i] = bz[i] = 0;
                wave[i] = ux[i] = uz[i] = 0;
            }
        }
    }

    // For each face the Rusanov flux removes (lambda + normal speed)/2
    // from one donor and (lambda - normal speed)/2 from the other. Bound
    // their sum in each cell, including divergent flow and the wet/dry edge.
    double courantRate(double[] proposed) {
        Arrays.fill(next, 0);
        double peak = 0;
        for (int i=0; i<n; ++i) {
            if (i>=width && (b[i]>0 || b[i-width]>0))
                peak = Math.max(peak, outgoing(i-width,i,proposed[i],ux));
            if (i%width!=0 && (b[i]>0 || b[i-1]>0))
                peak = Math.max(peak, outgoing(i-1,i,proposed[n+i],uz));
        }
        double maxOutgoing = 0;
        for (double outgoing : next) maxOutgoing = Math.max(maxOutgoing, outgoing);
        return Math.max(2*peak, 0.5*maxOutgoing) / dx;
    }

    private double outgoing(int a, int c, double mean, double[] velocity) {
        double speed = signal(a,c,mean,velocity);
        next[a] += speed + (mean+velocity[a]);
        next[c] += speed - (mean+velocity[c]);
        return speed;
    }

    private double signal(int a, int c, double mean, double[] velocity) {
        return Math.max(Math.abs(mean+velocity[a])+wave[a], Math.abs(mean+velocity[c])+wave[c]);
    }

    private void flux(int a, int c, double mean, double[] velocity, double[] normal, double scale) {
        if (b[a] == 0 && b[c] == 0) return;
        double speed = signal(a,c,mean,velocity);
        double left = 0.5 * scale * (mean + velocity[a] + speed);
        double right = 0.5 * scale * (mean + velocity[c] - speed);
        double amount = left*b[a] + right*b[c];
        double x = left*bx[a] + right*bx[c];
        double z = left*bz[a] + right*bz[c];
        // Hydrostatic pressure integrated over the current. A flat, uniform
        // pool has equal pressure on its two faces and no horizontal impulse.
        double pressure = 0.25 * scale * (b[a]*b[a] + b[c]*b[c]);
        next[a] -= amount;
        next[c] += amount;
        nextX[a] -= x;
        nextX[c] += x;
        nextZ[a] -= z;
        nextZ[c] += z;
        normal[a] -= pressure;
        normal[c] += pressure;
    }

    void advance(double dt, double[] u, double[] v, double[] drag, double[] elevation) {
        System.arraycopy(b,0,next,0,n);
        System.arraycopy(bx,0,nextX,0,n);
        System.arraycopy(bz,0,nextZ,0,n);
        double scale = dt / dx;
        for (int i=0; i<n; i++) {
            if (i>=width) flux(i-width,i,u[i],ux,nextX,scale);
            if (i%width!=0) flux(i-1,i,v[i],uz,nextZ,scale);
        }
        double memory = Math.exp(-dt / MIXING_SECONDS);
        for (int i=0; i<n; i++) {
            if (next[i] < TRACE) {
                b[i] = bx[i] = bz[i] = 0;
                continue;
            }
            // Reflecting edges exert pressure, with zero flux across the boundary.
            double boundary = 0.5 * scale * b[i]*b[i];
            if (i<width) nextX[i] += boundary;
            if (i+width>=n) nextX[i] -= boundary;
            if (i%width==0) nextZ[i] += boundary;
            if (i%width==width-1) nextZ[i] -= boundary;
            double sx = (elevation[i+width<n ? i+width : i] - elevation[i>=width ? i-width : i]) / (2*dx);
            double sz = (elevation[i%width+1<width ? i+1 : i] - elevation[i%width!=0 ? i-1 : i]) / (2*dx);
            double x = nextX[i]/next[i] - dt * next[i] / DEPTH * sx;
            double z = nextZ[i]/next[i] - dt * next[i] / DEPTH * sz;
            double speed = Math.sqrt(x*x+z*z);
            b[i] = next[i] * memory;
            // Dissipate unresolved shear as the head thins at a dry front.
            double damping = 1 / (1 + dt * (drag[i] + speed/230));
            if (speed*speed > 2*b[i]) damping = Math.min(damping, Math.sqrt(2*b[i])/speed);
            bx[i] = b[i]*x*damping;
            bz[i] = b[i]*z*damping;
        }
    }
}
