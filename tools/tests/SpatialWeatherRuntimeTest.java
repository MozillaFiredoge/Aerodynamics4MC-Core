package com.aerodynamics4mc.runtime;

import com.aerodynamics4mc.network.packet.AeroLocalWeatherPacket;
import com.mojang.authlib.GameProfile;
import net.minecraft.core.BlockPos;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.server.level.ClientInformation;
import java.util.UUID;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.level.block.Blocks;

import java.nio.file.Files;
import java.nio.file.Path;
import java.util.Map;

/** Called on the isolated flat fixture after the lake has warmed up. */
final class SpatialWeatherRuntimeTest {
    private static final BlockPos HOME = BlockPos.ZERO;
    private static final BlockPos SHORE = new BlockPos(-10,67,1);
    private static final BlockPos FAR = new BlockPos(-100_000,0,120_000);

    static void run(ServerLevel world, WorldWeather weather, BackgroundMetGrid outer, MesoscaleGrid local)
            throws Exception {
        var source = world.getChunkSource();
        int loaded = source.getLoadedChunksCount();
        long now = world.getGameTime();
        var home = weather.latest().at(HOME);
        var shore = weather.latest().at(SHORE);
        check(home.terrain().waterFraction()==0.25f && Math.hypot(shore.east(),shore.south())>0.01,"Missing lake breeze");

        // The survey has left the old lake behind, but it is still in L1.
        var nearby = HOME.offset(384,0,0);
        weather.survey(world,nearby);
        check(!weather.capture().local().containsKey(0L),"Test must outrun the survey");
        var nearbyFrame = step(world,weather,outer,local,nearby,now);
        check(nearbyFrame.at(HOME).terrain().waterFraction()==.25f,"Lake vanished when survey moved");
        check(nearbyFrame.at(HOME).airK()==home.airK(),"Moving the observer changed overlapping air");

        // Travel hundreds of kilometres without loading the destination.
        check(source.getChunkNow(FAR.getX()>>4,FAR.getZ()>>4)==null,"Remote test area was generated");
        weather.survey(world,FAR);
        check(weather.capture().tiles().isEmpty(),"Remote survey inherited player edits");
        var far = step(world,weather,outer,local,FAR,now);
        for (var c : far.columns()) {
            check(c.terrain().waterFraction()==0 && c.east()==0 && c.south()==0 && c.rainMmHour()==0,
                    "Dry plain inherited a remote coastline");
        }

        // Reopen from disk while still away. No fresh block scan at home.
        weather.select(WorldWeather.Mode.CLASSIC);
        weather.select(WorldWeather.Mode.NATURAL);
        check(weather.capture().tiles().isEmpty(),"Test must start without fresh measurements");
        var returned = step(world,weather,outer,local,HOME,now);
        var back = returned.at(HOME);
        check(home.equals(back),"Rapid return changed the lake column: "+home+" / "+back);
        var breeze = returned.at(SHORE);
        check(shore.equals(breeze),"Rapid return changed the shore breeze: "+shore+" / "+breeze);
        check(weather.regionStats().restored()>=1089 && weather.regionStats().failures()==0,
                "Missing archived air on return");
        check(weather.regionStats().pages()<=WeatherRegions.MAX_PAGES,"Region cache exceeded cap");

        // A partial survey cannot dilute the remembered 25% lake.
        weather.survey(world,HOME);
        check(step(world,weather,outer,local,HOME,now).at(HOME).terrain().waterFraction()==.25f,
                "First eight chunks erased the previous survey");
        step(world,weather,outer,local,FAR,now);
        weather.select(WorldWeather.Mode.CLASSIC);
        weather.select(WorldWeather.Mode.NATURAL);
        var later = step(world,weather,outer,local,HOME,now+240000);
        var aged = later.at(HOME);
        check(aged.terrain().waterFraction()==.25f && aged.airK()!=home.airK(),"Dormant state did not age");
        check(source.getChunkNow(FAR.getX()>>4,FAR.getZ()>>4)==null && loaded==source.getLoadedChunksCount(),
                "Weather generated or loaded a new chunk");

        verifyOverlap(world);
        verifyPlayers(world,weather,local);
        check(loaded==source.getLoadedChunksCount(),"Multiplayer weather loaded chunks");
        // Replace the lake and rescan. A measurement wins over the archive.
        for (int x=0;x<32;x++) for (int z=0;z<32;z++)
            world.setBlock(new BlockPos(x,-61,z),Blocks.GRASS_BLOCK.defaultBlockState(),2);
        for (int i=0;i<50;i++) weather.survey(world,HOME);
        check(step(world,weather,outer,local,HOME,now+240000).at(HOME).terrain().waterFraction()==0,
                "Remembered lake survived a verified fill");
        step(world,weather,outer,local,FAR,now+240000);
        weather.select(WorldWeather.Mode.CLASSIC);
        weather.select(WorldWeather.Mode.NATURAL);
        check(step(world,weather,outer,local,HOME,now+240000).at(HOME).terrain().waterFraction()==0,
                "Removed lake returned from disk");
        verifyStorage();
        profileWindows(world,weather,local);
        check(source.getLoadedChunksCount()==loaded,"Four-window run generated chunks");
        System.out.printf(java.util.Locale.ROOT,
                "THERMAL SPATIAL PASS loaded=%d->%d remembered=%.2f wind=%.4f->%.4f after10days=%.4f pages=%d%n",
                loaded,source.getLoadedChunksCount(),back.terrain().waterFraction(),
                Math.hypot(shore.east(),shore.south()),Math.hypot(breeze.east(),breeze.south()),
                Math.hypot(later.at(SHORE).east(),later.at(SHORE).south()),weather.regionStats().pages());
    }

