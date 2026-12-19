package com.aerodynamics4mc.windworks;

import com.simibubi.create.content.kinetics.KineticNetwork;
import com.simibubi.create.content.kinetics.base.GeneratingKineticBlockEntity;
import net.minecraft.ChatFormatting;
import net.minecraft.core.BlockPos;
import net.minecraft.core.HolderLookup;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.network.chat.Component;
import net.minecraft.world.level.block.state.BlockState;

import java.util.List;

import static com.aerodynamics4mc.windworks.WindFlywheelBlock.TEXT;

/** Inline shaft. Only surplus from a live wind bearing can charge the reserve. */
public final class WindFlywheelBlockEntity extends GeneratingKineticBlockEntity {
    public static final int CAPACITY = FlywheelReserve.CAPACITY;
    private int stored;
    private int direction;
    private int drawTorque;
    private int rate;
    private int idleTicks;
    private boolean supplying;
    private boolean locked;
    private float clientAngle;

    public WindFlywheelBlockEntity(BlockPos pos, BlockState state) {
        super(Windworks.FLYWHEEL_ENTITY.get(), pos, state);
    }

    public int storedTicks() {
        return stored;
    }

    public boolean releasing() {
        return supplying;
    }

    public float visualAngle(float partial) {
        return clientAngle + getSpeed() * .3f * partial;
    }

    int signal() {
        return FlywheelReserve.signal(stored);
    }

    @Override
    public float getGeneratedSpeed() {
        return supplying ? direction * FlywheelReserve.OUTPUT_RPM : 0;
    }

    @Override
    public float calculateAddedStressCapacity() {
        lastCapacityProvided = supplying ? FlywheelReserve.MAX_TORQUE : 0;
        return lastCapacityProvided;
    }

    @Override
    public float calculateStressApplied() {
        lastStressApplied = drawTorque;
        return lastStressApplied;
    }

    @Override
    public void tick() {
        super.tick();
        if (isRemoved()) return;
        if (level.isClientSide) {
            clientAngle = (clientAngle + getSpeed() * .3f) % 360;
            return;
        }
        int before = stored;
        int oldRate = rate;
        boolean previousLock = locked;
        locked = level.hasNeighborSignal(worldPosition);
        if (supplying) {
            payForTurn();
            if (locked || stored == 0 || hasSource() || !hasNetwork()) stopOutput();
        } else if (hasNetwork() && hasSource()) {
            idleTicks = 0;
            charge(getOrCreateNetwork());
        } else {
            setDraw(0);
            // Allow Create to reconnect another generator before starting a new network.
            if (locked || direction == 0 || stored < FlywheelReserve.START || getTheoreticalSpeed() != 0) {
                idleTicks = 0;
            } else if (++idleTicks >= 4) {
                idleTicks = 0;
                supplying = true;
                updateGeneratedRotation();
            }
        }
        rate = stored - before;
        boolean signalChanged = updateSignal(before);
        if (stored != before || previousLock != locked) setChanged();
        if (signalChanged || oldRate != rate || previousLock != locked
                || (rate != 0 && (level.getGameTime() + worldPosition.hashCode()) % 20 == 0)) sendData();
    }

    private boolean updateSignal(int before) {
        if (FlywheelReserve.signal(before) == signal()) return false;
        level.updateNeighbourForOutputSignal(worldPosition, getBlockState().getBlock());
        return true;
    }

    private void payForTurn() {
        stored -= FlywheelReserve.cost(stress, isOverStressed());
        if (stored < FlywheelReserve.START) stored = 0;
    }

