"use strict";
const assert = require("node:assert/strict");
const {Slice, nx, nz, sx} = require("../slice.js");
const {simulate, surfaces, frames} = require("../experiment.js");

function run(name, surface, options) {
    const series = [];
    let peak = 0, cfl = 0, error = 0, cloudAt = 0, rainAt = 0;
    for (const {s, stats:m, n} of simulate(surface, options)) {
        assert.ok(m.maxDiv < 1e-10, "pressure projection");
        assert.ok(m.peakCfl <= 0.78, "scalar stability bound");
        assert.ok(Math.abs(m.balance) < 1e-9, "water balance");
        for (const f of [s.vapour, s.cloud, s.rain]) {
            for (const value of f) assert.ok(value >= -1e-14 && Number.isFinite(value));
        }
        if (!n) assert.ok(m.air === m.vapour && !m.maxU && !m.maxW && !m.fallen);
        if (m.maxCloud >= 0.01 && !cloudAt) cloudAt = m.time;
        if (m.rate >= 0.01 && !rainAt) rainAt = m.time;
        peak = Math.max(peak, m.rate);
        cfl = Math.max(cfl, m.peakCfl);
        error = Math.max(error, Math.abs(m.balance));
        series.push(m);
    }
    const m = series.at(-1);
    assert.equal(m.time, 7200);
    console.log(name.padEnd(13), [m.deltaT,m.deltaP,m.low,m.high,peak,m.fallen,cfl].map(x =>
        x.toFixed(5).padStart(10)).join(" "), error.toExponential(2), cloudAt, rainAt);
    return series;
}

console.log("case         ΔT(K)       Δp(Pa)   u(low)    u(high)    peak mm/h  mean mm   max CFL  residual(mm) cloud(s) rain(s)");
const wet = run("coast", "coast");
const reversed = run("mirror", "mirror");
for (let i = 0; i <= frames; ++i) {
    for (const key of ["low","high","deltaT","deltaP"]) assert.ok(Math.abs(wet[i][key]+reversed[i][key]) < 1e-7, key);
    for (const key of ["rate","fallen"]) assert.ok(Math.abs(wet[i][key]-reversed[i][key]) < 1e-7, key);
}
assert.ok(wet.at(-1).low > 0 && wet.at(-1).high < 0 && wet.at(-1).fallen > 0);
for (const quiet of [run("land","flat"), run("no heat","coast",{sunlight:0}), run("water","generator")]) {
    for (const m of quiet) {
        assert.equal(m.maxU,0);
        assert.equal(m.maxW,0);
        assert.equal(m.fallen,0);
    }
}
const dry = run("dry","coast",{humidity:0.45});
assert.ok(dry.at(-1).low > 0 && dry.at(-1).fallen === 0);
assert.equal(surfaces.bay.reduce((a,b) => a+b)/nx,330/1024);
assert.ok(run("bay","bay").at(-1).maxU > 0);
const island = run("island","island");
for (const m of island) assert.ok(Math.abs(m.low) < 1e-10);
assert.ok(island.at(-1).maxU > 0);
assert.ok(run("no evap","coast",{evaporation:false}).at(-1).fallen > 0);
run("high flux","coast",{sunlight:1100,humidity:0.99});

// Separate numerical stress test. A strong initial circulation should shorten dt.
const trial = new Slice();
for (let j = 0; j < nz; ++j) for (let i = 1; i < nx; ++i)
    trial.u[j*sx+i] = 50*Math.sin(Math.PI*i/nx)*Math.cos(Math.PI*(j+0.5)/nz);
const dt = trial.step();
assert.ok(dt < 4 && trial.cfl <= 0.78);
assert.ok(Math.abs(trial.waterBudget().balance) < 1e-9);
console.log("PASS    high-speed stress dt =",dt.toFixed(5),"s, CFL bound =",trial.cfl.toFixed(5));

// Optional time-step refinement compares the same moments, not the largest rain burst.
if (process.argv.includes("--timesteps")) {
    console.log("step(s) time(s) u(low) u(high) dT(K) dp(Pa) rate(mm/h) fallen(mm) maxCFL");
    for (const dt of [4, 2, 1]) {
        const model = new Slice();
        for (const time of [3600, 4200, 7200]) {
            while (model.time < time-1e-8) model.step(Math.min(dt,time-model.time));
            const m = model.inspect();
            console.log(dt,time,...[m.low,m.high,m.deltaT,m.deltaP,m.rate,m.fallen,m.peakCfl].map(v=>v.toFixed(6)));
            assert.ok(m.low > 0 && m.high < 0 && m.fallen > 0 && Math.abs(m.balance) < 1e-9);
        }
    }
}
