package com.aerodynamics4mc.block;

import com.aerodynamics4mc.ModTemplate;
import com.aerodynamics4mc.runtime.AeroServerRuntime;
import com.aerodynamics4mc.runtime.FanAirflow;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.core.registries.Registries;
import net.minecraft.resources.Identifier;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.tags.TagKey;
import net.minecraft.world.entity.item.ItemEntity;
import net.minecraft.world.item.Item;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.entity.BlockEntity;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.Vec3;

public class FanBlockEntity extends BlockEntity {
    private static final TagKey<Item> LIGHT_CARGO = TagKey.create(Registries.ITEM,
            Identifier.fromNamespaceAndPath(ModTemplate.MOD_ID, "light_cargo"));
    private static final double LIFT_SPEED = 2.50; // m/s to balance gravity

    private int rotorTicks;

    public double rotorAngle(float partial) {
        return (rotorTicks - (getBlockState().getValue(FanBlock.ENABLED) ? 1 - partial : 0)) * Math.PI / 12;
    }

    public FanBlockEntity(BlockPos pos, BlockState state) {
        super(ModBlocks.FAN_BLOCK_ENTITY/*? neoforge{ */.get()/*?} */, pos, state);
    }

    public static void tick(Level level, BlockPos pos, BlockState state, FanBlockEntity fan) {
        if (!state.getValue(FanBlock.ENABLED)) return;
        if (level.isClientSide()) {
            fan.rotorTicks = (fan.rotorTicks + 1) % 24;
            return;
        }
        // Use one shared cadence so intersecting jets agree on which fan applies the impulse.
        if (!(level instanceof ServerLevel world) || (world.getGameTime() & 1) != 0) return;
        Direction facing = state.getValue(FanBlock.FACING);
        BlockPos first = pos.relative(facing);
        BlockPos last = pos.relative(facing, AeroServerRuntime.DUCT_JET_RANGE);
        AABB bore = new AABB(first).minmax(new AABB(last));
        BlockPos previous = null;
        Vec3 flow = Vec3.ZERO;
        for (ItemEntity item : world.getEntitiesOfClass(ItemEntity.class, bore)) {
            if (!item.isAlive() || item.isPassenger() || item.isNoGravity()) continue;
            Vec3 center = item.getBoundingBox().getCenter();
            if (!bore.contains(center)) continue;
            BlockPos cell = BlockPos.containing(center);
            if (!cell.equals(previous)) {
                previous = cell;
                // A paired line adds the fan head to the wind pressure once, at its owning hood.
                flow = WindLine.at(world, cell) == null ? FanAirflow.transportVelocity(world, cell, pos) : Vec3.ZERO;
            }
            if (flow.lengthSqr() > 0) blow(item, flow);
        }
    }

    static void blow(ItemEntity item, Vec3 flow) {
        if (flow.lengthSqr() == 0) return;
        if (applyFlow(item, flow)) DropAir.jet(item, flow);
    }

    static boolean applyFlow(ItemEntity item, Vec3 flow) {
        Vec3 velocity = item.getDeltaMovement();
        double horizontal = flow.horizontalDistance();
        double dx = 0, dy = 0, dz = 0;
        double slide = item.getItem().is(LIGHT_CARGO) ? WindPressure.LIGHT_SLIDE : WindPressure.SLIDE;
        if (horizontal > 0 && (!item.onGround() || horizontal >= slide)) {
            double scale = Math.min(0.095, 0.38 / horizontal);
            dx = (flow.x * scale - velocity.x) * 0.72;
            dz = (flow.z * scale - velocity.z) * 0.72;
        }
        if (flow.y != 0) {
            // Vanilla drops lose 0.04 blocks/tick of vertical velocity each tick.
            // Balance two ticks of gravity at the lift threshold, with drag about the midpoint.
            dy = 0.08 * flow.y / LIFT_SPEED - (velocity.y - 0.02) * 0.30;
            dy = Math.clamp(dy, -0.16, 0.16);
        }
        if (dx == 0 && dy == 0 && dz == 0) return false;
        item.setDeltaMovement(velocity.add(dx, dy, dz));
        return true;
    }
}
