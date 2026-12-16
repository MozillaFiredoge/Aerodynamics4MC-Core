package com.aerodynamics4mc.runtime;

import com.aerodynamics4mc.api.GameplayWindSample;
import net.minecraft.core.BlockPos;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.tags.BlockTags;
import net.minecraft.world.level.chunk.LevelChunk;
import net.minecraft.world.level.levelgen.Heightmap;

/** Near-surface correction for natural wind. Only the server thread may inspect live blocks. */
final class NaturalExposure {
    private NaturalExposure() {}

    static GameplayWindSample apply(ServerLevel world, BlockPos pos, GameplayWindSample wind) {
        if (!wind.hasFlow() || !world.getServer().isSameThread()) return wind;
        float f = openness(world,pos,wind.meanX(),wind.meanZ());
        if (f >= 1) return wind;
        return new GameplayWindSample(f*wind.meanX(), f*wind.meanY(), f*wind.meanZ(), wind.pressure(),
                f*wind.gustX(), f*wind.gustY(), f*wind.gustZ(), wind.temperatureKelvin(), wind.humidity(),
                wind.turbulenceIntensity(), f*wind.updraftMetersPerSecond(), wind.windShearMagnitudePerBlock(),
                1-f*(1-wind.shelterFactor()), wind.ablStability(), wind.ablMixingStrength(), wind.confidence(),
                wind.sourceLevel(), wind.authority(), wind.l1Epoch(), wind.worldDeltaEpoch(), wind.l2Epoch());
    }

    // Never request chunks. A roof needs a real opening upwind. In the open, a
    // wall's wake recovers over twelve blocks. A small fan of rays softens corners.
    static float openness(ServerLevel world, BlockPos pos, float east, float south) {
        LevelChunk chunk = world.getChunkSource().getChunkNow(pos.getX() >> 4, pos.getZ() >> 4);
        if (chunk == null) return 1;
        var state = chunk.getBlockState(pos);
        if (!state.getFluidState().isEmpty() || state.isCollisionShapeFullBlock(world,pos)) return 0;
        boolean exposed = clearAbove(chunk,pos);
        double speed = Math.hypot(east,south);
        if (speed < 1e-6) return exposed ? 1 : 0;
        double x = -east/speed, z = -south/speed;
        return (2*trace(world,pos,exposed,x,z) + trace(world,pos,exposed,x-.35*z,z+.35*x)
                + trace(world,pos,exposed,x+.35*z,z-.35*x))*.25f;
    }

    private static boolean clearAbove(LevelChunk chunk, BlockPos pos) {
        return chunk.getHeight(Heightmap.Types.MOTION_BLOCKING_NO_LEAVES,pos.getX(),pos.getZ()) < pos.getY();
    }

    private static boolean blocked(ServerLevel world, BlockPos pos) {
        var chunk = world.getChunkSource().getChunkNow(pos.getX() >> 4,pos.getZ() >> 4);
        if (chunk == null) return true;
        var state = chunk.getBlockState(pos);
        return !state.getFluidState().isEmpty() || state.isCollisionShapeFullBlock(world,pos);
    }

    private static float trace(ServerLevel world, BlockPos start, boolean open, double dx, double dz) {
        var p = new BlockPos.MutableBlockPos();
        float fraction = 1;
        double step = Math.max(Math.abs(dx),Math.abs(dz));
        int x = start.getX(), z = start.getZ();
        for (int i=1; i<=12; i++) {
            int nextX = start.getX() + (int)Math.round(i*dx/step);
            int nextZ = start.getZ() + (int)Math.round(i*dz/step);
            // A diagonal stride cannot escape a roofed room between two
            // touching solid walls, even if the next block sees the sky.
            if (!open && nextX!=x && nextZ!=z
                    && blocked(world,p.set(nextX,start.getY(),z))
                    && blocked(world,p.set(x,start.getY(),nextZ))) return 0;
            x = nextX;
            z = nextZ;
            p.set(x,start.getY(),z);
            var chunk = world.getChunkSource().getChunkNow(p.getX() >> 4,p.getZ() >> 4);
            if (chunk == null) break;
            var block = chunk.getBlockState(p);
            if (block.is(BlockTags.LEAVES)) fraction *= .8f;
            else if (!block.isAir() && (!block.getFluidState().isEmpty() || block.isCollisionShapeFullBlock(world,p))) {
                return open ? fraction*(i-1)/12 : 0;
            }
            if (!open && clearAbove(chunk,p)) open = true;
        }
        return open ? fraction : 0;
    }
}
