package com.aerodynamics4mc.block;

import java.util.List;

/** Well-mixed cabin, outdoor pressure ports and a finite thermal mass. SI units except gameSeconds. */
public final class RoomHeat {
    private static final double DENSITY = 1.2;
    private static final double AIR_CAPACITY = DENSITY * 1004;
    private static final double DISCHARGE = 0.65;
    // Effective sensible heat, shell conductance and time scale are gameplay parameters.
    private static final double FIRE_WATTS = 24_000;
    // Effective heat retained per unshaded square metre at clear noon (game tuning).
    private static final double GLASS_WATTS = 850;
    private static final double WALL_WATTS_PER_K = 8;
    private static final double THERMAL_SECONDS_PER_SECOND = 6;

    private RoomHeat() {}

    public record Port(double height, double pressurePa) {}

    /** One port per square metre. Signed fluxes are positive inward, in the order supplied. */
    public record Result(double insideK, double exchange, double[] fluxes) {}

    private static double flux(double head) {
        return Math.copySign(DISCHARGE * Math.sqrt(2 * Math.abs(head) / DENSITY), head);
    }

    private static double balance(List<Port> ports, double outside, double inside, double[] flows) {
        if (ports.size() < 2) return 0;
        double low = Double.POSITIVE_INFINITY;
        double high = Double.NEGATIVE_INFINITY;
        double buoyancy = DENSITY * 9.81 * (inside - outside) / inside;
        double reference = ports.get(0).height;
        for (int i = 0; i < flows.length; i++) {
            var port = ports.get(i);
            flows[i] = port.pressurePa - buoyancy * (port.height - reference);
            low = Math.min(low, flows[i]);
            high = Math.max(high, flows[i]);
        }
        // Solve for the room reference pressure at zero net mass flux.
        for (int step = 0; step < 48 && low < high; step++) {
            double neutral = (low + high) * .5;
            double net = 0;
            for (double head : flows) net += flux(head - neutral);
            if (net > 0) low = neutral;
            else high = neutral;
        }
        double incoming = 0;
        for (int i = 0; i < flows.length; i++) {
            flows[i] = flux(flows[i] - (low + high) * .5);
            incoming += Math.max(0, flows[i]);
        }
        return incoming;
    }

    // The atmosphere subtracts mean radiative losses. Here the walls already
    // dissipate that heat, so use only the incident component, with the same cloud law.
    static double sunlight(long dayTime, boolean sky, double cloudMm, double rainFraction) {
        long phase = Math.floorMod(dayTime, 24_000L);
        if (!sky || phase >= 12_000 || !Double.isFinite(cloudMm + rainFraction)) return 0;
        double clear = Math.sin(phase * Math.PI / 12_000);
        double cloud = .35 + .65 * Math.exp(-Math.max(0, cloudMm) / .25);
        return clear * cloud * (1 - .65 * Math.min(1, Math.max(0, rainFraction)));
    }

    static double solarWatts(int exposedRoof, double sunlight) {
        return exposedRoof * GLASS_WATTS * sunlight;
    }

    public static Result advance(int volume, int walls, int fires, List<Port> ports,
                                 double outsideK, double insideK, double gameSeconds) {
        return advance(volume, walls, fires, ports, outsideK, insideK, gameSeconds, 0);
    }

    static Result advance(int volume, int walls, int fires, List<Port> ports, double outsideK,
                          double insideK, double gameSeconds, double solarWatts) {
        double[] flows = new double[ports.size()];
        // Integrate losses exponentially. Re-evaluate stack pressure as the room warms or cools.
        while (gameSeconds > 0) {
            double dt = Math.min(.5, gameSeconds);
            double exchange = balance(ports, outsideK, insideK, flows);
            double conductance = WALL_WATTS_PER_K * walls + AIR_CAPACITY * exchange;
            double target = outsideK + (FIRE_WATTS * fires + solarWatts) / conductance;
            insideK += (target - insideK) * -Math.expm1(-dt * THERMAL_SECONDS_PER_SECOND
                    * conductance / (AIR_CAPACITY * volume));
            gameSeconds -= dt;
        }
        return new Result(insideK, balance(ports, outsideK, insideK, flows), flows);
    }
}