    private void charge(KineticNetwork grid) {
        float rpm = Math.abs(getTheoreticalSpeed());
        float wind = 0;
        int rotation = (int) Math.signum(getTheoreticalSpeed());
        if (rpm > 0 && (stored < CAPACITY || rotation != direction)) {
            // The sources map is small even on long drive trains. Don't count unloaded
            // capacity, back-driven idle rotors, other generators or stored power.
            for (var source : grid.sources.entrySet()) {
                if (source.getKey() instanceof WindPowerBearingBlockEntity rotor && !rotor.isRemoved()
                        && grid.id.equals(rotor.network)) {
                    wind += source.getValue() * Math.abs(rotor.getGeneratedSpeed());
                }
            }
        }
        float otherLoads = Math.max(0, stress - grid.members.getOrDefault(this, 0f) * rpm);
        int requested = stored == CAPACITY ? 0 : FlywheelReserve.chargeTorque(rpm, Math.min(wind, capacity) - otherLoads);
        setDraw(requested);
        if (isOverStressed() || getSpeed() == 0 || !grid.members.containsKey(this)) return;
        if (wind > 0 && rotation != direction) {
            direction = rotation;
            setChanged();
        }
        if (requested == 0) return;
        stored += FlywheelReserve.gain(stored, rpm * requested);
        if (stored == CAPACITY) setDraw(0);
    }

    private void setDraw(int torque) {
        if (drawTorque == torque) return;
        drawTorque = torque;
        if (hasNetwork()) getOrCreateNetwork().updateStressFor(this, calculateStressApplied());
    }

    // Returning wind can be slower than a 16 RPM reserve. Let go before Create
    // resolves the two sources so the wind always wins, even after a reversal.
    static void yieldToWind(KineticNetwork grid) {
        for (var source : grid.sources.keySet()) {
            if (source instanceof WindFlywheelBlockEntity wheel && wheel.supplying && grid.id.equals(wheel.network)) {
                // Settle the last turn even if this bearing ticks before the wheel.
                int before = wheel.stored;
                wheel.payForTurn();
                wheel.rate = 0;
                wheel.stopOutput();
                wheel.updateSignal(before);
                return;
            }
        }
    }

    private void stopOutput() {
        supplying = false;
        idleTicks = 0;
        updateGeneratedRotation();
        setChanged();
    }

    Component reading() {
        String mode = isOverStressed() ? "stalled" : supplying ? "output"
                : rate > 0 ? "charging" : stored == 0 ? "empty" : "ready";
        int seconds = rate == 0 || isOverStressed() ? 0
                : (int) Math.ceil((rate > 0 ? CAPACITY - stored : stored) / (20.0 * Math.abs(rate)));
        Component status = Component.translatable(TEXT + mode, seconds);
        if (locked) status = Component.translatable(TEXT + "locked", status);
        return Component.translatable(TEXT + "reading", stored * 100 / CAPACITY, status);
    }

    @Override
    public boolean addToGoggleTooltip(List<Component> lines, boolean sneaking) {
        super.addToGoggleTooltip(lines, sneaking);
        lines.add(Component.literal("    ").append(reading()).withStyle(ChatFormatting.AQUA));
        return true;
    }

    @Override
    public void write(CompoundTag tag, HolderLookup.Provider registries, boolean clientPacket) {
        super.write(tag, registries, clientPacket);
        tag.putInt("Stored", stored);
        tag.putInt("Direction", direction);
        tag.putBoolean("Supplying", supplying);
        if (clientPacket) {
            tag.putInt("Draw", drawTorque);
            tag.putInt("Rate", rate);
            tag.putBoolean("Locked", locked);
        }
    }

    @Override
    protected void read(CompoundTag tag, HolderLookup.Provider registries, boolean clientPacket) {
        if (!wasMoved) {
            stored = Math.clamp(tag.getInt("Stored"), 0, CAPACITY);
            direction = Integer.signum(tag.getInt("Direction"));
            supplying = tag.getBoolean("Supplying") && direction != 0 && stored >= FlywheelReserve.START;
            if (clientPacket) {
                drawTorque = tag.getInt("Draw");
                rate = tag.getInt("Rate");
                locked = tag.getBoolean("Locked");
            }
        }
        super.read(tag, registries, clientPacket);
    }
}
