package windtest;

import com.aerodynamics4mc.block.FanBlock;
import com.aerodynamics4mc.block.FanBlockEntity;
import com.aerodynamics4mc.block.WindTurbineProbeBlockEntity;
import com.aerodynamics4mc.runtime.FanAirflow;
import com.simibubi.create.content.contraptions.StructureTransform;
import dev.ryanhcode.sable.api.sublevel.SubLevelContainer;
import dev.ryanhcode.sable.sublevel.ServerSubLevel;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.ItemInteractionResult;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.block.Mirror;
import net.minecraft.world.level.block.Rotation;
import net.minecraft.world.level.block.entity.SignBlockEntity;
import net.minecraft.world.level.block.state.properties.BlockStateProperties;
import net.minecraft.world.phys.BlockHitResult;
import net.minecraft.world.phys.Vec3;
import net.neoforged.fml.common.Mod;
import net.neoforged.neoforge.common.NeoForge;
import net.neoforged.neoforge.common.util.FakePlayerFactory;
import net.neoforged.neoforge.event.server.ServerStartedEvent;
import net.neoforged.neoforge.event.server.ServerStoppingEvent;
import net.neoforged.neoforge.event.tick.ServerTickEvent;
import org.joml.Vector3d;

/** Drive the real launch signs, valve, receiving circuits and motor barge in the distributed save. */
@Mod("a4mcwindtest")
public final class TugRuntimeTest {
    private ServerLevel level;
    private int ticks;
    private BlockPos nozzle;

    public TugRuntimeTest() {
        if (!Boolean.getBoolean("a4mc.windtest")) return;
        NeoForge.EVENT_BUS.addListener(this::start);
        NeoForge.EVENT_BUS.addListener(this::tick);
        NeoForge.EVENT_BUS.addListener(this::stop);
    }

    private void start(ServerStartedEvent e) {
        level = e.getServer().overworld();
        var player = FakePlayerFactory.getMinecraft(level);
        player.setPos(-20.25, 65, 34.5);
        if (!level.players().contains(player)) level.players().add(player);
    }

    private void stop(ServerStoppingEvent e) {
        level.players().remove(FakePlayerFactory.getMinecraft(level));
    }

    private static void run(MinecraftServer server, String command) {
        server.getCommands().performPrefixedCommand(server.createCommandSourceStack(), command);
    }

    private void launch(BlockPos p) {
        var player = FakePlayerFactory.getMinecraft(level);
        var sign = (SignBlockEntity) level.getBlockEntity(p);
        check(sign.isFacingFrontText(player) && sign.executeClickCommandsIfPresent(player, level, p, true),
                "Launch sign did not fire");
        run(level.getServer(), "sable forceload add @e");
    }

    private void checkSignals(boolean east, boolean south) {
        int probes = 0;
        for (var body : SubLevelContainer.getContainer(level).getAllSubLevels()) {
            var pose = body.logicalPose();
            check(pose.transformNormal(new Vector3d(0, 1, 0), new Vector3d()).y > 0.95, "Capsize");
            for (var holder : body.getPlot().getLoadedChunks()) {
                for (var entity : holder.getChunk().getBlockEntities().values()) {
                    if (!(entity instanceof WindTurbineProbeBlockEntity probe)) continue;
                    boolean red = pose.position().x() > -14;
                    boolean expected = red ? east : south;
                    var pos = probe.getBlockPos();
                    var jet = FanAirflow.measure(level, pos.above()).velocity();
                    check((probe.redstonePower() > 0) == expected, "Wrong shipboard redstone");
                    check((jet.length() > 0.05) == expected, "No current or duplicate outlet");
                    check((red ? jet.x : jet.z) > -0.01, "Reversed jet");
                    for (var lamp : red ? new BlockPos[]{pos.north(), pos.south()} : new BlockPos[]{pos.east(), pos.west()}) {
                        check(level.getBlockState(lamp).getValue(BlockStateProperties.LIT) == expected, "Wrong lamp state");
                    }
                    probes++;
                }
            }
        }
        check(probes == 2, "Expected one probe on each receiver");
        System.out.printf("TUG t=%d red=%s cyan=%s%n", ticks, east, south);
    }

    private static void checkTransforms() {
        int count = 0;
        for (String id : new String[]{"aerodynamics4mc:fan", "aerodynamics4mc:wind_vane",
                "aerodynamics4mc:wind_catcher", "aerodynamics4mc:room_gauge", "aerodynamics4mc:wind_dial",
                "aerodynamics4mc_compat_create_aeronautics:airfoil_wing"}) {
            var block = BuiltInRegistries.BLOCK.getOptional(ResourceLocation.parse(id)).orElseThrow();
            var facing = block instanceof FanBlock ? BlockStateProperties.FACING : BlockStateProperties.HORIZONTAL_FACING;
            for (Rotation turn : Rotation.values()) {
                for (Mirror mirror : Mirror.values()) {
                    var transform = new StructureTransform(BlockPos.ZERO, Direction.Axis.Y, turn, mirror);
                    for (var state : block.getStateDefinition().getPossibleStates()) {
                        var expected = turn.rotate(mirror.mirror(state.getValue(facing)));
                        var result = transform.apply(state);
                        check(result.getValue(facing) == expected, "Incorrect facing after transform of " + state);
                        // Sensor readings are transient. Fan control and airfoil variants must survive placement.
                        if (block instanceof FanBlock || id.endsWith(":wind_dial") || id.endsWith(":airfoil_wing")) {
                            check(result == state.setValue(facing, expected), "Lost settings on " + state);
                        }
                        count++;
                    }
                }
            }
        }
        System.out.println("TUG Create rotation and mirror checks=" + count);
    }

