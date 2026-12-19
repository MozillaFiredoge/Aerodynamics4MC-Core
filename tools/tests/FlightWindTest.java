package com.aerodynamics4mc.block;

import static com.aerodynamics4mc.block.FlightWind.Advice.*;

public final class FlightWindTest {
    public static void main(String[] args) {
        // A south-facing dial looks back from the bow of a northbound ship.
        var departure = FlightWind.measure(.02, .06, 0, -1, 0, -.8);
        check(departure.preview() && departure.along() == 1 && departure.advice() == OPEN, "bow preview");
        var outbound = FlightWind.measure(0, -2, 0, -1, 0, -1);
        check(!outbound.preview() && outbound.along() == 1 && outbound.advice() == OPEN, "outrunning a tailwind");
        var returning = FlightWind.measure(0, 2, 0, -1, 0, -1);
        check(!returning.preview() && returning.along() == -1 && returning.advice() == STOW, "reverse travel");
        var diagonal = FlightWind.measure(3, 4, 0, 2, -1, 0);
        check(diagonal.speed() == 5 && diagonal.along() == 1.6 && diagonal.advice() == OPEN, "track projection");
        var across = FlightWind.measure(1, 0, 0, -2, 0, -1);
        check(across.along() == 0 && across.advice() == TRIM, "crosswind");
        check(FlightWind.measure(0, .2, 0, .05, 0, -1).advice() == STOW, "light wind");
        check(FlightWind.measure(0, 14, 0, 1, 0, 1).advice() == FAST, "speed cutoff");
        check(FlightWind.measure(0, 0, 0, 1, 0, 0) == null, "vertical bow");
        check(FlightWind.measure(0, Double.NaN, 0, 1, 0, 1) == null, "invalid speed");
        System.out.println("FLIGHT_WIND_PASS bow preview, reverse, natural wind, crosswind and speed cutoff");
    }

    private static void check(boolean ok, String reason) {
        if (!ok) throw new AssertionError(reason);
    }
}
