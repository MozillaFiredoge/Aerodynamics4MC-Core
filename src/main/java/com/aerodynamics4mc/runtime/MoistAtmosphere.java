package com.aerodynamics4mc.runtime;

import java.io.DataInput;
import java.io.DataOutput;
import java.io.IOException;
import java.util.Arrays;

/**
 * A reduced, two-layer overturning circulation. SI units. Index x * width + z,
 * followed by a second slab of the same size for the return flow. No world or
 * clock access, random terms, target wind or prescribed precipitation.
 */
final class MoistAtmosphere {
    static final double H = 520;
    private static final double SURFACE_LAYER = ColdPool.DEPTH;
    private static final double RHO = 1.12, MASS = RHO * H, CP = 1004, LV = 2.5e6;
    private static final double WATER_CAPACITY = 4_180_000, SURFACE_LOSS = 10;
    private static final double PEAK_SOLAR = 680;
    private static final double UPPER_HPA = 940, DRY_COOLING = 9.81 * H / CP, SETTLING = 5.2 / H;
    private static final double DIFFUSIVITY = 8, MAX_STEP = 4, MAX_OUTFLOW = 0.75;
    // Mixing ratios (kg / kg). Tunable bulk warm-rain closure, not a droplet spectrum.
    private static final double CLOUD_THRESHOLD = 0.000325, COLLECTOR_SCALE = 0.000025;
    private static final double RAIN_ENTRAINMENT = 0.096;
    private final int width, n;
    private final double dx, diffusion;
    private final ColdPool pool;
    // A parcel entrains ambient air as it leaves the ground. Keep one
    // quarter of the surface temperature excess at the inversion.
    private static final double PLUME_FRACTION = 0.25, MIN_STABILITY_K = 0.35;
    private final double[] warmth;
    private final double[] layerU, layerV;
    // Lower air enters the upper slab at a positive exchange rate. A matching
    // horizontal return flux closes every column without an external mass source.
    private final double[] u, v, exchange, pressure, tmp, work;
    private final double[] theta, vapour, cloud, rain;
    private final double[] land, sea, soil, water, heatCapacity, reference, drag, rate;
    private final double[][] fields;
    private double initialWater, evaporated, fallen, maxCourant;
    private double initialSoil, oceanSupply, returned, ventilation, lateral;
    // Equivalent depth of the rain-fed topsoil reservoir per square metre of land.
    private static final double SOIL_CAPACITY_MM = 12;
    private static final double ENTRAINMENT_SECONDS = 260_000;
    private final double[] freeVapour;
    // Static terrain is supplied again after a shift or a checkpoint restore.
    private final double[] elevation, skinBuoyancy;
    // One completed interval, in joules per square metre. Start after any
    // recenter, terrain edit or reload so no moving footprint is counted as heat.
    private double heatStart, radiationHeat, surfaceLoss, upperHeat, edgeHeat;
    private boolean heatStarted;

    static double clearSkyFlux(long dayTime, boolean sky) {
        if (!sky) return 0;
        double sun = Math.sin(Math.floorMod(dayTime,24000L)*Math.PI/12000);
        // The terrain reference already includes the mean climate. The mean
        // of max(0,sin) over a day is 1/pi. Subtract that outgoing flux day
        // and night, leaving the simulated temperatures free to evolve.
        return PEAK_SOLAR*Math.max(0,sun) - PEAK_SOLAR/Math.PI;
    }

    MoistAtmosphere(int width, int spacing) {
        this.width = width;
        n = width * width;
        elevation = new double[n];
        skinBuoyancy = new double[n];
        dx = spacing;
        diffusion = DIFFUSIVITY / (dx * dx);
        pool = new ColdPool(width, dx);
        warmth = new double[n];
        layerU = new double[n];
        layerV = new double[n];
        u = new double[n];
        v = new double[n];
        exchange = new double[n];
        pressure = new double[n];
        tmp = new double[n];
        work = new double[2*n];
        theta = new double[2*n];
        vapour = new double[2*n];
        cloud = new double[2*n];
        rain = new double[2*n];
        land = new double[n];
        sea = new double[n];
        soil = new double[n];
        water = new double[n];
        heatCapacity = new double[n];
        reference = new double[n];
        drag = new double[n];
        rate = new double[n];
        freeVapour = new double[n];
        fields = new double[][] {land, sea, soil, u, v, theta, vapour, cloud, rain, pool.b, pool.bx, pool.bz};
    }

