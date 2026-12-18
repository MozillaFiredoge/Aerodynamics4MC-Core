package com.aerodynamics4mc.block;

import com.aerodynamics4mc.runtime.AeroServerRuntime;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.core.particles.ParticleTypes;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.entity.item.ItemEntity;
import net.minecraft.world.level.block.CampfireBlock;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.block.state.properties.BlockStateProperties;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.Vec3;

/** Steady local stack model for a one-block bore. No regional wind or forced chunk tickets. */
public final class ChimneyDraft {
    private static final int MAX_HEIGHT = 16;
    private static final Direction[] SIDES = {Direction.WEST, Direction.EAST, Direction.NORTH, Direction.SOUTH};
    private static final Reading STILL = new Reading(0,0,Vec3.ZERO);

    private ChimneyDraft() {}

    public record Reading(int height, double riseK, Vec3 velocity) {}

    private record Stack(BlockPos fire, Direction inlet, int height, double riseK, double speed) {
        BlockPos mouth() { return fire.above().relative(inlet); }
        Vec3 intake() { return new Vec3(-inlet.getStepX()*speed,0,-inlet.getStepZ()*speed); }
        Vec3 lift() { return new Vec3(0,speed,0); }
    }

    // Model parameters for one square metre of bore, including a turn and an open exit.
    // Balance sensible heat carried by the moving air plus wall losses against fuel heat,
    // and buoyancy head against quadratic flow losses. The residual is monotone in speed.
    private static Stack solve(ServerLevel world, BlockPos fire, Direction inlet, int height) {
        var air = AeroServerRuntime.surfaceWeatherAt(world,fire.above());
        double ambient = air == null ? 288.15 : Math.clamp(air.airK(),230,315);
        double loss = 2 + .055*height;
        double low = 0, high = Math.sqrt(2*9.81*height/loss);
        for (int k=0; k<18; ++k) {
            double speed = (low+high)*.5;
            double rise = temperatureRise(speed,height);
            if (loss*speed*speed < 2*9.81*height*rise/(ambient+rise)) low = speed;
            else high = speed;
        }
        double speed = (low+high)*.5;
        return new Stack(fire,inlet,height,temperatureRise(speed,height),speed);
    }

    private static double temperatureRise(double speed, int height) {
        // Nominal game heat input in watts. Four walls lose 4 W per m² per kelvin each.
        return 110_000.0/(1.2*1004*speed + 4*4*height);
    }

    private static BlockState loaded(ServerLevel world, BlockPos pos) {
        if (world.isOutsideBuildHeight(pos)) return null;
        var chunk = world.getChunkSource().getChunkNow(pos.getX() >> 4,pos.getZ() >> 4);
        return chunk == null ? null : chunk.getBlockState(pos);
    }

    private static boolean air(ServerLevel world, BlockPos pos) {
        var state = loaded(world,pos);
        return state != null && state.isAir();
    }

    private static Stack find(ServerLevel world, BlockPos fire) {
        BlockState source = loaded(world,fire);
        if (source == null || !(source.getBlock() instanceof CampfireBlock)
                || !source.getValue(BlockStateProperties.LIT)) return null;
        Direction inlet = null;
        var wall = new BlockPos.MutableBlockPos();
        for (int y=1; y<=MAX_HEIGHT+1; ++y) {
            BlockPos centre = fire.above(y);
            if (!air(world,centre)) return null;
            int openings = 0;
            for (Direction side : SIDES) {
                wall.setWithOffset(centre,side);
                BlockState state = loaded(world,wall);
                if (state == null) return null;
                if (state.isAir()) {
                    openings++;
                    if (y==1) {
                        if (inlet!=null) return null; // ordinary open fire
                        inlet = side;
                    }
                } else if (!state.isCollisionShapeFullBlock(world,wall)) return null;
            }
            if (y==1) {
                if (inlet==null || !air(world,centre.relative(inlet,2))) return null;
            } else if (openings>0) {
                if (y<=3 || openings!=4 || !air(world,centre.above())) return null;
                return solve(world,fire,inlet,y-1);
            }
        }
        return null;
    }

    /** Sample the mouth, vertical shaft, or the first block beyond the rim. */
    public static Reading sample(ServerLevel world, BlockPos pos) {
        if (!world.getServer().isSameThread() || !air(world,pos)) return STILL;
        for (Direction side : SIDES) {
            var stack = find(world,pos.relative(side).below());
            if (stack!=null && stack.mouth().equals(pos))
                return new Reading(stack.height,stack.riseK,stack.intake());
        }
        for (int y=1;y<=MAX_HEIGHT+1;y++) {
            var below = pos.below(y);
            if (air(world,below)) continue;
            var stack = find(world,below);
            if (stack!=null && y<=stack.height+1)
                return new Reading(stack.height,stack.riseK,stack.lift());
            break;
        }
        return STILL;
    }

    /** Only the open plume above the rim can carry a glider. It entrains still air over six blocks. */
    public static double plumeAt(ServerLevel world, BlockPos pos) {
        if (!air(world, pos)) return 0;
        for (int y = 1; y <= MAX_HEIGHT + 6; y++) {
            BlockPos below = pos.below(y);
            if (air(world, below)) continue;
            var stack = find(world, below);
            if (stack == null) return 0;
            int height = y - stack.height - 1;
            return height < 0 || height >= 6 ? 0 : stack.speed * (1 - height / 6.0);
        }
        return 0;
    }

    public static void tick(ServerLevel world, BlockPos fire) {
        var stack = find(world,fire);
        if (stack == null) return;
        var mouth = stack.mouth();
        var vent = fire.above(stack.height+1);
        if ((world.getGameTime()+fire.asLong()*2)%20 == 0) {
            world.sendParticles(ParticleTypes.CAMPFIRE_COSY_SMOKE,vent.getX()+.5,vent.getY()+.5,
                    vent.getZ()+.5,0,0,1,0,stack.speed/20);
        }
        var area = new AABB(mouth).minmax(new AABB(vent)).minmax(new AABB(fire));
        for (ItemEntity item : world.getEntitiesOfClass(ItemEntity.class,area)) {
            if (!item.isAlive() || item.isNoGravity() || item.isPassenger()) continue;
            var p = BlockPos.containing(item.getBoundingBox().getCenter());
            if (p.equals(mouth)) {
                FanBlockEntity.blow(item,stack.intake());
            } else if (p.getX()==fire.getX() && p.getZ()==fire.getZ()
                    && p.getY()>=fire.getY() && p.getY()<=vent.getY()) {
                FanBlockEntity.blow(item,stack.lift());
            }
        }
    }
}