    private static ThermalDomain.Frame step(ServerLevel world, WorldWeather weather, BackgroundMetGrid outer,
                                             MesoscaleGrid local, BlockPos focus, long gameTime) {
        var input = weather.capture(gameTime);
        input.engine().advance(input,world,focus,AeroServerRuntime.getInstance().tickCounter,6000,
                new WorldgenSeedTerrainProvider(),outer,local);
        var frame = weather.latest();
        check(frame.budget().cfl()<=.75 && frame.budget().error()<1e-8,"Invalid window ledger");
        check(frame==local.snapshot().thermal(),"Unpublished thermal return");
        return frame;
    }

    private static void verifyOverlap(ServerLevel world) {
        check(WorldWeather.Engine.skippedNight(13000,24030,64)==10966,"Night duration");
        check(WorldWeather.Engine.skippedNight(23980,24044,64)==0,"Double-counted midnight");
        check(WorldWeather.Engine.skippedNight(6000,6000,64)==0,"Frozen time advanced");
        check(WorldWeather.Engine.skippedNight(18000,0,64)==0,"Time command cooled backwards");
        var west = new ThermalDomain(64,4);
        var east = new ThermalDomain(64,4);
        var left = new BlockPos(-128,-60,0);
        var right = new BlockPos(128,-60,0);
        var provider = new WorldgenSeedTerrainProvider();
        var lake = Map.of(0L,new SurfaceSurvey.Observation(256,-60,1,0,0));
        var pair = java.util.List.of(west,east);
        boolean transported = false;
        for (int k=0;k<=8;k++) {
            var frames = new java.util.ArrayList<ThermalDomain.Frame>();
            frames.add(west.refresh(world,left,k*64,.05f,400,provider,lake));
            frames.add(east.refresh(world,right,k*64,.05f,400,provider,lake));
            ThermalDomain.synchronize(world,pair,frames);
            for (int x=-2;x<=2;x++) {
                var p = new BlockPos(64*x,-60,0);
                check(frames.get(0).at(p).equals(frames.get(1).at(p)),"Seam disagreement at "+p);
            }
            for (var frame:frames) {
                transported |= Math.abs(frame.budget().lateral())>1e-10;
                check(frame.budget().error()<1e-7 && Math.abs(frame.heat().residual())<1e-4
                        && frame.budget().cfl()<=.75,"Overlap lost heat or water");
            }
        }
        check(transported,"No halo exchange");
        System.out.println("THERMAL OVERLAP PASS identical air across the seam, water and energy accounted, sleep clock");
    }

