package windtest;

import com.aerodynamics4mc.api.A4mcId;
import com.aerodynamics4mc.api.AeroAtmosphereApi;
import com.aerodynamics4mc.api.AeroBackgroundWindSample;
import com.aerodynamics4mc.runtime.AeroServerRuntime;
import com.aerodynamics4mc.windworks.WindPowerBearingBlockEntity;
import com.mojang.authlib.GameProfile;
import com.simibubi.create.content.contraptions.bearing.BearingContraption;
import com.simibubi.create.content.kinetics.base.KineticBlockEntity;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.network.chat.Component;
import net.minecraft.network.chat.contents.TranslatableContents;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.Container;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.ItemInteractionResult;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.block.state.properties.BlockStateProperties;
import net.minecraft.world.phys.BlockHitResult;
import net.minecraft.world.phys.Vec3;
import net.neoforged.fml.common.Mod;
import net.neoforged.neoforge.common.NeoForge;
import net.neoforged.neoforge.common.util.FakePlayer;
import net.neoforged.neoforge.event.server.ServerStartedEvent;
import net.neoforged.neoforge.event.server.ServerStoppingEvent;
import net.neoforged.neoforge.event.tick.ServerTickEvent;

import java.util.List;
import java.util.UUID;

/** Run the saved coastal farm in its natural wind before isolating the wake on a high test stand. */
@Mod("a4mcwindtest")
public final class WakeRuntimeTest {
    private static final BlockPos FRONT = new BlockPos(-7, 74, 70);
    private static final BlockPos BACK = new BlockPos(0, 74, 54);
    private static final BlockPos OFFSET = new BlockPos(19, 74, 54);
    private static final BlockPos CANDIDATE = BACK.west(16);
    private static final String SITE_TEXT = "block.aerodynamics4mc.wind_power_bearing.site.";
    private static final List<BlockPos> SITES = List.of(FRONT, BACK, OFFSET);
    private static final int FACTORY_TICKS = 4400;
    private static final BlockPos MIDDLE = new BlockPos(0, 160, 0);
    private static final BlockPos WEST = MIDDLE.west(16);
    private static final BlockPos EAST = MIDDLE.east(16);
    private static final BlockPos SIDE = MIDDLE.south(17);
    private static final BlockPos FAR = EAST.east(64);
    private static final BlockPos SHAFT = MIDDLE.south(48);
    private static final BlockPos LEFT = SHAFT.west(8);
    private static final BlockPos RIGHT = SHAFT.east(8);
    private static final List<BlockPos> RIGS = List.of(WEST, MIDDLE, EAST, SIDE, FAR, LEFT, RIGHT);
    private final boolean reopen = Boolean.getBoolean("a4mc.windtest.reopen");
    private ServerLevel level;
    private FakePlayer player;
    private Component reading;
    private AutoCloseable weather;
    private volatile float east = 1, south;
    private int ticks, stage, elapsed, stable;
    private int backCount, offsetCount;
    private float baselineRpm, baselineCapacity, offsetRpm, shelteredRpm, distantLoss;

    public WakeRuntimeTest() {
        if (!Boolean.getBoolean("a4mc.windtest")) return;
        NeoForge.EVENT_BUS.addListener(this::start);
        NeoForge.EVENT_BUS.addListener(this::stop);
        NeoForge.EVENT_BUS.addListener(this::tick);
    }

    private void start(ServerStartedEvent event) {
        level = event.getServer().overworld();
        player = new FakePlayer(level, new GameProfile(UUID.randomUUID(), "WindSurvey")) {
            @Override
            public void displayClientMessage(Component message, boolean overlay) {
                if (overlay) reading = message;
            }
        };
        player.setPos(3.6, 73, 54.5);
        if (!level.players().contains(player)) level.players().add(player);
        if (reopen) controlWind();
    }

    private void controlWind() {
        weather = AeroAtmosphereApi.registerBackgroundWindProvider(A4mcId.of("minecraft", "overworld"),
                (w, x, z) -> AeroBackgroundWindSample.available(east, south));
    }

    private void stop(ServerStoppingEvent event) {
        level.players().remove(player);
        try {
            if (weather != null) weather.close();
        } catch (Exception ex) {
            throw new IllegalStateException(ex);
        }
    }

    private void run(String command) {
        var server = level.getServer();
        server.getCommands().performPrefixedCommand(server.createCommandSourceStack(), command);
    }

    private void click(BlockPos p) {
        var face = p.equals(OFFSET) ? Direction.WEST : SITES.contains(p) ? Direction.EAST : Direction.NORTH;
        var center = Vec3.atCenterOf(p);
        player.setPos(center.relative(face, 2).add(0, -1.5, 0));
        var hit = new BlockHitResult(center.relative(face, 0.5), face, p, false);
        check(level.getBlockState(p).useItemOn(ItemStack.EMPTY, level, player, InteractionHand.MAIN_HAND, hit)
                == ItemInteractionResult.SUCCESS, "Refused bearing interaction at " + p);
    }

