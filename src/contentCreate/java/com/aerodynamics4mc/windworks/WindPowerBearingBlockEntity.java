package com.aerodynamics4mc.windworks;

import com.aerodynamics4mc.runtime.AeroServerRuntime;
import com.aerodynamics4mc.runtime.MovingAir;
import com.simibubi.create.content.contraptions.bearing.BearingBlock;
import com.simibubi.create.content.contraptions.bearing.BearingContraption;
import com.simibubi.create.content.contraptions.bearing.WindmillBearingBlockEntity;
import com.simibubi.create.foundation.blockEntity.behaviour.BlockEntityBehaviour;
import net.minecraft.ChatFormatting;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.core.HolderLookup;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.network.chat.Component;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.util.Mth;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.phys.Vec3;

import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.WeakHashMap;

import static com.aerodynamics4mc.windworks.WindPowerBearingBlock.TEXT;

/** A stationary, reversible-wind rotor. Create owns assembly, shaft direction and the kinetic network. */
public final class WindPowerBearingBlockEntity extends WindmillBearingBlockEntity {
    static final int SITE_OFFSET = 16;
    private static final int SURVEY_SAILS = 52;
    // Server thread only. RotorField holds just coordinates and wind samples.
    private static final Map<ServerLevel, RotorField> FIELDS = new WeakHashMap<>();
    private RotorField.Hub registered;
    private float wakeLoss;
    private int sails;
    private int rpm;
    private float axial;
    private boolean crosswind;
    private boolean aboard;
    private int missingTicks;

    public WindPowerBearingBlockEntity(BlockPos pos, BlockState state) {
        super(Windworks.ENTITY.get(), pos, state);
    }

    @Override
    public void addBehaviours(List<BlockEntityBehaviour> behaviours) {
        super.addBehaviours(behaviours);
        // Reserve the entire side for assembly and meter readings until the player holds a wrench.
        movementDirection.requiresWrench();
    }

    @Override
    public void tick() {
        super.tick();
        if (!(level instanceof ServerLevel world) || !running) return;
        // On chunk reload the saved network can arrive before the rotor entity.
        if (movedContraption == null || !movedContraption.isAlive()
                || !(movedContraption.getContraption() instanceof BearingContraption rotor)) {
            if (++missingTicks == 40) {
                forgetRotor();
                axial = wakeLoss = 0;
                applyWind(0, 0);
            }
            return;
        }
        missingTicks = 0;
        int count = Mth.clamp(rotor.getSailBlocks(), 0, RotorPower.MAX_SAILS);
        if (count == sails && Math.floorMod(world.getGameTime() + worldPosition.hashCode(), 20) != 0) return;
        Direction face = getBlockState().getValue(BearingBlock.FACING);
        int oldWake = Math.round(wakeLoss * 100);
        boolean wasAboard = aboard;
        boolean wasCrosswind = crosswind;
        aboard = MovingAir.at(world, Vec3.atCenterOf(worldPosition), null) != null;
        axial = wakeLoss = 0;
        crosswind = false;
        int next = 0;
        if (count > 0 && face.getAxis().isHorizontal() && !aboard) {
            var hub = hub(face);
            var wind = sampleRotor(world, face, count);
            var field = FIELDS.computeIfAbsent(world, ignored -> new RotorField());
            wakeLoss = field.sample(hub, registered, world.getGameTime(), count, wind).loss();
            axial = wind.axial() * (1 - wakeLoss);
            crosswind = wind.crosswind();
            next = RotorPower.rpm(axial, rpm);
            // Use wind available at the rotor, independent of downstream loads.
            // Otherwise an overloaded shared shaft would flicker its own wake.
            if (next != 0) {
                if (!hub.equals(registered)) forgetRotor();
                field.put(hub, world.getGameTime(), count, wind);
                registered = hub;
            }
        }
        if (next == 0) forgetRotor();
        if (count == sails && next == rpm && (Math.round(wakeLoss * 100) != oldWake
                || wasAboard != aboard || wasCrosswind != crosswind)) sendData();
        applyWind(count, next);
    }

    public float wakeLoss() {
        return wakeLoss;
    }

    private RotorField.Hub hub(Direction face) {
        BlockPos center = worldPosition.relative(face);
        return new RotorField.Hub(center.getX(), center.getY(), center.getZ());
    }

    private RotorField.Wind sampleRotor(ServerLevel world, Direction face, int count) {
        // Read only the regional mean with local shelter. No jets, ducts or vehicle velocity.
        BlockPos hub = worldPosition.relative(face);
        int radius = Mth.clamp((int) Math.round(Math.sqrt(count) * .45), 2, 5);
        double along = 0, across = 0, east = 0, south = 0;
        for (Direction spoke : new Direction[]{Direction.UP, Direction.DOWN, face.getClockWise(), face.getCounterClockWise()}) {
            BlockPos point = hub.relative(spoke, radius);
            if (world.getChunkSource().getChunkNow(point.getX() >> 4, point.getZ() >> 4) == null) continue;
            var wind = AeroServerRuntime.sampleExposedWind(world, point);
            if (!wind.hasFlow()) continue;
            east += wind.meanX();
            south += wind.meanZ();
            along += Math.abs(wind.meanX() * face.getStepX() + wind.meanZ() * face.getStepZ());
            across += Math.abs(wind.meanX() * face.getStepZ() - wind.meanZ() * face.getStepX());
        }
        float available = Double.isFinite(along) ? (float) (along * .25) : 0;
        return new RotorField.Wind(east * .25, south * .25, available, across > Math.max(1, 2 * along));
    }

