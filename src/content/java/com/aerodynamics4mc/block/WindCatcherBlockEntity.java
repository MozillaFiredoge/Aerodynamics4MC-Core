package com.aerodynamics4mc.block;

import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.core.particles.ParticleTypes;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.entity.item.ItemEntity;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.entity.BlockEntity;
import net.minecraft.world.level.block.state.BlockState;

public final class WindCatcherBlockEntity extends BlockEntity {
    private static final int SCAN_INTERVAL = 10;
    private WindLine.Line active;
    private long nextScan;

    public WindCatcherBlockEntity(BlockPos pos, BlockState state) {
        super(ModBlocks.WIND_CATCHER_BLOCK_ENTITY/*? neoforge{ */.get()/*?} */,pos,state);
    }

    public static void tick(Level level, BlockPos pos, BlockState state, WindCatcherBlockEntity catcher) {
        if (!(level instanceof ServerLevel world)) return;
        long now = world.getGameTime();
        if ((now & 1) != 0) return;
        WindLine.Reading reading = null;
        if (now >= catcher.nextScan) {
            catcher.nextScan = now + SCAN_INTERVAL;
            var line = WindLine.inspect(world, pos).line();
            reading = line == null ? null : line.read(world);
            int signal = reading == null ? 0 : reading.receivingSignal();
            int stage = switch (signal) {
                case 15 -> 2;
                case 7 -> 1;
                default -> 0;
            };
            if (state.getValue(WindCatcherBlock.STAGE) != stage) {
                world.setBlockAndUpdate(pos, state.setValue(WindCatcherBlock.STAGE, stage));
            }
            // Exactly one end owns the items, independent of wind and block tick order.
            boolean ownsItems = line != null && line.axis().getAxisDirection() == Direction.AxisDirection.POSITIVE;
            catcher.active = ownsItems ? line : null;
            if (catcher.active != null && reading.capacity() > 0) {
                var v = reading.velocity().normalize();
                var first = v.dot(line.velocity(1)) > 0 ? line.first() : line.last();
                world.sendParticles(ParticleTypes.END_ROD, first.getX() + .5, first.getY() - .42, first.getZ() + .5,
                        0, v.x, 0, v.z, .16);
            }
        }
        if (catcher.active == null) return;
        var bore = catcher.active.bore();
        var items = world.getEntitiesOfClass(ItemEntity.class, bore);
        if (items.isEmpty()) return;
        // Never move a parcel through a stale tube after a block edit or unload.
        if (reading == null) {
            if (!catcher.active.equals(WindLine.inspect(world, pos).line())) {
                catcher.active = null;
                catcher.nextScan = 0;
                return;
            }
            reading = catcher.active.read(world);
        }
        for (var item : items) {
            if (!item.isAlive() || item.isPassenger() || item.isNoGravity()
                    || !bore.contains(item.getBoundingBox().getCenter())) continue;
            FanBlockEntity.blow(item, reading.velocity());
        }
    }
}
