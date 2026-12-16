/* Shared scenario inputs and sampling clock for the viewer and regression checks. */
const WeatherExperiment = (() => {
    "use strict";
    const {Slice,nx} = typeof module === "undefined" ? WeatherSlice : require("./slice.js");
    const interval = 40, frames = 7200 / interval;
    // Water at the top of 32 sampled columns per z, from z=60 to -64 in Windward Cove.
    const wetByZ = [31,31,32,32,32,32,30,30,25,21,16,14,4,0,0,0,0,0,0,0,0,0,0,0,0,0,0,0,0,0,0,0];
    const coast = Array.from({length:nx}, (_,i) => +(i < nx/2));
    const surfaces = {
        coast, mirror:[...coast].reverse(), flat:Array(nx).fill(0),
        island:coast.map((_,i) => +(i < nx/4 || i >= nx*3/4)),
        bay:wetByZ.flatMap(count => [count/32, count/32]), generator:Array(nx).fill(1)
    };

    function* simulate(surface, options = {}) {
        const water = typeof surface === "string" ? surfaces[surface] : surface;
        if (!water) throw new Error("Unknown surface");
        const s = new Slice({...options, water});
        for (let n = 0; n <= frames; n++) {
            const target = n*interval;
            while (target - s.time > 1e-8) s.step(target - s.time);
            // Mutable solver, callers retaining history need to copy the fields they use.
            yield {s, stats:s.inspect(), n};
        }
    }

    return {interval, frames, surfaces, simulate};
})();
if (typeof module !== "undefined") module.exports = WeatherExperiment;