    // A moving grid preserves the interior by world coordinate. At a newly
    // exposed edge use the nearest column as an open-boundary initial estimate.
    // Do not carry a stale face velocity across a closed edge or a teleport.
    void shift(int x, int z) {
        if (x == 0 && z == 0) return;
        boolean reset = Math.abs(x) >= width || Math.abs(z) >= width;
        for (double[] field : fields) {
            if (reset) {
                Arrays.fill(field, 0);
                continue;
            }
            for (int i = 0; i < width; ++i) for (int j = 0; j < width; ++j) {
                int dest = i*width+j;
                int from = Math.max(0,Math.min(width-1,i+x))*width + Math.max(0,Math.min(width-1,j+z));
                boolean edge = (field == u && (i == 0 || i+x <= 0 || i+x >= width))
                        || (field == v && (j == 0 || j+z <= 0 || j+z >= width));
                // Soil stays attached to the ground. A copied edge estimate
                // must never plant a duplicate wet patch or cold front outside the window.
                boolean attached = field==soil || field==pool.b || field==pool.bx || field==pool.bz;
                boolean clear = attached && (i+x<0 || i+x>=width || j+z<0 || j+z>=width);
                work[dest] = edge || clear ? 0 : field[from];
                if (field.length > n) work[dest+n] = field[from+n];
            }
            System.arraycopy(work, 0, field, 0, field.length);
        }
        // A teleport publishes the rebuilt window at t=0, before momentum
        // recomputes convergence. Never publish the previous window's lift.
        Arrays.fill(rate, 0);
        rebaseWindow();
    }

    // Dormant columns contain physical state only. Reconstruct surface
    // properties from the terrain and restart the two ledgers on re-entry.
    record ColumnState(long tick, double land, double sea, double soil, double u, double v,
                       double t0, double t1, double q0, double q1, double c0, double c1,
                       double r0, double r1, double rate, double head, double mx, double mz) {
        void write(DataOutput out) throws IOException {
            out.writeLong(tick);
            out.writeDouble(land);
            out.writeDouble(sea);
            out.writeDouble(soil);
            out.writeDouble(u);
            out.writeDouble(v);
            out.writeDouble(t0);
            out.writeDouble(t1);
            out.writeDouble(q0);
            out.writeDouble(q1);
            out.writeDouble(c0);
            out.writeDouble(c1);
            out.writeDouble(r0);
            out.writeDouble(r1);
            out.writeDouble(rate);
            out.writeDouble(head);
            out.writeDouble(mx);
            out.writeDouble(mz);
        }

        static ColumnState read(DataInput in, boolean withPool) throws IOException {
            long tick = in.readLong();
            if (tick<0) throw new IOException("Invalid weather time");
            return new ColumnState(tick,readValue(in,150,420),readValue(in,150,420),
                    readValue(in,0,SOIL_CAPACITY_MM),readValue(in,-200,200),readValue(in,-200,200),
                    readValue(in,150,420),readValue(in,150,420),readValue(in,0,1),readValue(in,0,1),
                    readValue(in,0,1),readValue(in,0,1),readValue(in,0,1),readValue(in,0,1),
                    readValue(in,0,1e6), withPool ? readValue(in,0,ColdPool.MAX_HEAD) : 0,
                    withPool ? readValue(in,-1e7,1e7) : 0, withPool ? readValue(in,-1e7,1e7) : 0);
        }
    }

    ColumnState sleep(int i, long tick) {
        return new ColumnState(tick,land[i],sea[i],soil[i],u[i],v[i],theta[i],theta[i+n],
                vapour[i],vapour[i+n],cloud[i],cloud[i+n],rain[i],rain[i+n],rate[i],pool.b[i],pool.bx[i],pool.bz[i]);
    }

    private static double blend(double background, double value, double memory) {
        if (memory==1) return value;
        return background+(value-background)*memory;
    }

    void wake(int i, ColumnState past, long unsimulatedTicks) {
        // Relax anomalies across a long absence. A remembered lake/soil
        // persists longer than a gust. All time scales here are in game ticks.
        double fast = Math.exp(-unsimulatedTicks/600.0);
        double slow = Math.exp(-unsimulatedTicks/6000.0);
        land[i] = blend(land[i],past.land,slow);
        sea[i] = blend(sea[i],past.sea,Math.exp(-unsimulatedTicks/48000.0));
        soil[i] = Math.min(SOIL_CAPACITY_MM*(1-water[i]),past.soil);
        if (i>=width) u[i] = blend(u[i],past.u,fast);
        if (i%width!=0) v[i] = blend(v[i],past.v,fast);
        theta[i] = blend(theta[i],past.t0,slow);
        theta[i+n] = blend(theta[i+n],past.t1,slow);
        vapour[i] = blend(vapour[i],past.q0,slow);
        vapour[i+n] = blend(vapour[i+n],past.q1,slow);
        cloud[i] = blend(cloud[i],past.c0,fast);
        cloud[i+n] = blend(cloud[i+n],past.c1,fast);
        rain[i] = blend(rain[i],past.r0,fast);
        rain[i+n] = blend(rain[i+n],past.r1,fast);
        rate[i] = past.rate*fast;
        pool.b[i] = past.head*fast;
        pool.bx[i] = past.mx*fast*fast;
        pool.bz[i] = past.mz*fast*fast;
    }