    private TranslatableContents survey(BlockPos p) {
        var original = player.position();
        boolean wasRunning = mill(p).isRunning();
        reading = null;
        var meter = new ItemStack(BuiltInRegistries.ITEM.getOptional(
                ResourceLocation.parse("aerodynamics4mc:wind_meter")).orElseThrow());
        var center = Vec3.atCenterOf(p);
        player.setPos(center.add(0, -1.5, -2));
        player.setItemInHand(InteractionHand.MAIN_HAND, meter);
        player.setShiftKeyDown(true);
        // Sneaking normally bypasses block interactions. Exercise NeoForge's real event dispatch.
        player.gameMode.useItemOn(player, level, meter, InteractionHand.MAIN_HAND,
                new BlockHitResult(center.add(0, 0, -.5), Direction.NORTH, p, false));
        player.setShiftKeyDown(false);
        player.setItemInHand(InteractionHand.MAIN_HAND, ItemStack.EMPTY);
        player.setPos(original);
        System.out.println("WAKE survey=" + p.toShortString() + " " + reading);
        check(wasRunning == mill(p).isRunning(), "Meter toggled the bearing");
        check(reading != null && reading.getContents() instanceof TranslatableContents, "Missing survey");
        return (TranslatableContents) reading.getContents();
    }

    private void expectMove(BlockPos p, int distance, String dir) {
        var msg = survey(p);
        check(msg.getKey().equals(SITE_TEXT + "wake") && msg.getArgs()[3].equals(distance)
                && msg.getArgs()[4] instanceof Component move && move.getContents() instanceof TranslatableContents hint
                && hint.getKey().equals(SITE_TEXT + "move") && hint.getArgs()[1].equals(16)
                && hint.getArgs()[0] instanceof Component side && side.getContents() instanceof TranslatableContents direction
                && direction.getKey().equals("message.aerodynamics4mc.wind_meter.direction." + dir),
                "Meter failed to recommend the unoccupied side");
    }

    private static boolean usable(TranslatableContents msg) {
        return msg.getKey().equals(SITE_TEXT + "wake")
                && msg.getArgs()[4] instanceof Component advice
                && advice.getContents() instanceof TranslatableContents hint
                && hint.getKey().equals(SITE_TEXT + "usable");
    }

    private WindPowerBearingBlockEntity mill(BlockPos p) {
        check(level.getBlockEntity(p) instanceof WindPowerBearingBlockEntity, "Missing wind rotor at " + p);
        return (WindPowerBearingBlockEntity) level.getBlockEntity(p);
    }

    private float rpm(BlockPos p) {
        var rotor = mill(p);
        check(rotor.isRunning() && rotor.getMovedContraption() != null, "No rotor at " + p);
        check(((BearingContraption) rotor.getMovedContraption().getContraption()).getSailBlocks() == 52,
                "Expected 52 sails at " + p);
        check(rotor.getSpeed() == rotor.getGeneratedSpeed(), "Shaft stalled at " + p);
        return rotor.getSpeed();
    }

    private float capacity(BlockPos p) {
        return mill(p).getOrCreateNetwork().calculateCapacity();
    }

    private int copper(BlockPos p) {
        var box = (Container) level.getBlockEntity(p.offset(0, -2, -3));
        int count = 0;
        for (int i = 0; i < box.getContainerSize(); i++) {
            ItemStack stack = box.getItem(i);
            if (BuiltInRegistries.ITEM.getKey(stack.getItem()).toString().equals("create:crushed_raw_copper")) {
                count += stack.getCount();
            }
        }
        return count;
    }

    private int lamps(BlockPos p) {
        int y = p.equals(FRONT) ? 79 : p.equals(BACK) ? 76 : 73;
        int count = 0;
        for (int z = 61; z <= 75; z++) {
            if (level.getBlockState(new BlockPos(10, y, z)).getValue(BlockStateProperties.LIT)) count++;
        }
        return count;
    }

    private int signal(BlockPos p) {
        var side = p.equals(OFFSET) ? Direction.EAST : Direction.WEST;
        return level.getSignal(p.relative(side), side.getOpposite());
    }

