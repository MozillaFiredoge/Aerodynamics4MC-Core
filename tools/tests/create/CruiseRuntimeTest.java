package windtest;

import com.aerodynamics4mc.block.WindDialBlockEntity;
import com.aerodynamics4mc.runtime.AeroServerRuntime;
import com.mojang.authlib.GameProfile;
import com.simibubi.create.content.kinetics.base.KineticBlockEntity;
import dev.ryanhcode.sable.api.block.propeller.BlockEntitySubLevelPropellerActor;
import dev.ryanhcode.sable.companion.math.Pose3d;
import dev.ryanhcode.sable.sublevel.ServerSubLevel;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.core.Vec3i;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.network.chat.Component;
import net.minecraft.network.chat.contents.TranslatableContents;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.state.properties.BlockStateProperties;
import net.minecraft.world.level.levelgen.structure.templatesystem.StructurePlaceSettings;
import net.minecraft.world.level.levelgen.structure.templatesystem.StructureTemplate;
import net.minecraft.world.phys.BlockHitResult;
import net.minecraft.world.phys.Vec3;
import net.neoforged.fml.common.Mod;
import net.neoforged.neoforge.common.util.FakePlayer;
import net.neoforged.neoforge.event.tick.ServerTickEvent;
import org.joml.Vector3d;

import java.util.UUID;

/** Fly the saved route first. Reassemble an identical powered craft for each measured leg. */
@Mod("a4mcwindtest")
public final class CruiseRuntimeTest extends AirshipFlight {
    private static final BlockPos LAUNCH = new BlockPos(35, 85, 122);
    private static final BlockPos DOCK = new BlockPos(34, 85, 38);
    private static final int START = 260;
    private final StructureTemplate template = new StructureTemplate();
    private int ticks;
    private BlockPos dial;
    private boolean folded;
    private int driveTicks, stoppedAt, deliveredAt, returnTicks, homeAt, descentTicks, trialsStart;
    private Component reading;

    @Override
    void tick(ServerTickEvent.Post event) {
        int t = ++ticks;
        if (t == 1) {
            pilot.setPos(34.5, 85, 125.5);
            run("forceload add -16 16 79 159");
        }
        if (t == 50) run("tick sprint 16500t");
        if (t == 100) {
            template.fillFromWorld(level, new BlockPos(30, 81, 120), new Vec3i(9, 14, 10), false, null);
            launch(LAUNCH);
        }
        if (t < 140) return;
        if (trialsStart == 0) {
            check(t < 4400, "Flight did not complete both legs");
            voyage(t);
            if (homeAt != 0 && t == homeAt + 60) {
                var p = craft().logicalPose().position();
                System.out.printf("CRUISE parked x=%.2f y=%.2f z=%.2f%n", p.x(), p.y(), p.z());
                check(Math.abs(p.x()-34.5) < 4 && Math.abs(p.y()-87) < 3 && p.z() > 121 && p.z() < 127,
                        "Missed the home berth");
                beginTrials();
                // Loading inland terrain earlier would change the bay's natural sea breeze.
                run("forceload add -16 -96 15 15");
                trialsStart = t + 40;
            }
        } else if (t >= trialsStart) compare(t - trialsStart);
    }

    private void locate(ServerSubLevel ship) {
        var box = ship.getPlot().getBoundingBox();
        for (var pos : BlockPos.betweenClosed(box.minX(), box.minY(), box.minZ(), box.maxX(), box.maxY(), box.maxZ())) {
            if (level.getBlockEntity(pos) instanceof WindDialBlockEntity) {
                dial = pos.immutable();
                return;
            }
        }
        throw new AssertionError("No wind dial on deck");
    }

    private void flip() {
        var lever = dial.offset(2, 1, 5);
        var state = level.getBlockState(lever);
        var hit = new BlockHitResult(Vec3.atCenterOf(lever), Direction.UP, lever, false);
        check(state.is(Blocks.LEVER) && state.useWithoutItem(level, pilot, hit).consumesAction(), "Sail lever failed");
    }

    private void trim(ServerSubLevel ship, boolean spread) {
        var rigs = ship.getPlot().getContraptions();
        check(rigs.size() == 1, "Missing sail bearing");
        var rig = rigs.iterator().next();
        check(rig.sable$liftProviders().size() == 13, "Incomplete sail");
        var normal = rig.sable$getLocalPose(new Pose3d(), 1).transformNormal(new Vector3d(1, 0, 0), new Vector3d());
        System.out.printf("CRUISE spread=%s normal=%.3f %.3f %.3f%n", spread, normal.x, normal.y, normal.z);
        check(Math.abs(spread ? normal.z : normal.x) > .99, "Unexpected sail angle");
    }

