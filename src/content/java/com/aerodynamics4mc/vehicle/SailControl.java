package com.aerodynamics4mc.vehicle;

import com.aerodynamics4mc.officialcontent.AeroContentConstants;
import io.netty.buffer.ByteBuf;
import net.minecraft.network.codec.ByteBufCodecs;
import net.minecraft.network.codec.StreamCodec;
import net.minecraft.network.protocol.common.custom.CustomPacketPayload;
import net.minecraft.resources.Identifier;
import net.minecraft.world.entity.player.Player;

/** Send only a requested sheet position, never a wind vector or velocity. */
public record SailControl(int boatId, byte setting) implements CustomPacketPayload {
    public static final Type<SailControl> TYPE = new Type<>(
            Identifier.fromNamespaceAndPath(AeroContentConstants.CONTENT_MOD_ID, "sail"));
    public static final StreamCodec<ByteBuf, SailControl> CODEC = StreamCodec.composite(
            ByteBufCodecs.VAR_INT, SailControl::boatId, ByteBufCodecs.BYTE, SailControl::setting, SailControl::new);

    @Override
    public Type<SailControl> type() {
        return TYPE;
    }

    public void handle(Player player) {
        if (player.getVehicle() instanceof SailboatEntity boat && boat.getId() == boatId) {
            boat.setSail(player, setting);
        }
    }
}