    WindSiteReadout.Survey survey() {
        Direction face = getBlockState().getValue(BearingBlock.FACING);
        if (!(level instanceof ServerLevel world) || face.getAxis().isVertical()
                || MovingAir.at(world, Vec3.atCenterOf(worldPosition), null) != null) return null;
        int count = sails > 0 ? sails : SURVEY_SAILS;
        var wind = sampleRotor(world, face, count);
        var field = FIELDS.get(world);
        if (field == null) return new WindSiteReadout.Survey(wind.axial(), 0, 0, null);
        var here = hub(face);
        var reading = field.sample(here, registered, world.getGameTime(), count, wind);
        Direction best = null;
        if (reading.loss() > 0) {
            float lowest = reading.loss();
            // Compare only known wakes at the same inflow. Do not probe remote
            // terrain or request chunks while suggesting a lateral move.
            for (Direction side : new Direction[]{face.getClockWise(), face.getCounterClockWise()}) {
                var site = new RotorField.Hub(here.x() + side.getStepX() * SITE_OFFSET, here.y(),
                        here.z() + side.getStepZ() * SITE_OFFSET);
                var prediction = field.sample(site, registered, world.getGameTime(), count, wind);
                if (!prediction.crowded() && prediction.loss() < lowest) {
                    lowest = prediction.loss();
                    best = side;
                }
            }
        }
        return new WindSiteReadout.Survey(wind.axial(), reading.loss(), reading.distance(), best);
    }

    private void forgetRotor() {
        if (registered == null) return;
        var field = FIELDS.get(level);
        if (field != null) field.remove(registered);
        registered = null;
    }

    @Override
    public void invalidate() {
        forgetRotor();
        super.invalidate();
    }

    @Override
    public void onChunkUnloaded() {
        forgetRotor();
        super.onChunkUnloaded();
    }

    private void applyWind(int count, int next) {
        if (count == sails && rpm == next) return;
        if (rpm == 0 && next != 0 && hasNetwork()) WindFlywheelBlockEntity.yieldToWind(getOrCreateNetwork());
        int oldSignal = signal();
        sails = count;
        rpm = next;
        updateGeneratedRotation();
        setChanged();
        if (oldSignal != signal()) level.updateNeighbourForOutputSignal(worldPosition, getBlockState().getBlock());
    }

    @Override
    public void disassemble() {
        int oldSignal = signal();
        forgetRotor();
        rpm = sails = missingTicks = 0;
        axial = wakeLoss = 0;
        aboard = crosswind = false;
        super.disassemble();
        if (oldSignal != 0) level.updateNeighbourForOutputSignal(worldPosition, getBlockState().getBlock());
    }

    @Override
    public float getGeneratedSpeed() {
        return running && rpm != 0 ? rpm * getAngleSpeedDirection() : 0;
    }

    @Override
    public float calculateAddedStressCapacity() {
        lastCapacityProvided = running ? RotorPower.capacityPerRpm(sails, rpm) : 0;
        return lastCapacityProvided;
    }

    int signal() {
        return running ? RotorPower.signal(rpm) : 0;
    }

    private Component instruction() {
        if (getBlockState().getValue(BearingBlock.FACING).getAxis().isVertical()) return Component.translatable(TEXT + "horizontal");
        if (!running) return Component.translatable(TEXT + "build");
        if (aboard) return Component.translatable(TEXT + "stationary");
        return null;
    }

    private Component status() {
        if (wakeLoss > 0 && !isOverStressed()) return Component.translatable(TEXT + "wake", Math.round(wakeLoss * 100));
        String status = isOverStressed() ? "overload" : rpm != 0 ? "active" : crosswind ? "cross" : "calm";
        return Component.translatable(TEXT + status);
    }

    private Component flow() {
        return Component.translatable(TEXT + "flow", sails, String.format(Locale.ROOT, "%.2f", axial), rpm);
    }

    Component reading() {
        Component hint = instruction();
        return hint != null ? hint : Component.translatable(TEXT + "reading", flow(),
                Math.round(rpm * RotorPower.capacityPerRpm(sails, rpm)), status());
    }

    @Override
    public boolean addToGoggleTooltip(List<Component> tooltip, boolean sneaking) {
        // Create already displays network capacity. Keep the extra information out of the crosshair.
        boolean added = super.addToGoggleTooltip(tooltip, sneaking);
        if (!running) return added;
        Component hint = instruction();
        tooltip.add(Component.literal("    ").append(hint == null ? flow() : hint).withStyle(ChatFormatting.AQUA));
        if (hint == null && (rpm == 0 || wakeLoss > 0 || isOverStressed())) {
            tooltip.add(Component.literal("    ").append(status()).withStyle(ChatFormatting.GOLD));
        }
        return true;
    }

    @Override
    public void write(CompoundTag tag, HolderLookup.Provider registries, boolean clientPacket) {
        super.write(tag, registries, clientPacket);
        tag.putInt("WindSails", sails);
        tag.putInt("WindRpm", rpm);
        if (clientPacket) {
            tag.putFloat("AxialWind", axial);
            tag.putFloat("WakeLoss", wakeLoss);
            tag.putBoolean("Crosswind", crosswind);
            tag.putBoolean("Aboard", aboard);
        }
    }

    @Override
    protected void read(CompoundTag tag, HolderLookup.Provider registries, boolean clientPacket) {
        if (!wasMoved) {
            sails = Mth.clamp(tag.getInt("WindSails"), 0, RotorPower.MAX_SAILS);
            rpm = Mth.clamp(tag.getInt("WindRpm"), 0, RotorPower.MAX_RPM);
            if (clientPacket) {
                axial = tag.getFloat("AxialWind");
                wakeLoss = tag.getFloat("WakeLoss");
                crosswind = tag.getBoolean("Crosswind");
                aboard = tag.getBoolean("Aboard");
            }
        }
        super.read(tag, registries, clientPacket);
    }
}
