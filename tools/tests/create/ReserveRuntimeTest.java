package windtest;

import com.aerodynamics4mc.api.A4mcId;
import com.aerodynamics4mc.api.AeroAtmosphereApi;
import com.aerodynamics4mc.api.AeroBackgroundWindSample;
import com.aerodynamics4mc.runtime.AeroServerRuntime;
import com.aerodynamics4mc.windworks.WindFlywheelBlockEntity;
import com.simibubi.create.content.kinetics.base.KineticBlockEntity;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.Container;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.ItemInteractionResult;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.crafting.CraftingInput;
import net.minecraft.world.item.crafting.RecipeType;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.state.properties.BlockStateProperties;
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

/** The two saved lines share a physical gate. Only the later controlled trials override the weather. */
@Mod("a4mcwindtest")
public final class ReserveRuntimeTest {
    private static final String FLYWHEEL = "aerodynamics4mc:wind_flywheel";
    private static final int FULL = 480000;
    private static final BlockPos DIRECT = new BlockPos(-7, 74, 54);
    private static final BlockPos BUFFER = new BlockPos(7, 74, 54);
    private static final BlockPos GATE = new BlockPos(15, 68, 57);
    private static final int FACTORY_TICKS = 2800;
    private static final BlockPos REVERSE = new BlockPos(0, 160, 0);
    private static final BlockPos HEAVY = new BlockPos(0, 160, 16);
    private static final BlockPos PAIR = new BlockPos(0, 160, 32);
    private static final BlockPos CREATE = new BlockPos(0, 160, 48);
    private static final List<BlockPos> ROTORS = List.of(REVERSE, HEAVY, PAIR, CREATE);
    private static final ResourceLocation CHECKPOINT = ResourceLocation.parse("a4mcwindtest:reserve");
    private final boolean reopen = Boolean.getBoolean("a4mc.windtest.reopen");
    private ServerLevel level;
    private FakePlayer player;
    private AutoCloseable weather;
    private volatile float east;
    private int ticks;
    private int directCount, bufferCount, locked;
    private int stage, elapsed, stable;
    private int idleEnergy, loadedEnergy, pairEnergy;

    public ReserveRuntimeTest() {
        if (!Boolean.getBoolean("a4mc.windtest")) return;
        NeoForge.EVENT_BUS.addListener(this::start);
        NeoForge.EVENT_BUS.addListener(this::stop);
        NeoForge.EVENT_BUS.addListener(this::tick);
    }