    // The overlap of two moving windows represents the same air twice.
    // Fill the duplicate from its owner, accounting for the imported heat
    // and atmospheric water exactly as at a parent-grid boundary. Soil is
    // attached to the ground and does not travel with an air update.
    void copyHalo(int dest, MoistAtmosphere source, int from) {
        for (int layer=0; layer<2; layer++) {
            int a=dest+layer*n, b=from+layer*source.n;
            double dq=source.vapour[b]-vapour[a];
            edgeHeat += MASS*(CP*(source.theta[b]-theta[a])+LV*dq);
            lateral += MASS*(dq+(source.cloud[b]-cloud[a])+(source.rain[b]-rain[a]))/n;
            theta[a] = source.theta[b];
            vapour[a] = source.vapour[b];
            cloud[a] = source.cloud[b];
            rain[a] = source.rain[b];
        }
        if (dest>=width && from>=source.width) u[dest]=source.u[from];
        if (dest%width!=0 && from%source.width!=0) v[dest]=source.v[from];
        rate[dest]=source.rate[from];
        pool.b[dest] = source.pool.b[from];
        pool.bx[dest] = source.pool.bx[from];
        pool.bz[dest] = source.pool.bz[from];
    }

    void finishHalo() {
        updateExchange();
        diagnosePressure();
    }

    void rebaseWindow() {
        updateExchange();
        heatStarted = false;
        initialWater = atmosphericWater();
        initialSoil = soilWater();
        evaporated = fallen = maxCourant = 0;
        oceanSupply = returned = ventilation = lateral = 0;
    }

    private void updateExchange() {
        pool.refresh();
        if (pool.active()) layerFaces(u,v,0);
        double[] u = pool.active() ? layerU : this.u;
        double[] v = pool.active() ? layerV : this.v;
        for (int i=0;i<n;i++) {
            exchange[i] = (u[i]-(i+width<n?u[i+width]:0)+v[i]-(i%width+1<width?v[i+1]:0))/dx;
        }
    }

    void elevation(int i, double height) {
        elevation[i] = height;
    }

    void surface(int i, double base, double wet, double capacity, double roughness, double saturationFraction) {
        heatStarted = false;
        reference[i] = base;
        water[i] = wet;
        drag[i] = 1/230.0 + 0.016*Math.sqrt(roughness);
        heatCapacity[i] = capacity;
        freeVapour[i] = 0.60*saturation(base-0.0065*H,UPPER_HPA);
        if (theta[i] != 0) return;
        land[i] = sea[i] = theta[i] = base;
        theta[n+i] = base + DRY_COOLING - 0.0065*H;
        vapour[i] = saturationFraction*saturation(base,1000);
        vapour[n+i] = saturationFraction*saturation(base-0.0065*H,UPPER_HPA);
        initialWater += MASS*(vapour[i]+vapour[n+i])/n;
    }

    /** Advance on a bounded weather clock. A skipped refresh cannot create one huge step. */
    void advance(double seconds, double netRadiation) {
        advance(seconds,netRadiation,0);
    }

