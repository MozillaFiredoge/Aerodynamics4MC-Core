package windtest;

import com.aerodynamics4mc.api.A4mcId;
import com.aerodynamics4mc.api.AeroAtmosphereApi;
import com.aerodynamics4mc.api.AeroBackgroundWindSample;
import com.aerodynamics4mc.runtime.AeroServerRuntime;
import com.aerodynamics4mc.runtime.FanAirflow;
import com.simibubi.create.content.contraptions.bearing.BearingContraption;
import com.simibubi.create.content.contraptions.bearing.WindmillBearingBlockEntity;
import com.simibubi.create.content.kinetics.base.KineticBlockEntity;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.Container;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.ItemInteractionResult;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.item.crafting.CraftingInput;
import net.minecraft.world.item.crafting.RecipeType;
import net.minecraft.world.phys.BlockHitResult;
import net.minecraft.world.phys.Vec3;
import net.neoforged.fml.common.Mod;
import net.neoforged.neoforge.common.NeoForge;
import net.neoforged.neoforge.common.util.FakePlayer;
import net.neoforged.neoforge.common.util.FakePlayerFactory;
import net.neoforged.neoforge.event.server.ServerStartedEvent;
import net.neoforged.neoforge.event.server.ServerStoppingEvent;
import net.neoforged.neoforge.event.tick.ServerTickEvent;

import java.util.List;

/** Work the three saved factories first. Only the isolated rooftop tests impose any weather. */
@Mod("a4mcwindtest")
public final class WindworksRuntimeTest {
    private static final String BEARING = "aerodynamics4mc:wind_power_bearing";
    private static final BlockPos COAST = new BlockPos(0, 74, 54);
    private static final BlockPos RIDGE = new BlockPos(24, 92, 47);
    private static final BlockPos VALLEY = new BlockPos(-24, 76, 43);
    private static final BlockPos[] SITES = {COAST, RIDGE, VALLEY};
    private static final BlockPos OPEN = new BlockPos(0, 160, 0);
    private static final BlockPos SMALL = OPEN.south(16);
    private static final BlockPos SHADE = OPEN.south(32);
    private static final BlockPos REVERSE = OPEN.south(48);
    private static final BlockPos CREATE = OPEN.south(64);
    private static final BlockPos[] BENCH = {OPEN, SMALL, SHADE, REVERSE, CREATE};
    private static final int FACTORY_TICKS = 2400;
    private final boolean reopen = Boolean.getBoolean("a4mc.windtest.reopen");
    private ServerLevel level;
    private FakePlayer player;
    private AutoCloseable weather;
    private volatile float east, south;
    private int ticks;
    private int stage, elapsed, stable;

    private void gate(boolean reverse) {
        var handle = level.getBlockEntity(new BlockPos(-17, 71, 46));
        try {
            check(Boolean.TRUE.equals(handle.getClass().getMethod("activate", boolean.class).invoke(handle, reverse)),
                    "Gate wheel refused input");
        } catch (ReflectiveOperationException e) {
            throw new AssertionError("Cannot turn gate wheel", e);
        }
    }

    public WindworksRuntimeTest() {
        if (!Boolean.getBoolean("a4mc.windtest")) return;
        NeoForge.EVENT_BUS.addListener(this::start);
        NeoForge.EVENT_BUS.addListener(this::stop);
        NeoForge.EVENT_BUS.addListener(this::tick);
    }

