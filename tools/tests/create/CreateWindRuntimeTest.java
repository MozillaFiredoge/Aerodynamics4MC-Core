package windtest;

import com.aerodynamics4mc.api.A4mcId;
import com.aerodynamics4mc.api.AeroAtmosphereApi;
import com.aerodynamics4mc.api.AeroBackgroundWindSample;
import com.aerodynamics4mc.runtime.AeroServerRuntime;
import com.aerodynamics4mc.runtime.FanAirflow;
import net.minecraft.core.BlockPos;
import net.minecraft.server.MinecraftServer;
import net.minecraft.world.level.block.state.properties.BlockStateProperties;
import net.neoforged.fml.ModList;
import net.neoforged.fml.common.Mod;
import net.neoforged.neoforge.common.NeoForge;
import net.neoforged.neoforge.common.util.FakePlayerFactory;
import net.neoforged.neoforge.event.server.ServerStartedEvent;
import net.neoforged.neoforge.event.server.ServerStoppingEvent;
import net.neoforged.neoforge.event.tick.ServerTickEvent;

/** Disposable server fixture, never packaged into a game jar. See tools/check-create-wind.py. */
@Mod("a4mcwindtest")
public final class CreateWindRuntimeTest {
    private static final int[] LANES = {0, 12, 24, 36};
    private volatile float east = 3;
    private AutoCloseable wind;
    private MinecraftServer server;
    private boolean boats;

    public CreateWindRuntimeTest() {
        if (!Boolean.getBoolean("a4mc.windtest")) return;
        NeoForge.EVENT_BUS.addListener(this::start);
        NeoForge.EVENT_BUS.addListener(this::stop);
        NeoForge.EVENT_BUS.addListener(this::tick);
    }

    private void start(ServerStartedEvent e) {
        server = e.getServer();
        boats = ModList.get().isLoaded("aerodynamics4mc_compat_create_aeronautics");
        var level = server.overworld();
        wind = AeroAtmosphereApi.registerBackgroundWindProvider(A4mcId.of("minecraft", "overworld"),
                (w, x, z) -> AeroBackgroundWindSample.available(east, 0));
        var player = FakePlayerFactory.getMinecraft(level);
        player.setPos(3.5, 80, 3.5);
        if (!level.players().contains(player)) level.players().add(player);
    }

    private void stop(ServerStoppingEvent e) {
        var level = server.overworld();
        level.players().remove(FakePlayerFactory.getMinecraft(level));
        try {
            wind.close();
        } catch (Exception ex) {
            throw new IllegalStateException(ex);
        }
    }

    private void run(String command) {
        server.getCommands().performPrefixedCommand(server.createCommandSourceStack(), command);
    }

    private void raft(int z, String axis) {
        run("fill 4 78 " + (z-1) + " 6 78 " + (z+1) + " oak_planks");
        if (axis.equals("z")) run("fill 4 79 " + z + " 6 80 " + z + " simulated:white_symmetric_sail[axis=z]");
        if (axis.equals("x")) run("fill 5 79 " + (z-1) + " 5 80 " + (z+1) + " simulated:white_symmetric_sail[axis=x]");
        run("sable assemble area 4 78 " + (z-1) + " 6 80 " + (z+1));
    }

    private void fan(int y, int z, int rpm) {
        run("setblock 0 " + y + " " + z + " air");
        run("setblock 0 " + y + " " + z + " create:creative_motor[facing=east]{ScrollValue:" + rpm + "}");
        run("setblock 1 " + y + " " + z + " create:encased_fan[facing=east]");
    }

    private void read(String name, int y, int z) {
        var p = new BlockPos(5, y, z);
        var level = server.overworld();
        var measured = FanAirflow.measure(level, p);
        int power = level.getBlockState(p.below()).getOptionalValue(BlockStateProperties.POWER).orElse(-1);
        System.out.println("JET " + name + " " + measured.velocity().x + " " + measured.nativeFan().speed()
                + " " + measured.blowing() + " " + measured.sucking() + " " + power);
    }

    private void snapshot(String name) {
        var w = AeroServerRuntime.sampleExposedWind(server.overworld(), new BlockPos(5, 80, 0));
        System.out.println("BOATS " + name + " " + w.meanX());
        run("sable info @e");
        run("aero_ca structure_wind");
        System.out.println("END_BOATS");
        run("sable remove @e");
    }

    private void poweredCraft() {
        run("fill 4 85 0 4 86 1 aeronautics:levitite");
        run("setblock 5 85 0 create:creative_motor[facing=east]{ScrollValue:128}");
        run("setblock 6 85 0 create:encased_fan[facing=east]");
        run("sable assemble area 4 85 0 6 86 1");
        run("sable forceload add @e");
    }

    private void tugs() {
        for (int z : new int[]{0, 12, 24}) {
            run("fill -5 78 " + (z-3) + " 1 79 " + (z+3) + " oak_planks");
            fan(80, z, z == 12 ? -128 : 128);
        }
        run("fill 3 77 22 3 83 26 glass");
        // A fan blowing directly into a sail on its own hull cannot drive that hull.
        run("fill -2 78 33 4 79 39 oak_planks");
        run("setblock -1 80 36 aerodynamics4mc:fan[facing=east]");
        run("fill 3 80 35 3 80 37 simulated:white_symmetric_sail[axis=x]");
    }

