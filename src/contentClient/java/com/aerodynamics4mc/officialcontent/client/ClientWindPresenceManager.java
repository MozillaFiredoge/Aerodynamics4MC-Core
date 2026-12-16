package com.aerodynamics4mc.officialcontent.client;

import com.aerodynamics4mc.client.AeroClientMod;
import com.aerodynamics4mc.client.ClientWindEnvironment;
import com.aerodynamics4mc.particle.ModParticles;
import net.minecraft.client.Minecraft;
import net.minecraft.client.multiplayer.ClientLevel;
import net.minecraft.core.BlockPos;
import net.minecraft.core.particles.SimpleParticleType;
import net.minecraft.tags.BlockTags;
import net.minecraft.util.Mth;
import net.minecraft.util.RandomSource;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.levelgen.Heightmap;
import net.minecraft.world.phys.Vec3;

public final class ClientWindPresenceManager {
    private static final double MIN_VISIBLE_WIND_METERS_PER_SECOND = 0.60;
    private static final double MAX_VISUAL_WIND_METERS_PER_SECOND = 8.0;
    private static final double METERS_PER_SECOND_TO_BLOCKS_PER_TICK = 1.0 / 20.0;
    private static final int MAX_PARTICLES_PER_TICK = 5;
    private static final int CANDIDATE_ATTEMPTS = 14;

    private final RandomSource random = RandomSource.create();
    private ClientLevel lastLevel;
    private long lastTick = Long.MIN_VALUE;
    private float stormVisualIntensity;
    private float gustPulse;
    private double leafBudget;
    private double grassBudget;
    private double traceBudget;
    private double cinematicMoteBudget;

    public void onClientTick(Minecraft minecraft) {
        tickActive(minecraft);
    }

    public void clear() {
        lastLevel = null;
        lastTick = Long.MIN_VALUE;
        leafBudget = 0.0;
        grassBudget = 0.0;
        traceBudget = 0.0;
        cinematicMoteBudget = 0.0;
    }

    private void tickActive(Minecraft minecraft) {
        if (minecraft == null || minecraft.level == null || minecraft.player == null) {
            clear();
            return;
        }

        if (minecraft.isPaused()) {
            return;
        }
        ClientLevel world = minecraft.level;
        long gameTime = world.getGameTime();
        if (world != lastLevel) {
            clear();
            lastLevel = world;
        }
        if (gameTime == lastTick) {
            return;
        }
        lastTick = gameTime;

        var listener = AeroClientMod.getInstance().getWindEnvironment().listener(minecraft);
        var terrain = listener.surroundings();
        Vec3 cameraPos = listener.position();
        Vec3 wind = listener.outdoorWind();
        double speed = wind.horizontalDistance();
        stormVisualIntensity = listener.storm();
        gustPulse = listener.gustPulse();
        if (listener.gustStarted()) {
            leafBudget += terrain.leaves() * 1.8 * gustPulse;
            grassBudget += terrain.grass() * 1.4 * gustPulse;
            traceBudget += 1.2 * gustPulse;
        }
        if (speed < MIN_VISIBLE_WIND_METERS_PER_SECOND && gustPulse <= 0.02f) {
            leafBudget = Math.max(0.0, leafBudget - 0.25);
            grassBudget = Math.max(0.0, grassBudget - 0.25);
            traceBudget = Math.max(0.0, traceBudget - 0.25);
            return;
        }

        double windFactor = smoothstep(
                MIN_VISIBLE_WIND_METERS_PER_SECOND,
                MAX_VISUAL_WIND_METERS_PER_SECOND,
                speed
        );
        // Leave outdoor candidates visible through windows. Each spawn tests its own shelter.
        double exposureWeight = 0.45 + 0.55 * listener.exposure();
        double stormBoost = stormVisualIntensity * exposureWeight;
        double gustBoost = gustPulse * (0.55 + exposureWeight * 0.65);
        leafBudget = Math.min(10.0, leafBudget + terrain.leaves() * exposureWeight * (0.05 + windFactor * 0.36 + gustBoost * 0.70 + stormBoost * 0.22));
        grassBudget = Math.min(10.0, grassBudget + terrain.grass() * exposureWeight * (0.04 + windFactor * 0.32 + gustBoost * 0.55 + stormBoost * 0.18));
        traceBudget = Math.min(8.0, traceBudget + exposureWeight * (windFactor * 0.05 + gustBoost * 0.18 + stormBoost * (0.04 + windFactor * 0.16)));
        if (listener.cinematic() > 0.05f) {
            cinematicMoteBudget = Math.min(12.0, cinematicMoteBudget + exposureWeight * listener.cinematic() * (0.35 + windFactor * 0.65));
        } else {
            cinematicMoteBudget = Math.max(0.0, cinematicMoteBudget - 0.30);
        }

        int spawned = 0;
        while (spawned < MAX_PARTICLES_PER_TICK && cinematicMoteBudget >= 1.0) {
            spawnCinematicMote(world, cameraPos, wind);
            cinematicMoteBudget -= 1.0;
            spawned++;
        }
        while (spawned < MAX_PARTICLES_PER_TICK && leafBudget >= 1.0) {
            if (trySpawnLeafMote(world, cameraPos, wind)) {
                leafBudget -= 1.0;
                spawned++;
            } else {
                leafBudget = Math.min(leafBudget, 0.75);
                break;
            }
        }
        while (spawned < MAX_PARTICLES_PER_TICK && grassBudget >= 1.0) {
            if (trySpawnGrassMote(world, cameraPos, wind)) {
                grassBudget -= 1.0;
                spawned++;
            } else {
                grassBudget = Math.min(grassBudget, 0.75);
                break;
            }
        }
        while (spawned < MAX_PARTICLES_PER_TICK && traceBudget >= 1.0) {
            if (trySpawnGroundTrace(world, cameraPos, wind)) {
                traceBudget -= 1.0;
                spawned++;
            } else {
                traceBudget = Math.min(traceBudget, 0.75);
                break;
            }
        }
    }

