package com.aerodynamics4mc.runtime;

import net.minecraft.core.BlockPos;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.level.levelgen.FlatLevelSource;

import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.Locale;

/** Ordinary Overworld generator, no players, no /forceload and no test-surface generation. */
public final class WorldgenWeatherRuntimeTest {
    public static void run(ServerLevel world) throws Exception {
        var source = world.getChunkSource();
        check(!(source.getGenerator() instanceof FlatLevelSource),"Expected a normal Overworld");
        int loaded = source.getLoadedChunksCount();
        var home = new BlockPos(131072,80,-98304);
        var other = new BlockPos(-163840,80,196608);
        var weather = new WorldWeather(world);
        var provider = new WorldgenSeedTerrainProvider();
        var outer = new BackgroundMetGrid(256,20,256);
        var local = new MesoscaleGrid(64,16,40,8,3.2f,100);
        try {
            // No mode command or file. A fresh world must publish natural weather on its own.
            check(weather.mode()==WorldWeather.Mode.NATURAL,"Fresh world did not default to natural weather");
            check(weather.capture().engine()!=null,"Default weather did not start the thermal engine");
            check(source.getChunkNow(home.getX()>>4,home.getZ()>>4)==null,"Unexpected loaded terrain");
            var samples = new ArrayList<ThermalDomain.Frame>();
            long start = System.nanoTime();
            for (int i=0;i<=32;i++) {
                weather.survey(world,home);
                var input = weather.capture(i*64L);
                check(input.tiles().isEmpty(),"Unexpected measurements");
                input.engine().advance(input,world,home,i*64L,6000,provider,outer,local);
                var sample = weather.latest();
                check(sample.budget().error()<1e-8 && sample.budget().cfl()<=.75,"Numerical control");
                if (i%2==0) samples.add(sample);
            }
            var frame = weather.latest();
            check(frame!=null && local.snapshot().thermal()==frame,"Default weather did not reach gameplay");
            double low = Double.POSITIVE_INFINITY, high = Double.NEGATIVE_INFINITY, peak = 0;
            int water = 0;
            for (var column : frame.columns()) {
                var terrain = column.terrain();
                check(terrain.observedColumns()==0,"Unexpected terrain override");
                low = Math.min(low,terrain.terrainHeightBlocks());
                high = Math.max(high,terrain.terrainHeightBlocks());
                if (terrain.waterFraction()>0) water++;
                peak = Math.max(peak,Math.hypot(column.east(),column.south()));
            }
            check(high>low && peak>0.01 && Double.isFinite(peak),"Missing terrain circulation");
            for (var c : samples.getFirst().columns())
                check(c.east()==0 && c.south()==0 && !c.external(), "Atmosphere did not start at rest");
            var away = weather.capture(2048);
            away.engine().advance(away,world,other,2048,6000,provider,outer,local);
            check(!weather.latest().at(other).terrain().equals(frame.at(home).terrain())
                    || !weather.latest().columns()[0].terrain().equals(frame.columns()[0].terrain()),
                    "Stale terrain after teleport");
            check(java.util.Arrays.stream(weather.latest().columns())
                    .anyMatch(c -> Math.hypot(c.east(),c.south())>0), "Destination stayed at rest");
            weather.close();
            weather = new WorldWeather(world);
            var back = weather.capture(2048);
            back.engine().advance(back,world,home,2048,6000,provider,outer,local);
            check(java.util.Arrays.equals(frame.columns(),weather.latest().columns()),"Worldgen weather changed on return");
            check(loaded==source.getLoadedChunksCount() && source.getChunkNow(home.getX()>>4,home.getZ()>>4)==null
                    && source.getChunkNow(other.getX()>>4,other.getZ()>>4)==null,"Generated or loaded far chunks");
            double runtime = (System.nanoTime()-start)*1e-9;
            // Sample a deterministic subset of the slow reference path. It
            // also uses only generator queries and never requests a chunk.
            double error = 0, worst = 0;
            int same = 0, count = 0;
            for (int i=0;i<frame.columns().length;i+=10) {
                int x = (frame.centerX()-16+i/33)*64+32, z = (frame.centerZ()-16+i%33)*64+32;
                var truth = provider.sample(world,x,z);
                var estimate = frame.columns()[i].terrain();
                double delta = Math.abs(truth.terrainHeightBlocks()-estimate.terrainHeightBlocks());
                error += delta;
                worst = Math.max(worst,delta);
                if (truth.waterFraction()==estimate.waterFraction()) same++;
                count++;
            }
            System.out.printf(Locale.ROOT,"THERMAL TERRAIN COMPARE points=%d meanAbs=%.2f max=%.1f waterAgreement=%d/%d%n",
                    count,error/count,worst,same,count);
            check(same>=0.90*count && error/count<=10, "Inaccurate Overworld terrain estimate");
            check(source.getLoadedChunksCount()==loaded,"Reference queries loaded chunks");
            // Keep rendering and file IO outside the solver timing above.
            try (var rows = Files.newBufferedWriter(Path.of("terrain.csv"))) {
                rows.write("tick,x,z,height,wet,east,south,airK,surfaceK,rainMmHour\n");
                for (var sample : samples) {
                    int width = sample.width(), step = sample.spacing();
                    for (int i=0;i<sample.columns().length;i++) {
                        var c = sample.columns()[i];
                        int x = (sample.centerX()-width/2+i/width)*step+step/2;
                        int z = (sample.centerZ()-width/2+i%width)*step+step/2;
                        rows.write(sample.tick()+","+x+","+z+","+c.terrain().terrainHeightBlocks()+","
                                +c.terrain().waterFraction()+","+c.east()+","+c.south()+","+c.airK()+","
                                +c.surfaceK()+","+c.rainMmHour()+"\n");
                    }
                }
            }
            System.out.printf(Locale.ROOT,
                    "THERMAL WORLDGEN PASS seed=%d height=%.0f..%.0f water=%d/1089 peak=%.4f m/s loaded=%d->%d elapsed=%.2fs%n",
                    world.getSeed(),low,high,water,peak,loaded,source.getLoadedChunksCount(),runtime);
        } finally {
            weather.close();
            local.close();
        }
    }

    private static void check(boolean ok, String reason) {
        if (!ok) throw new AssertionError(reason);
    }
}
