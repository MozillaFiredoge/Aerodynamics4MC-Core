package windtest;

import com.aerodynamics4mc.block.WindVaneBlockEntity;
import com.aerodynamics4mc.runtime.FanAirflow;
import com.aerodynamics4mc.runtime.MovingAir;
import dev.ryanhcode.sable.api.sublevel.SubLevelContainer;
import dev.ryanhcode.sable.companion.math.Pose3d;
import dev.ryanhcode.sable.sublevel.ServerSubLevel;
import net.minecraft.core.BlockPos;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.Container;
import net.minecraft.world.item.Items;
import net.minecraft.world.level.block.entity.SignBlockEntity;
import net.minecraft.world.level.block.state.properties.BlockStateProperties;
import net.minecraft.world.phys.Vec3;
import net.neoforged.fml.common.Mod;
import net.neoforged.neoforge.common.NeoForge;
import net.neoforged.neoforge.common.util.FakePlayerFactory;
import net.neoforged.neoforge.event.server.ServerStartedEvent;
import net.neoforged.neoforge.event.server.ServerStoppingEvent;
import net.neoforged.neoforge.event.tick.ServerTickEvent;
import org.joml.Vector3d;

/** Run the actual example save with its saved atmosphere. Only the wheel and container interactions are automated. */
@Mod("a4mcwindtest")
public final class HelmRuntimeTest {
    private static final BlockPos RECEIVER = new BlockPos(-4, 64, 19);
    private ServerLevel level;
    private int ticks;
    private int furl;
    private int delivered;
    private double turnX;
    private boolean apparent;

    public HelmRuntimeTest() {
        if (!Boolean.getBoolean("a4mc.windtest")) return;
        NeoForge.EVENT_BUS.addListener(this::start);
        NeoForge.EVENT_BUS.addListener(this::tick);
        NeoForge.EVENT_BUS.addListener(this::stop);
    }

    private void start(ServerStartedEvent e) {
        level = e.getServer().overworld();
        var player = FakePlayerFactory.getMinecraft(level);
        player.setPos(-10, 65, 38.5);
        if (!level.players().contains(player)) level.players().add(player);
    }

    private void stop(ServerStoppingEvent e) {
        level.players().remove(FakePlayerFactory.getMinecraft(level));
    }

    private static void run(MinecraftServer server, String command) {
        server.getCommands().performPrefixedCommand(server.createCommandSourceStack(), command);
    }

    private void tick(ServerTickEvent.Post event) {
        var server = event.getServer();
        int t = ++ticks;
        if (t == 1) run(server, "forceload add -48 -16 31 63");
        if (t == 60) run(server, "tick sprint 4600t");
        if (t == 100) {
            var p = new BlockPos(-7, 65, 38);
            var sign = (SignBlockEntity) level.getBlockEntity(p);
            var player = FakePlayerFactory.getMinecraft(level);
            check(sign.isFacingFrontText(player) && sign.executeClickCommandsIfPresent(player, level, p, true),
                    "Launch sign did not fire");
            run(server, "sable forceload add @e");
            check(FanAirflow.measure(level, new BlockPos(-12, 66, 19)).velocity().x > 5, "Jet too short");
        }
        if (t < 120 || t % 20 != 0) return;
        check(t < 4400, "Voyage timed out");
        var vessels = SubLevelContainer.getContainer(level).getAllSubLevels();
        check(vessels.size() == 1, "Expected one ship");
        ServerSubLevel ship = vessels.getFirst();
        var pose = ship.logicalPose();
        var center = pose.position();
        var box = ship.getPlot().getBoundingBox();
        var origin = new BlockPos(box.minX(), box.minY(), box.minZ());
        check(pose.transformNormal(new Vector3d(0, 1, 0), new Vector3d()).y > 0.9, "Capsize");
        if (t > 200 && furl == 0 && center.z() < 20.25) {
            furl = t;
            turnX = center.x();
            check(apparent, "Missing apparent wind on deck");
            System.out.printf("HELM arrival t=%d x=%.2f z=%.2f%n", t, turnX, center.z());
        }
        if (t == 180 || t == 200 || t == furl || t == furl + 20) {
            var wheel = level.getBlockEntity(origin.offset(3, 2, 4));
            try {
                check(Boolean.TRUE.equals(wheel.getClass().getMethod("activate", boolean.class).invoke(wheel, false)),
                        "Create rejected the wheel input");
            } catch (ReflectiveOperationException ex) {
                throw new AssertionError("Missing valve handle", ex);
            }
        }
        if (t >= 220) {
            var rigs = ship.getPlot().getContraptions();
            check(rigs.size() == 1, "Bearing lost the sail");
            var rig = rigs.iterator().next();
            check(rig.sable$liftProviders().size() == 15, "Expected 15 rotating sail blocks");
            var normal = rig.sable$getLocalPose(new Pose3d(), 1).transformNormal(new Vector3d(1, 0, 0), new Vector3d());
            if (t == 220) check(Math.abs(normal.z) > 0.99, "Sail did not turn to face the wind");
            if (t == furl + 40) check(Math.abs(normal.x) > 0.99, "Sail did not turn to face the dock fan");
            var vane = (WindVaneBlockEntity) level.getBlockEntity(origin.offset(0, 2, 0));
            var reading = vane.aboard();
            check(reading != null && Math.abs(reading.position().getX() - center.x()) < 8,
                    "Vane sampled plot coordinates");
            if (furl == 0 && reading.ground().z < -0.5 && reading.apparent().z - reading.ground().z > 0.08) {
                apparent = true;
            }
            var frame = MovingAir.at(level, Vec3.atCenterOf(vane.getBlockPos()), null);
            check(frame.apparent(frame.pointVelocity()).lengthSqr() < 1e-10, "Following wind should be calm");
        }
        if (furl > 0 && delivered == 0 && center.x() > -7.75 && center.z() < 20.5) {
            check(center.x()-turnX > 3, "Missing lateral docking motion");
            var cargo = (Container) level.getBlockEntity(origin.offset(1, 2, 5));
            var receiver = (Container) level.getBlockEntity(RECEIVER);
            var ingots = cargo.removeItem(0, 8);
            check(ingots.is(Items.COPPER_INGOT) && ingots.getCount() == 8 && receiver.isEmpty(), "Lost cargo");
            receiver.setItem(0, ingots);
            receiver.setChanged();
            delivered = t;
        }
        if (delivered > 0 && t >= delivered + 40) {
            check(level.getBlockState(RECEIVER.east(2)).getValue(BlockStateProperties.LIT), "Receiving lamp is dark");
            System.out.printf("HELM_PASS t=%d x=%.2f z=%.2f 8 copper delivered%n", t, center.x(), center.z());
            server.halt(false);
        }
    }

    private static void check(boolean ok, String message) {
        if (!ok) throw new AssertionError(message);
    }
}
