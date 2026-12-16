package com.aerodynamics4mc.runtime;

import com.aerodynamics4mc.vehicle.SailingPhysics;
import net.minecraft.core.BlockPos;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.phys.Vec3;

import java.io.PrintWriter;
import java.nio.file.Path;
import java.util.Arrays;
import java.util.Locale;

/** Accelerated integration run on a disposable copy. Only this fixture loads the test surface. */
public final class WeatherDaysRuntimeTest {
    private static final BlockPos PIER = new BlockPos(-4,64,32);
    private static final int STEPS = 24000 / AeroServerRuntime.MESOSCALE_REFRESH_TICKS;

    public static void run(ServerLevel world) throws Exception {
        int days = Integer.getInteger("a4mc.test.days", 2);
        var survey = new SurfaceSurvey();
        for (int x=-12;x<=7;x++) for (int z=-8;z<=11;z++) world.getChunk(x,z);
        for (int i=0;i<50;i++) survey.tick(world,PIER);
        var observations = survey.snapshot(64);
        var outer = survey.snapshot(256);
        var provider = new WorldgenSeedTerrainProvider();
        var domains = new WeatherCheckpoint.Domains();
        String id = world.dimension().location().toString();
        // Start the survival map at its actual morning hour. Run the same
        // equations from sunrise, without prescribing a breeze or a storm.
        if (days == 0) {
            long morning = world.getDayTime();
            if (morning <= 0 || morning > 12000 || !world.getBlockState(new BlockPos(106,64,74))
                    .is(net.minecraft.world.level.block.Blocks.BARREL))
                throw new AssertionError("Expected a newly generated morning mail route");
            for (long tick=0;;tick=Math.min(morning,tick+AeroServerRuntime.MESOSCALE_REFRESH_TICKS)) {
                double rad = WorldWeather.Engine.radiation(tick,true);
                domains.coarse().refresh(world,PIER,tick,.05f,rad,provider,outer);
                var grid = domains.local().refresh(world,PIER,tick,.05f,rad,provider,observations,domains.coarse());
                if (tick==morning) {
                    var store = new WeatherCheckpoint(Path.of("long-run","morning.bin"),id,world.getSeed());
                    byte[] state = store.encode(domains);
                    store.publish(state,tick);
                    store.close();
                    if (!Arrays.equals(state,store.encode(store.load()))) throw new AssertionError("Morning checkpoint mismatch");
                    var pier = grid.at(PIER);
                    System.out.printf(Locale.ROOT, "THERMAL MORNING tick=%d east=%.3f south=%.3f rain=%.3f%n",
                            tick,pier.east(),pier.south(),pier.rainMmHour());
                    return;
                }
            }
        }
        var path = Path.of("long-run","air.bin");
        double course = Math.toDegrees(Math.atan2(-32,-26));
        int dryPassages=0, wetSamples=0, rainRestarts=0, restarts=0;
        double worst=0, worstHeat=0, peakCfl=0;
        try (var out = new PrintWriter("coast.csv")) {
            out.println("tick,day,sun,water,deltaK,east,south,cloud,rain,cfl,budget,toPier,toBeacon,beam,soil,air,ground,upper,edge,heatChange,radiationJ,surfaceLossJ,upperHeatJ,edgeHeatJ,heatErrorJ");
            for (int day=1;day<=days;day++) {
                int inbound=0, outbound=0, wet=0, overlap=0;
                double maxWind=0, maxRain=0;
                for (int k=0;k<STEPS;k++) {
                    int step=(day-1)*STEPS+k;
                    long tick=step*(long)AeroServerRuntime.MESOSCALE_REFRESH_TICKS;
                    double rad=WorldWeather.Engine.radiation(tick,true);
                    var coarse=domains.coarse().refresh(world,PIER,tick,.05f,rad,provider,outer);
                    var frame=domains.local().refresh(world,PIER,tick,.05f,rad,provider,observations,domains.coarse());
                    var c=frame.at(PIER);
                    var wind=new Vec3(c.east(),0,c.south());
                    double speed=wind.horizontalDistance();
                    double home=drive(wind,course), away=drive(wind,course+180);
                    double beam=drive(new Vec3(speed,0,0),0);
                    if (home>2.3) inbound++;
                    if (away>2.3) outbound++;
                    if (c.rainMmHour()>.1) {
                        wet++;
                        if (home>2.3) overlap++;
                    }
                    maxRain=Math.max(maxRain,c.rainMmHour());
                    maxWind=Math.max(maxWind,speed);
                    for (var grid : new ThermalDomain.Frame[]{frame,coarse}) {
                        worst=Math.max(worst,grid.budget().error());
                        worstHeat=Math.max(worstHeat,Math.abs(grid.heat().residual()));
                        peakCfl=Math.max(peakCfl,grid.budget().cfl());
                        for (var col : grid.columns()) {
                            if (!Float.isFinite(col.airK()+col.surfaceK()+col.east()+col.south()+col.up()+col.pressurePa())
                                    || !(col.cloudMm()>=0 && col.rainMmHour()>=0 && col.soilMm()>=0 && col.soilMm()<=12))
                                throw new AssertionError("Invalid column at step "+step);
                        }
                    }
                    if (!(worst<1e-7 && worstHeat<0.0001 && peakCfl<=.75))
                        throw new AssertionError("Ledger or CFL at step "+step+" water="+worst+" heat="+worstHeat+" CFL="+peakCfl);
                    var b=frame.budget();
                    var h=frame.heat();
                    out.printf(Locale.ROOT,"%d,%d,%.2f,%.4f,%.3f,%.5f,%.5f,%.5f,%.5f,%.5f,%.3g,%.4f,%.4f,%.4f,%.5f,%.4f,%.4f,%.5f,%.5f,%.8f,%.8f,%.8f,%.8f,%.8f,%.4g%n",
                            tick,day,rad,c.terrain().waterFraction(),c.surfaceK()-c.airK(),c.east(),c.south(),
                            c.cloudMm(),c.rainMmHour(),b.cfl(),b.error(),home,away,beam,c.soilMm(),
                            c.airK(),c.surfaceK(),b.ventilation(),b.lateral(),
                            h.change(),h.radiation(),h.surfaceLoss(),h.upper(),h.edge(),h.residual());

                    // Restart while raining too. Replaying the same instant must not accumulate rainfall.
                    if (k==STEPS-1 || (c.rainMmHour()>.1 && rainRestarts==0)) {
                        var store=new WeatherCheckpoint(path,id,world.getSeed());
                        byte[] before=store.encode(domains);
                        store.publish(before,tick);
                        store.close();
                        domains=store.load();
                        domains.coarse().refresh(world,PIER,tick,.05f,rad,provider,outer);
                        var resumed=domains.local().refresh(world,PIER,tick,.05f,rad,provider,observations,domains.coarse());
                        if (resumed.heat().change()!=0 || resumed.heat().residual()!=0)
                            throw new AssertionError("Reload added heat");
                        int byteIndex = Arrays.mismatch(before, store.encode(domains));
                        int columnIndex = Arrays.mismatch(frame.columns(),resumed.columns());
                        if (byteIndex>=0 || columnIndex>=0)
                            throw new AssertionError("Restart changed day "+day+" byte="+byteIndex+" cell="+columnIndex);
                        if (c.rainMmHour()>.1) rainRestarts++;
                        restarts++;
                    }
                }
                // A permanently saturated bay formerly passed the first few days,
                // then lost the dry return window or the outbound breeze.
                if (day>=10 && (inbound==overlap || outbound==0))
                    throw new AssertionError("Lost sailing window on day "+day);
                out.flush();
                dryPassages+=inbound-overlap;
                wetSamples+=wet;
                System.out.printf(Locale.ROOT,"THERMAL DAY %d peakWind=%.3f peakRain=%.3f home=%d away=%d wet=%d wetHome=%d%n",
                        day,maxWind,maxRain,inbound,outbound,wet,overlap);
            }
            if (out.checkError()) throw new AssertionError("Coastal report failed");
        }
        if (dryPassages==0) throw new AssertionError("No dry sailing opportunity");
        if (days>=5 && (wetSamples==0 || rainRestarts==0)) throw new AssertionError("No rain lifecycle or wet restart");
        System.out.printf(Locale.ROOT,"THERMAL DAYS PASS days=%d restarts=%d wetRestarts=%d worst=%.3g CFL=%.6f heat=%.3g J/m2%n",
                days,restarts,rainRestarts,worst,peakCfl,worstHeat);
    }

    // Directional potential at ideal automatic trim, not an actual voyage.
    private static double drive(Vec3 wind,double yaw) {
        var air=SailingPhysics.air(Vec3.ZERO,wind,(float)yaw);
        return air.drive(SailingPhysics.AUTO,air.boom(SailingPhysics.AUTO,0));
    }
}