    void advance(double seconds, double netRadiation, double skippedNightSeconds) {
        beginHeat();
        // A bed skips dark hours on the world clock, never thousands of
        // transport steps. Integrate local night-time heat exchange only.
        // At night there is no evaporative input. 240 s is below 1/15 of
        // the shortest land relaxation time (115000 / (10 + 20) s).
        while (skippedNightSeconds > 0) {
            double dt = Math.min(skippedNightSeconds,240);
            for (int i=0;i<n;i++) surfaceFlux(i,dt,-PEAK_SOLAR/Math.PI);
            skippedNightSeconds -= dt;
        }
        // A resumed frame has no elapsed ticks. Keep the previous interval's rain.
        if (seconds <= 0) {
            diagnosePressure();
            return;
        }
        feedingArea();
        Arrays.fill(rate,0);
        double span = seconds;
        while (seconds > 1e-8) {
            diagnosePressure();
            double dt = Math.min(MAX_STEP, seconds);
            // Compute proposed face velocities without mutating the accepted state.
            for (;;) {
                double outgoing = momentum(dt);
                if (dt*outgoing <= MAX_OUTFLOW) {
                    maxCourant = Math.max(maxCourant, dt*outgoing);
                    break;
                }
                dt = 0.68/outgoing;
                if (!(dt > 1e-6)) throw new IllegalStateException("Atmospheric step did not converge");
            }
            System.arraycopy(work, 0, u, 0, n);
            System.arraycopy(work, n, v, 0, n);
            if (pool.active()) pool.advance(dt,u,v,drag,elevation);
            advect(theta,dt,false);
            advect(vapour,dt,false);
            advect(cloud,dt,false);
            advect(rain,dt,true);
            double background = -Math.expm1(-dt/ENTRAINMENT_SECONDS);
            for (int i = 0; i < n; ++i) {
                double fraction = verticalMixing(i,dt);
                surfaceFlux(i,dt,netRadiation);
                // Split from resolved overturning. Equal layer masses make
                // this exchange conservative. Rain settles separately.
                exchangeLayers(theta,i,fraction);
                exchangeLayers(vapour,i,fraction);
                exchangeLayers(cloud,i,fraction);
                // Represent exchange with unsimulated air above the lid. The
                // imported or exported water is explicit in both ledgers.
                // Extra entrainment in precipitating convection. Use the upper
                // rain mixing ratio as a proxy for mature clouds, so merely
                // reaching saturation doesn't remove water before drops grow.
                // Both factors are bounded (dt * exchange by the transport CFL).
                double drops = rain[n+i];
                double entrained = background + RAIN_ENTRAINMENT*dt*Math.max(0,exchange[i])*drops/(drops+0.00004);
                double dq = entrained*(freeVapour[i]-vapour[n+i]);
                vapour[n+i] += dq;
                ventilation += MASS*dq/n;
                double dTheta = entrained*(reference[i]+DRY_COOLING-0.0065*H-theta[n+i]);
                theta[n+i] += dTheta;
                upperHeat += MASS*(CP*dTheta+LV*dq);
                condense(i,dt,0,1000);
                // Only sustained surface heating under a converging column
                // permits ascent beyond the usual upper-slab midpoint.
                double rise = 0;
                if (warmth[i]>0 && exchange[i]>0) {
                    double stability = Math.max(MIN_STABILITY_K,theta[i+n]-theta[i]);
                    // w/N bounds penetration into stable air. Use the smaller
                    // grid dimension for the overturning length, never a full
                    // slab of vertical speed concentrated in one narrow cell.
                    double w = Math.min(dx,H) * exchange[i];
                    double penetration = w*Math.sqrt(H*theta[i]/(9.81*stability));
                    rise = Math.min(H*.5, Math.min(penetration,H*warmth[i]/stability));
                }
                if (rise>0) condense(i+n,dt,DRY_COOLING+9.81*rise/CP,UPPER_HPA*Math.exp(-rise/8300));
                else condense(i+n,dt,DRY_COOLING,UPPER_HPA);
            }
            if (pool.active()) pool.refresh();
            seconds -= dt;
        }
        diagnosePressure();
        if (span > 0) for (int i=0; i<n; ++i) rate[i] *= 3600/span;
    }

    // Average the supply of warm air over a patch about one slab deep
    // in both directions, once per weather interval. Clipped at the edge.
    private void feedingArea() {
        int radius = (int)(H/(2*dx));
        for (int i=0;i<n;i++) tmp[i] = PLUME_FRACTION*(surface(i) - theta[i]) - Math.max(MIN_STABILITY_K,theta[n+i]-theta[i]);
        for (int x=0; x<width; x++) for (int z=0; z<width; z++) {
            int a = Math.max(0,z-radius), c = Math.min(width-1,z+radius);
            double sum = 0;
            for (int j=a; j<=c; j++) sum += tmp[x*width+j];
            work[x*width+z] = sum/(c-a+1);
        }
        for (int x=0; x<width; x++) for (int z=0; z<width; z++) {
            int a = Math.max(0,x-radius), c = Math.min(width-1,x+radius);
            double sum = 0;
            for (int j=a; j<=c; j++) sum += work[j*width+z];
            warmth[x*width+z] = sum/(c-a+1);
        }
    }

    // Mixing length estimate for unresolved turbulence. Use the speed
    // relative to the surface, plus buoyancy work over the surface layer.
    // A calm, unheated column must retain its initial stratification.
    private double verticalMixing(int i, double dt) {
        double x = east(i), z = south(i);
        double warm = (1-water[i])*(land[i]-theta[i]) + water[i]*(sea[i]-theta[i]);
        double buoyancy = 9.81*SURFACE_LAYER*Math.max(0,warm)/theta[i];
        double k = 0.25*SURFACE_LAYER*Math.sqrt(x*x+z*z+buoyancy);
        // Bound diffusivity by the horizontal value. The resulting mixing
        // fraction is below 0.00012 at MAX_STEP, so the update stays convex.
        return dt*Math.min(DIFFUSIVITY,k)/(H*H);
    }

    private void exchangeLayers(double[] field, int i, double fraction) {
        double amount = fraction*(field[n+i]-field[i]);
        field[i] += amount;
        field[n+i] -= amount;
    }