    private static void verifyPlayers(ServerLevel world, WorldWeather weather, MesoscaleGrid local)
            throws Exception {
        var runtime = AeroServerRuntime.getInstance();
        var server = world.getServer();
        var capture = AeroServerRuntime.class.getDeclaredMethod("captureBackgroundRefreshBatch",
                net.minecraft.server.MinecraftServer.class);
        var apply = AeroServerRuntime.class.getDeclaredMethod("applyBackgroundRefreshBatch",capture.getReturnType());
        var payload = AeroServerRuntime.class.getDeclaredMethod("buildLocalWeatherPayloadForPlayer",ServerPlayer.class);
        capture.setAccessible(true);
        apply.setAccessible(true);
        payload.setAccessible(true);
        var home = world.players().getFirst();
        var sailor = new ServerPlayer(server,world,new GameProfile(UUID.randomUUID(),"WeatherAway"),
                ClientInformation.createDefault());
        var third = new ServerPlayer(server,world,new GameProfile(UUID.randomUUID(),"WeatherFar"),
                ClientInformation.createDefault());
        sailor.setPos(FAR.getX(),80,FAR.getZ());
        third.setPos(30000,80,-20000);
        world.players().add(sailor);
        world.players().add(third);
        try {
            apply.invoke(runtime,capture.invoke(runtime,server));
            check(weather.activeCount()==3,"Distant players lost coverage");
            var homeSnapshot = local.snapshotAt(home.blockPosition());
            var remote = local.snapshotAt(sailor.blockPosition());
            var another = local.snapshotAt(third.blockPosition());
            check(remote!=another && remote!=homeSnapshot && homeSnapshot!=another,"Map alias");
            check(remote.covers(FAR) && another.covers(third.blockPosition()) && homeSnapshot.covers(HOME),
                    "Map routed to midpoint or wrong player");
            check(local.sample(FAR)!=null && local.sample(third.blockPosition())!=null,"Missing remote wind");
            check(AeroServerRuntime.surfaceWeatherAt(world,FAR).waterFraction()==0 &&
                    AeroServerRuntime.surfaceWeatherAt(world,HOME).waterFraction()==.25f,"Remote meter leaked");
            check(AeroServerRuntime.backgroundMetGrids.get(world.dimension()).sample(FAR)!=null,"Missing remote L0");
            var a = (AeroLocalWeatherPacket)payload.invoke(runtime,home);
            var b = (AeroLocalWeatherPacket)payload.invoke(runtime,sailor);
            check(a!=null && b!=null && a!=b && b.getCenterCellX()==remote.centerCellX()
                    && b.getCenterCellZ()==remote.centerCellZ(),"Remote precipitation packet mismatch");
            check(payload.invoke(runtime,home)==a,"Alternating requests rebuilt the first packet");

            weather.select(WorldWeather.Mode.CLASSIC);
            weather.select(WorldWeather.Mode.NATURAL);
            java.util.Collections.swap(world.players(),0,1);
            apply.invoke(runtime,capture.invoke(runtime,server));
            check(weather.activeCount()==3 && "resumed".equals(weather.checkpointStatus()),"Multi-window reload");
            check(local.snapshotAt(HOME).thermal().at(HOME).equals(homeSnapshot.thermal().at(HOME)),
                    "Changing player order changed weather");
            check(local.snapshotAt(FAR).thermal().at(FAR).equals(remote.thermal().at(FAR)),"Lost remote snapshot");

            sailor.setPos(20,80,10);
            third.setPos(-12,80,2);
            apply.invoke(runtime,capture.invoke(runtime,server));
            check(weather.activeCount()==1 && local.sample(FAR)==null,"Retired window still published");
            check(local.snapshotAt(HOME)==local.snapshotAt(sailor.blockPosition()),"Nearby players failed to share a grid");
            check(local.snapshotAt(HOME).thermal().at(HOME).terrain().waterFraction()==.25f,"Regroup lost lake");
            System.out.println("THERMAL PLAYERS PASS 3 separate areas, L0/L1, map, meter, rain packets, restart, regroup");
        } finally {
            world.players().remove(sailor);
            world.players().remove(third);
        }
    }