    private void start(ServerStartedEvent event) {
        level = event.getServer().overworld();
        player = FakePlayerFactory.getMinecraft(level);
        player.setPos(-3.4, 73, 54.5);
        if (!level.players().contains(player)) level.players().add(player);
        if (reopen) controlWind();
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

    private void controlWind() {
        weather = AeroAtmosphereApi.registerBackgroundWindProvider(A4mcId.of("minecraft", "overworld"),
                (w, x, z) -> AeroBackgroundWindSample.available(east, 0));
    }

    private void gate(boolean reverse) {
        var handle = level.getBlockEntity(GATE);
        try {
            check(Boolean.TRUE.equals(handle.getClass().getMethod("activate", boolean.class).invoke(handle, reverse)),
                    "Gate wheel refused input");
        } catch (ReflectiveOperationException e) {
            throw new AssertionError("Cannot turn gate wheel", e);
        }
    }

    private void click(BlockPos p) {
        player.setPos(p.getX()+2.5, p.getY()-1, p.getZ()+0.5);
        var hit = new BlockHitResult(Vec3.atCenterOf(p).add(0.5, 0, 0), Direction.EAST, p, false);
        var state = level.getBlockState(p);
        boolean used = state.is(Blocks.LEVER) ? state.useWithoutItem(level, player, hit).consumesAction()
                : state.useItemOn(ItemStack.EMPTY, level, player, InteractionHand.MAIN_HAND, hit) == ItemInteractionResult.SUCCESS;
        check(used, "Refused interaction at " + p);
    }

    private static ItemStack stack(String name) {
        return new ItemStack(BuiltInRegistries.ITEM.getOptional(ResourceLocation.parse(name)).orElseThrow());
    }

    private void recipe() {
        var input = CraftingInput.of(3, 1, List.of(stack("aerodynamics4mc:wind_vane"),
                stack("create:shaft"), stack("create:flywheel")));
        var recipe = level.getServer().getRecipeManager().getRecipeFor(RecipeType.CRAFTING, input, level).orElseThrow();
        var result = recipe.value().assemble(input, level.registryAccess());
        check(result.is(stack(FLYWHEEL).getItem()) && result.getCount() == 1, "Wrong flywheel recipe");
    }

    private KineticBlockEntity kinetic(BlockPos p) {
        check(level.getBlockEntity(p) instanceof KineticBlockEntity, "Missing kinetic block at " + p);
        return (KineticBlockEntity) level.getBlockEntity(p);
    }

    private WindFlywheelBlockEntity wheel(BlockPos p) {
        return (WindFlywheelBlockEntity) kinetic(p);
    }

    private int copper(BlockPos p) {
        var box = (Container) level.getBlockEntity(p.offset(0, -2, -4));
        int count = 0;
        for (int i = 0; i < box.getContainerSize(); i++) {
            ItemStack stack = box.getItem(i);
            if (BuiltInRegistries.ITEM.getKey(stack.getItem()).toString().equals("create:crushed_raw_copper")) {
                count += stack.getCount();
            }
        }
        return count;
    }

    private int lamps() {
        int count = 0;
        for (int x = 3; x <= 17; x++) {
            var state = level.getBlockState(BUFFER.north().east(x).below());
            if (state.getValue(BlockStateProperties.LIT)) count++;
        }
        return count;
    }

    private void factory(int t) {
        var bank = wheel(BUFFER.north());
        int signal = level.getSignal(BUFFER.north().east(), Direction.WEST);
        if (t % 200 == 0) {
            System.out.printf("RESERVE t=%d direct=%.1f buffered=%.1f energy=%d releasing=%s signal=%d lamps=%d copper=%d/%d%n",
                    t, kinetic(DIRECT.north()).getSpeed(), bank.getSpeed(), bank.storedTicks(), bank.releasing(),
                    signal, lamps(), copper(DIRECT), copper(BUFFER));
        }
        switch (t) {
            case 100 -> {
                recipe();
                check(bank.storedTicks() == 0 && signal == 0 && copper(BUFFER) == 0 && copper(DIRECT) == 0,
                        "Preloaded production or energy");
                click(DIRECT);
                click(BUFFER);
            }
            case 800 -> check(bank.storedTicks() > 0 && !bank.releasing() && signal > 0 && signal < 15 && lamps() == signal,
                    "Wind did not charge the bank");
            case 1500 -> {
                check(bank.storedTicks() == FULL && signal == 15 && lamps() == 15, "Bank not full");
                check(copper(DIRECT) > 0 && copper(BUFFER) > 0, "Both lines must work while charging");
                gate(false);
            }
            case 1660 -> {
                check(level.getBlockState(new BlockPos(7, 80, 57)).is(Blocks.WAXED_OXIDIZED_CUT_COPPER),
                        "Gate failed to rise");
                check(kinetic(DIRECT.north()).getSpeed() == 0 && kinetic(BUFFER).getGeneratedSpeed() == 0,
                        "Wind reached a sheltered bearing");
                check(bank.releasing() && bank.getSpeed() == 16 && bank.storedTicks() < FULL, "No handover");
                directCount = copper(DIRECT);
                bufferCount = copper(BUFFER);
            }
            case 2240 -> {
                check(copper(DIRECT) == directCount && copper(BUFFER) > bufferCount, "Missing reserve production");
                click(BUFFER.north().above());
            }
            case 2300 -> {
                check(!bank.releasing() && bank.getSpeed() == 0 && bank.storedTicks() > 0, "Lock failed");
                locked = bank.storedTicks();
            }
            case 2400 -> {
                check(bank.storedTicks() == locked && signal == lamps(), "Lock or reserve gauge failed");
                gate(true);
            }
            case 2680 -> {
                check(bank.storedTicks() > locked && !bank.releasing(), "Lock prevented charging");
                click(BUFFER.north().above());
            }
            case FACTORY_TICKS -> {
                check(bank.getSpeed() > 0 && kinetic(DIRECT.north()).getSpeed() > 0, "Gated lines failed to restart");
                controlWind();
            }
        }
    }

    private void tick(ServerTickEvent.Post event) {
        int t = ++ticks;
        if (t == 1) run("forceload add -32 -16 31 95");
        if (t == 50) run("tick sprint 18000t");
        if (!reopen && t >= 100 && t <= FACTORY_TICKS) factory(t);
        if (reopen ? t >= 120 : t > FACTORY_TICKS) bench();
    }

    private void install(BlockPos rotor) {
        int z = rotor.getZ();
        int radius = rotor.equals(HEAVY) ? 2 : 4;
        String bearing = rotor.equals(CREATE) ? "create:windmill_bearing" : "aerodynamics4mc:wind_power_bearing";
        run("setblock 0 160 " + z + " " + bearing + "[facing=east]{ScrollValue:" + (rotor.equals(REVERSE) ? 1 : 0) + "}");
        run("setblock -1 160 " + z + " " + FLYWHEEL + "[axis=x]");
        String load = rotor.equals(HEAVY) ? "create:crushing_wheel" : rotor.equals(PAIR) ? FLYWHEEL : "create:shaft";
        run("setblock -2 160 " + z + " " + load + "[axis=x]");
        run("fill 1 158 " + (z-radius) + " 1 161 " + (z+radius-1) + " create:white_sail[facing=east]");
    }

    private boolean settled(int wait) {
        var wind = AeroServerRuntime.sampleExposedWind(level, REVERSE.east().above(3));
        check(++elapsed < 1000 + wait, "Wind did not settle at stage " + stage + " expected " + east
                + " got " + wind.meanX() + "/" + wind.meanZ());
        if (Math.abs(wind.meanX()-east) < .01 && Math.abs(wind.meanZ()) < .01) stable++;
        else stable = 0;
        if (stable < wait) return false;
        elapsed = stable = 0;
        return true;
    }

    private void save(int reserve, int loaded) {
        var tag = new CompoundTag();
        tag.putInt("Locked", reserve);
        tag.putInt("Loaded", loaded);
        level.getServer().getCommandStorage().set(CHECKPOINT, tag);
        System.out.println("RESERVE_SAVE");
        level.getServer().halt(false);
    }

    private void bench() {
        if (!reopen && stage == 0) {
            for (var rotor : ROTORS) install(rotor);
            stage++;
            return;
        }
        if (!reopen && stage == 1) {
            if (!settled(40)) return;
            for (var rotor : ROTORS) click(rotor);
            stage++;
            return;
        }
        // Let the weather field converge first, then measure a fixed number of game ticks.
        int wait = 80;
        if (!reopen && stage == 5) wait = 1350; // 480,000 SU·t at 409 SU·t per tick
        if (reopen && stage == 2) wait = 3300;  // one full reserve at 160 SU·t per tick
        if (!settled(wait)) return;
        var idle = wheel(REVERSE.west());
        var loaded = wheel(HEAVY.west());
        var first = wheel(PAIR.west());
        var second = wheel(PAIR.west(2));
        int total = first.storedTicks() + second.storedTicks();
        System.out.printf("RESERVE %s stage=%d east=%.2f idle=%d@%.0f loaded=%d@%.0f pair=%d/%d@%.0f/%.0f%n",
                reopen ? "reopen" : "bench", stage, east, idle.storedTicks(), idle.getSpeed(),
                loaded.storedTicks(), loaded.getSpeed(), first.storedTicks(), second.storedTicks(),
                first.getGeneratedSpeed(), second.getGeneratedSpeed());
        var stock = wheel(CREATE.west());
        check(stock.getSpeed() == 4 && stock.storedTicks() == 0, "Stock Create motor charged a wind reserve");
        if (reopen) {
            restored(idle, loaded, first, second);
            return;
        }
        switch (stage++) {
            case 2 -> {
                check(idle.storedTicks() + loaded.storedTicks() + total == 0, "Energy without wind");
                east = -.27f;
            }
            case 3 -> {
                check(kinetic(HEAVY).getGeneratedSpeed() == 4 && loaded.isOverStressed()
                        && loaded.getSpeed() == 0 && loaded.storedTicks() == 0, "Overloaded rotor charged a reserve");
                check(first.getSpeed() == 4 && second.getSpeed() == 4, "Charger stalled a live rotor");
                pairEnergy = total;
            }
            case 4 -> {
                // A single 32-sail source at 4 RPM supplies 32 SU shared by both reserves.
                check(total > pairEnergy && total - pairEnergy <= 80 * 25, "Doubled available wind capacity");
                east = -2;
            }
            case 5 -> {
                check(idle.getSpeed() == -32 && loaded.getSpeed() == 32, "Wrong charging directions");
                check(idle.storedTicks() == FULL && loaded.storedTicks() == FULL && total == 2 * FULL,
                        "Incomplete charge under sustained full wind");
                east = 0;
            }
            case 6 -> {
                check(idle.releasing() && idle.getSpeed() == -16 && loaded.releasing() && loaded.getSpeed() == 16,
                        "Lost last drive direction");
                check(first.releasing() != second.releasing(), "Expected one active source per shaft");
                idleEnergy = idle.storedTicks();
                loadedEnergy = loaded.storedTicks();
                pairEnergy = total;
            }
            case 7 -> {
                check(idleEnergy - idle.storedTicks() == 80 * 32, "Friction cost mismatch");
                check(loadedEnergy - loaded.storedTicks() == 80 * (32 + 8 * 16), "Load cost mismatch");
                check(pairEnergy - total == 80 * 32, "Parallel reserves powered each other");
                run("setblock -1 161 0 redstone_block");
            }
            case 8 -> {
                check(!idle.releasing() && idle.getSpeed() == 0, "Reverse shaft ignored lock");
                save(idle.storedTicks(), loaded.storedTicks());
            }
        }
    }

    private void restored(WindFlywheelBlockEntity idle, WindFlywheelBlockEntity loaded,
                          WindFlywheelBlockEntity first, WindFlywheelBlockEntity second) {
        switch (stage++) {
            case 0 -> {
                var tag = level.getServer().getCommandStorage().get(CHECKPOINT);
                check(idle.storedTicks() > 0 && idle.storedTicks() == tag.getInt("Locked")
                        && !idle.releasing() && idle.getSpeed() == 0, "Restart changed locked reserve");
                check(loaded.releasing() && loaded.getSpeed() == 16 && loaded.storedTicks() < tag.getInt("Loaded"),
                        "Loaded reserve did not resume");
                check(first.releasing() != second.releasing(), "Restart duplicated reserve output");
                run("setblock -1 161 0 air");
            }
            case 1 -> {
                check(idle.releasing() && idle.getSpeed() == -16, "Restart lost reverse drive");
                // Put a real load on the two inline reserves and wait for the first to drain.
                run("setblock -3 160 32 create:crushing_wheel[axis=x]");
            }
            case 2 -> {
                check(!loaded.releasing() && loaded.getSpeed() == 0 && loaded.storedTicks() == 0,
                        "Exhausted reserve kept turning");
                check(idle.releasing() && idle.getSpeed() == -16, "Unloaded wheel drained too early");
                check(first.releasing() != second.releasing() && kinetic(PAIR.west(3)).getSpeed() == 16
                        && Math.min(first.storedTicks(), second.storedTicks()) == 0
                        && Math.max(first.storedTicks(), second.storedTicks()) < FULL,
                        "Second reserve failed to take over the loaded shaft");
                east = -.5f;
            }
            case 3 -> {
                check(!idle.releasing() && idle.getSpeed() == -8 && !first.releasing() && !second.releasing(),
                        "Slow returning wind failed to retake control");
                check(!loaded.releasing() && loaded.getSpeed() == 8 && loaded.storedTicks() > 0,
                        "Exhausted reserve failed to recharge");
                System.out.println("RESERVE_PASS");
                level.getServer().halt(false);
            }
        }
    }

    private static void check(boolean ok, String reason) {
        if (!ok) throw new AssertionError(reason);
    }
}
