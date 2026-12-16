package com.aerodynamics4mc.vehicle;

import com.aerodynamics4mc.ModTemplate;
import com.aerodynamics4mc.api.GameplayWindSample;
import com.aerodynamics4mc.api.minecraft.AeroMinecraftVectors;
import com.aerodynamics4mc.api.minecraft.AeroMinecraftWindApi;
import com.aerodynamics4mc.block.ModBlocks;
import net.minecraft.core.particles.ParticleTypes;
import net.minecraft.network.syncher.EntityDataAccessor;
import net.minecraft.network.syncher.EntityDataSerializers;
import net.minecraft.network.syncher.SynchedEntityData;
import net.minecraft.resources.Identifier;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.util.Mth;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.player.Player;
//? >=1.21.11 {
import net.minecraft.world.entity.vehicle.boat.Boat;
//?} <1.21.11 {
/*import net.minecraft.world.entity.vehicle.Boat;
import net.minecraft.world.item.Item;
*///?}
import net.minecraft.world.level.Level;
import net.minecraft.world.phys.Vec3;

public class SailboatEntity extends Boat {
    private static final EntityDataAccessor<Float> DATA_SAILING_WIND_X = SynchedEntityData.defineId(
            SailboatEntity.class,
            EntityDataSerializers.FLOAT
    );
    private static final EntityDataAccessor<Float> DATA_SAILING_WIND_Z = SynchedEntityData.defineId(
            SailboatEntity.class,
            EntityDataSerializers.FLOAT
    );
    private static final EntityDataAccessor<Byte> SAIL = SynchedEntityData.defineId(
            SailboatEntity.class, EntityDataSerializers.BYTE);
    private static final Identifier FIRST_VOYAGE = Identifier.fromNamespaceAndPath(ModTemplate.MOD_ID, "sailing/first_voyage");
    private Vec3 lastPosition;
    private double passage;
    private float rudder, turnRate, riderTurn;
    private Vec3 sailingWind = Vec3.ZERO;
    private int lastWindTick;
    private boolean forwardHeld, brakeHeld, rowing;
    private float boom, oldBoom, hoist, oldHoist, fill, oldFill;
    private Vec3 observedVelocity = Vec3.ZERO;
    private SailingPhysics.Air air = SailingPhysics.air(Vec3.ZERO, Vec3.ZERO, 0);

    public SailboatEntity(EntityType<? extends SailboatEntity> entityType, Level level) {
        //? >=1.21.11 {
        super(entityType, level, () -> ModBlocks.SAILBOAT_ITEM/*? neoforge{ */.get()/*?} */);
        //?} <1.21.11 {
        /*super(entityType, level);
        setVariant(Boat.Type.OAK);
        *///?}
    }

    //? <1.21.11 {
    /*@Override
    public net.minecraft.world.phys.AABB getBoundingBoxForCulling() {
        return super.getBoundingBoxForCulling().inflate(1.6, 0.0, 1.6).expandTowards(0, 3.8, 0);
    }

    @Override
    public Item getDropItem() {
        return ModBlocks.SAILBOAT_ITEM.get();
    }
    *///?}

    @Override
    protected void defineSynchedData(SynchedEntityData.Builder builder) {
        super.defineSynchedData(builder);
        builder.define(DATA_SAILING_WIND_X, 0.0F);
        builder.define(DATA_SAILING_WIND_Z, 0.0F);
        builder.define(SAIL, (byte) SailingPhysics.LOWERED);
    }

    @Override
    public void setInput(boolean pressingLeft, boolean pressingRight, boolean pressingForward, boolean pressingBack) {
        rudder = (pressingRight ? 1 : 0) - (pressingLeft ? 1 : 0);
        forwardHeld = pressingForward;
        brakeHeld = pressingBack;
        // Retain the vanilla buoyancy and vehicle protocol, but never add motor-like paddle thrust.
        super.setInput(false, false, false, false);
    }

    @Override
    public void setPaddleState(boolean left, boolean right) {
        if (level().isClientSide() && localHelm()) super.setPaddleState(rowing, rowing);
        else super.setPaddleState(left, right);
    }