    private BlockPos findNozzle() {
        for (ServerSubLevel body : SubLevelContainer.getContainer(level).getAllSubLevels()) {
            var box = body.getPlot().getBoundingBox();
            if (box.maxX() - box.minX() == 6) return new BlockPos(box.minX()+3, box.minY()+4, box.minZ()+3);
        }
        throw new AssertionError("Missing turntable");
    }

    private void checkNozzle(Direction direction, boolean enabled, boolean redstone) {
        var state = level.getBlockState(nozzle);
        check(level.getBlockEntity(nozzle) instanceof FanBlockEntity, "Fan did not detach from the bearing");
        check(state.getValue(FanBlock.FACING) == direction && state.getValue(FanBlock.ENABLED) == enabled
                && state.getValue(FanBlock.REDSTONE) == redstone, "Unexpected fan state " + state);
        check(!state.getShape(level, nozzle).isEmpty(), "Missing fan selection box");
        System.out.printf("TUG t=%d fan=%s enabled=%s redstone=%s%n", ticks, direction, enabled, redstone);
    }

    private void useFan(boolean sneak) {
        var player = FakePlayerFactory.getMinecraft(level);
        player.setShiftKeyDown(sneak);
        try {
            var hit = new BlockHitResult(Vec3.atCenterOf(nozzle), Direction.WEST, nozzle, false);
            check(level.getBlockState(nozzle).useWithoutItem(level, player, hit).consumesAction(), "Fan refused input");
        } finally {
            player.setShiftKeyDown(false);
        }
    }

    private void rotate(boolean reverse) {
        var wheel = level.getBlockEntity(nozzle.offset(0, -2, 1));
        try {
            check(Boolean.TRUE.equals(wheel.getClass().getMethod("activate", boolean.class).invoke(wheel, reverse)),
                    "Valve refused input");
        } catch (ReflectiveOperationException ex) {
            throw new AssertionError("Missing valve", ex);
        }
    }

    private void tick(ServerTickEvent.Post event) {
        var server = event.getServer();
        switch (++ticks) {
            case 1 -> run(server, "forceload add -48 -16 31 63");
            case 60 -> {
                checkTransforms();
                run(server, "tick sprint 2600t");
            }
            case 100 -> launch(new BlockPos(-17, 65, 34));
            case 500 -> {
                nozzle = findNozzle();
                checkNozzle(Direction.EAST, true, false);
                checkSignals(true, false);
                rotate(false);
            }
            case 505 -> check(level.getBlockState(nozzle).isAir(), "Expected fan to travel on the bearing");
            case 560 -> {
                checkNozzle(Direction.SOUTH, true, false);
                checkSignals(false, true);
                rotate(false);
            }
            case 620 -> {
                checkNozzle(Direction.WEST, true, false);
                checkSignals(false, false);
                rotate(false);
            }
            case 680 -> {
                checkNozzle(Direction.NORTH, true, false);
                checkSignals(false, false);
                rotate(false);
            }
            case 740 -> {
                checkNozzle(Direction.EAST, true, false);
                checkSignals(true, false);
                useFan(false);
            }
            case 800 -> {
                checkNozzle(Direction.EAST, false, false);
                checkSignals(false, false);
                useFan(true);
                rotate(false);
            }
            case 860 -> {
                checkNozzle(Direction.SOUTH, false, true);
                checkSignals(false, false);
                useFan(true);
                useFan(false);
            }
            case 1000 -> {
                checkNozzle(Direction.SOUTH, true, false);
                checkSignals(false, true);
                rotate(true);
            }
            case 1060 -> {
                checkNozzle(Direction.EAST, true, false);
                checkSignals(true, false);
            }
            case 1100 -> {
                FakePlayerFactory.getMinecraft(level).setPos(-15.5, 64, 27.5);
                launch(new BlockPos(-16, 64, 26));
            }
            case 1200 -> {
                var ships = SubLevelContainer.getContainer(level).getAllSubLevels();
                check(ships.size() == 5, "Expected five independent ships");
                double barge = Double.NaN, target = Double.NaN;
                for (var body : ships) {
                    var p = body.logicalPose().position();
                    if (p.z() > 25) continue;
                    if (p.x() < -14) barge = p.x();
                    else target = p.x();
                }
                check(barge < -19 && target > -8.5, "Barge and raft did not separate");
                System.out.printf("TUG 5s barge=%.2f raft=%.2f%n", barge, target);
            }
            case 2100 -> {
                checkSignals(true, false);
                // Existing saves keep the original bearing setting until the player detaches the fan.
                run(server, "data merge block " + nozzle.below().toShortString().replace(",", "") + " {ScrollValue:2}");
            }
            case 2120 -> rotate(false);
            case 2180 -> {
                checkSignals(false, true);
                check(level.isEmptyBlock(nozzle), "Expected held fan on the old bearing setting");
                var pos = nozzle.below();
                var player = FakePlayerFactory.getMinecraft(level);
                var hit = new BlockHitResult(Vec3.atCenterOf(pos).add(-0.5, 0, 0.28), Direction.WEST, pos, false);
                check(level.getBlockState(pos).useItemOn(ItemStack.EMPTY, level, player, InteractionHand.MAIN_HAND, hit)
                        == ItemInteractionResult.SUCCESS, "Bearing refused manual detachment");
            }
            case 2240 -> {
                checkNozzle(Direction.SOUTH, true, false);
                checkSignals(false, true);
                run(server, "aero_ca structure_wind false");
            }
            case 2300 -> {
                checkSignals(false, false);
                System.out.println("TUG_PASS");
                server.halt(false);
            }
        }
    }

    private static void check(boolean ok, String message) {
        if (!ok) throw new AssertionError(message);
    }
}