    private void diagnosePressure() {
        // Hydrostatic pressure difference between slab centres. Split it
        // equally about the column mean so the two accelerations are opposite.
        double mean = 0;
        for (int i = 0; i < n; ++i) {
            double virtual = 0.5*(theta[i]+theta[i+n]-2*293.15)
                    + 293.15*0.5*(0.61*(vapour[i]+vapour[i+n]) - cloud[i]-cloud[i+n]-rain[i]-rain[i+n]);
            // Subgrid surface-layer closure: the air/skin temperature difference
            // tapers linearly to zero across the lowest 40 m. Its vertical integral
            // vanishes over a well-mixed surface and changes sign after cooling.
            double surfaceIntegral = 0.5*SURFACE_LAYER*(surface(i)-theta[i]);
            // Only the heated/cooled skin of land drives slope flow. A water
            // surface is level even when its cell contains part of a valley wall.
            skinBuoyancy[i] = (1-water[i])*9.81*(0.5*SURFACE_LAYER/H)*(land[i]-theta[i])/theta[i];
            pressure[i] = -0.5*RHO*9.81*(H*virtual+surfaceIntegral) / 293.15;
            mean += pressure[i];
        }
        mean /= n;
        for (int i = 0; i < n; ++i) pressure[i] -= mean;
        // Suppress grid-scale pressure gradients shallower than the slab depth.
        smooth(pressure,tmp);
        smooth(tmp,pressure);
    }

    private void smooth(double[] from, double[] to) {
        for (int i = 0; i < n; ++i) {
            int z = i%width;
            to[i] = 0.5*from[i] + 0.125*((from[i < width ? i : i-width] + from[i+width >= n ? i : i+width])
                    + (from[z == 0 ? i : i-1] + from[z == width-1 ? i : i+1]));
        }
    }

    private double face(double old, int a, int b, double dt) {
        double gradient = (pressure[b]-pressure[a])/(RHO*dx);
        // Project buoyancy onto the inclined surface and then onto the
        // horizontal face normal (sin(angle)*cos(angle)). No slope, no forcing.
        double slope = (elevation[b]-elevation[a])/dx;
        double upslope = 0.5*(skinBuoyancy[a]+skinBuoyancy[b])*slope/(1+slope*slope);
        return (old + dt*(upslope-gradient)) / (1 + dt*(0.5*(drag[a]+drag[b]) + Math.abs(old)/230));
    }

    // Only the shallow fraction of the low slab participates in the cold
    // current. Use that same volume flux for convergence, every transported
    // field and the compensating upper return flow.
    private void layerFaces(double[] x, double[] z, int offset) {
        for (int i=0;i<n;i++) {
            layerU[i] = i<width ? 0 : x[i]+pool.faceX(i);
            layerV[i] = i%width==0 ? 0 : z[i+offset]+pool.faceZ(i);
        }
    }

    private double momentum(double dt) {
        for (int i = 0; i < n; ++i) {
            work[i] = i < width ? 0 : face(u[i],i-width,i,dt);
            work[i+n] = i%width == 0 ? 0 : face(v[i],i-1,i,dt);
        }
        double peak = 0;
        boolean current = pool.active();
        if (current) layerFaces(work,work,n);
        double[] x = current ? layerU : work, z = current ? layerV : work;
        int offset = current ? 0 : n;
        for (int i = 0; i < n; ++i) {
            double west = x[i], east = i+width<n ? x[i+width] : 0;
            double north = z[i+offset], south = i%width+1<width ? z[i+offset+1] : 0;
            exchange[i] = ((west-east)+(north-south))/dx;
            // Sum of absolute normal fluxes bounds outflow in both layers.
            double speed = Math.abs(west)+Math.abs(east)+Math.abs(north)+Math.abs(south);
            peak = Math.max(peak,speed/dx+Math.abs(exchange[i]));
        }
        double transport = peak + 4*diffusion + SETTLING;
        return current ? Math.max(transport, pool.courantRate(work)) : transport;
    }

    private void flux(double[] q, int a, int b, double velocity, double dt) {
        double amount = dt*(velocity/dx*(velocity > 0 ? q[a] : q[b]) + diffusion*(q[a]-q[b]));
        work[a] -= amount;
        work[b] += amount;
    }

    private void advect(double[] q, double dt, boolean settling) {
        double[] u = pool.active() ? layerU : this.u;
        double[] v = pool.active() ? layerV : this.v;
        System.arraycopy(q,0,work,0,2*n);
        for (int i = 0; i < n; ++i) {
            if (i >= width) {
                flux(q,i-width,i,u[i],dt);
                flux(q,n+i-width,n+i,-u[i],dt);
            }
            if (i%width != 0) {
                flux(q,i-1,i,v[i],dt);
                flux(q,n+i-1,n+i,-v[i],dt);
            }
            double w = exchange[i] - (settling ? SETTLING : 0);
            double amount = dt*w*(w>0 ? q[i] : q[i+n]);
            work[i] -= amount;
            work[i+n] += amount;
            if (settling) {
                double loss = dt*SETTLING*q[i];
                work[i] -= loss;
                fallen += MASS*loss/n;
                double previous = soil[i];
                double landFraction = 1-water[i];
                soil[i] = Math.min(SOIL_CAPACITY_MM*landFraction, previous + MASS*loss*landFraction);
                // Rain over water, runoff, or inundation of previously wet soil.
                returned += (MASS*loss + previous-soil[i])/n;
                rate[i] += MASS*loss;
            }
        }
        System.arraycopy(work,0,q,0,2*n);
    }