    @Override
    protected void removePassenger(Entity passenger) {
        boolean helm = passenger == getFirstPassenger();
        super.removePassenger(passenger);
        if (helm) {
            if (!level().isClientSide()) getEntityData().set(SAIL, (byte) SailingPhysics.LOWERED);
            lastPosition = null;
            passage = 0;
            rudder = turnRate = riderTurn = 0;
            forwardHeld = brakeHeld = rowing = false;
        }
    }

    void setSail(Player player, int setting) {
        if (level().isClientSide() || player != getControllingPassenger() || !player.isAlive()
                || !SailingPhysics.validSetting(setting)) return;
        if (setting() == setting) return;
        if (setting == SailingPhysics.LOWERED || setting() == SailingPhysics.LOWERED) {
            playSound(SoundEvents.WOOL_PLACE, 0.55F, setting == SailingPhysics.LOWERED ? 0.76F : 1.16F);
        }
        getEntityData().set(SAIL, (byte) setting);
    }

    private boolean localHelm() {
        return getControllingPassenger() instanceof Player player && player.isLocalPlayer();
    }

    @Override
    public void tick() {
        boolean crew = getControllingPassenger() instanceof Player;
        if (level() instanceof ServerLevel server) {
            if (!crew && setting() != SailingPhysics.LOWERED) {
                getEntityData().set(SAIL, (byte) SailingPhysics.LOWERED);
            }
            // Sample at the sail, above the water. Docked boats still carry a wind pennant.
            if (crew || (tickCount + getId()) % 5 == 0) updateServerSailingWind(server);
        }

        boolean pilot = localHelm();
        boolean afloat = isInWater() && !isUnderWater();
        rowing = false;
        turnRate = pilot && afloat
                ? SailingPhysics.turnRate(turnRate, rudder, getDeltaMovement().horizontalDistance()) : 0;
        float heading = getYRot() + turnRate;

        int setting = crew ? setting() : SailingPhysics.LOWERED;
        Vec3 velocity = pilot ? getDeltaMovement() : observedVelocity;
        air = SailingPhysics.air(velocity, wind(), heading);
        oldHoist = hoist;
        oldBoom = boom;
        oldFill = fill;
        hoist = Mth.approach(hoist, setting == SailingPhysics.LOWERED ? 0 : 1, 0.055F);
        boom = Mth.approach(boom, (float) air.boom(setting, boom), 7.5F);
        double pressure = air.pressure() * air.trim(boom) * Math.min(1, air.potential() / 1.6);
        fill += (float) (pressure * hoist - fill) * 0.23F;

        if (level() instanceof ServerLevel server && getControllingPassenger() instanceof ServerPlayer player) {
            trackPassage(server, player, afloat, setting);
        }

        // A ridden vanilla boat moves on the controlling player's client. Other clients interpolate it.
        if (pilot && afloat) {
            rowing = forwardHeld && !brakeHeld && setting != SailingPhysics.LOWERED
                    && air.drive(setting, boom) * hoist < 2.3 && velocity.horizontalDistance() < 0.14;
            setDeltaMovement(SailingPhysics.step(velocity, heading, air, setting, boom, hoist, rowing, brakeHeld));
        }
        if (!crew && !level().isClientSide() && afloat) {
            setDeltaMovement(getDeltaMovement().multiply(0.72, 1, 0.72));
        }
        double x = getX(), z = getZ();
        super.tick();
        // Entity.tick snapshots the previous yaw. Turning earlier erases the
        // interval the renderer needs to interpolate between simulation ticks.
        if (turnRate != 0) setYRot(getYRot() + turnRate);
        riderTurn = turnRate;
        Vec3 moved = new Vec3(getX() - x, 0, getZ() - z);
        observedVelocity = observedVelocity.lerp(moved.horizontalDistanceSqr() > 1 ? Vec3.ZERO : moved, 0.35);
        if (level().isClientSide() && afloat && speed() > 1.4) wake();
    }