    // Time capture (normally on the game thread) separately from the
    // asynchronous computation. Deliberately serialize them for repeatability.
    private static void profileWindows(ServerLevel world, WorldWeather weather, MesoscaleGrid local)
            throws Exception {
        var runtime = AeroServerRuntime.getInstance();
        var server = world.getServer();
        var capture = AeroServerRuntime.class.getDeclaredMethod("captureBackgroundRefreshBatch",
                net.minecraft.server.MinecraftServer.class);
        var apply = AeroServerRuntime.class.getDeclaredMethod("applyBackgroundRefreshBatch",capture.getReturnType());
        capture.setAccessible(true);
        apply.setAccessible(true);
        var crew = new java.util.ArrayList<ServerPlayer>();
        int initial = runtime.tickCounter;
        try {
            for (int count : new int[]{1,4}) {
                // Two pairs of neighbours exercise both shared grid borders and remote terrain.
                for (int i=1;i<count;i++) {
                    var p = new ServerPlayer(server,world,new GameProfile(UUID.randomUUID(),"Survey"+i),
                            ClientInformation.createDefault());
                    p.setPos((i%2)*1152,80,(i/2)*8192);
                    world.players().add(p);
                    crew.add(p);
                }
                int samples = 32;
                long[] setup = new long[samples], solve = new long[samples];
                for (int i=-6;i<samples;i++) {
                    runtime.tickCounter += AeroServerRuntime.MESOSCALE_REFRESH_TICKS;
                    long start = System.nanoTime();
                    var batch = capture.invoke(runtime,server);
                    long captured = System.nanoTime();
                    apply.invoke(runtime,batch);
                    long done = System.nanoTime();
                    if (i>=0) {
                        setup[i] = captured-start;
                        solve[i] = done-captured;
                    }
                    check(weather.activeCount()==count,"Unexpected active window count "+weather.activeCount());
                    for (var player : world.players()) {
                        var frame = local.snapshotAt(player.blockPosition()).thermal();
                        check(frame.tick()==runtime.tickCounter && frame.budget().error()<1e-7
                                && frame.budget().cfl()<=.75 && Math.abs(frame.heat().residual())<1e-4,
                                "Stale or unbalanced player weather");
                    }
                }
                java.util.Arrays.sort(setup);
                java.util.Arrays.sort(solve);
                int p95 = (int)Math.ceil(.95*samples)-1;
                System.out.printf(java.util.Locale.ROOT,
                        "THERMAL PERF windows=%d samples=%d captureP95=%.3f ms solveP50=%.2f ms solveP95=%.2f ms max=%.2f ms%n",
                        count,samples,setup[p95]/1e6,solve[samples/2]/1e6,solve[p95]/1e6,solve[samples-1]/1e6);
            }
        } finally {
            world.players().removeAll(crew);
            runtime.tickCounter = initial;
        }
    }

    private static void verifyStorage() throws Exception {
        var dir = Path.of("region-test");
        var memory = new WeatherRegions(dir,"test",42);
        var tile = new SurfaceSurvey.Tile(-1,-1,16,1024,16,0,0);
        memory.begin(16384,100,Map.of(0L,tile));
        var air = new MoistAtmosphere(4,64);
        for (int i=0;i<16;i++) air.surface(i,290,1,115000,0.05,.8);
        var state = air.sleep(0,90);
        memory.put(-1,-1,64,state);
        check(memory.flush().failures()==0,"Region write");
        check(memory.observation(255,255,64).water()==1,"Wrapped observation alias");
        check(memory.get(255,255,64).equals(state),"Wrapped weather alias");
        memory.begin(0,100,Map.of());
        for (int i=0;i<100;i++) memory.observation(i*32,0,64);
        check(memory.flush().pages()<=WeatherRegions.MAX_PAGES && state.equals(memory.get(-1,-1,64)),"Eviction");
        try (var files=Files.list(dir)) {
            check(files.count()==1,"Reading unknown regions wrote empty files");
        }
        var other = new WeatherRegions(dir,"test",41);
        other.begin(0,100,Map.of());
        check(other.get(-1,-1,64)==null,"Mismatched seed");
        var path = dir.resolve("r.-1.-1.gz");
        byte[] broken = Files.readAllBytes(path);
        broken[broken.length-8] ^= 42;
        Files.write(path,broken);
        var damaged = new WeatherRegions(dir,"test",42);
        damaged.begin(0,100,Map.of());
        check(damaged.observation(-1,-1,64)==null && damaged.flush().failures()==1,
                "Corrupt region partially applied");
    }

    private static void check(boolean ok, String reason) {
        if (!ok) throw new AssertionError(reason);
    }
}