    private void surfaceFlux(int i, double dt, double radiation) {
        double wet = water[i], dry = 1-wet, air = theta[i];
        // Cloud shades the ground by day and reduces radiative cooling at night.
        radiation *= 0.35 + 0.65*Math.exp(-cloudMm(i)/0.25);
        double landHeat = 20*(land[i]-air), seaHeat = 20*(sea[i]-air);
        double available = Math.max(0,radiation)/LV;
        double evap = Math.min(available,0.015*RHO*Math.max(0,saturation(sea[i],1000)-vapour[i]));
        double soilEvap = dry <= 0 || soil[i] <= 0 ? 0 : Math.min(soil[i]/(dry*dt),
                Math.min(available,0.008*RHO*Math.max(0,saturation(land[i],1000)-vapour[i])));
        soil[i] = Math.max(0,soil[i]-dt*dry*soilEvap);
        double dryLoss = SURFACE_LOSS*(land[i]-reference[i]);
        double wetLoss = SURFACE_LOSS*(sea[i]-reference[i]);
        radiationHeat += dt*radiation;
        surfaceLoss += dt*(dry*dryLoss+wet*wetLoss);
        land[i] += dt*(radiation - dryLoss - landHeat - LV*soilEvap)/heatCapacity[i];
        sea[i] += dt*(radiation - wetLoss - seaHeat - LV*evap)/WATER_CAPACITY;
        theta[i] += dt*(dry*landHeat+wet*seaHeat)/(MASS*CP);
        double supply = dt*(dry*soilEvap+wet*evap);
        vapour[i] += supply/MASS;
        evaporated += supply/n;
        oceanSupply += dt*wet*evap/n;
    }

    private static double saturation(double kelvin, double pressureHpa) {
        double c = kelvin-273.15;
        double e = 6.112*Math.exp(17.67*c/(c+243.5));
        return 0.622*e/(pressureHpa-e);
    }

    private void condense(int a, double dt, double cooling, double pressureHpa) {
        double t = theta[a]-cooling;
        if (cloud[a] == 0 && rain[a] == 0 && vapour[a] <= saturation(t,pressureHpa)) return;
        double lower = -cloud[a]-rain[a]*(1-Math.exp(-dt/85));
        double dq = 0;
        // Implicit saturation adjustment includes heating from condensation.
        for (int k=0; k<4; ++k) {
            double temp = t+LV/CP*dq, sat = saturation(temp,pressureHpa);
            double derivative = sat*(1+sat/0.622)*17.67*243.5/((temp-29.65)*(temp-29.65));
            double next = Math.max(lower,Math.min(vapour[a],dq+(vapour[a]-dq-sat)/(1+LV/CP*derivative)));
            // Both bounds are fixed during the solve. An identical iterate
            // (often complete evaporation) would just repeat the same work.
            if (next == dq) break;
            dq = next;
        }
        theta[a] += LV/CP*dq;
        vapour[a] -= dq;
        cloud[a] += dq;
        if (cloud[a] < 0) {
            if (a < n) pool.evaporate(a, -cloud[a], theta[a], LV/CP);
            rain[a] += cloud[a];
            cloud[a] = 0;
        }
        // Autoconversion seeds rain. As the population of falling collectors
        // grows, it sweeps up even sub-threshold liquid. Take the second
        // fraction from the remainder so no step can spend the same water twice.
        double collector = rain[a] / (rain[a] + COLLECTOR_SCALE);
        double converted = Math.max(0, cloud[a] - CLOUD_THRESHOLD) * -Math.expm1(-dt / 50);
        converted += (cloud[a] - converted) * -Math.expm1(-dt * collector * collector / 58);
        cloud[a] -= converted;
        rain[a] += converted;
    }

    private double atmosphericWater() {
        double total = 0;
        for (int i=0; i<2*n; ++i) total += vapour[i]+cloud[i]+rain[i];
        return MASS*total/n;
    }

    private double soilWater() {
        double total = 0;
        for (double amount : soil) total += amount;
        return total/n;
    }

    /**
     * One-way nesting. Relax only the outer skirt towards the coarser air.
     * Offset is the fine centre relative to the parent centre in fine cells.
     * Both grids have already advanced to the same time. No ground state is copied.
     */
    void couple(MoistAtmosphere parent, int offsetX, int offsetZ, double seconds) {
        if (seconds <= 0) return;
        if (!heatStarted) beginHeat();
        nest(parent,offsetX,offsetZ,seconds,false);
    }