    private void readSite(int t, BlockPos p) {
        var wind = AeroServerRuntime.sampleExposedWind(level, p.south().above(3));
        var rotor = mill(p);
        System.out.printf("WAKE t=%d site=%s east=%.3f south=%.3f offNorth=%.1f loss=%.3f rpm=%.0f su=%.0f copper=%d signal=%d lamps=%d%n",
                t, p.toShortString(), wind.meanX(), wind.meanZ(), Math.toDegrees(Math.atan2(wind.meanX(), -wind.meanZ())),
                rotor.wakeLoss(), rotor.getSpeed(), rotor.getSpeed() == 0 ? 0f : capacity(p), copper(p), signal(p), lamps(p));
    }

    private void factory(int t) {
        if (t % 400 == 0) for (var p : SITES) readSite(t, p);
        switch (t) {
            case 100 -> {
                for (var p : SITES) check(!mill(p).isRunning() && copper(p) == 0, "Preloaded site " + p);
                click(BACK);
                click(OFFSET);
            }
            case 800 -> {
                baselineRpm = rpm(BACK);
                baselineCapacity = capacity(BACK);
                offsetRpm = rpm(OFFSET);
                check(baselineRpm > 0 && offsetRpm > 0 && mill(BACK).wakeLoss() == 0, "Idle sails cast a wake");
                click(FRONT);
            }
            case 1200 -> {
                check(rpm(FRONT) > 0 && mill(FRONT).wakeLoss() == 0, "Front failed to catch the wind");
                check(mill(BACK).wakeLoss() > .1 && rpm(BACK) < baselineRpm && capacity(BACK) < baselineCapacity,
                        "Aligned line failed to slow down");
                check(mill(OFFSET).wakeLoss() == 0 && rpm(OFFSET) >= offsetRpm - 2, "Offset line lost wind");
                backCount = copper(BACK);
                offsetCount = copper(OFFSET);
            }
            case 2400 -> {
                for (var p : SITES) {
                    int signal = signal(p);
                    check(signal == Math.ceil(rpm(p) * 15 / 32) && lamps(p) == signal, "Wrong speed display at " + p);
                }
                check(lamps(BACK) < lamps(OFFSET), "Display did not reveal the wake");
                expectMove(BACK, 17, "west");
                var candidate = survey(CANDIDATE);
                check(!mill(CANDIDATE).isRunning() && (candidate.getKey().equals(SITE_TEXT + "clear") || usable(candidate)),
                        "Expected a usable site before assembly");
            }
            case 4000 -> {
                check(copper(FRONT) > 0 && copper(BACK) > backCount, "Production stalled");
                check(copper(OFFSET) - offsetCount > copper(BACK) - backCount, "No offset production benefit");
                shelteredRpm = rpm(BACK);
                click(FRONT);
            }
            case FACTORY_TICKS -> {
                // Compare against the simultaneous control. The sea breeze changes during this run.
                check(!mill(FRONT).isRunning() && mill(BACK).wakeLoss() == 0 && rpm(BACK) > shelteredRpm
                                && Math.abs(rpm(BACK) - rpm(OFFSET)) <= 2,
                        "Stopping front rotor failed to restore production");
                controlWind();
            }
        }
    }

    private void tick(ServerTickEvent.Post event) {
        int t = ++ticks;
        if (t == 1) run("forceload add -32 -16 95 95");
        if (t == 50) run("tick sprint 18000t");
        if (!reopen && t <= FACTORY_TICKS) factory(t);
        else if (!reopen || t >= 120) bench(reopen ? t : t - FACTORY_TICKS);
    }

    private void install(BlockPos p) {
        int x = p.getX(), z = p.getZ();
        String face = p.equals(LEFT) ? "west" : "east";
        int hub = p.equals(LEFT) ? x - 1 : x + 1;
        run("setblock " + x + " 160 " + z + " aerodynamics4mc:wind_power_bearing[facing=" + face + "]");
        run("fill " + hub + " 158 " + (z-6) + " " + hub + " 161 " + (z+6) + " create:white_sail[facing=" + face + "]");
    }

    private boolean settled() {
        var wind = AeroServerRuntime.sampleExposedWind(level, MIDDLE.east().above(3));
        check(++elapsed < 1100, "Unsettled wind at stage " + stage + " expected " + east + "/" + south
                + " got " + wind.meanX() + "/" + wind.meanZ());
        if (Math.abs(wind.meanX()-east) < .01 && Math.abs(wind.meanZ()-south) < .01) stable++;
        else stable = 0;
        // A removal must reach the next rotor sample before the 40-tick stale entry fallback.
        int wait = reopen && stage > 0 ? 25 : 100;
        if (stable < wait) return false;
        elapsed = stable = 0;
        return true;
    }

    private void free(BlockPos p) {
        check(mill(p).wakeLoss() == 0 && rpm(p) == 16, "Unexpected wake at " + p);
    }

    private void sheltered(BlockPos p) {
        float loss = mill(p).wakeLoss();
        check(loss >= .2 && loss <= .4 && rpm(p) >= 9 && rpm(p) <= 13, "Wrong aligned wake at " + p);
    }