    private void spawnCinematicMote(ClientLevel world, Vec3 cameraPos, Vec3 wind) {
        double speed = horizontalLength(wind);
        if (speed < 0.10) {
            return;
        }
        Vec3 direction = new Vec3(wind.x / speed, 0.0, wind.z / speed);
        Vec3 side = new Vec3(-direction.z, 0.0, direction.x);
        double forward = 3.5 + random.nextDouble() * 7.0;
        double lateral = (random.nextDouble() * 2.0 - 1.0) * 5.0;
        double vertical = -0.8 + random.nextDouble() * 3.2;
        Vec3 position = cameraPos
                .add(direction.scale(forward))
                .add(side.scale(lateral))
                .add(0.0, vertical, 0.0);
        spawnMote(
                world,
                ModParticles.GRASS_MOTE/*? neoforge{ */.get()/*?} */,
                position.x,
                position.y,
                position.z,
                0.46,
                0.004,
                0.022
        );
    }

    private boolean trySpawnLeafMote(ClientLevel world, Vec3 cameraPos, Vec3 wind) {
        double speed = horizontalLength(wind);
        if (speed < 0.10) {
            return false;
        }
        BlockPos.MutableBlockPos cursor = new BlockPos.MutableBlockPos();
        for (int attempt = 0; attempt < CANDIDATE_ATTEMPTS; attempt++) {
            int x = Mth.floor(cameraPos.x) + random.nextInt(23) - 11;
            int y = Mth.floor(cameraPos.y) + random.nextInt(10) - 3;
            int z = Mth.floor(cameraPos.z) + random.nextInt(23) - 11;
            cursor.set(x, y, z);
            if (!world.isLoaded(cursor) || !world.getBlockState(cursor).is(BlockTags.LEAVES)) {
                continue;
            }
            double px = cursor.getX() + random.nextDouble();
            double py = cursor.getY() + random.nextDouble();
            double pz = cursor.getZ() + random.nextDouble();
            spawnMote(world, ModParticles.LEAF_MOTE/*? neoforge{ */.get()/*?} */, px, py, pz, 0.36, 0.018, 0.028);
            return true;
        }
        return false;
    }

    private boolean trySpawnGrassMote(ClientLevel world, Vec3 cameraPos, Vec3 wind) {
        double speed = horizontalLength(wind);
        if (speed < 0.10) {
            return false;
        }
        BlockPos.MutableBlockPos cursor = new BlockPos.MutableBlockPos();
        for (int attempt = 0; attempt < CANDIDATE_ATTEMPTS; attempt++) {
            int x = Mth.floor(cameraPos.x) + random.nextInt(19) - 9;
            int z = Mth.floor(cameraPos.z) + random.nextInt(19) - 9;
            if (!world.isLoaded(new BlockPos(x, Mth.floor(cameraPos.y), z))) {
                continue;
            }
            int surfaceY = world.getHeight(Heightmap.Types.MOTION_BLOCKING, x, z);
            for (int dy = 1; dy >= -2; dy--) {
                cursor.set(x, surfaceY + dy, z);
                if (!world.isLoaded(cursor)) {
                    continue;
                }
                if (!ClientWindEnvironment.isWindResponsivePlant(world.getBlockState(cursor))) {
                    continue;
                }
                double px = cursor.getX() + random.nextDouble();
                double py = cursor.getY() + 0.10 + random.nextDouble() * 0.65;
                double pz = cursor.getZ() + random.nextDouble();
                spawnMote(world, ModParticles.GRASS_MOTE/*? neoforge{ */.get()/*?} */, px, py, pz, 0.30, 0.010, 0.020);
                return true;
            }
        }
        return false;
    }

