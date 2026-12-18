package com.aerodynamics4mc.runtime;

import java.io.BufferedOutputStream;
import java.io.DataOutputStream;
import java.io.FileOutputStream;
import java.io.PrintWriter;
import java.util.Arrays;
import java.util.Locale;
import net.minecraft.core.BlockPos;
import net.minecraft.server.level.ServerLevel;

/** Record real weather publications, including the cells where nothing happened. */
public final class WeatherFrontTrial {
    public static void run(ServerLevel world) throws Exception {
        int days = Integer.getInteger("a4mc.test.frontDays");
        boolean bay = Boolean.getBoolean("a4mc.test.bay");
        var focus = bay ? new BlockPos(-4,64,32) : world.getSharedSpawnPos();
        var survey = new SurfaceSurvey();
        // Only the test loads these chunks. Survey the same 320 m square as Phase 1.
        int x0 = 4 * Math.floorDiv(focus.getX(),64) - 8;
        int z0 = 4 * Math.floorDiv(focus.getZ(),64) - 8;
        for (int x=0; x<20; x++) for (int z=0; z<20; z++) world.getChunk(x0+x,z0+z);
        for (int t=0; t<50; t++) survey.tick(world,focus);
        if (survey.tiles().size()!=400) throw new AssertionError("Incomplete survey");
        var provider = new WorldgenSeedTerrainProvider();
        var domains = new WeatherCheckpoint.Domains();
        var inner = survey.snapshot(64);
        var outer = survey.snapshot(256);
        int step = AeroServerRuntime.MESOSCALE_REFRESH_TICKS;
        double[] elapsed = new double[days*24000/step];
        double cfl = 0, heat = 0, water = 0;
        try (var cells = new DataOutputStream(new BufferedOutputStream(new FileOutputStream("front.bin")));
             var meta = new PrintWriter("front.txt")) {
            for (int tick=0; tick<days*24000; tick+=step) {
                double radiation = WorldWeather.Engine.radiation(tick,true);
                long start = System.nanoTime();
                var coarse = domains.coarse().refresh(world,focus,tick,.05f,radiation,provider,outer);
                var grid = domains.local().refresh(world,focus,tick,.05f,radiation,provider,inner,domains.coarse());
                elapsed[tick/step] = (System.nanoTime()-start)*1e-6;
                if (tick==0) {
                    meta.printf("%s %d %d %d %d %d%n",bay ? "bay" : world.getSeed(),grid.centerX(),
                            grid.centerZ(),grid.width(),grid.spacing(),step);
                    for (var col : grid.columns()) meta.println(col.terrain().terrainHeightBlocks()+" "+col.terrain().waterFraction());
                }
                for (var frame : new ThermalDomain.Frame[]{coarse,grid}) {
                    cfl = Math.max(cfl,frame.budget().cfl());
                    heat = Math.max(heat,Math.abs(frame.heat().residual()));
                    water = Math.max(water,frame.budget().error());
                }
                for (int i=0; i<grid.columns().length; ++i) {
                    var col = grid.columns()[i];
                    float head = (float)domains.local().coldHead(i);
                    float speed = (float)domains.local().outflowSpeed(i);
                    if (!Float.isFinite(col.east()+col.south()+col.rainMmHour()+head+speed+col.up()+col.airK()+col.cloudMm())
                            || head<0 || col.rainMmHour()<0 || (tick==0 && (speed!=0 || col.east()!=0 || col.south()!=0)))
                        throw new AssertionError("Invalid initial or published state at "+tick+"/"+i);
                    cells.writeFloat(col.east());
                    cells.writeFloat(col.south());
                    cells.writeFloat(col.rainMmHour());
                    cells.writeFloat(head);
                    cells.writeFloat(speed);
                    cells.writeFloat(col.up());
                    cells.writeFloat(col.airK());
                    cells.writeFloat(col.cloudMm());
                }
            }
            if (meta.checkError()) throw new AssertionError("Metadata write");
        }
        if (!(cfl<=.75 && heat<1e-4 && water<1e-8)) throw new AssertionError("CFL or ledger error");
        Arrays.sort(elapsed);
        System.out.printf(Locale.ROOT,"THERMAL FRONT days=%d CFL=%.9f heat=%.4g water=%.4g median=%.2f p95=%.2f ms%n",
                days,cfl,heat,water,elapsed[elapsed.length/2],elapsed[elapsed.length*95/100]);
    }
}