    private void launchTugs() {
        for (int z : new int[]{0, 12, 24}) {
            run("sable assemble area -5 78 " + (z-3) + " 1 80 " + (z+3));
            // Leave room for both vessels to close for five seconds without a collision.
            run("fill 5 78 " + (z-1) + " 7 78 " + (z+1) + " oak_planks");
            run("fill 6 79 " + (z-1) + " 6 80 " + (z+1) + " simulated:white_symmetric_sail[axis=x]");
            run("sable assemble area 5 78 " + (z-1) + " 7 80 " + (z+1));
        }
        run("sable assemble area -2 78 33 4 80 39");
        run("sable forceload add @e");
    }

    private void tick(ServerTickEvent.Post event) {
        int t = (int) server.overworld().getGameTime();
        switch (t) {
            case 1 -> {
                run("gamerule doMobSpawning false");
                run("gamerule doDaylightCycle false");
                run("forceload add -32 -32 63 63");
            }
            case 40 -> {
                fan(80, -12, 128);
                run("setblock 5 79 -12 aerodynamics4mc:wind_turbine_probe[tunnel_mode=true]");
                // A second Create fan washes red wool through water against a stop.
                run("fill 0 81 -22 8 81 -18 stone");
                run("fill 1 82 -21 7 82 -21 glass");
                run("fill 1 82 -19 7 82 -19 glass");
                run("setblock 7 82 -20 glass");
                fan(82, -20, 128);
                run("setblock 2 82 -20 water");
                run("summon item 4.5 82.25 -19.5 {Item:{id:\"minecraft:red_wool\",count:1}}");
                run("tick sprint 1900t");
            }
            case 80 -> {
                read("push", 80, -12);
                fan(80, -12, -128);
            }
            case 120 -> {
                read("pull", 80, -12);
                run("setblock 3 80 -12 stone");
            }
            case 160 -> {
                read("blocked", 80, -12);
                run("setblock 3 80 -12 air");
                run("setblock 0 80 -12 air");
            }
            case 200 -> {
                read("idle", 80, -12);
                run("execute if entity @e[type=item,nbt={Item:{id:\"minecraft:white_wool\"}}] run say WASHED_WOOL");
                if (!boats) finish();
            }
        }
        if (!boats) return;
        switch (t) {
            case 60 -> run("fill 2 75 31 2 86 41 stone");
            case 120 -> {
                raft(0, "x");
                raft(12, "z");
                raft(24, "");
                raft(36, "x");
                run("sable forceload add @e");
            }
            case 320 -> {
                snapshot("east");
                east = -3;
            }
            case 420 -> {
                raft(0, "x");
                run("sable forceload add @e");
            }
            case 620 -> {
                snapshot("west");
                run("aero_ca structure_wind false");
            }
            case 640 -> {
                raft(0, "x");
                run("sable forceload add @e");
            }
            case 740 -> {
                snapshot("disabled");
                run("aero_ca structure_wind true");
                east = 0;
                run("fill 2 75 31 2 86 41 air");
                fan(79, 0, 128);
                fan(79, 12, -128);
                run("setblock 1 79 24 aerodynamics4mc:fan[facing=east,enabled=true]");
            }
            case 840 -> {
                for (int z : LANES) {
                    read("dock" + z, 79, z);
                    raft(z, "x");
                }
                run("sable forceload add @e");
            }
            case 940 -> snapshot("dock");
            case 950 -> {
                for (int z : LANES) run("fill 0 79 " + z + " 1 79 " + z + " air");
                poweredCraft();
            }
            case 1050 -> {
                snapshot("powered");
                run("aero_ca structure_wind false");
            }
            case 1060 -> poweredCraft();
            case 1160 -> {
                snapshot("baseline");
                run("aero_ca structure_wind true");
                east = 3;
            }
            case 1260 -> {
                for (int z = 0; z <= 55; z += 5) raft(z, "x");
                run("sable forceload add @e");
            }
            case 1360 -> {
                snapshot("fleet");
                east = 0;
            }
            case 1440, 1590 -> tugs();
            case 1460, 1610 -> launchTugs();
            case 1540 -> {
                read("mobilePush", 79, 0);
                read("mobilePull", 79, 12);
                read("mobileWall", 79, 24);
                var own = FanAirflow.measure(server.overworld(), new BlockPos(1, 79, 36));
                if (own.velocity().x < 0.2) throw new AssertionError("Missing A4MC current on the self-test rig");
            }
            case 1560 -> {
                snapshot("mobile");
                run("aero_ca structure_wind false");
            }
            case 1690 -> read("mobileOff", 79, 0);
            case 1710 -> snapshot("mobileBaseline");
            case 1730 -> finish();
        }
    }

    private void finish() {
        System.out.println("WIND_TEST_DONE");
        server.halt(false);
    }
}