    private void readCourse(String mode, String direction, String advice) {
        var observer = new FakePlayer(level, new GameProfile(UUID.randomUUID(), "CruiseMeter")) {
            @Override
            public void displayClientMessage(Component message, boolean overlay) {
                if (overlay) reading = message;
            }
        };
        var meter = new ItemStack(BuiltInRegistries.ITEM.getOptional(
                ResourceLocation.parse("aerodynamics4mc:wind_meter")).orElseThrow());
        observer.setPos(pilot.position());
        observer.setItemInHand(InteractionHand.MAIN_HAND, meter);
        var state = level.getBlockState(dial);
        var hit = new BlockHitResult(Vec3.atCenterOf(dial).add(0, 0, .5), Direction.SOUTH, dial, false);
        reading = null;
        observer.gameMode.useItemOn(observer, level, meter, InteractionHand.MAIN_HAND, hit);
        System.out.println("CRUISE meter=" + reading);
        String key = "message.aerodynamics4mc.wind_dial.";
        check(state == level.getBlockState(dial), "Meter changed dial settings");
        check(reading != null && reading.getContents() instanceof TranslatableContents msg
                && msg.getKey().equals(key + mode), "Missing " + mode + " from wind meter");
        var args = ((TranslatableContents) reading.getContents()).getArgs();
        var speed = Double.parseDouble((String) args[0]);
        check(mode.equals("preview") ? speed <= .2 : speed >= .2, "Wrong ground speed");
        if (direction != null) {
            check(args[1] instanceof Component along && along.getContents() instanceof TranslatableContents part
                    && part.getKey().equals(key + direction), "Incorrect along-track wind");
        }
        check(args[2] instanceof Component action && action.getContents() instanceof TranslatableContents tip
                && tip.getKey().equals(key + advice), "Wrong sailing advice");
    }

    private void voyage(int t) {
        var ship = craft();
        var p = ship.logicalPose().position();
        if (t == 140) {
            locate(ship);
            readCourse("preview", "following", "open");
            flip();
        }
        if (t == START) trim(ship, true);
        if (t % 100 == 0) {
            var gauge = (WindDialBlockEntity) level.getBlockEntity(dial);
            System.out.printf("CRUISE t=%d x=%.2f y=%.2f z=%.2f forward=%.3f right=%.3f drive=%d return=%d thrust=%.3f%n",
                    t, p.x(), p.y(), p.z(), gauge.forward(), gauge.right(), driveTicks, returnTicks, thrust(ship));
        }
        if (t < START) return;
        if (!folded && p.z() <= 58) {
            flip();
            folded = true;
        }
        if (t % 10 == 0) {
            if (stoppedAt == 0 && p.z() <= 46.2) stoppedAt = t;
            boolean drive = stoppedAt == 0;
            boolean reverse = deliveredAt > 0 && t >= deliveredAt + 60 && p.z() < 122.5 && homeAt == 0;
            // Descend for four seconds after passing the white markers on the saved route.
            boolean descend = p.z() <= 84 && descentTicks < 80;
            input(drive, reverse, false, false, false, descend);
            if (descend) descentTicks += 10;
            if (drive) driveTicks += 10;
            if (reverse) returnTicks += 10;
        }
        if (stoppedAt > 0 && t == stoppedAt + 40) {
            trim(ship, false);
            System.out.printf("CRUISE arrived t=%d drive=%d x=%.2f y=%.2f z=%.2f%n", t-START, driveTicks,
                    p.x(), p.y(), p.z());
            check(Math.abs(p.x()-34.5) < 3 && Math.abs(p.y()-87) < 2 && p.z() > 42 && p.z() < 46,
                    "Missed the green cargo berth");
            deliver(DOCK);
            deliveredAt = t;
        }
        if (deliveredAt > 0 && t == deliveredAt + 40) {
            check(level.getBlockState(DOCK.north(2)).getValue(BlockStateProperties.LIT), "Dark delivery lamp");
        }
        if (deliveredAt > 0 && t == deliveredAt + 560 && homeAt == 0) readCourse("course", "head", "stow");
        if (homeAt == 0 && deliveredAt > 0 && p.z() >= 122.5) {
            trim(ship, false);
            homeAt = t;
            System.out.printf("CRUISE return drive=%d descent=%d x=%.2f y=%.2f z=%.2f%n",
                    returnTicks, descentTicks, p.x(), p.y(), p.z());
        }
    }

    private record Leg(float north, boolean spread, int poweredTicks, int bottom) {
        Leg(float north, boolean spread) {
            this(north, spread, 600, 130);
        }
    }
    private static final Leg[] LEGS = {
        new Leg(1, false), new Leg(1, true), new Leg(0, false), new Leg(0, true),
        new Leg(-1, false), new Leg(-1, true),
        new Leg(1, true, 500, 130),
        new Leg(1, true, 600, 84), new Leg(3, true, 600, 84)
    };
    private final double[] distances = new double[LEGS.length];
    private final int[] arrivals = new int[LEGS.length];
    private double startX, startZ, lastZ, sampleZ, peak, poweredThrust, atRelease;
    private int drive;

    private double thrust(ServerSubLevel ship) {
        double north = 0;
        for (var actor : ship.getPlot().getBlockEntityActors()) {
            if (actor instanceof BlockEntitySubLevelPropellerActor motor) {
                var prop = motor.getPropeller();
                if (prop.isActive()) north -= prop.getBlockDirection().getStepZ() * prop.getScaledThrust();
            }
        }
        return north;
    }

