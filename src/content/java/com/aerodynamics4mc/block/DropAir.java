package com.aerodynamics4mc.block;

import com.aerodynamics4mc.content.ItemAir;
import com.aerodynamics4mc.runtime.AeroServerRuntime;
import net.minecraft.core.BlockPos;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.entity.item.ItemEntity;
import net.minecraft.world.phys.Vec3;

/** Per-drop state. Vanilla owns movement, collisions, merging and pickup on both sides. */
public final class DropAir extends ItemAir {
    static final byte STILL = 0, WEATHER = 1, JET = 2;
    private static final int REFRESH_TICKS = 12;
    private static final int DRIFT_TICKS = 40;
    private byte mode;
    private Vec3 flow = Vec3.ZERO;
    private int sinceUpdate;
    private int jetTicks;
    private boolean pulse;
    private int airborneTicks;
    private BlockPos sampledAt;

    private static DropAir attach(ItemEntity item) {
        Carrier carrier = (Carrier) item;
        if (carrier.a4mc$air() instanceof DropAir air) return air;
        DropAir air = new DropAir();
        carrier.a4mc$air(air);
        return air;
    }

    // Fans, paired hoods and chimneys share a two-tick pulse. A pulse takes
    // priority over ambient wind, even for a feather inside a mail tube.
    static void jet(ItemEntity item, Vec3 velocity) {
        DropAir air = attach(item);
        air.jetTicks = 2;
        air.publish(item, JET, velocity);
    }

    static void receive(ItemEntity item, byte mode, Vec3 flow) {
        if (!item.level().isClientSide() || !item.isAlive()) return;
        DropAir air = attach(item);
        air.beginTracking(item);
        if (mode == JET && (air.mode != JET || air.sinceUpdate >= REFRESH_TICKS + 4)) air.pulse = true;
        air.mode = mode;
        air.flow = flow;
        air.sinceUpdate = 0;
    }

    private void publish(ItemEntity item, byte next, Vec3 velocity) {
        if (mode == next && sinceUpdate < REFRESH_TICKS && flow.distanceToSqr(velocity) < 0.01
                && (flow.lengthSqr() == 0) == (velocity.lengthSqr() == 0)) return;
        mode = next;
        flow = velocity;
        sinceUpdate = 0;
        DropAirSample.send(item, mode, flow);
    }

    @Override
    protected boolean beforeMove(ItemEntity item) {
        if (item.level() instanceof ServerLevel world) {
            sinceUpdate++;
            if (jetTicks > 0) {
                jetTicks--;
                sampledAt = null;
                return true; // Block entity already applied this pulse.
            }
            if (!freeFeather(item)) {
                publish(item, STILL, Vec3.ZERO);
                // One final vanilla velocity/position update when the drive ends.
                //? >=1.21.11 {
                item.needsSync = true;
                //?} else {
                /*item.hasImpulse = true;
                *///?}
                return false;
            }
            BlockPos pos = BlockPos.containing(item.getBoundingBox().getCenter());
            if (airborneTicks >= DRIFT_TICKS) {
                // A cliff drop must not carry the item hundreds of blocks away.
                publish(item, WEATHER, Vec3.ZERO);
            } else if (!pos.equals(sampledAt) || (airborneTicks & 3) == 0) {
                sampledAt = pos;
                var wind = AeroServerRuntime.sampleExposedWind(world, pos);
                Vec3 breeze = wind.hasFlow() ? new Vec3(wind.meanX(), 0, wind.meanZ()) : Vec3.ZERO;
                publish(item, WEATHER, breeze);
            }
            airborneTicks++;
            drift(item, flow);
            return true;
        }

        // A delayed packet replaces the forecast. We never replay missed impulses.
        int age = sinceUpdate++;
        if (mode == STILL) return age < 10;
        if (age >= REFRESH_TICKS + 4) return age < REFRESH_TICKS + 12;
        if (item.isNoGravity() || item.isPassenger()) return false;
        if (mode == JET) {
            // A refresh can arrive one tick late. Keep the local two-tick cadence.
            if (pulse) FanBlockEntity.applyFlow(item, flow);
            pulse = !pulse;
        }
        if (mode == WEATHER && freeFeather(item)) drift(item, flow);
        return true;
    }

    private static void drift(ItemEntity item, Vec3 air) {
        Vec3 v = item.getDeltaMovement();
        // m/s to blocks/tick. Ease the throw towards the wind and limit carry.
        double scale = 1 / Math.max(20, air.horizontalDistance() / 0.12);
        // Let the initial throw clear the player's hand before the feather
        // catches the breeze. Slower drops (e.g. chicken loot) respond at once.
        double drag = 0.21 - 0.16 * Math.clamp((v.horizontalDistance() - 0.14) / 0.08, 0, 1);
        // Vanilla will apply its usual 0.04 gravity immediately after this hook.
        item.setDeltaMovement(v.x + (air.x * scale - v.x) * drag,
                Math.max(-0.030, v.y * 0.90), v.z + (air.z * scale - v.z) * drag);
    }
}
