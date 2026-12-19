package com.aerodynamics4mc.client;

import com.aerodynamics4mc.api.AeroWindLimits;
import com.aerodynamics4mc.api.SamplePolicy;
import com.aerodynamics4mc.network.packet.AeroCoarseWindPacket;
import net.minecraft.core.BlockPos;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.phys.Vec3;

/** Exercise the real packet decoder, the presentation clock and the listener mix without a game window. */
public final class WindPresenceClientContractTest {
    private static final ResourceLocation DIM = ResourceLocation.fromNamespaceAndPath("test", "cove");
    private static final SamplePolicy POLICY = SamplePolicy.CLIENT_LOCAL_PREFERRED;

    public static void main(String[] args) {
        var visualizer = new AeroVisualizer();
        var on = new AeroVisualizer.AeroFlowState(true, false, false);
        visualizer.onRuntimeState(on);
        Vec3 overlap = new Vec3(16, 16, 48);
        visualizer.onCoarseWindField(packet(0, 20, 1, 2, 1));
        near(visualizer.presentationFlow(DIM, overlap, POLICY).velocity().x, 3, "mean plus gust once");
        ticks(visualizer, 20);
        visualizer.onCoarseWindField(packet(32, 40, 6, 8, 3));
        near(visualizer.sampleFlow(DIM, overlap, POLICY).velocityX(), 6, "API immediately sees new mean");
        near(visualizer.presentationFlow(DIM, overlap, POLICY).velocity().x, 3, "world-space grid overlap");
        near(visualizer.presentationFlow(DIM, overlap.add(0, 0, 32), POLICY).velocity().x, 11, "new footprint");
        near(visualizer.presentationFlow(DIM, overlap.add(0, 0, -32), POLICY).velocity().x, 0, "left footprint");
        ticks(visualizer, 10);
        var midpoint = visualizer.presentationFlow(DIM, overlap, POLICY);
        near(midpoint.velocity().x, 6, "interpolated effective wind");
        near(midpoint.gust().x, 2, "interpolated gust");
        ticks(visualizer, 10);
        near(visualizer.presentationFlow(DIM, overlap, POLICY).velocity().x, 9, "bounded end point");
        visualizer.onCoarseWindField(packet(32, 100, 2, 2, 0));
        visualizer.onCoarseWindField(packet(0, 100, 1, 5, 0));
        near(visualizer.presentationFlow(DIM, overlap, POLICY).velocity().x, 5, "same tick arrival order");
        ticks(visualizer, 121);
        near(visualizer.presentationFlow(DIM, overlap, POLICY).velocity().x, 0, "expired packet");
        visualizer.onCoarseWindField(packet(0, 120, 1, 7, 0));
        near(visualizer.presentationFlow(DIM, overlap, POLICY).velocity().x, 7, "late packet skips stale history");
        visualizer.clearState();
        visualizer.onRuntimeState(on);
        visualizer.onCoarseWindField(packet(0, 140, 1, 4, 0));
        near(visualizer.presentationFlow(DIM, overlap, POLICY).velocity().x, 4, "no history across levels");

        passingFront();
        sceneryPassage();
        pennant();
        windsock();
        smoke();
        var cue = new ClientWindEnvironment.GustCue();
        check(!cue.advance(wind(2), true), "no gust on join");
        for (int i = 0; i < 60; i++) {
            check(!cue.advance(wind(2), false), "steady gust cannot retrigger");
        }
        int cues = 0;
        for (int i = 0; i < 60; i++) {
            if (cue.advance(wind(2 + 0.04 * i), false)) cues++;
        }
        check(cues == 1, "one cue for a gradual front");
        var open = mix(0.90f, true, 0, 0, 0);
        var shut = mix(0.03f, true, 0, 0, 0);
        check(open.breeze() > 4 * shut.breeze() && open.pitch() > shut.pitch(), "shutter contrast");
        check(mix(1, false, 1, 0, 0).leaves() > 0, "canopy rustle");
        check(mix(1, false, 0, 1, 0).ground() > 0, "sand layer");
        check(mix(1, false, 0, 0, 1).breeze() > open.breeze(), "exposed pier");
        System.out.println("WIND_PRESENCE_PASS: interpolation, API isolation, freshness, gust onset, shelter, terrain, pennant, windsock and smoke");
    }

