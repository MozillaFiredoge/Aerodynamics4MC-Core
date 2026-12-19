package com.aerodynamics4mc.compat.createaeronautics;

public final class CruiseAssistTest {
    private static void check(boolean condition, String message) {
        if (!condition) throw new AssertionError(message);
    }

    private static double pass(CruiseAssist assist, double thrust, double speed, double wind, double area) {
        assist.begin(0, -thrust, 0, -speed);
        assist.receive(0, -wind, 0, 1, area);
        return assist.force(100);
    }

    public static void main(String[] args) {
        CruiseAssist assist = new CruiseAssist();
        double tail = pass(assist, 100, 2, 0.8, 24);
        check(tail > pass(assist, 100, 2, 0.8, 4), "exposed sail area");
        check(tail > pass(assist, 100, 2, 0.4, 24), "tailwind strength");
        check(tail > pass(assist, 100, 0.2, 0.8, 24), "gentle launch");
        check(tail > 0 && pass(assist, 100, 2, 5, 6000) < 35, "bounded cruise gain");
        check(Math.abs(4 * pass(assist, 100, 8, 0.8, 24) - tail) < 1e-8, "bounded cruise power");
        check(pass(assist, 0, 2, 1, 24) == 0, "coasting");
        check(pass(assist, 100, 0, 1, 24) == 0, "stationary");
        check(pass(assist, 100, -2, 1, 24) == 0, "braking");
        check(pass(assist, 100, 2, 0, 24) == 0, "calm");
        check(pass(assist, 100, 2, -1, 24) == 0, "headwind");
        assist.begin(100, 0, 2, 0);
        assist.receive(0, 5, 0.6, 0.8, 24);
        assist.receive(5, 0, 0, 1, 24);
        assist.receive(1, -2, 0.6, 0.8, 24);
        check(assist.force(100) == 0, "crosswind, feathered and backwinded sails");
        assist.receive(0.8, 4, -1, 0, 24);
        check(assist.force(100) == tail && assist.east() == 1 && assist.south() == 0, "rotated course");
        check(assist.force(200) < tail, "cargo mass");
        assist.begin(-60, 80, -1.2, 1.6);
        assist.receive(-0.48, 0.64, 0.6, -0.8, 24);
        check(Math.abs(assist.force(100) - tail) < 1e-8, "diagonal cruise");
        check(CruiseAssist.floatingResponse(1.8) == 1 && CruiseAssist.floatingResponse(2.5) == 0
                && Math.abs(CruiseAssist.floatingResponse(2.15) - 0.5) < 1e-8, "Levitite transition");
        check(CruiseAssist.speedResponse(6) == 1 && CruiseAssist.speedResponse(10) == 0.5
                && CruiseAssist.speedResponse(14) == 0 && CruiseAssist.speedResponse(50) == 0, "speed limit");
        System.out.println("Cruise assist checks passed");
    }
}
