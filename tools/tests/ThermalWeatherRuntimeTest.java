package com.aerodynamics4mc.runtime;

import com.aerodynamics4mc.api.*;
import com.aerodynamics4mc.network.packet.AeroLocalWeatherPacket;
import com.mojang.authlib.GameProfile;
import net.minecraft.core.BlockPos;
import net.minecraft.server.level.ClientInformation;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.level.block.Blocks;

import java.nio.file.Files;
import java.util.Arrays;
import java.util.Locale;
import java.util.UUID;

/** Disposable worlds only. WeatherOriginProbe has already loaded the 128 x 128 test area. */
public final class ThermalWeatherRuntimeTest {
    public static void run(ServerLevel world) throws Exception {
        var runtime = AeroServerRuntime.getInstance();
        var server = world.getServer();
        var id = world.dimension().location();
        var player = new ServerPlayer(server, world, new GameProfile(UUID.randomUUID(), "WeatherTest"),
                ClientInformation.createDefault());
        player.setPos(1,80,1);
        var capture = AeroServerRuntime.class.getDeclaredMethod("captureBackgroundRefreshBatch",net.minecraft.server.MinecraftServer.class);
        capture.setAccessible(true);
        var apply = AeroServerRuntime.class.getDeclaredMethod("applyBackgroundRefreshBatch",capture.getReturnType());
        apply.setAccessible(true);
        var local = AeroServerRuntime.class.getDeclaredMethod("localWeatherPayload",ServerLevel.class,MesoscaleGrid.Snapshot.class);
        local.setAccessible(true);
        var state = runtime.weatherFor(world);
        boolean cove = world.getSeed() == 112038L;
        long day = world.getDayTime();
        int ticks = runtime.tickCounter;
        var originalMode = state.mode();
        report("initialMode=%s",originalMode);
        world.players().add(player);
        try {
            world.setDayTime(6000);
            runtime.selectWeather(world,WorldWeather.Mode.OBSERVE);
            checkSavedMode(world,WorldWeather.Mode.OBSERVE);
            for (int x=-4; x<4; x++) for (int z=-4; z<4; z++) {
                world.getChunk(x,z);
                check(world.getChunkSource().getChunkNow(x,z)!=null,"Test chunk unavailable "+x+" "+z);
            }
            int loaded = world.getChunkSource().getLoadedChunksCount();
            for (int i=0; i<50; i++) state.survey(world,BlockPos.ZERO);
            check(loaded==world.getChunkSource().getLoadedChunksCount(),"Survey loaded chunks");
            var seen = state.capture().local();
            int observations = 0;
            double water = 0;
            for (int x=-1;x<=0;x++) for (int z=-1;z<=0;z++) {
                var column = seen.get(SurfaceSurvey.key(x,z));
                check(column!=null,"No surface observations");
                report("cell %d %d n=%d water=%.3f height=%.2f",x,z,column.count(),column.water(),column.height());
                observations += column.count();
                water += column.water()*column.count();
            }
            report("survey %s columns=%d wet=%.0f loaded=%d",cove?"bay":"flat",observations,water,loaded);
            check(observations==1024,"Missing loaded terrain");
            check(cove ? water>0 && water<1024 : water==0,"Unexpected observed water");
            runtime.tickCounter=1;
            apply.invoke(runtime,capture.invoke(runtime,server));
            var grid = AeroServerRuntime.mesoscaleMetGrids.get(world.dimension());
            var outer = AeroServerRuntime.backgroundMetGrids.get(world.dimension());
            check(state.latest()!=null && grid.snapshot().thermal()==null,"Observation must stay separate");
            check(state.latest().at(BlockPos.ZERO).terrain().observedColumns()==256,"Wrong sample provenance");
            runtime.selectWeather(world,WorldWeather.Mode.NATURAL);
            checkSavedMode(world,WorldWeather.Mode.NATURAL);
            var old = state.latest();
            double peak = 0, peakRain = 0;
            long start = System.nanoTime();
            double beforeLake = 0;
            for (int k=1; k<=60; k++) {
                if (!cove && k==10) {
                    beforeLake = peak;
                    for (int x=0;x<32;x++) for (int z=0;z<32;z++)
                        world.setBlock(new BlockPos(x,-61,z),Blocks.WATER.defaultBlockState(),2);
                    for (int i=0;i<50;i++) state.survey(world,BlockPos.ZERO);
                    check(state.capture().local().get(0L).water()==0.25f,"The new lake must occupy a quarter cell");
                }
                runtime.tickCounter += 64;
                apply.invoke(runtime,capture.invoke(runtime,server));
                grid.runPendingSteps();
                var frame = state.latest();
                var snapshot = grid.snapshot();
                check(snapshot.thermal()==frame && frame.tick()==runtime.tickCounter,"Stale publication");
                var packet = (AeroLocalWeatherPacket)local.invoke(runtime,world,snapshot);
                var sample = grid.sample(new BlockPos(1,cove?68:-60,1));
                float[] u = new float[1], v = new float[1], w = new float[1];
                check(grid.seedL2Window(new BlockPos(1,cove?68:-60,1),1,1,1,u,w,v,new float[1],new float[1]),
                        "Unable to seed thermal column");
                check(sample!=null && sample.thermal()==frame.at(BlockPos.ZERO)
                        && Math.abs(sample.windX()-u[0])+Math.abs(sample.windZ()-v[0])+Math.abs(sample.windY()-w[0])<1e-5,
                        "Gameplay and L2 used different interpolated winds");
                double speed = 0, rain = 0;
                for (int i=0; i<frame.columns().length; ++i) {
                    var c = frame.columns()[i];
                    speed = Math.max(speed, Math.hypot(c.east(),c.south()));
                    rain = Math.max(rain,c.rainMmHour());
                    short packed = packet.getPackedWeather()[i*AeroLocalWeatherPacket.CHANNEL_COUNT + AeroLocalWeatherPacket.CH_PRECIPITATION];
                    double encoded = (packed/32767.0+1)*0.5;
                    check(Math.abs(encoded + Math.expm1(-c.rainMmHour()/1.5))<0.00004,"Rain packet does not match fallout");
                }
                var budget = frame.budget();
                check(budget.error()<1e-8 && budget.cfl()<=0.75,"Budget/CFL");
                if (!cove && k<10) {
                    check(speed==0 && rain==0 && outer.sample(BlockPos.ZERO).backgroundWindX()==0,"Calm control drifted");
                }
                check(snapshot.terrainCoastBreezeX()[snapshot.index(16,0,16)]==0,"Empirical coast term leaked");
                if (k==1 || k%10==0 || rain>peakRain+0.2) {
                    var center = frame.at(new BlockPos(-10,67,1));
                    report("k=%d ground=%.3f dP=%.5f u=%.4f v=%.4f max=%.5f cloud=%.4f rain=%.5f peakRain=%.5f cfl=%.4f err=%.2e",
                            k,center.surfaceK(),center.pressurePa(),center.east(),center.south(),speed,
                            center.cloudMm(),center.rainMmHour(),rain,budget.cfl(),budget.error());
                }
                peak = Math.max(peak,speed);
                peakRain = Math.max(peakRain,rain);
            }
            report("elapsed_ms_per_refresh=%.3f max_speed=%.5f max_rain=%.6f prior_speed=%.6f",
                    (System.nanoTime()-start)/60e6,peak,peakRain,beforeLake);
            check(old.tick()==1 && old.at(BlockPos.ZERO).east()==0,"Published frame mutated");
            check(peak>0.01,"Heating failed to start circulation");
            check(peakRain==0,"Dry start must allow sailing without immediate rain");
            if (cove) check(peak>1.0,"No usable sea breeze");
            else verifyShelter(world);
            var last = state.latest();
            runtime.selectWeather(world,WorldWeather.Mode.CLASSIC);
            checkSavedMode(world,WorldWeather.Mode.CLASSIC);
            runtime.selectWeather(world,WorldWeather.Mode.NATURAL);
            runtime.tickCounter=1;
            apply.invoke(runtime,capture.invoke(runtime,server));
            check("resumed".equals(state.checkpointStatus()),"Missing checkpoint on re-entry");
            check(Arrays.equals(last.columns(),state.latest().columns()) && last.budget().equals(state.latest().budget()),
                    "Restart lost thermal, soil or wind history before the first survey");
            var sampleStore = new WeatherCheckpoint(java.nio.file.Path.of("check","air.bin"),id.toString(),world.getSeed());
            var domains = new WeatherCheckpoint.Domains();
            var focus = BlockPos.ZERO;
            var provider = new WorldgenSeedTerrainProvider();
            var humid = state.capture();
            domains.coarse().refresh(world,focus,10,.05f,680,provider,humid.coarse());
            domains.local().refresh(world,focus,10,.05f,680,provider,humid.local(),domains.coarse());
            byte[] first = sampleStore.encode(domains);
            sampleStore.publish(first,10);
            domains.coarse().refresh(world,focus,74,.05f,680,provider,humid.coarse());
            domains.local().refresh(world,focus,74,.05f,680,provider,humid.local(),domains.coarse());
            sampleStore.publish(sampleStore.encode(domains),74);
            sampleStore.close();
            var primary = java.nio.file.Path.of("check","air.bin");
            byte[] corrupt = Files.readAllBytes(primary);
            corrupt[corrupt.length/2] ^= 1;
            Files.write(primary,corrupt);
            var recovered = new WeatherCheckpoint(primary,id.toString(),world.getSeed());
            var previous = recovered.load();
            check("recovered backup".equals(recovered.status()) && Arrays.equals(first,recovered.encode(previous)),
                    "Corrupted primary did not restore previous state");
            Files.write(primary.resolveSibling("air.bin.bak"),new byte[]{1,2,3});
            var empty = new WeatherCheckpoint(primary,id.toString(),world.getSeed());
            empty.load();
            check("reinitialized".equals(empty.status()),"Unrecoverable checkpoint was trusted");
            report("CHECKPOINT PASS initial re-entry, exact state, checksum, backup and safe reinitialization");
            if (!cove) SpatialWeatherRuntimeTest.run(world,state,outer,grid);
            var dimension = A4mcId.of(id.getNamespace(),id.getPath());
            try (var terrain = AeroTerrainApi.registerProvider(A4mcId.parse("test:weather"),
                        (w,x,z)->AeroTerrainSample.available(64,.8f,.04f,AeroTerrainSurfaceClass.FOREST));
                 var wind = AeroAtmosphereApi.registerBackgroundWindProvider(dimension,
                        (w,x,z)->AeroBackgroundWindSample.available(3,-4))) {
                runtime.tickCounter += 64;
                apply.invoke(runtime,capture.invoke(runtime,server));
                var column=state.latest().at(BlockPos.ZERO);
                check(column.terrain().observedColumns()<0 && column.terrain().waterFraction()==0,"Terrain API ignored");
                check(column.external() && column.east()==3 && column.south()==-4,"Wind API ignored");
            }
            runtime.selectWeather(world,WorldWeather.Mode.CLASSIC);
            runtime.tickCounter += 64;
            apply.invoke(runtime,capture.invoke(runtime,server));
            check(grid.snapshot().thermal()==null && state.latest()==null,"Stale thermal state after restore");
            report("PASS");
        } finally {
            world.players().remove(player);
            world.setDayTime(day);
            runtime.tickCounter=ticks;
            runtime.selectWeather(world,originalMode);
        }
    }