    private void start(ServerStartedEvent event) {
        level = event.getServer().overworld();
        player = FakePlayerFactory.getMinecraft(level);
        player.setPos(0.5, 74, 54.5);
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

    private WindmillBearingBlockEntity bearing(BlockPos p) {
        var entity = level.getBlockEntity(p);
        check(entity instanceof WindmillBearingBlockEntity, "Missing windmill at " + p);
        String id = BuiltInRegistries.BLOCK.getKey(entity.getBlockState().getBlock()).toString();
        check(id.equals(p.equals(CREATE) ? "create:windmill_bearing" : BEARING), "Unexpected bearing " + id);
        return (WindmillBearingBlockEntity) entity;
    }

    private void click(BlockPos p) {
        use(p, ItemStack.EMPTY);
    }

    private void use(BlockPos p, ItemStack stack) {
        player.setPos(p.getX()+2.5, p.getY()-1, p.getZ()+0.5);
        var hit = new BlockHitResult(Vec3.atCenterOf(p).add(0.5, 0, 0), Direction.EAST, p, false);
        check(level.getBlockState(p).useItemOn(stack, level, player, InteractionHand.MAIN_HAND, hit)
                == ItemInteractionResult.SUCCESS, "Bearing refused interaction at " + p);
    }

    private static ItemStack stack(String name) {
        return new ItemStack(BuiltInRegistries.ITEM.getOptional(ResourceLocation.parse(name)).orElseThrow());
    }

    private void recipe() {
        var input = CraftingInput.of(3, 1, List.of(stack("aerodynamics4mc:wind_vane"),
                new ItemStack(Items.COPPER_INGOT), stack("create:windmill_bearing")));
        var recipe = level.getServer().getRecipeManager().getRecipeFor(RecipeType.CRAFTING, input, level).orElseThrow();
        var result = recipe.value().assemble(input, level.registryAccess());
        check(result.is(stack(BEARING).getItem()) && result.getCount() == 1, "Wrong wind bearing recipe");
    }

    private static int sails(WindmillBearingBlockEntity bearing) {
        check(bearing.isRunning() && bearing.getMovedContraption() != null, "No rotor at " + bearing.getBlockPos());
        return ((BearingContraption) bearing.getMovedContraption().getContraption()).getSailBlocks();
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

    private void factory(int t) {
        if (t == 100) {
            recipe();
            for (BlockPos site : SITES) {
                check(copper(site) == 0 && !bearing(site).isRunning(), "Factory already active at " + site);
                click(site);
            }
        }
        if (t >= 200 && t % 300 == 0) {
            for (BlockPos site : SITES) {
                var wind = AeroServerRuntime.sampleExposedWind(level, site.south(3));
                var mill = bearing(site);
                System.out.printf("WINDWORKS t=%d site=%s sails=%d south=%.3f rpm=%.2f copper=%d%n",
                        t, site.toShortString(), sails(mill), wind.meanZ(), mill.getSpeed(), copper(site));
            }
        }
        if (t == 900) {
            check(copper(COAST) > 0 && copper(RIDGE) > 0 && copper(VALLEY) == 0, "Missing exposed factory output");
            check(bearing(VALLEY).getSpeed() == 0, "Closed gate leaked");
            gate(false);
        }
        if (t == 1100) {
            check(level.getBlockState(new BlockPos(-24, 71, 55)).is(Blocks.WAXED_OXIDIZED_CUT_COPPER)
                    && level.isEmptyBlock(new BlockPos(-24, 80, 46)), "Windbreak did not lower");
            check(bearing(VALLEY).getSpeed() > 0, "Valley did not catch the breeze");
        }
        if (t == 2100) {
            check(copper(VALLEY) > 0, "No output after opening gate");
            gate(true);
        }
        if (t == FACTORY_TICKS) {
            check(bearing(VALLEY).getSpeed() == 0, "Closing the gate did not stop the line");
            controlWind();
        }
    }

    private void install(BlockPos p) {
        int z = p.getZ(), radius = p.equals(SMALL) ? 2 : 4;
        String type = p.equals(CREATE) ? "create:windmill_bearing" : BEARING;
        run("setblock 0 160 " + z + " " + type + "[facing=east]{ScrollValue:" + (p.equals(REVERSE) ? 1 : 0) + "}");
        run("setblock -1 160 " + z + " create:shaft[axis=x]");
        run("fill 1 158 " + (z-radius) + " 1 161 " + (z+radius-1) + " create:white_sail[facing=east]");
        if (p.equals(OPEN)) {
            run("setblock 0 159 1 stone");
            run("setblock 0 160 1 comparator[facing=north]");
        }
    }

    private float rpm(BlockPos p) {
        var mill = bearing(p);
        check(sails(mill) == (p.equals(SMALL) ? 16 : 32), "Wrong rotor at " + p);
        var shaft = (KineticBlockEntity) level.getBlockEntity(p.west());
        check(shaft.getSpeed() == mill.getSpeed() && mill.getSpeed() == mill.getGeneratedSpeed(),
                "Rotation did not reach the output shaft at " + p);
        return shaft.getSpeed();
    }

    private void read(String label) {
        var wind = AeroServerRuntime.sampleExposedWind(level, OPEN.east().above(3));
        System.out.printf("WINDWORKS %s east=%.3f south=%.3f open=%.3f small=%.3f wall=%.3f reverse=%.3f create=%.3f%n",
                label, wind.meanX(), wind.meanZ(), rpm(OPEN), rpm(SMALL), rpm(SHADE), rpm(REVERSE), rpm(CREATE));
        check(rpm(CREATE) == 4, "Stock Create bearing changed");
        int signal = level.getSignal(OPEN.south(), Direction.NORTH);
        check(signal == Math.ceil(rpm(OPEN) * 15 / 32), "Comparator at " + label + " returned " + signal);
    }

    private void calm(String label) {
        read(label);
        for (BlockPos p : BENCH) if (!p.equals(CREATE)) check(rpm(p) == 0, "Expected idle shaft at " + p);
    }

    private void turning(String label) {
        read(label);
        check(rpm(OPEN) == rpm(SMALL) && rpm(SMALL) > 0, "Incorrect rotor speeds");
        check(rpm(REVERSE) == -rpm(OPEN), "Lost configured direction");
        float torque = bearing(OPEN).calculateAddedStressCapacity();
        check(torque > 0 && torque == 2 * bearing(SMALL).calculateAddedStressCapacity(), "Wrong sail capacity");
    }

    private void loadedPair() {
        turning("paired");
        var network = bearing(OPEN).getOrCreateNetwork();
        float capacity = network.calculateCapacity();
        System.out.printf("WINDWORKS pair sources=%d capacity=%.0f stress=%.0f%n",
                network.sources.size(), capacity, network.calculateStress());
        check(network == bearing(SMALL).getOrCreateNetwork() && network.sources.size() == 2,
                "The two rotors do not share the gear train");
        check(rpm(OPEN) == 16 && capacity == (32+16) * 4 * 16, "Combined stress capacity is wrong");
    }

    private boolean settled() {
        var wind = AeroServerRuntime.sampleExposedWind(level, OPEN.east().above(3));
        check(++elapsed < 1000, "Wind did not settle at step " + stage + " expected " + east + "/" + south
                + " got " + wind.meanX() + "/" + wind.meanZ());
        if (Math.abs(wind.meanX()-east) < .01 && Math.abs(wind.meanZ()-south) < .01) stable++;
        else stable = 0;
        if (stable < 80) return false;
        elapsed = stable = 0;
        return true;
    }

    private void bench(int t) {
        if (t == 1) for (BlockPos p : BENCH) install(p);
        if (t == 20) for (BlockPos p : BENCH) click(p);
        if (t < 40 || !settled()) return;
        switch (stage++) {
            case 0 -> {
                calm("still");
                run("setblock 7 163 0 create:creative_motor[facing=west]{ScrollValue:192}");
                run("setblock 6 163 0 create:encased_fan[facing=west]");
                run("setblock 6 162 16 aerodynamics4mc:fan[facing=west,enabled=true]");
            }
            case 1 -> {
                check(FanAirflow.measure(level, OPEN.east().above(3)).velocity().x < -1, "Create fan was off");
                check(FanAirflow.measure(level, SMALL.east().above(2)).velocity().x < -0.1, "Native fan was off");
                calm("fans");
                run("fill 6 162 0 7 163 16 air");
                south = 3;
            }
            case 2 -> {
                calm("cross");
                south = 0;
                east = -3;
                run("fill 4 154 26 4 166 38 stone");
            }
            case 3 -> {
                turning("head");
                use(OPEN, stack("aerodynamics4mc:wind_meter"));
                check(bearing(OPEN).isRunning(), "Reading the bearing stopped it");
                check(Math.abs(rpm(SHADE)) < rpm(OPEN), "No shelter behind wall");
                run("fill 4 154 26 4 166 38 air");
                east = 3;
            }
            case 4 -> {
                turning("tail");
                check(rpm(SHADE) == rpm(OPEN), "Formerly sheltered rotor did not recover");
                east = 0;
            }
            case 5 -> {
                calm("stopped");
                run("setblock -2 160 16 create:crushing_wheel[axis=x]");
                east = -.27f;
            }
            case 6 -> {
                var wheel = (KineticBlockEntity) level.getBlockEntity(SMALL.west(2));
                System.out.printf("WINDWORKS weak wind rpm=%.2f overload=%s%n",
                        bearing(SMALL).getGeneratedSpeed(), wheel.isOverStressed());
                check(rpm(OPEN) == 4 && bearing(SMALL).getGeneratedSpeed() == 4
                        && wheel.isOverStressed() && wheel.getSpeed() == 0, "Wheel failed to overload");
                east = -1;
            }
            case 7 -> {
                turning("recovered");
                var wheel = (KineticBlockEntity) level.getBlockEntity(SMALL.west(2));
                check(!wheel.isOverStressed() && wheel.getSpeed() == 16, "Wheel still overloaded");
                // Connect matching shaft outputs with an even number of gear reversals.
                run("fill -3 160 0 -3 160 16 create:cogwheel[axis=x]");
                run("setblock -2 160 0 create:shaft[axis=x]");
            }
            case 8 -> {
                loadedPair();
                east = 0;
            }
            case 9 -> {
                calm("paired-stop");
                run("fill -3 160 0 -2 160 16 air");
                east = -3;
            }
            case 10 -> {
                turning("running");
                System.out.println("WINDWORKS_SAVE");
                level.getServer().halt(false);
            }
        }
    }

    private void tick(ServerTickEvent.Post event) {
        int t = ++ticks;
        if (t == 1) run("forceload add -48 -16 47 95");
        if (t == 50) run("tick sprint 15000t");
        if (!reopen) {
            if (t <= FACTORY_TICKS) factory(t);
            else bench(t - FACTORY_TICKS);
        } else if (t > 120 && stage == 0 && settled()) {
            calm("restored");
            east = -3;
            stage++;
        } else if (stage == 1 && settled()) {
            turning("restarted");
            click(OPEN);
            stage++;
        } else if (stage == 2 && settled()) {
            check(!bearing(OPEN).isRunning() && !level.isEmptyBlock(OPEN.east()), "Failed to disassemble");
            System.out.println("WINDWORKS_PASS");
            level.getServer().halt(false);
        }
    }

    private static void check(boolean ok, String reason) {
        if (!ok) throw new AssertionError(reason);
    }
}
