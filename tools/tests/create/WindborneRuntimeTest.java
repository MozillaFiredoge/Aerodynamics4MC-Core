package windtest;

import com.aerodynamics4mc.runtime.AeroServerRuntime;
import com.aerodynamics4mc.runtime.MovingAir;
import net.minecraft.core.BlockPos;
import net.minecraft.world.level.block.entity.BannerBlockEntity;
import net.minecraft.world.level.block.entity.BannerPatterns;
import net.minecraft.world.level.block.state.properties.BlockStateProperties;
import net.minecraft.world.phys.Vec3;
import net.neoforged.fml.common.Mod;
import net.neoforged.neoforge.event.tick.ServerTickEvent;

/** Use the save's actual controller and receivers. Only the second set of trials imposes a wind. */
@Mod("a4mcwindtest")
public final class WindborneRuntimeTest extends AirshipFlight {
    private int ticks;
    private boolean left;
    private double altitude;

    @Override
    void tick(ServerTickEvent.Post e) {
        int t = ++ticks;
        if (t == 1) run("forceload add -48 16 79 111");
        if (t == 50) run("tick sprint 6000t");
        if (t == 80) run("clone 22 81 62 31 89 70 22 230 62");
        if (t == 100) {
            var sock = (BannerBlockEntity) level.getBlockEntity(new BlockPos(-28, 91, 57));
            check(sock.getPatterns().layers().getFirst().pattern().is(BannerPatterns.STRIPE_MIDDLE), "Missing windsock");
            launch(new BlockPos(24, 85, 67));
        }
        if (t >= 140 && t < 2300) voyage(t);
        if (t == 2300) beginTrials();
        if (t >= 2340) compare(t-2340);
    }

    private void voyage(int t) {
        var ship = craft();
        var p = ship.logicalPose().position();
        if (t == 260) {
            var air = AeroServerRuntime.sampleExposedWind(level, new BlockPos(0, 85, 80));
            var high = AeroServerRuntime.sampleExposedWind(level, new BlockPos(0, 240, 80));
            var lee = AeroServerRuntime.sampleExposedWind(level, new BlockPos(30, 85, 74));
            var clear = AeroServerRuntime.sampleExposedWind(level, new BlockPos(30, 110, 74));
            System.out.printf("WINDBORNE wind z low=%.3f high=%.3f lee=%.3f above=%.3f%n",
                    air.meanZ(), high.meanZ(), lee.meanZ(), clear.meanZ());
            check(air.meanZ() < -0.15 && high.meanZ() > 0, "Missing high return flow");
            check(Math.abs(lee.meanZ()) < 0.85 * Math.abs(clear.meanZ()), "Missing ridge shelter");
            check(p.z() < 66.3, "Missing hover drift");
        }
        if (t % 10 == 0) {
            // Repeated short key presses to hold the centreline, like a pilot using the controller.
            if (p.z() < 64.9) left = true;
            if (p.z() > 66.4) left = false;
            input(t >= 300 && t < 1100 && p.x() > -20.6, t >= 1190 && t < 2000 && p.x() < 27,
                    t >= 300 && t < 2000 && left, t >= 2000 && t < 2040,
                    t >= 2070 && t < 2140, t >= 2180 && t < 2250);
        }
        if (t % 200 == 0 || t == 1100)
            System.out.printf("WINDBORNE t=%d xyz=%.2f %.2f %.2f%n", t, p.x(), p.y(), p.z());
        if (t == 500) {
            var box = ship.getPlot().getBoundingBox();
            var pt = new Vec3(box.minX()+0.5, box.minY()+6.5, box.minZ()+2.5);
            var reading = MovingAir.at(level, pt, null).read(level);
            check(reading.apparent().x > reading.ground().x + 0.4, "No headwind from forward motion");
        }
        if (t == 1100) {
            check(p.x() < -19.5 && Math.abs(p.z()-66.5) < 3 && Math.abs(p.y()-86) < 2.5, "Missed green gate");
            deliver();
        }
        if (t == 1150) check(level.getBlockState(RECEIVER.west(2)).getValue(BlockStateProperties.LIT), "Dark lamp");
        if (t == 2000) {
            check(p.x() > 25 && Math.abs(p.z()-66.5) < 3.5 && Math.abs(p.y()-86) < 3, "Missed return gate");
            altitude = p.y();
        }
        if (t == 2160) check(p.y() > altitude + 1.5, "No climb");
        if (t == 2290) check(Math.abs(p.y()-altitude) < 1.5, "No descent");
    }

    private static final float[][] WINDS = {{0, 0}, {-2, 0}, {2, 0}, {-1, -1}, {-1, 1}, {0, 0}};
    private final double[] distances = new double[WINDS.length];
    private double startX, startZ;

    private void compare(int elapsed) {
        int test = elapsed / 500, t = elapsed % 500;
        if (t == 0) {
            east = WINDS[test][0];
            south = WINDS[test][1];
            if (test == WINDS.length-1) run("aero_ca structure_wind false");
        }
        if (t == 200) {
            run("clone 22 230 62 31 238 70 22 130 62");
            run("sable assemble area 22 130 62 31 138 70");
            run("sable forceload add @e");
        }
        if (t < 230 || t > 430) return;
        var p = craft().logicalPose().position();
        if (t == 230) {
            var wind = AeroServerRuntime.sampleExposedWind(level, pilot.blockPosition());
            check(Math.abs(wind.meanX()-east) < 0.02 && Math.abs(wind.meanZ()-south) < 0.02, "Trial wind mismatch");
            startX = p.x();
            startZ = p.z();
        }
        if (t % 10 == 0) input(t < 430);
        if (t == 430) {
            distances[test] = startX - p.x();
            double drift = p.z() - startZ;
            System.out.printf("WINDBORNE trial=%d west=%.3f south=%.3f%n", test, distances[test], drift);
            if (south != 0) check(drift * south > 0.8, "Missing crosswind under power");
            run("sable remove @e");
            if (test == WINDS.length-1) {
                check(distances[0] > 5 && distances[1] > distances[0]+0.05 && distances[2] < distances[0]-0.05,
                        "Unexpected headwind or following wind response");
                check(Math.abs(distances[0]-distances[test]) < 0.1, "Still-air flight changed");
                System.out.println("WINDBORNE_PASS");
                level.getServer().halt(false);
            }
        }
    }
}