    void inherit(MoistAtmosphere parent, int offsetX, int offsetZ) {
        nest(parent,offsetX,offsetZ,0,true);
    }

    private void nest(MoistAtmosphere parent, int offsetX, int offsetZ, double seconds, boolean initial) {
        int border = Math.max(1,width/6);
        double gain = -Math.expm1(-seconds/720);
        double ratio = dx/parent.dx;
        for (int x=0; x<width; ++x) for (int z=0; z<width; ++z) {
            int edge = Math.min(Math.min(x,width-1-x),Math.min(z,width-1-z));
            if (!initial && edge >= border) continue;
            double weight = initial ? 1 : gain*(border-edge)/border;
            // Interpolate parent cell centres, accounting for the half-cell offset.
            double px = parent.width/2 + (offsetX+x-width/2+0.5)*ratio - 0.5;
            double pz = parent.width/2 + (offsetZ+z-width/2+0.5)*ratio - 0.5;
            int ix = (int)Math.floor(px), iz = (int)Math.floor(pz);
            if (ix<0 || iz<0 || ix+1>=parent.width || iz+1>=parent.width) continue;
            int i=x*width+z, j=ix*parent.width+iz;
            double a=px-ix, b=pz-iz;
            for (int k=0;k<=1;k++) {
                int dest=i+k*n, from=j+k*parent.n;
                double dTheta = mix(theta,dest,parent.theta,from,parent.width,a,b,weight);
                double dv = mix(vapour,dest,parent.vapour,from,parent.width,a,b,weight);
                edgeHeat += MASS*(CP*dTheta+LV*dv);
                double dq = dv + mix(cloud,dest,parent.cloud,from,parent.width,a,b,weight)
                        + mix(rain,dest,parent.rain,from,parent.width,a,b,weight);
                lateral += MASS*dq/n;
            }
            mix(pool.b,i,parent.pool.b,j,parent.width,a,b,weight);
            mix(pool.bx,i,parent.pool.bx,j,parent.width,a,b,weight);
            mix(pool.bz,i,parent.pool.bz,j,parent.width,a,b,weight);
            // u and v live on west and north faces, not at cell centres.
            double offset=0.5*(1-ratio);
            if (x>0 && ix+2<parent.width) {
                double fx=a+offset;
                mix(u,i,parent.u,j+(int)fx*parent.width,parent.width,fx-(int)fx,b,weight);
            }
            if (z>0 && iz+2<parent.width) {
                double fz=b+offset;
                mix(v,i,parent.v,j+(int)fz,parent.width,a,fz-(int)fz,weight);
            }
        }
        updateExchange();
        diagnosePressure();
    }

    private static double mix(double[] dest, int i, double[] field, int j,
                              int stride, double x, double z, double gain) {
        double left = field[j]+z*(field[j+1]-field[j]);
        double right = field[j+stride]+z*(field[j+stride+1]-field[j+stride]);
        double delta = gain*((left-dest[i])+x*(right-left));
        dest[i] += delta;
        return delta;
    }

    record Budget(double initial, double evaporated, double air, double fallen, double cfl,
                  double soilStart, double soil, double ocean, double returned,
                  double ventilation, double lateral) {
        double residual() { return air+fallen-initial-evaporated-ventilation-lateral; }
        double combinedResidual() { return air+soil+returned-initial-soilStart-ocean-ventilation-lateral; }
        double error() { return Math.max(Math.abs(residual()),Math.abs(combinedResidual())); }
    }

    private void beginHeat() {
        heatStart = thermalContent();
        radiationHeat = surfaceLoss = upperHeat = edgeHeat = 0;
        heatStarted = true;
    }

    // Sensible heat on both surfaces and in both slabs, plus latent heat of
    // vapour. This is the model's heat inventory, excluding kinetic energy.
    private double thermalContent() {
        double sum = 0;
        for (int i=0; i<n; ++i) {
            double t = reference[i];
            sum += (1-water[i])*heatCapacity[i]*(land[i]-t) + water[i]*WATER_CAPACITY*(sea[i]-t)
                    + MASS*(CP*((theta[i]-t)+(theta[i+n]-t))+LV*(vapour[i]+vapour[i+n]));
        }
        return sum/n;
    }

    record HeatBudget(double change, double radiation, double surfaceLoss, double upper, double edge) {
        double residual() { return change-radiation+surfaceLoss-upper-edge; }
    }

    HeatBudget heatBudget() {
        if (!heatStarted) return new HeatBudget(0,0,0,0,0);
        return new HeatBudget(thermalContent()-heatStart,radiationHeat/n,surfaceLoss/n,upperHeat/n,edgeHeat/n);
    }

    Budget budget() {
        return new Budget(initialWater,evaporated,atmosphericWater(),fallen,maxCourant,
                initialSoil,soilWater(),oceanSupply,returned,ventilation,lateral);
    }

