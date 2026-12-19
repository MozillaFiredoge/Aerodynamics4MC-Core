package windtest;

import com.aerodynamics4mc.block.WindDialBlock;
import com.aerodynamics4mc.block.WindDialBlockEntity;
import dev.ryanhcode.sable.companion.math.Pose3d;
import dev.ryanhcode.sable.sublevel.ServerSubLevel;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.core.Vec3i;
import net.minecraft.world.level.block.state.properties.BlockStateProperties;
import net.minecraft.world.level.levelgen.structure.templatesystem.StructurePlaceSettings;
import net.minecraft.world.level.levelgen.structure.templatesystem.StructureTemplate;
import net.minecraft.world.phys.BlockHitResult;
import net.minecraft.world.phys.Vec3;
import net.neoforged.fml.common.Mod;
import net.neoforged.neoforge.event.tick.ServerTickEvent;
import org.joml.Vector3d;

/** First fly in the map's own weather, then compare fresh copies of the same ship in controlled winds. */
@Mod("a4mcwindtest")
public final class CockpitRuntimeTest extends AirshipFlight {
    private final StructureTemplate template = new StructureTemplate();
    private int ticks;
    private BlockPos dial;
    private BlockPos trim;

    @Override
    void tick(ServerTickEvent.Post e) {
        int t = ++ticks;
        if (t == 1) run("forceload add -48 16 79 111");
        if (t == 50) run("tick sprint 9500t");
        if (t == 100) {
            // Keep the reference in memory so no second radio on the same frequencies can interfere.
            template.fillFromWorld(level, new BlockPos(22, 81, 62), new Vec3i(10, 14, 9), false, null);
            launch(new BlockPos(24, 85, 65));
        }
        if (t >= 140 && t < 2450) voyage(t);
        if (t == 2450) beginTrials();
        if (t >= 2500) compare(t - 2500);
    }

    private void locate(ServerSubLevel ship) {
        var box = ship.getPlot().getBoundingBox();
        for (BlockPos pos : BlockPos.betweenClosed(box.minX(), box.minY(), box.minZ(), box.maxX(), box.maxY(), box.maxZ())) {
            if (level.getBlockEntity(pos) instanceof WindDialBlockEntity) {
                dial = pos.immutable();
                trim = dial.offset(5, 1, -2);
                var state = level.getBlockState(dial);
                check(state.getValue(WindDialBlock.PULSE) && !state.getValue(WindDialBlock.APPARENT)
                        && state.getValue(WindDialBlock.FACING) == Direction.EAST, "Wrong cockpit settings");
                return;
            }
        }
        throw new AssertionError("No instrument on the assembled deck");
    }

    private void use(BlockPos pos, boolean sneak) {
        pilot.setShiftKeyDown(sneak);
        try {
            var hit = new BlockHitResult(Vec3.atCenterOf(pos), Direction.EAST, pos, false);
            check(level.getBlockState(pos).useWithoutItem(level, pilot, hit).consumesAction(),
                    "Could not operate " + level.getBlockState(pos));
        } finally {
            pilot.setShiftKeyDown(false);
        }
    }

    private void verifyTrim(ServerSubLevel ship, boolean spread) {
        var rigs = ship.getPlot().getContraptions();
        check(rigs.size() == 1, "Missing sail on bearing");
        var rig = rigs.iterator().next();
        check(rig.sable$liftProviders().size() == 13, "Incomplete sail");
        var n = rig.sable$getLocalPose(new Pose3d(), 1).transformNormal(new Vector3d(1, 0, 0), new Vector3d());
        System.out.printf("COCKPIT trim=%s normal=%.3f %.3f %.3f%n", spread, n.x, n.y, n.z);
        check(spread ? n.x * n.z > 0.48 : Math.abs(n.z) < 0.03, "Incorrect trim");
    }