    private void checkEngines(ServerSubLevel ship) {
        int drives = 0;
        for (var actor : ship.getPlot().getBlockEntityActors()) {
            if (actor instanceof BlockEntitySubLevelPropellerActor motor
                    && motor.getPropeller().getBlockDirection().getAxis() == Direction.Axis.Z) {
                check(actor instanceof KineticBlockEntity engine && Math.abs(engine.getSpeed()) == 143,
                        "Main engine RPM changed between trials");
                drives++;
            }
        }
        check(drives == 2, "Expected a twin-propeller airship");
    }

    private void compare(int elapsed) {
        int index = elapsed / 1040, t = elapsed % 1040;
        var leg = LEGS[index];
        if (t == 0) south = -leg.north;
        if (t == 200) {
            // Shift the low passes west over open water so a following wind can't ram the berth.
            var pos = new BlockPos(leg.bottom < 100 ? -4 : 30, leg.bottom, 132);
            check(template.placeInWorld(level, pos, pos, new StructurePlaceSettings().setKnownShape(true),
                    level.random, 2), "Failed to restore reference ship");
            run("sable assemble area " + pos.getX() + " " + leg.bottom + " 132 " + (pos.getX() + 8)
                    + " " + (leg.bottom + 13) + " 141");
            run("sable forceload add @e");
        }
        if (t < 240 || t > 1000) return;
        var ship = craft();
        var p = ship.logicalPose().position();
        if (t == 240) {
            locate(ship);
            flip();
        }
        // Compare the same assembled bearing in both orientations.
        if (t == 308 && !leg.spread) flip();
        if (t < 400) return;
        if (t == 400) {
            trim(ship, leg.spread);
            var wind = AeroServerRuntime.sampleExposedWind(level, pilot.blockPosition());
            System.out.printf("CRUISE trial=%d wind=%.3f,%.3f mass=%.1f%n",
                    index, wind.meanX(), wind.meanZ(), ship.getMassTracker().getMass());
            check(Math.abs(wind.meanX()) < .02 && Math.abs(wind.meanZ()-south) < .02, "Wrong benchmark wind");
            startX = p.x();
            sampleZ = lastZ = startZ = p.z();
            peak = 0;
            drive = 0;
        }
        if (t % 10 == 0) {
            boolean powered = t < 400 + leg.poweredTicks;
            input(powered);
            if (powered) drive += 10;
        }
        if (t % 20 == 0) {
            peak = Math.max(peak, sampleZ - p.z());
            sampleZ = p.z();
            if (leg.north > 1 && t % 100 == 0) {
                System.out.printf("CRUISE strong t=%d x=%.2f y=%.2f z=%.2f peak=%.3f thrust=%.3f%n",
                        t, p.x(), p.y(), p.z(), peak, thrust(ship));
            }
        }
        double north = startZ - p.z();
        if (t == 400 + leg.poweredTicks) atRelease = north;
        if (arrivals[index] == 0 && north >= 16) arrivals[index] = t - 400;
        if (t == 800) {
            lastZ = p.z();
            checkEngines(ship);
            poweredThrust = thrust(ship);
            readCourse("course", leg.north > 0 ? "following" : leg.north < 0 ? "head" : null,
                    leg.north > 0 ? "open" : "stow");
        }
        if (t < 1000) return;
        distances[index] = north;
        System.out.printf("CRUISE %d %s north=%.3f east=%.3f finalSpeed=%.3f marker16=%d drive=%d peak=%.3f thrust=%.3f/%.3f%n",
                index, leg, north, p.x() - startX, (lastZ - p.z()) / 10, arrivals[index], drive,
                peak, poweredThrust, thrust(ship));
        check(drive == leg.poweredTicks && poweredThrust > 0, "Propellers did not run as commanded");
        if (leg.poweredTicks < 600) {
            System.out.printf("CRUISE coast release=%.3f gain=%.3f%n", atRelease, north-atRelease);
            check(Math.abs(thrust(ship)) < 1 && north > atRelease, "Failed to coast with unpowered propellers");
        }
        check(arrivals[index] > 0, "Failed to reach the 16-block marker");
        check(peak > 0 && peak < 5, "Cruise speed exceeded the flight envelope");
        run("sable remove @e");
        if (index == LEGS.length - 1) {
            check(distances[1] > distances[0] * 1.1 && arrivals[1] < arrivals[0],
                    "Opening the sail gave no useful gain in following wind");
            check(distances[1] > distances[3] && distances[3] <= distances[2],
                    "Sail provided free propulsion in calm air");
            check(distances[5] < distances[4] && distances[4] < distances[2],
                    "Stowing the sail did not help against the wind");
            check(distances[6] >= distances[0] && arrivals[6] < arrivals[0],
                    "Five seconds less throttle failed to cover the same course");
            System.out.println("CRUISE_PASS");
            level.getServer().halt(false);
        }
    }
}
