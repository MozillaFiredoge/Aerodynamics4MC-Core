/* An isolated cross section for testing the origin of wind and precipitation.
 * SI throughout. Water species are kg per kg dry air. x is horizontal, z points up.
 * There are no timers for weather events, wind inputs, random perturbations or seeds.
 */
const WeatherSlice = (() => {
    "use strict";
    const nx = 64, nz = 24, sx = nx + 1;
    const dx = 120, dz = 60, g = 9.81, cp = 1004, lv = 2.5e6, rho = 1.12;
    const baseT = 298.15, lapseTheta = 0.0035;
    const diffusivity = 8, fallSpeed = 3.8;
    const field = () => new Float64Array(sx * (nz + 1));
    const row = () => new Float64Array(nx);
    const refTheta = [], exner = [], pressure = [];
    for (let j = 0; j < nz; ++j) {
        const z = (j + 0.5) * dz;
        refTheta.push(baseT + lapseTheta * z);
        exner.push(1 - g * z / (cp * baseT));
        pressure.push(1000 * exner[j] ** (cp / 287));
    }

    // Bolton saturation vapour pressure over liquid water, in hPa. See README.
    function saturation(T, p) {
        const c = T - 273.15;
        const e = 6.112 * Math.exp(17.67 * c / (c + 243.5));
        return 0.622 * e / (p - e);
    }

    // Both components live on faces. The discrete pressure and divergence operators
    // use the same stencil, with impermeable walls and zero normal pressure derivative.
    // Separate the vertical Neumann modes, then solve one tridiagonal system per mode.
    const Dxx = 1 / (dx * dx), Dzz = 1 / (dz * dz);
    // Solve the even and odd horizontal parts separately. Identical arithmetic
    // at mirror-image points avoids seeding convection with a sweep direction.
    const half = nx/2;
    function factors(lambda, odd) {
        const inv = new Float64Array(half);
        const start = lambda === 0 && !odd ? 1 : 0; // pressure datum
        for (let i = start; i < half; ++i) {
            const diagonal = i === 0 ? 1 : i < half-1 ? 2 : odd ? 3 : 1;
            inv[i] = 1 / (lambda + diagonal*Dxx - (i > start ? Dxx*Dxx*inv[i-1] : 0));
        }
        return inv;
    }
    const modes = Array.from({length:nz}, (_, k) => {
        const phi = Array.from({length:nz}, (_, j) =>
            Math.sqrt((k ? 2 : 1) / nz) * Math.cos(Math.PI * k * (j + 0.5) / nz));
        const lambda = 4 * Dzz * Math.sin(Math.PI * k / (2 * nz)) ** 2;
        return {phi, even:factors(lambda,false), odd:factors(lambda,true)};
    });

    function project(u, w, dt, p, rhs, mode) {
        p.fill(0);
        for (let j = 0; j < nz; ++j) for (let i = 0; i < nx; ++i) {
            const a = j * sx + i;
            rhs[a] = -((u[a+1] - u[a]) / dx + (w[a+sx] - w[a]) / dz) * rho / dt;
        }
        for (const {phi, even, odd} of modes) {
            mode.fill(0);
            for (let j = 0; j < nz; ++j) for (let i = 0; i < nx; ++i)
                mode[i] += phi[j] * rhs[j*sx+i];
            let sum = 0, difference = 0;
            for (let l = 0; l < half; ++l) {
                const r = nx-1-l;
                sum = ((mode[l]+mode[r])*0.5 + Dxx*sum)*even[l];
                difference = ((mode[l]-mode[r])*0.5 + Dxx*difference)*odd[l];
                mode[l] = sum;
                mode[r] = difference;
            }
            sum = difference = 0;
            for (let l = half-1; l >= 0; --l) {
                const r = nx-1-l;
                sum = mode[l]+even[l]*Dxx*sum;
                difference = mode[r]+odd[l]*Dxx*difference;
                mode[l] = sum+difference;
                mode[r] = sum-difference;
            }
            for (let j = 0; j < nz; ++j) for (let i = 0; i < nx; ++i)
                p[j*sx+i] += phi[j] * mode[i];
        }
        for (let j = 0; j < nz; ++j) for (let i = 0; i < nx; ++i) {
            const a = j*sx+i;
            if (i) u[a] -= (p[a]-p[a-1]) * dt / (rho * dx);
            if (j) w[a] -= (p[a]-p[a-sx]) * dt / (rho * dz);
        }
    }

    function sample(f, i, xShift, z, width, height) {
        // Interpolate relative to the original face to preserve left/right symmetry.
        const dir = xShift < 0 ? -1 : 1;
        const distance = Math.min(Math.abs(xShift), dir < 0 ? i : width-1-i);
        const jump = Math.floor(distance), tx = distance-jump;
        z = Math.max(0, Math.min(height-1, z));
        const j = Math.min(height-2, Math.floor(z)), tz = z-j;
        const a = i+dir*jump+j*sx, b = tx ? a+dir : a;
        return (f[a]*(1-tx)+f[b]*tx)*(1-tz) + (f[a+sx]*(1-tx)+f[b+sx]*tx)*tz;
    }

    class Slice {
        constructor({water, humidity = 0.95, sunlight = 620, evaporation = true} = {}) {
            this.water = water ? Float64Array.from(water) : row().map((_,i) => +(i < nx/2));
            if (this.water.length !== nx || !this.water.every(x => x >= 0 && x <= 1))
                throw new Error("Expected 64 water fractions between 0 and 1");
            if (!(humidity >= 0 && humidity <= 1)) throw new Error("Invalid initial vapour fraction");
            this.sunlight = sunlight;
            this.evaporation = evaporation;
            this.time = this.cfl = this.peakCfl = this.steps = this.evaporated = 0;
            this.u = field(); this.w = field(); this.p = field();
            this.du = field(); this.dw = field(); this.rhs = field(); this.mode = row();
            this.theta = field(); this.vapour = field(); this.cloud = field(); this.rain = field();
            this.b = field(); this.work = field();
            this.surface = row().fill(baseT);
            this.fallen = row(); this.rate = row();
            for (let j = 0; j < nz; ++j) {
                const q = humidity * saturation(refTheta[j] * exner[j], pressure[j]);
                for (let i = 0; i < nx; ++i) {
                    this.theta[j*sx+i] = refTheta[j];
                    this.vapour[j*sx+i] = q;
                }
            }
            this.initial = this.waterBudget().air;
        }

        // A well-mixed surface slab. Identical incident energy, different heat capacities.
        // Only water can evaporate here, and only out of the available radiative energy.
        surfaceFlux(dt) {
            for (let i = 0; i < nx; ++i) {
                const wet = this.water[i], T = this.surface[i];
                const capacity = 115000 * (1-wet) + 4180000 * wet;
                const air = baseT + (this.theta[i] - refTheta[0]);
                const sensible = 22 * (T - air);
                const demand = rho * 0.014 * Math.max(0, saturation(T, 1000) - this.vapour[i]);
                const evap = this.evaporation ? wet * Math.min(this.sunlight / lv, demand) : 0;
                this.surface[i] += dt * (this.sunlight - 7 * (T-baseT) - sensible - lv*evap) / capacity;
                this.theta[i] += dt * sensible / (rho * dz * cp * exner[0]);
                this.vapour[i] += dt * evap / (rho * dz);
                this.evaporated += dt * evap / nx;
            }
        }

        // Only horizontal buoyancy differences drive this closed slice. Remove the mean
        // of each height (absorbed into the hydrostatic reference pressure).
        buoyancy() {
            const {theta, vapour, cloud, rain, b} = this;
            for (let j = 0; j < nz; ++j) {
                const r = j*sx;
                let sum = 0;
                for (let i = 0; i < nx; ++i) {
                    const a = r+i;
                    b[a] = g*((theta[a]-refTheta[j])/baseT + 0.61*vapour[a] - cloud[a] - rain[a]);
                }
                const ref = 0.5*(b[r]+b[r+nx-1]);
                for (let i = 0; i < half; ++i) sum += (b[r+i]-ref) + (b[r+nx-1-i]-ref);
                const mean = ref + sum / nx;
                for (let i = 0; i < nx; ++i) b[r+i] -= mean;
            }
        }

        // Match momentum mixing to the scalar eddy diffusivity (Prandtl number 1).
        // Normal wall velocities stay zero. Tangential velocity uses free slip.
        mixVelocity(v, dt, vertical) {
            const tmp = this.work;
            tmp.set(v);
            const width = vertical ? nx : nx+1;
            for (let j = vertical ? 1 : 0; j < nz; ++j) {
                for (let i = vertical ? 0 : 1; i < nx; ++i) {
                    const a = j*sx+i;
                    const left = i === 0 ? a : a-1;
                    const right = i+1 === width ? a : a+1;
                    const down = j === 0 ? a : a-sx;
                    const up = j+1 === nz && !vertical ? a : a+sx;
                    v[a] += dt*diffusivity*(Dxx*(tmp[left]+tmp[right]-2*tmp[a])
                        + Dzz*(tmp[down]+tmp[up]-2*tmp[a]));
                }
            }
        }

        momentum(dt) {
            const {u,w,du,dw,b} = this;
            for (let j = 0; j < nz; ++j) for (let i = 0; i < nx; ++i) {
                const a = j*sx+i;
                if (i) {
                    const vz = 0.25*((w[a]+w[a-1])+(w[a+sx]+w[a+sx-1]));
                    const vx = sample(u, i, -dt*u[a]/dx, j-dt*vz/dz, nx+1, nz);
                    du[a] = vx / (1 + dt * (1/1800 + (j === 0 ? 1/400 : 0)));
                }
                if (j) {
                    const vx = 0.25*((u[a]+u[a+1])+(u[a-sx]+u[a+1-sx]));
                    const vz = sample(w, i, -dt*vx/dx, j-dt*w[a]/dz, nx, nz+1);
                    dw[a] = (vz + dt*0.5*(b[a]+b[a-sx])) / (1+dt/1800);
                }
            }
            this.mixVelocity(du,dt,false);
            this.mixVelocity(dw,dt,true);
            project(du, dw, dt, this.p, this.rhs, this.mode);
            // Upper bound on outgoing scalar flux, including settling and diffusion.
            let peak = 0;
            for (let j = 0; j < nz; ++j) for (let i = 0; i < nx; ++i) {
                const a = j*sx+i;
                const h = (Math.max(0,-du[a]) + Math.max(0,du[a+1])) / dx;
                const v = (Math.max(0,-dw[a]) + Math.max(0,dw[a+sx]) + fallSpeed) / dz;
                peak = Math.max(peak, h+v);
            }
            return dt * (peak + 2*diffusivity*(Dxx+Dzz));
        }

        // Each shared face contributes equal and opposite changes to its neighbours.
        transport(q, dt, thermal = false, settle = 0) {
            const {u, w, work} = this;
            work.set(q);
            for (let j = 0; j < nz; ++j) {
                const refJump = thermal && j ? refTheta[j]-refTheta[j-1] : 0;
                let incoming = 0;
                for (let i = 0; i < nx; ++i) {
                    const a = j*sx+i;
                    let outgoing = 0;
                    if (i+1 < nx) {
                        const v = u[a+1];
                        outgoing = dt * (v*(v>0 ? q[a] : q[a+1])/dx + diffusivity*Dxx*(q[a]-q[a+1]));
                    }
                    work[a] += incoming - outgoing;
                    incoming = outgoing;
                    if (j) {
                        const v = w[a]-settle;
                        const flux = dt * (v*(v>0 ? q[a-sx] : q[a])/dz
                            + diffusivity*Dzz*(q[a-sx]-q[a]+refJump));
                        work[a-sx] -= flux;
                        work[a] += flux;
                    } else if (settle) {
                        const mass = dt*settle*rho*q[a];
                        this.fallen[i] += mass;
                        this.rate[i] = mass*3600/dt;
                        work[a] -= mass/(rho*dz);
                    }
                }
            }
            q.set(work);
        }

        phaseChanges(dt) {
            const {theta, vapour, cloud, rain} = this;
            for (let j = 0; j < nz; ++j) for (let i = 0; i < nx; ++i) {
                const a = j*sx+i;
                const T = theta[a]*exner[j], p = pressure[j];
                let sat = saturation(T,p);
                if (vapour[a] > sat || cloud[a] > 0 || rain[a] > 0) {
                    // Solve qv - dq = qsat(T + Lv/cp * dq). Evaporate cloud first.
                    const limit = -cloud[a]-rain[a]*(1-Math.exp(-dt/85));
                    let dq = 0;
                    for (let k = 0; k < 4; ++k) {
                        const temp = T + lv/cp*dq;
                        sat = saturation(temp,p);
                        const derivative = sat*(1+sat/0.622)*17.67*243.5/(temp-29.65)**2;
                        dq = Math.max(limit, Math.min(vapour[a], dq+(vapour[a]-dq-sat)/(1+lv/cp*derivative)));
                    }
                    vapour[a] -= dq;
                    theta[a] += dq*lv/(cp*exner[j]);
                    cloud[a] += dq;
                    if (cloud[a] < 0) {
                        rain[a] += cloud[a];
                        cloud[a] = 0;
                    }
                    // Bulk conversion is a closure, not a specified rain rate.
                    const converted = Math.max(0,cloud[a]-0.00035)*(1-Math.exp(-dt/150));
                    cloud[a] -= converted;
                    rain[a] += converted;
                }
            }
        }

        step(maxDt = 4) {
            if (!(this.sunlight >= 0 && this.sunlight <= 1100 && maxDt > 0))
                throw new RangeError("Invalid heat flux or time step");
            this.buoyancy();
            let dt = Math.min(4,maxDt);
            for (;;) {
                this.cfl = this.momentum(dt);
                if (this.cfl <= 0.78) break;
                dt *= 0.7 / this.cfl;
                if (!(dt > 1e-6)) throw new Error("Step did not converge");
            }
            this.peakCfl = Math.max(this.peakCfl, this.cfl);
            [this.u,this.du] = [this.du,this.u];
            [this.w,this.dw] = [this.dw,this.w];
            this.transport(this.theta,dt,true);
            this.transport(this.vapour,dt);
            this.transport(this.cloud,dt);
            this.transport(this.rain,dt,false,fallSpeed);
            this.surfaceFlux(dt);
            this.phaseChanges(dt);
            this.steps++;
            this.time += dt;
            return dt;
        }

        waterBudget() {
            let vapour = 0, cloud = 0, rain = 0, fallen = 0;
            for (let j = 0; j < nz; ++j) for (let i = 0; i < nx; ++i) {
                const a = j*sx+i;
                vapour += this.vapour[a];
                cloud += this.cloud[a];
                rain += this.rain[a];
            }
            for (const amount of this.fallen) fallen += amount;
            const scale = rho*dz / nx;
            const air = scale*(vapour+cloud+rain);
            return {air, vapour:scale*vapour, cloud:scale*cloud, rain:scale*rain, fallen:fallen/nx,
                balance:air+fallen/nx-(this.initial ?? air)-this.evaporated};
        }

        // Probe the centres of the two halves, interpolating equally on both sides.
        contrast(q) {
            const l = nx/4, r = 3*nx/4;
            return 0.5*((q[r]+q[r-1]) - (q[l]+q[l-1]));
        }

        inspect() {
            let low = 0, high = 0, maxW = 0, maxU = 0, maxCloud = 0, maxDiv = 0;
            for (let j = 0; j < nz; ++j) {
                const r = j*sx;
                if (j < 3) low += this.u[r+nx/2]/3;
                if (j >= nz-6) high += this.u[r+nx/2]/6;
                for (let i = 0; i < nx; ++i) {
                    const a = i+r;
                    maxU = Math.max(maxU,Math.abs(this.u[a]));
                    maxW = Math.max(maxW,this.w[a]);
                    maxCloud = Math.max(maxCloud,this.cloud[a]*1000);
                    const div = (this.u[a+1]-this.u[a])/dx + (this.w[a+sx]-this.w[a])/dz;
                    maxDiv = Math.max(maxDiv, Math.abs(div));
                }
            }
            return {time:this.time, low, high, maxU, maxW, maxDiv, maxCloud,
                deltaT:this.contrast(this.surface),
                deltaP:this.contrast(this.p), rate:Math.max(...this.rate), peakCfl:this.peakCfl,
                ...this.waterBudget()};
        }
    }

    return {Slice,nx,nz,sx,dx,dz,exner,refTheta,baseT,saturation};
})();
if (typeof module !== "undefined") module.exports = WeatherSlice;