    private void voyage(int t) {
        var ship = craft();
        var p = ship.logicalPose().position();
        if (t == 140) locate(ship);
        var instrument = (WindDialBlockEntity) level.getBlockEntity(dial);
        if (t % 200 == 0) {
            System.out.printf("COCKPIT t=%d xyz=%.2f %.2f %.2f forward=%.3f right=%.3f%n",
                    t, p.x(), p.y(), p.z(), instrument.forward(), instrument.right());
        }
        if (t == 180) use(trim, false);
        if (t == 280) verifyTrim(ship, true);
        if (t % 10 == 0) {
            input(t >= 300 && t < 1240 && p.x() > -20.6, t >= 1330 && t < 2400 && p.x() < 27,
                    false, false, false, t >= 1610 && t < 1650);
        }
        if (t == 600) {
            double ground = instrument.forward();
            use(dial, false);
            check(instrument.forward() < ground - 0.35, "Apparent wind did not account for speed");
            use(dial, false);
            check(Math.abs(instrument.forward() - ground) < 0.02, "Ground wind did not recover");
        }
        if (t == 480) {
            BlockPos panel = new BlockPos(-34, 86, 66);
            var state = level.getBlockState(panel);
            var meter = (WindDialBlockEntity) level.getBlockEntity(panel);
            check(meter.right() > 0.15 && level.hasSignal(panel, Direction.SOUTH), "No northward shore signal");
            check(state.getAnalogOutputSignal(level, panel) == meter.speedSignal(), "Comparator mismatch");
            check(level.getBlockState(panel.north()).getValue(BlockStateProperties.LIT), "Dark starboard lamp");
            check(!level.getBlockState(panel.south()).getValue(BlockStateProperties.LIT), "Unexpected port lamp");
            use(panel, true);
            check(level.getBlockState(panel).getValue(WindDialBlock.PULSE), "No pulse mode");
            use(panel, true);
            check(!level.getBlockState(panel).getValue(WindDialBlock.PULSE), "No continuous mode");
        }
        if (t == 900) use(trim, false);
        if (t == 1020) verifyTrim(ship, false);
        if (t == 1240) {
            System.out.printf("COCKPIT arrival x=%.2f y=%.2f z=%.2f%n", p.x(), p.y(), p.z());
            check(p.x() < -19.5 && Math.abs(p.z() - 66.5) < 3.5 && Math.abs(p.y() - 87) < 2,
                    "Missed the green gate");
            deliver();
        }
        if (t == 1300) check(level.getBlockState(RECEIVER.west(2)).getValue(BlockStateProperties.LIT), "Dark lamp");
        if (t == 2400) {
            check(p.x() > 25 && Math.abs(p.z() - 66.5) < 4 && Math.abs(p.y() - 87) < 2, "Missed the return berth");
            System.out.printf("COCKPIT return x=%.2f y=%.2f z=%.2f%n", p.x(), p.y(), p.z());
        }
    }

    private record Trial(float east, float south, boolean assisted, boolean sail) {}
    private static final Trial[] TRIALS = {
            new Trial(0, -0.6f, false, false), new Trial(0, -0.6f, true, false),
            new Trial(0,  0.6f, false, false), new Trial(0,  0.6f, true, false),
            new Trial(0, -1.5f, false, false), new Trial(0, -1.5f, false, true),
            new Trial(0,  0, true, false), new Trial(0,  0, true, true)
    };
    private final double[] distance = new double[TRIALS.length];
    private final double[] drift = new double[TRIALS.length];
    private int pulses;
    private double startX, startZ;

    private void compare(int elapsed) {
        int index = elapsed / 680, t = elapsed % 680;
        var trial = TRIALS[index];
        if (t == 0) {
            east = trial.east;
            south = trial.south;
            pulses = 0;
        }
        if (t == 180) {
            var pos = new BlockPos(22, 130, 62);
            check(template.placeInWorld(level, pos, pos, new StructurePlaceSettings().setKnownShape(true),
                    level.random, 2), "Failed to restore reference ship");
            run("sable assemble area 22 130 62 31 143 70");
            run("sable forceload add @e");
        }
        if (t < 205 || t > 620) return;
        var ship = craft();
        var p = ship.logicalPose().position();
        if (t == 205) {
            locate(ship);
            if (!trial.assisted) use(dial.above(), false);
            use(trim, false);
        }
        // Bring both trials into the same assembled bearing state before comparing trim.
        if (t == 246 && !trial.sail) use(trim, false);
        if (t == 300) {
            verifyTrim(ship, trial.sail);
            startX = p.x();
            startZ = p.z();
        }
        if (t < 300) return;
        var sensor = (WindDialBlockEntity) level.getBlockEntity(dial);
        if (t % 10 == 0) input(t < 620);
        if (t == 300) {
            check(sensor.muted() != trial.assisted, "Lever did not isolate transmitter");
            check(Math.abs(sensor.right() + south) < 0.09, "Wrong direction on dial");
        }
        if (t < 620) {
            boolean north = level.hasSignal(dial, Direction.SOUTH);
            boolean southward = level.hasSignal(dial, Direction.NORTH);
            if (north || southward) {
                pulses++;
                check(trial.assisted && (north == (south < 0)) && (southward == (south > 0)), "Wrong side powered");
            }
            return;
        }
        distance[index] = startX - p.x();
        drift[index] = p.z() - startZ;
        System.out.printf("COCKPIT %d %s west=%.3f south=%.3f pulses=%d%n", index, trial, distance[index], drift[index], pulses);
        if (trial.assisted && south != 0) check(pulses == 96, "Wrong crosswind duty cycle");
        run("sable remove @e");
        if (index == TRIALS.length - 1) {
            for (int i : new int[]{0, 2}) {
                check(drift[i] * TRIALS[i].south > 0.25 && Math.abs(drift[i+1]) < 0.7 * Math.abs(drift[i]),
                        "Assist failed to reduce drift in trial " + i);
            }
            // The trim changes native drag in calm air as well. Require a gain beyond that change.
            double stillAir = distance[7] - distance[6];
            check(distance[5] - distance[4] > Math.max(0, stillAir) + 0.25, "No thrust gain from the sea breeze");
            System.out.println("COCKPIT_PASS");
            level.getServer().halt(false);
        }
    }
}