    private boolean trySpawnGroundTrace(ClientLevel world, Vec3 cameraPos, Vec3 wind) {
        double requiredWindSpeed = stormVisualIntensity > 0.55f ? 1.20 : 2.0;
        if (gustPulse < 0.30f && horizontalLength(wind) < requiredWindSpeed) {
            return false;
        }
        double speed = horizontalLength(wind);
        if (speed < 0.10) {
            return false;
        }
        Vec3 direction = new Vec3(wind.x / speed, 0.0, wind.z / speed);
        Vec3 side = new Vec3(-direction.z, 0.0, direction.x);
        for (int attempt = 0; attempt < CANDIDATE_ATTEMPTS; attempt++) {
            double along = -3.0 - random.nextDouble() * 10.0;
            double lateral = (random.nextDouble() * 2.0 - 1.0) * 7.0;
            Vec3 candidate = cameraPos.add(direction.scale(along)).add(side.scale(lateral));
            int x = Mth.floor(candidate.x);
            int z = Mth.floor(candidate.z);
            if (!world.isLoaded(new BlockPos(x, Mth.floor(cameraPos.y), z))) {
                continue;
            }
            int surfaceY = world.getHeight(Heightmap.Types.MOTION_BLOCKING, x, z);
            if (Math.abs(surfaceY - cameraPos.y) > 4.5) {
                continue;
            }
            BlockPos surfacePos = new BlockPos(x, surfaceY, z);
            if (!world.isLoaded(surfacePos) || !world.canSeeSky(surfacePos)) {
                continue;
            }
            BlockState ground = world.getBlockState(surfacePos.below());
            SimpleParticleType type = traceParticleFor(ground);
            if (type == null || (!ground.is(BlockTags.SNOW)
                    && random.nextFloat() < AeroClientMod.getInstance().getLocalWeatherData()
                    .precipitationIntensityAt(world, surfacePos))) {
                continue;
            }
            double px = surfacePos.getX() + random.nextDouble();
            double py = surfacePos.getY() + 0.03 + random.nextDouble() * 0.04;
            double pz = surfacePos.getZ() + random.nextDouble();
            spawnMote(world, type, px, py, pz, 0.42, 0.006, 0.020);
            return true;
        }
        return false;
    }

    private void spawnMote(
            ClientLevel world,
            SimpleParticleType type,
            double x,
            double y,
            double z,
            double coupling,
            double minLift,
            double maxLift
    ) {
        Vec3 position = new Vec3(x, y, z);
        if (!world.isLoaded(BlockPos.containing(position))) {
            return;
        }
        Vec3 wind = AeroClientMod.getInstance().getWindEnvironment().localWindAt(world, position);
        double speed = wind.horizontalDistance();
        if (speed < MIN_VISIBLE_WIND_METERS_PER_SECOND) {
            return;
        }
        coupling *= Math.min(1, MAX_VISUAL_WIND_METERS_PER_SECOND / speed);
        double dirX = speed > 1.0e-6 ? wind.x / speed : 0.0;
        double dirZ = speed > 1.0e-6 ? wind.z / speed : 0.0;
        double sideX = -dirZ;
        double sideZ = dirX;
        double lateral = (random.nextDouble() * 2.0 - 1.0) * (0.006 + gustPulse * 0.018);
        double velocityX = wind.x * METERS_PER_SECOND_TO_BLOCKS_PER_TICK * coupling + sideX * lateral;
        double velocityY = minLift
                + random.nextDouble() * Math.max(0.001, maxLift - minLift)
                + gustPulse * 0.010
                + stormVisualIntensity * 0.006;
        double velocityZ = wind.z * METERS_PER_SECOND_TO_BLOCKS_PER_TICK * coupling + sideZ * lateral;
        world.addParticle(type, x, y, z, velocityX, velocityY, velocityZ);
    }

    private static SimpleParticleType traceParticleFor(BlockState state) {
        if (state.is(BlockTags.SNOW)) {
            return ModParticles.SNOW_DRIFT/*? neoforge{ */.get()/*?} */;
        }
        if (state.is(BlockTags.SAND)) {
            return ModParticles.SAND_DUST/*? neoforge{ */.get()/*?} */;
        }
        if (state.is(BlockTags.DIRT)) {
            return ModParticles.DIRT_DUST/*? neoforge{ */.get()/*?} */;
        }
        return null;
    }

    private static double horizontalLength(Vec3 vector) {
        return Math.sqrt(vector.x * vector.x + vector.z * vector.z);
    }

    private static double smoothstep(double edge0, double edge1, double value) {
        if (edge1 <= edge0) {
            return value >= edge1 ? 1.0 : 0.0;
        }
        double t = Mth.clamp((value - edge0) / (edge1 - edge0), 0.0, 1.0);
        return t * t * (3.0 - 2.0 * t);
    }
}
