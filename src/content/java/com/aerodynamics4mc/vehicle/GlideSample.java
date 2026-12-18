package com.aerodynamics4mc.vehicle;

import com.aerodynamics4mc.block.WindMeterItem;
import com.aerodynamics4mc.officialcontent.AeroContentConstants;
import io.netty.buffer.ByteBuf;
import net.minecraft.network.codec.ByteBufCodecs;
import net.minecraft.network.codec.StreamCodec;
import net.minecraft.network.protocol.common.custom.CustomPacketPayload;
import net.minecraft.resources.Identifier;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.entity.EquipmentSlot;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.Items;

/** A short-lived measurement for the controlling client. No client-specified forces. */
public record GlideSample(int playerId, float up) implements CustomPacketPayload {
    public static final Type<GlideSample> TYPE = new Type<>(
            Identifier.fromNamespaceAndPath(AeroContentConstants.CONTENT_MOD_ID, "glide"));
    public static final StreamCodec<ByteBuf, GlideSample> CODEC = StreamCodec.composite(
            ByteBufCodecs.VAR_INT, GlideSample::playerId, ByteBufCodecs.FLOAT, GlideSample::up, GlideSample::new);

    @Override
    public Type<GlideSample> type() {
        return TYPE;
    }

    public static boolean active(Player player) {
        return player != null && player.isFallFlying() && !player.isPassenger() && !player.onGround()
                && !player.isInWater() && !player.isSpectator() && !player.getAbilities().flying
                && player.getItemBySlot(EquipmentSlot.CHEST).is(Items.ELYTRA)
                && player.getOffhandItem().getItem() instanceof WindMeterItem;
    }

    public void send(ServerPlayer player) {
        //? fabric {
        /*net.fabricmc.fabric.api.networking.v1.ServerPlayNetworking.send(player, this);
        *///?} neoforge {
        net.neoforged.neoforge.network.PacketDistributor.sendToPlayer(player, this);
        //?}
    }

    // Only touched on the client game thread. Keep the latest sample rather
    // than adding impulses for a burst of network packets after a stall.
    private static GlideSample latest;
    private static int receivedTick;

    public void receive(Player player) {
        if (!active(player) || player.getId() != playerId || !Float.isFinite(up)) return;
        latest = this;
        receivedTick = player.tickCount;
    }

    public static void clear() {
        latest = null;
    }

    public static void clientTick(Player player) {
        if (latest == null) return;
        if (!active(player) || latest.playerId != player.getId()) {
            clear();
            return;
        }
        double up = AirResponse.recentLift(latest.up, player.tickCount - receivedTick);
        if (up <= 0) {
            clear();
            return;
        }
        var speed = player.getDeltaMovement();
        double lift = AirResponse.glideStep(up, speed.y, speed.horizontalDistance());
        if (lift > 0) player.setDeltaMovement(speed.add(0, lift, 0));
    }
}