    @Override
    protected void positionRider(Entity passenger, Entity.MoveFunction move) {
        // Like vanilla boat steering, turn the camera after the passenger has
        // saved its previous head yaw. Preserve free look and apply once per tick.
        if (riderTurn != 0 && passenger == getControllingPassenger()) {
            passenger.setYRot(passenger.getYRot() + riderTurn);
            passenger.setYHeadRot(passenger.getYHeadRot() + riderTurn);
            riderTurn = 0;
        }
        super.positionRider(passenger, move);
    }

    private void trackPassage(ServerLevel level, ServerPlayer player, boolean afloat, int setting) {
        // A packet-driven vehicle has zero delta on the server. Count actual horizontal travel between ticks.
        if (setting == SailingPhysics.LOWERED || !afloat) {
            lastPosition = null;
            passage = 0;
            return;
        }
        if (passage >= 20) return;
        Vec3 here = position();
        if (lastPosition != null && hoist >= 0.95 && air.drive(setting, boom) > 2.3) {
            Vec3 step = here.subtract(lastPosition);
            if (step.horizontalDistance() <= 2.0) passage += Math.max(0, step.dot(SailingPhysics.forward(getYRot())));
            if (passage >= 20) {
                var goal = level.getServer().getAdvancements().get(FIRST_VOYAGE);
                if (goal != null) player.getAdvancements().award(goal, "sailed");
            }
        }
        lastPosition = here;
    }

    private void wake() {
        Vec3 bow = SailingPhysics.forward(getYRot());
        double speed = Math.min(1, speed() / SailingPhysics.SPEED_LIMIT);
        double surface = getY() + 0.40;
        for (int side = -1; side <= 1; side += 2) {
            double x = side * bow.z, z = -side * bow.x;
            double spread = 0.027 + 0.046 * speed;
            level().addParticle(ParticleTypes.FISHING, getX() + x * 0.55 - bow.x * 0.8,
                    surface, getZ() + z * 0.55 - bow.z * 0.8, x * spread, 0, z * spread);
            if (random.nextFloat() < speed * 0.48) {
                level().addParticle(ParticleTypes.SPLASH, getX() + x * 0.67 + bow.x * 0.52,
                        surface, getZ() + z * 0.67 + bow.z * 0.52, x * spread, 0, z * spread);
            }
        }
    }

    private void updateServerSailingWind(ServerLevel level) {
        GameplayWindSample sample = AeroMinecraftWindApi.sampleGameplay(level, position().add(0, 2.4, 0));
        int elapsed = Math.max(1, tickCount - lastWindTick);
        lastWindTick = tickCount;
        // Keep full precision between samples. Feeding quantized network values
        // back into the filter would discard slow shifts, especially at anchor.
        sailingWind = SailingPhysics.sailingWind(sailingWind,
                sample.hasFlow() ? AeroMinecraftVectors.meanVelocity(sample) : Vec3.ZERO,
                sample.hasFlow() ? AeroMinecraftVectors.gustVelocity(sample) : Vec3.ZERO, elapsed);
        Vec3 sent = wind();
        if (sailingWind == Vec3.ZERO || sent.distanceToSqr(sailingWind) >= 0.003 * 0.003) {
            getEntityData().set(DATA_SAILING_WIND_X, (float) sailingWind.x);
            getEntityData().set(DATA_SAILING_WIND_Z, (float) sailingWind.z);
        }
    }

    public int setting() { return getEntityData().get(SAIL); }
    public SailingPhysics.Air air() { return air; }
    public double speed() { return observedVelocity.horizontalDistance() * 20; }
    public float boom(float partial) { return Mth.lerp(partial, oldBoom, boom); }
    public float hoist(float partial) { return Mth.lerp(partial, oldHoist, hoist); }
    public float fill(float partial) { return Mth.lerp(partial, oldFill, fill); }

    public Vec3 wind() {
        return new Vec3(getEntityData().get(DATA_SAILING_WIND_X), 0, getEntityData().get(DATA_SAILING_WIND_Z));
    }
}
