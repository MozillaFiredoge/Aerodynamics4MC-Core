package com.aerodynamics4mc.block;

import com.aerodynamics4mc.officialcontent.AeroContentConstants;
import io.netty.buffer.ByteBuf;
import net.minecraft.network.codec.ByteBufCodecs;
import net.minecraft.network.codec.StreamCodec;
import net.minecraft.network.protocol.common.custom.CustomPacketPayload;
import net.minecraft.resources.Identifier;
import net.minecraft.world.entity.item.ItemEntity;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.phys.Vec3;

/** Wind input for a tracked item, never a position or a client-authored force. */
public record DropAirSample(int id, byte mode, float x, float y, float z) implements CustomPacketPayload {
    public static final Type<DropAirSample> TYPE = new Type<>(
            Identifier.fromNamespaceAndPath(AeroContentConstants.CONTENT_MOD_ID, "drop_air"));
    public static final StreamCodec<ByteBuf, DropAirSample> CODEC = StreamCodec.composite(
            ByteBufCodecs.VAR_INT, DropAirSample::id, ByteBufCodecs.BYTE, DropAirSample::mode,
            ByteBufCodecs.FLOAT, DropAirSample::x, ByteBufCodecs.FLOAT, DropAirSample::y,
            ByteBufCodecs.FLOAT, DropAirSample::z, DropAirSample::new);

    @Override
    public Type<DropAirSample> type() {
        return TYPE;
    }

    static void send(ItemEntity item, byte mode, Vec3 flow) {
        var packet = new DropAirSample(item.getId(), mode, (float) flow.x, (float) flow.y, (float) flow.z);
        //? fabric {
        /*for (var watcher : net.fabricmc.fabric.api.networking.v1.PlayerLookup.tracking(item)) {
            net.fabricmc.fabric.api.networking.v1.ServerPlayNetworking.send(watcher, packet);
        }
        *///?} neoforge {
        net.neoforged.neoforge.network.PacketDistributor.sendToPlayersTrackingEntity(item, packet);
        //?}
    }

    public void receive(Player player) {
        if (player != null && player.level().getEntity(id) instanceof ItemEntity item
                && mode >= DropAir.STILL && mode <= DropAir.JET && Float.isFinite(x + y + z)) {
            DropAir.receive(item, mode, new Vec3(x, y, z));
        }
    }
}
