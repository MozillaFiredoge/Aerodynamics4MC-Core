package com.aerodynamics4mc.runtime;

import com.aerodynamics4mc.vehicle.SailControl;
import com.aerodynamics4mc.vehicle.SailboatEntity;
import com.aerodynamics4mc.vehicle.SailingPhysics;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.phys.Vec3;

import static com.aerodynamics4mc.vehicle.SailingPhysics.*;

final class SailingRuntimeTest {
    private static void check(boolean ok, String reason) {
        if (!ok) throw new AssertionError(reason);
    }

    static void run(SailboatEntity boat, ServerPlayer helm) {
        check(boat.setting() == LOWERED, "An empty boat must be furled");
        new SailControl(boat.getId(), (byte) AUTO).handle(helm);
        check(boat.setting() == LOWERED, "A nearby player cannot hoist the sail");
        check(helm.startRiding(boat, true), "Could not board the crafted dinghy");
        int id = boat.getId();
        new SailControl(id, (byte) AUTO).handle(helm);
        check(boat.setting() == AUTO, "Helm could not hoist");
        new SailControl(id + 1, (byte) 35).handle(helm);
        new SailControl(id, (byte) 99).handle(helm);
        new SailControl(id, (byte) -2).handle(helm);
        check(boat.setting() == AUTO, "Wrong boat or invalid trim accepted");
        var passenger = new WindTunnelRuntimeTest.TestPlayer(helm.serverLevel());
        check(passenger.startRiding(boat, true), "Could not board second passenger");
        new SailControl(id, (byte) 30).handle(passenger);
        check(boat.setting() == AUTO, "Second passenger changed trim");
        new SailControl(id, (byte) 30).handle(helm);
        check(boat.setting() == 30, "Manual setting was lost");
        passenger.stopRiding();
        check(boat.setting() == 30, "Passenger dismounted and dropped the sail");
        helm.stopRiding();
        check(boat.setting() == LOWERED, "Boat ran away after the helm dismounted");

        steering();
        prevailingWind();

        Vec3 head = new Vec3(0, 0, -4), tail = new Vec3(0, 0, 4), beam = new Vec3(4, 0, 0);
        double reach = cruise(beam, AUTO, false);
        check(cruise(head, AUTO, false) < 0.05 && cruise(tail, AUTO, false) > 8, "Headwind or run");
        check(reach > 8 && reach > cruise(tail, AUTO, false), "Reaching must be fast");
        check(cruise(new Vec3(3.5, 0, -2), AUTO, false) > 3, "Cannot tack upwind");
        check(Math.abs(reach - cruise(beam.scale(-1), AUTO, false)) < 0.01, "Port/starboard bias");
        check(cruise(beam, OPEN, false) < reach * 0.6, "Poor trim must depower");
        check(cruise(beam, 28, false) > reach, "Well-trimmed manual sail should reward the player");
        check(cruise(tail, LOWERED, false) == 0 && cruise(Vec3.ZERO, AUTO, false) == 0, "Idle drift");
        check(cruise(head, AUTO, true) > 1.9 && cruise(Vec3.ZERO, AUTO, true) < 2.5, "Oar fallback");
        check(cruise(new Vec3(30, 0, 25), AUTO, false) <= SPEED_LIMIT + 1e-5, "Storm cap");
        check(air(new Vec3(0, 0, 0.3), beam, 0).ideal() < air(Vec3.ZERO, beam, 0).ideal(), "Apparent wind");
        check(air(Vec3.ZERO, beam, -90).course() == Course.RUN, "Minecraft yaw convention");
        Vec3 v = new Vec3(0.08, -0.06, 0.53);
        for (int i = 0; i < 10; i++) {
            v = step(v, 0, air(v, tail, 0), LOWERED, 0, 0, false, true).multiply(0.9, 1, 0.9);
        }
        check(v.horizontalDistance() < 0.004 && v.y == -0.06, "Docking or buoyancy");
        System.out.printf("SAILING_PASS: head %.2f, beam %.2f, run %.2f b/s, trim, helm, docking%n",
                cruise(head, AUTO, false), reach, cruise(tail, AUTO, false));
    }

