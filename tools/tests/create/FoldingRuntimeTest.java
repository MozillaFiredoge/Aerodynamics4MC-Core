package windtest;

import com.aerodynamics4mc.api.A4mcId;
import com.aerodynamics4mc.api.AeroAtmosphereApi;
import com.aerodynamics4mc.api.AeroBackgroundWindSample;
import com.aerodynamics4mc.runtime.AeroServerRuntime;
import dev.ryanhcode.sable.api.sublevel.SubLevelContainer;
import dev.ryanhcode.sable.companion.math.Pose3d;
import dev.ryanhcode.sable.sublevel.ServerSubLevel;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.core.Vec3i;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.entity.SignBlockEntity;
import net.minecraft.world.level.levelgen.structure.templatesystem.StructurePlaceSettings;
import net.minecraft.world.level.levelgen.structure.templatesystem.StructureTemplate;
import net.minecraft.world.phys.BlockHitResult;
import net.minecraft.world.phys.Vec3;
import net.neoforged.fml.common.Mod;
import net.neoforged.neoforge.common.NeoForge;
import net.neoforged.neoforge.common.util.FakePlayer;
import net.neoforged.neoforge.common.util.FakePlayerFactory;
import net.neoforged.neoforge.event.server.ServerStartedEvent;
import net.neoforged.neoforge.event.server.ServerStoppingEvent;
import net.neoforged.neoforge.event.tick.ServerTickEvent;
import org.joml.Vector3d;

/** Cycle the real sail in the saved weather, then compare two copies under identical wind. */
@Mod("a4mcwindtest")
public final class FoldingRuntimeTest {
    private final StructureTemplate platform = new StructureTemplate();
    private ServerLevel level;
    private FakePlayer pilot;
    private AutoCloseable provider;
    private int ticks;
    private double startZ, folded;

    public FoldingRuntimeTest() {
        if (!Boolean.getBoolean("a4mc.windtest")) return;
        NeoForge.EVENT_BUS.addListener(this::start);
        NeoForge.EVENT_BUS.addListener(this::tick);
        NeoForge.EVENT_BUS.addListener(this::stop);
    }

    private void start(ServerStartedEvent e) {
        level = e.getServer().overworld();
        pilot = FakePlayerFactory.getMinecraft(level);
        pilot.setPos(2.5, 86, 81.5);
        if (!level.players().contains(pilot)) level.players().add(pilot);
    }

    private void stop(ServerStoppingEvent e) {
        level.players().remove(pilot);
        try {
            if (provider != null) provider.close();
        } catch (Exception ex) {
            throw new IllegalStateException(ex);
        }
    }

    private void run(String command) {
        var server = level.getServer();
        server.getCommands().performPrefixedCommand(server.createCommandSourceStack(), command);
    }

    private ServerSubLevel ship() {
        var ships = SubLevelContainer.getContainer(level).getAllSubLevels();
        check(ships.size() == 1, "Expected one folding platform, found " + ships.size());
        var ship = ships.getFirst();
        var p = ship.logicalPose().position();
        pilot.setPos(p.x(), p.y()+1, p.z());
        check(ship.logicalPose().transformNormal(new Vector3d(0, 1, 0), new Vector3d()).y > 0.9, "Excessive tilt");
        return ship;
    }

    private void flip() {
        var bounds = ship().getPlot().getBoundingBox();
        var lever = new BlockPos(bounds.minX()+6, bounds.minY()+2, bounds.minZ()+1);
        var state = level.getBlockState(lever);
        var hit = new BlockHitResult(Vec3.atCenterOf(lever), Direction.UP, lever, false);
        check(state.is(Blocks.LEVER) && state.useWithoutItem(level, pilot, hit).consumesAction(), "Lever failed");
    }

    private void checkSail(boolean raised) {
        var rigs = ship().getPlot().getContraptions();
        check(rigs.size() == 1, "Missing sail assembly");
        var rig = rigs.iterator().next();
        check(rig.sable$liftProviders().size() == 16, "Incomplete 4x4 sail");
        var pose = rig.sable$getLocalPose(new Pose3d(), 1);
        // The free edge, originally south of the hinge, must rise above the deck.
        var edge = pose.transformNormal(new Vector3d(0, 0, 1), new Vector3d());
        System.out.printf("FOLDING raised=%s edge=%.3f %.3f %.3f%n", raised, edge.x, edge.y, edge.z);
        check((raised ? edge.y : edge.z) > 0.99, "Incorrect fold angle");
    }

    private void tick(ServerTickEvent.Post e) {
        int t = ++ticks;
        if (t == 1) run("forceload add -32 32 47 111");
        if (t == 50) run("tick sprint 2200t");
        if (t == 100) {
            platform.fillFromWorld(level, new BlockPos(-4, 85, 78), new Vec3i(9, 3, 5), false, null);
            var pos = new BlockPos(0, 86, 81);
            var sign = (SignBlockEntity) level.getBlockEntity(pos);
            check(sign.isFacingFrontText(pilot) && sign.executeClickCommandsIfPresent(pilot, level, pos, true),
                    "Could not launch from the sign");
            run("sable forceload add @e");
        }
        if (t == 140) flip();
        if (t == 240) checkSail(true);
        if (t == 260) flip();
        if (t == 360) {
            checkSail(false);
            run("sable remove @e");
            provider = AeroAtmosphereApi.registerBackgroundWindProvider(A4mcId.of("minecraft", "overworld"),
                    (w, x, z) -> AeroBackgroundWindSample.available(0, -1));
        }
        if (t >= 540) trial((t-540) % 600, t >= 1140);
    }

    private void trial(int t, boolean raised) {
        if (t == 0) {
            var pos = new BlockPos(-4, 130, 78);
            check(platform.placeInWorld(level, pos, pos, new StructurePlaceSettings().setKnownShape(true),
                    level.random, 2), "Platform copy failed");
            run("sable assemble area -4 130 78 4 132 82");
            run("sable forceload add @e");
        }
        // Both samples start with an assembled bearing, including the folded control.
        if (t == 40 || (t == 160 && !raised)) flip();
        if (t == 140) checkSail(true);
        if (t == 320 || t == 520) {
            checkSail(raised);
            var p = ship().logicalPose().position();
            var wind = AeroServerRuntime.sampleExposedWind(level, pilot.blockPosition());
            check(Math.abs(wind.meanZ()+1) < 0.02 && Math.abs(wind.meanX()) < 0.02, "Unexpected trial wind");
            if (t == 320) {
                startZ = p.z();
                return;
            }
            double north = startZ - p.z();
            System.out.printf("FOLDING raised=%s north=%.3f in 10s%n", raised, north);
            run("sable remove @e");
            if (!raised) {
                folded = north;
                return;
            }
            check(north > 1 && north > 2 * Math.abs(folded), "Insufficient downwind gain from raising the sail");
            System.out.println("FOLDING_PASS");
            level.getServer().halt(false);
        }
    }

    private static void check(boolean ok, String message) {
        if (!ok) throw new AssertionError(message);
    }
}