    void write(DataOutput out) throws IOException {
        for (double value : new double[]{initialWater,evaporated,fallen,maxCourant,initialSoil,
                oceanSupply,returned,ventilation,lateral}) out.writeDouble(value);
        for (double[] field : fields) for (double value : field) out.writeDouble(value);
        for (double value : exchange) out.writeDouble(value);
        for (double value : rate) out.writeDouble(value);
    }

    private static double readValue(DataInput in,double min,double max) throws IOException {
        double v = in.readDouble();
        if (!(v>=min && v<=max)) throw new IOException("Invalid atmospheric value");
        return v;
    }

    void read(DataInput in) throws IOException {
        read(in,true);
    }

    void read(DataInput in, boolean withPool) throws IOException {
        heatStarted = false;
        initialWater = readValue(in,0,1e6);
        evaporated = readValue(in,0,1e12);
        fallen = readValue(in,0,1e12);
        maxCourant = readValue(in,0,MAX_OUTFLOW);
        initialSoil = readValue(in,0,SOIL_CAPACITY_MM+1e-6);
        oceanSupply = readValue(in,0,1e12);
        returned = readValue(in,-1e-6,1e12);
        ventilation = readValue(in,-1e12,1e12);
        lateral = readValue(in,-1e12,1e12);
        for (double[] field : fields) {
            boolean temperature = field==theta || field==land || field==sea;
            boolean speed = field==u || field==v;
            double min = temperature?150:speed?-200:0;
            double max = temperature?420:speed?200:field==soil?SOIL_CAPACITY_MM:1;
            if (field==pool.b || field==pool.bx || field==pool.bz) {
                if (!withPool) {
                    Arrays.fill(field,0);
                    continue;
                }
                min = field==pool.b ? 0 : -1e7;
                max = field==pool.b ? ColdPool.MAX_HEAD : 1e7;
            }
            for (int i=0;i<field.length;i++) field[i]=readValue(in,min,max);
        }
        for (int i=0;i<n;i++) exchange[i]=readValue(in,-20,20);
        for (int i=0;i<n;i++) rate[i]=readValue(in,0,1e6);
        pool.refresh();
        if (budget().error()>1e-5) throw new IOException("Invalid water ledger");
    }

    double soilMm(int i) { return soil[i]; }
    double air(int i) { return pool.temperature(i,theta[i]); }
    double surface(int i) { return land[i]*(1-water[i])+sea[i]*water[i]; }
    double humidity(int i) { return Math.min(1,vapour[i]/saturation(air(i),1000)); }
    // The watch is an observation of stored liquid, not a forecast.
    static final double WATCH_MM = 0.8 * MASS * CLOUD_THRESHOLD;
    double cloudMm(int i) { return MASS*(cloud[i]+cloud[i+n]); }
    double rainRate(int i) { return rate[i]; }
    double pressure(int i) { return pressure[i]; }
    double gradientX(int i) { return (pressure[i+width<n ? i+width : i]-pressure[i>=width ? i-width : i])/(2*dx); }
    double gradientZ(int i) { return (pressure[i%width+1<width ? i+1 : i]-pressure[i%width>0 ? i-1 : i])/(2*dx); }
    // Face momentum transports the full 520 m layer. At the ground the
    // heated skin moves relative to that mean, even when the closed domain
    // develops a balancing pressure gradient. Integrate the residual buoyancy
    // work over the same mixing length as verticalMixing. Diagnostic only:
    // never advect water or heat a second time with this boundary velocity.
    private double skinFlow(int i, boolean alongX) {
        int x=i/width, z=i%width;
        double sx = (elevation[x+1<width?i+width:i]-elevation[x==0?i:i-width])/(2*dx);
        double sz = (elevation[z+1<width?i+1:i]-elevation[z==0?i:i-1])/(2*dx);
        double slope = Math.sqrt(sx*sx+sz*sz);
        if (slope < 1e-8 || water[i] == 1) return 0;
        double buoyancy = 9.81*(land[i]-theta[i])/theta[i]*(1-0.5*SURFACE_LAYER/H);
        double work = 2*(0.25*SURFACE_LAYER)*buoyancy*slope/(1+slope*slope);
        return (1-water[i])*Math.copySign(Math.sqrt(Math.abs(work)),work)*(alongX?sx:sz)/slope;
    }

    double front(int i) { return pool.b[i]; }
    double strength(int i) { return Math.hypot(pool.east(i),pool.south(i)); }
    double surfaceEast(int i) { return east(i) + skinFlow(i,true) + pool.east(i); }
    double surfaceSouth(int i) { return south(i) + skinFlow(i,false) + pool.south(i); }

    double east(int i) { return 0.5*(u[i]+(i+width<n ? u[i+width] : 0)); }
    double south(int i) { return 0.5*(v[i]+(i%width+1<width ? v[i+1] : 0)); }
    double up(int i) { return H*exchange[i]; }
}