    private static void pennant() {
        var flag = new PennantMotion(73);
        Vec3 west = new Vec3(-6, 0, 0);
        Vec3 east = new Vec3(6, 0, 0);
        double length = 3.56;
        flag.advance(1, Vec3.ZERO, length);
        Vec3 pin = flag.point(0, 1);
        check(pin.y - flag.point(PennantMotion.LINKS, 1).y > 3.2, "calm cloth hangs down");
        for (int tick = 2; tick <= 45; tick++) flag.advance(tick, west, length);
        Vec3 tip = flag.point(PennantMotion.LINKS, 1);
        check(tip.x < pin.x - 3, "cloth extends downwind");
        flag.advance(45, east, length);
        check(tip.equals(flag.point(PennantMotion.LINKS, 1)), "render calls cannot advance the simulation");
        for (int tick = 46; tick <= 95; tick++) {
            flag.advance(tick, east, length);
            check(pin.equals(flag.point(0, 1)), "hoist stays pinned");
            for (int link = 1; link <= PennantMotion.LINKS; link++) {
                near(flag.point(link, 1).distanceTo(flag.point(link - 1, 1)), length / PennantMotion.LINKS,
                        "fixed link length during reversal");
            }
            if (tick == 46) {
                check(tip.equals(flag.point(PennantMotion.LINKS, 0)), "previous pose survives a tick");
                check(flag.point(PennantMotion.LINKS, 1).x < pin.x, "the tail cannot instantly reverse");
            }
        }
        check(flag.point(PennantMotion.LINKS, 1).x > pin.x + 3, "the free end follows a reversal");
        flag.advance(200, Vec3.ZERO, length);
        check(flag.point(PennantMotion.LINKS, 0).equals(flag.point(PennantMotion.LINKS, 1)),
                "no interpolation through an unloaded interval");
    }

    private static void windsock() {
        var sock = new PennantMotion(49, true);
        long tick = 0;
        double lastDrop = 4;
        for (double wind : new double[]{0, 0.5, 1.5, 5, 12}) {
            for (int i = 0; i < 50; i++) {
                sock.advance(tick++, new Vec3(0, 0, -wind), 3.3);
            }
            Vec3 mouth = sock.point(0, 1);
            Vec3 tip = sock.point(PennantMotion.LINKS, 1);
            double drop = mouth.y - tip.y;
            check(drop < lastDrop, "stronger winds straighten the sock");
            if (wind == 0) check(drop > 3, "calm sock hangs down");
            else check(mouth.z < 0 && tip.z < mouth.z, "opening turns and tail points downwind");
            lastDrop = drop;
        }
        Vec3 last = sock.point(0, 1);
        for (int i = 0; i < 32; i++) {
            sock.advance(tick++, new Vec3(0, 0, 5), 3.3);
            Vec3 mouth = sock.point(0, 1);
            check(mouth.distanceTo(last) < 0.20, "swivel turns smoothly");
            check(last.equals(sock.point(0, 0)), "interpolates from previous pose");
            last = mouth;
        }
        check(last.z > 1 && sock.point(PennantMotion.LINKS, 1).z > 4, "wind reversal");
    }

    private static void smoke() {
        Vec3 wind = new Vec3(4, 0, 0);
        Vec3 velocity = new Vec3(0, 0.07, 0);
        var fresh = ParticleWindController.smokeResponse(velocity, wind, 1, 0);
        var older = ParticleWindController.smokeResponse(velocity, wind, 30, 0);
        check(fresh.x > 0 && older.x > fresh.x * 4, "smoke rises before bending");
        near(fresh.y, velocity.y, "neutral wind retains vertical buoyancy");
        for (int age = 1; age < 320; age++) {
            velocity = ParticleWindController.smokeResponse(velocity, wind.scale(10), age, age * 0.14);
            check(velocity.horizontalDistance() <= 0.240001 && velocity.y >= 0 && velocity.y <= 0.19,
                    "smoke drift and lift remain bounded");
        }
    }