    private static void checkSavedMode(ServerLevel world, WorldWeather.Mode expected) {
        var reopened = new WorldWeather(world);
        try {
            check(reopened.mode()==expected,"Lost saved weather mode " + expected);
            check((reopened.capture().engine()!=null)==(expected!=WorldWeather.Mode.CLASSIC),
                    "Wrong thermal engine state for " + expected);
        } finally {
            reopened.close();
        }
    }

    private static void report(String fmt,Object... values) {
        System.out.printf(Locale.ROOT,"THERMAL "+fmt+"%n",values);
    }

    // In the flat fixture these five air blocks surround a point near the lake.
    private static void verifyShelter(ServerLevel world) {
        var p = new BlockPos(-10,-58,1);
        var walls = new BlockPos[]{p.north(),p.east(),p.south(),p.west(),p.above()};
        var open = AeroServerRuntime.surfaceWeatherAt(world,p);
        check(Math.hypot(open.east(),open.south())>.01,"No wind at the shelter test");
        var wind = AeroServerRuntime.sampleGameplay(world,p,SamplePolicy.SERVER_COARSE_ONLY);
        check(wind.meanX()==open.east() && wind.meanZ()==open.south(),"Outdoor meter and gameplay disagree");
        for (var wall:walls) world.setBlockAndUpdate(wall,Blocks.STONE.defaultBlockState());
        var indoor = AeroServerRuntime.surfaceWeatherAt(world,p);
        var sheltered = AeroServerRuntime.sampleGameplay(world,p,SamplePolicy.SERVER_COARSE_ONLY);
        check(indoor.east()==0 && indoor.south()==0 && sheltered.meanX()==0 && sheltered.meanZ()==0,
                "Outdoor wind reached closed room "+indoor);
        for (int x=-1;x<=1;x++) for (int z=-1;z<=1;z++) {
            check(NaturalExposure.openness(world,p,x,z)==0,"Wind crossed a sealed corner "+x+","+z);
        }
        for (var wall:walls) world.setBlockAndUpdate(wall,Blocks.AIR.defaultBlockState());
        check(AeroServerRuntime.surfaceWeatherAt(world,p).equals(open),"Removing walls left a stale shadow");
        report("SHELTER PASS outdoor=%.3f indoor=0 meter and gameplay",Math.hypot(open.east(),open.south()));
    }

    private static void check(boolean ok,String reason) {
        if (!ok) throw new AssertionError(reason);
    }
}
