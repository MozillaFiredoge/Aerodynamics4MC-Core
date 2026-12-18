package com.aerodynamics4mc.network;
//? fabric {

/*import com.aerodynamics4mc.ModTemplate;
import com.github.razorplay.packet_handler.network.IPacket;
import com.github.razorplay.packet_handler.network.PacketTCP;
import com.google.common.io.ByteArrayDataInput;
import com.google.common.io.ByteStreams;
import io.netty.buffer.ByteBuf;
import net.fabricmc.fabric.api.networking.v1.PayloadTypeRegistry;
import net.minecraft.network.RegistryFriendlyByteBuf;
import net.minecraft.network.chat.Component;
import net.minecraft.network.codec.StreamCodec;
import net.minecraft.network.protocol.common.custom.CustomPacketPayload;
import net.minecraft.resources.Identifier;
import java.util.Collection;

public record FabricCustomPayload(IPacket packet) implements CustomPacketPayload {
	public static final Type<FabricCustomPayload> CUSTOM_PAYLOAD_ID = new Type<>(Identifier.fromNamespaceAndPath(ModTemplate.MOD_ID, "packets_channel_v3"));
	private static final Identifier LEGACY_CHANNEL = Identifier.fromNamespaceAndPath(ModTemplate.MOD_ID, "packets_channel");
	private static final Identifier WEATHER_PREVIEW_CHANNEL = Identifier.fromNamespaceAndPath(ModTemplate.MOD_ID, "packets_channel_v2");
	public static final Component VERSION_MISMATCH = Component.literal(
			"Aerodynamics4MC " + ModTemplate.MOD_VERSION + " requires matching client and server versions. Update Core and any installed Content addon on both.");

	public static boolean hasIncompatibleChannel(Collection<Identifier> channels) {
		return channels.contains(LEGACY_CHANNEL) || channels.contains(WEATHER_PREVIEW_CHANNEL);
	}

	public static final StreamCodec<RegistryFriendlyByteBuf, FabricCustomPayload> CODEC = StreamCodec.composite(
			new StreamCodec<ByteBuf, IPacket>() {
				@Override
				public IPacket decode(ByteBuf byteBuf) {
					try {
						byte[] data = new byte[byteBuf.readableBytes()];
						byteBuf.readBytes(data);
						ByteArrayDataInput in = ByteStreams.newDataInput(data);
						return PacketTCP.read(in);
					} catch (Exception e) {
						ModTemplate.LOGGER.error("Error decoding packet: {}", e.getMessage());
						return null;
					}
				}

				@Override
				public void encode(ByteBuf byteBuf, IPacket packet) {
					try {
						byteBuf.writeBytes(PacketTCP.write(packet));
					} catch (Exception e) {
						ModTemplate.LOGGER.error("Error encoding packet: {}", e.getMessage());
					}
				}
			},
			FabricCustomPayload::packet,
			FabricCustomPayload::new
	);

	@Override
	public Type<? extends CustomPacketPayload> type() {
		return CUSTOM_PAYLOAD_ID;
	}

	public static void register() {
		ModTemplate.LOGGER.info("Registering Packets for " + ModTemplate.MOD_ID);
		PayloadTypeRegistry.playC2S().register(FabricCustomPayload.CUSTOM_PAYLOAD_ID, FabricCustomPayload.CODEC);
		PayloadTypeRegistry.playS2C().register(FabricCustomPayload.CUSTOM_PAYLOAD_ID, FabricCustomPayload.CODEC);
	}
}
*///?}