    private static void steering() {
        float first = turnRate(0, 1, 0);
        check(first > 0 && first < 0.5 && first == -turnRate(0, -1, 0), "Fine helm control");
        float rate = first;
        double tap = first;
        for (int i = 0; i < 10; i++) {
            rate = turnRate(rate, 0, 0);
            tap += rate;
        }
        check(rate == 0 && tap < 1, "A tap should turn less than one degree at rest and settle");
        for (int i = 0; i < 25; i++) {
            float next = turnRate(rate, 1, 0.4);
            check(next > rate && next <= 3.3F, "Helm must build smoothly to cruising turn rate");
            rate = next;
        }
        check(rate > 3.2 && turnRate(turnRate(rate, -1, 0.4), -1, 0.4) < 0, "Slow helm reversal");
        for (int i = 0; i < 10; i++) rate = turnRate(rate, 0, 0.4);
        check(rate == 0, "Helm kept drifting after release");
    }

    private static void prevailingWind() {
        Vec3 east = new Vec3(2, 0, 0);
        Vec3 south = new Vec3(0, 0, 2);
        Vec3 wind = east;
        for (int i = 0; i < 200; i++) {
            wind = sailingWind(wind, east, new Vec3(1, 0, i % 2 == 0 ? 3 : -3), 1);
        }
        check(wind.x > 2.9 && wind.z == 0, "Gusts should load the sail without changing course");
        wind = east;
        Vec3 moored = east;
        for (int i = 0; i < 20 * 90; i++) {
            Vec3 next = sailingWind(wind, south, Vec3.ZERO, 1);
            double turn = Math.atan2(wind.x * next.z - wind.z * next.x, wind.dot(next));
            check(turn >= 0 && Math.toDegrees(turn) <= 1.5 / 20 + 1e-8, "Wind changed too quickly");
            wind = next;
            if (i % 5 == 4) moored = sailingWind(moored, south, Vec3.ZERO, 5);
        }
        check(wind.z > 1.99 && wind.distanceTo(moored) < 0.001, "Persistent shift or moored cadence");
        wind = east;
        boolean lull = false;
        for (int i = 0; i < 400; i++) {
            wind = sailingWind(wind, east.scale(-1), Vec3.ZERO, 1);
            if (wind.horizontalDistance() < 0.2) lull = true;
            check(Math.abs(wind.z) < 1e-6 && (wind.x >= 0 || lull), "Powered turn through a reversal");
        }
        check(wind.x < -1.9, "Wind never reversed");
        for (int i = 0; i < 300; i++) wind = sailingWind(wind, Vec3.ZERO, east, 1);
        check(wind.lengthSqr() == 0, "An isolated gust created wind in a calm");

        Air run = air(new Vec3(0, 0, 0.28), new Vec3(-0.25, 0, 2), 0);
        check(run.boom(AUTO, 75) > 0 && run.trim(75) == run.trim(-75), "Unwanted gybe or trim penalty");
        check(air(Vec3.ZERO, new Vec3(-0.6, 0, 2), 0).boom(AUTO, 75) < 0, "Helm cannot gybe");
    }

    // Reproduce the horizontal in-water drag applied by vanilla after the impulse.
    private static double cruise(Vec3 wind, int setting, boolean rowing) {
        Vec3 v = Vec3.ZERO;
        double boom = 0;
        for (int i = 0; i < 150; i++) {
            SailingPhysics.Air air = air(v, wind, 0);
            boom = air.boom(setting, boom);
            v = step(v, 0, air, setting, boom, setting == LOWERED ? 0 : 1, rowing, false).multiply(0.9, 1, 0.9);
        }
        return v.horizontalDistance() * 20;
    }
}