    // Feed the two cells the same L1 pulse one packet apart. A camera-wide random cue would fail this.
    private static void passingFront() {
        var field = new AeroVisualizer();
        field.onRuntimeState(new AeroVisualizer.AeroFlowState(true, false, false));
        var pier = new Vec3(16, 16, 48);
        var house = new Vec3(16, 16, 16);
        var seaCue = new ClientWindEnvironment.GustCue();
        var landCue = new ClientWindEnvironment.GustCue();
        int atPier = -1, atHouse = -1;
        for (int tick = 0; tick <= 60; tick++) {
            if (tick % 20 == 0) {
                var grid = packet(0, tick, 0, 0, 0);
                for (int cell = 0; cell < 8; cell++) {
                    grid.getPackedFlow()[cell * 4 + 2] = AeroWindLimits.encodeCoarseVelocity(-2);
                    boolean crossing = tick == (cell % 2 == 1 ? 20 : 40);
                    grid.getPackedAtmosphere()[cell * 10 + 5] = AeroWindLimits.encodeCoarseVelocity(crossing ? -2 : 0);
                }
                field.onCoarseWindField(grid);
            }
            if (seaCue.advance(field.presentationFlow(DIM, pier, POLICY), tick == 0)) atPier = tick;
            if (landCue.advance(field.presentationFlow(DIM, house, POLICY), tick == 0)) atHouse = tick;
            field.onClientTick();
        }
        check(atPier > 20 && atPier < 40 && atHouse - atPier == 20, "the front reaches the pier before the house");
    }

    private static void sceneryPassage() {
        var field = new AeroVisualizer();
        var west = new Vec3(16, 16, 32);
        var east = new Vec3(48, 16, 32);
        field.onRuntimeState(new AeroVisualizer.AeroFlowState(true, false, false));
        field.onCoarseWindField(packet(0, 20, -2, -2, 0));
        ticks(field, 20);
        // An eastward change opposing a westerly velocity. No gust channel.
        field.onCoarseWindField(packet(0, 40, -1, -1, 0));
        near(field.sampleFlow(DIM, east, POLICY).velocityX(), -1, "raw sample unaffected by passage");
        double lastWest = -2.01, lastEast = -2.01;
        for (int i = 0; i <= 20; ++i) {
            double a = field.sceneryFlow(DIM, west, POLICY).velocity().x;
            double b = field.sceneryFlow(DIM, east, POLICY).velocity().x;
            check(a >= lastWest && a <= -0.998 && b >= lastEast && b <= -0.998, "bounded velocity");
            if (i == 10) check(a > b + 0.8, "west bank should respond first");
            lastWest = a;
            lastEast = b;
            if (i < 20) field.onClientTick();
        }
        near(lastWest, -1, "west endpoint");
        near(lastEast, -1, "east endpoint");
        field.onCoarseWindField(packet(0, 60, -3, -3, 0));
        ticks(field, 10);
        check(field.sceneryFlow(DIM, east, POLICY).velocity().x
                < field.sceneryFlow(DIM, west, POLICY).velocity().x - 1.6, "reverse sweep");
        field.clearState();
        check(!field.passingWind(), "passage across levels");
        var steady = WeatherView.Passage.between(west, east, east);
        near(steady.progress(east, 0.3), 0.3, "no synthetic gust on steady input");
    }

    private static AeroCoarseWindPacket packet(int originZ, long tick, float first, float second, float gust) {
        var flow = new short[8 * 4];
        var atmosphere = new short[8 * 10];
        for (int i = 0; i < 8; i++) {
            flow[i * 4] = AeroWindLimits.encodeCoarseVelocity(i % 2 == 0 ? first : second);
            atmosphere[i * 10 + 3] = AeroWindLimits.encodeCoarseVelocity(gust);
        }
        return new AeroCoarseWindPacket(DIM, new BlockPos(0, 0, originZ), 32, 2, 2, 2, tick, flow, atmosphere);
    }

    private static void ticks(AeroVisualizer visualizer, int count) {
        for (int i = 0; i < count; i++) visualizer.onClientTick();
    }

    private static ClientWindEnvironment.Flow wind(double gust) {
        return new ClientWindEnvironment.Flow(new Vec3(2 + gust, 0, 0), new Vec3(gust, 0, 0), 0);
    }

    private static ClientWindAmbienceManager.Mix mix(float exposure, boolean covered, float leaves, float sand, float water) {
        var terrain = new ClientWindEnvironment.Surroundings(leaves, 0, 0, sand, water);
        return ClientWindAmbienceManager.mix(new ClientWindEnvironment.Listener(
                Vec3.ZERO, new Vec3(4, 0, 0), new Vec3(-1, 0, 0), exposure, covered,
                terrain, 0, 0, 0, 0, false));
    }

    private static void near(double actual, double expected, String message) {
        check(Math.abs(actual - expected) < 0.003, message + " got " + actual);
    }

    private static void check(boolean value, String message) {
        if (!value) throw new AssertionError(message);
    }
}
