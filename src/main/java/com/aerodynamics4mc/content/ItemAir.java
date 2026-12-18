package com.aerodynamics4mc.content;

import net.minecraft.world.entity.item.ItemEntity;
import net.minecraft.world.item.Items;
import net.minecraft.world.phys.Vec3;

import java.util.function.Supplier;

/** Optional Content hook. Only a moving parcel or an airborne feather needs state. */
public abstract class ItemAir {
    public interface Carrier {
        ItemAir a4mc$air();
        void a4mc$air(ItemAir motion);
    }

    private static Supplier<ItemAir> factory;

    public static void register(Supplier<ItemAir> provider) {
        factory = provider;
    }

    public static boolean freeFeather(ItemEntity item) {
        return !item.onGround() && item.getItem().is(Items.FEATHER) && !item.isInWater()
                && !item.isInLava() && !item.isNoGravity() && !item.isPassenger() && item.isAlive();
    }

    public static void tick(ItemEntity item) {
        Carrier carrier = (Carrier) item;
        ItemAir motion = carrier.a4mc$air();
        if (motion == null) {
            if (factory == null || !freeFeather(item)) return;
            // Remember the first rendered tick even when tracking starts one tick
            // before the wind packet. Wait for the server before applying forces.
            if (item.level().isClientSide() && item.tickCount > 1) return;
            motion = factory.get();
            carrier.a4mc$air(motion);
        }
        if (!motion.beforeMove(item)) carrier.a4mc$air(null);
    }

    protected abstract boolean beforeMove(ItemEntity item);

    // The client still accepts every vanilla correction, including position and
    // velocity. Blend only its visible error. Never write back into the hitbox.
    private Vec3 from;
    private Vec3 to;

    // The first jet update can arrive in the same client tick as the first
    // vanilla correction. Seed the blend before that second packet lands.
    protected final void beginTracking(ItemEntity item) {
        if (to != null || item.tickCount == 0) return;
        from = new Vec3(item.xOld, item.yOld, item.zOld);
        to = item.position();
    }

    public final void afterMove(ItemEntity item) {
        Vec3 start = new Vec3(item.xo, item.yo, item.zo);
        Vec3 end = item.position();
        if (to == null || to.distanceToSqr(start) > 1 || start.distanceToSqr(end) > 1) {
            from = start;
            to = end;
            return;
        }
        from = to;
        Vec3 error = from.subtract(start);
        to = error.lengthSqr() < 1.0e-6 ? end : end.add(error.scale(0.60));
    }

    public static Vec3 renderOffset(ItemEntity item, float partialTick) {
        ItemAir air = ((Carrier) item).a4mc$air();
        if (air == null || air.to == null || air.to.distanceToSqr(item.position()) > 1) return Vec3.ZERO;
        Vec3 actual = new Vec3(item.xOld, item.yOld, item.zOld).lerp(item.position(), partialTick);
        return air.from.lerp(air.to, partialTick).subtract(actual);
    }
}