    private void chain() {
        free(east > 0 ? WEST : EAST);
        sheltered(MIDDLE);
        var last = east > 0 ? EAST : WEST;
        sheltered(last);
        // Compare the pair with independently measured 16- and 32-block losses.
        // A rotor sampling its neighbour's reduced inflow would compound the deficit.
        double expected = Math.hypot(mill(MIDDLE).wakeLoss(), distantLoss);
        check(Math.abs(mill(last).wakeLoss() - expected) < .005, "Wake compounded along the row");
    }

    private void shaft() {
        var left = mill(LEFT);
        var right = mill(RIGHT);
        float a = left.getGeneratedSpeed(), b = right.getGeneratedSpeed();
        for (int x = -7; x <= 7; x++) {
            check(level.getBlockEntity(SHAFT.offset(x, 0, 0)) instanceof KineticBlockEntity ax
                    && ax.getSpeed() == Math.max(a, b), "Broken drive shaft at x=" + x);
        }
        if (east == 0) {
            check(a == 0 && b == 0, "Crosswind drove the shared shaft");
            return;
        }
        var grid = left.getOrCreateNetwork();
        float su = grid.calculateCapacity();
        System.out.printf("WAKE shaft generators=%.0f/%.0f actual=%.0f/%.0f su=%.3f%n",
                a, b, left.getSpeed(), right.getSpeed(), su);
        check(grid == right.getOrCreateNetwork() && grid.sources.size() == 2, "Lost shared drive");
        check(Math.max(a, b) == 16 && Math.min(a, b) > 0 && Math.min(a, b) < 16
                && (a > b) == (east > 0), "Shared shaft ignored the wind direction");
        // At 16 RPM or less, a 52-sail rotor contributes 52 * rpm³ / 64 SU.
        check(Math.abs(su - 52 * (a*a*a + b*b*b) / 64) < .01, "Shared shaft used the wrong capacity");
    }

    private void bench(int t) {
        if (!reopen) {
            if (t == 1) {
                for (var rig : RIGS) install(rig);
                run("fill -7 160 48 7 160 48 create:shaft[axis=x]");
            }
            if (t == 20) for (var rig : RIGS) if (!rig.equals(MIDDLE)) click(rig);
            if (t < 40) return;
        }
        if (!settled()) return;
        System.out.printf("WAKE %s stage=%d flow=%.1f/%.1f%n", reopen ? "reload" : "stand", stage, east, south);
        for (var rig : RIGS) {
            if (level.getBlockEntity(rig) instanceof WindPowerBearingBlockEntity rotor) {
                System.out.printf("WAKE rotor=%s loss=%.3f rpm=%.0f%n", rig.toShortString(), rotor.wakeLoss(),
                        rotor.getGeneratedSpeed());
            }
        }
        shaft();
        if (east != 0) {
            free(FAR);
            free(SIDE);
        }
        if (reopen) {
            restored();
            return;
        }
        switch (stage++) {
            case 0 -> {
                free(WEST);
                distantLoss = mill(EAST).wakeLoss();
                check(distantLoss > 0 && distantLoss < .2 && rpm(EAST) < 16, "Wrong 32-block wake");
                expectMove(MIDDLE, 16, "north");
                run("setblock 0 160 -12 aerodynamics4mc:wind_power_bearing[facing=east]");
                check(usable(survey(MIDDLE.north(12))), "A slight wake should not trigger another move");
                click(MIDDLE);
            }
            case 1 -> {
                chain();
                east = -1;
            }
            case 2 -> {
                chain();
                east = 0;
                south = 1;
            }
            case 3 -> {
                for (var p : RIGS) check(mill(p).getSpeed() == 0, "Crosswind spun " + p);
                south = 0;
                east = 1;
            }
            case 4 -> {
                chain();
                System.out.println("WAKE_SAVE");
                level.getServer().halt(false);
            }
        }
    }

    private void restored() {
        switch (stage++) {
            case 0 -> {
                free(WEST);
                sheltered(MIDDLE);
                sheltered(EAST);
                run("setblock -16 160 0 air");
            }
            case 1 -> {
                check(level.isEmptyBlock(WEST), "Upstream bearing survived destruction");
                free(MIDDLE);
                sheltered(EAST);
                run("setblock 0 160 0 air");
            }
            case 2 -> {
                check(level.isEmptyBlock(MIDDLE), "Middle bearing survived destruction");
                free(EAST);
                System.out.println("WAKE_PASS");
                level.getServer().halt(false);
            }
        }
    }

    private static void check(boolean ok, String reason) {
        if (!ok) throw new AssertionError(reason);
    }
}
