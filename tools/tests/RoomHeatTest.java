package com.aerodynamics4mc.block;

import java.util.List;
import java.util.Locale;

public final class RoomHeatTest {
    private static void check(boolean ok, String message) {
        if (!ok) throw new AssertionError(message);
    }

    private static RoomHeat.Result run(double start, int fires, double seconds, RoomHeat.Port... holes) {
        var result = RoomHeat.advance(100, 130 - holes.length, fires, List.of(holes), 290, start, seconds);
        double net = 0;
        for (double flow : result.fluxes()) net += flow;
        check(Math.abs(net) < 1e-6, "mass balance " + net);
        return result;
    }

    public static void main(String[] args) {
        var low = new RoomHeat.Port(1, 0);
        var high = new RoomHeat.Port(4, 0);
        var inlet = new RoomHeat.Port(1, WindPressure.port(2));
        var outlet = new RoomHeat.Port(1, WindPressure.port(-2));
        double noon = RoomHeat.sunlight(6000, true, 0, 0);
        check(noon == 1 && RoomHeat.sunlight(18000, true, 0, 0) == 0
                && RoomHeat.sunlight(6000, false, 0, 0) == 0, "solar clock");
        check(RoomHeat.sunlight(24000 + 6000, true, 0, 0) == noon
                && RoomHeat.sunlight(3000, true, 0, 0) < noon, "daylight cycle");
        check(RoomHeat.sunlight(6000, true, 1, 0) < .4 && RoomHeat.sunlight(6000, true, 0, 1) < .4,
                "weather attenuation");
        double sun = RoomHeat.solarWatts(30, noon);
        var closed = RoomHeat.advance(105, 140, 0, List.of(high, high), 285, 285, 60, sun);
        var growing = RoomHeat.advance(105, 139, 0, List.of(low, high, high), 285, 285, 60, sun);
        var night = RoomHeat.advance(105, 139, 0, List.of(low, high, high), 285, growing.insideK(), 60, 0);
        check(closed.insideK() > 301.15 && growing.insideK() > 291.15 && growing.insideK() < 301.15
                && growing.exchange() > .2 && night.insideK() < 286, "greenhouse heat and ventilation");
        check(RoomHeat.advance(105, 140, 0, List.of(), 285, 285, 60, RoomHeat.solarWatts(0, noon))
                .insideK() == 285, "shade");
        System.out.printf(Locale.ROOT, "GREENHOUSE_HEAT_PASS calm at 60s closed=%.2f C open=%.2f C night=%.2f C%n",
                closed.insideK()-273.15, growing.insideK()-273.15, night.insideK()-273.15);
        var sealed = run(290, 1, 60);
        var windows = run(290, 1, 60, low, low);
        var stack = run(290, 1, 60, low, high);
        var cross = run(290, 1, 60, inlet, outlet);
        check(sealed.exchange() == 0 && windows.exchange() == 0, "invented driving pressure");
        check(run(290, 0, 60, low, high).exchange() == 0, "cold stack moved air");
        check(run(305, 1, 12, high).exchange() == 0, "unbalanced single vent");
        check(stack.fluxes()[0] > 0 && stack.fluxes()[1] < 0, "stack reversed");
        check(run(280, 0, 0, low, high).fluxes()[0] < 0, "cold air did not sink");
        check(stack.insideK() < sealed.insideK() - 4 && cross.insideK() < sealed.insideK() - 4, "ventilation");
        check(run(310, 0, 10, low, high).insideK() < run(310, 0, 10).insideK(), "cooling");
        check(run(290, 1, 5).insideK() < sealed.insideK(), "instant heating");
        check(run(300, 1, 0, outlet, inlet).fluxes()[0] < 0, "wind reversal");
        check(run(300, 1, 0, low, new RoomHeat.Port(4, WindPressure.port(3))).fluxes()[0] < 0, "wind beats stack");
        check(Math.abs(run(305, 1, 0, low, high).exchange()
                - run(305, 1, 0, new RoomHeat.Port(301, 0), new RoomHeat.Port(304, 0)).exchange()) < 1e-9, "height offset");
        var extreme = run(290, 1, 60, new RoomHeat.Port(4, WindPressure.port(40)), low, low, high);
        check(extreme.insideK() > 290 && extreme.insideK() < 292, "strong wind unstable");
        System.out.printf(Locale.ROOT, "ROOM_HEAT_PASS 60s sealed=+%.2f K cross=+%.2f K stack=+%.2f K still-air Q=%.3f m3/s%n",
                sealed.insideK() - 290, cross.insideK() - 290, stack.insideK() - 290, stack.exchange());
    }
}
