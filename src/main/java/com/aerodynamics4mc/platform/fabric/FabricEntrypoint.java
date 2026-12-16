package com.aerodynamics4mc.platform.fabric;

//? fabric {

/*import com.aerodynamics4mc.ModTemplate;
import com.aerodynamics4mc.content.AeroContentBootstraps;
import com.aerodynamics4mc.network.FabricCustomPayload;
import com.aerodynamics4mc.network.packet.AeroClientL2PreferencePacket;
import com.aerodynamics4mc.network.packet.AeroMesoscaleMapRequestPacket;
import com.aerodynamics4mc.runtime.AeroCommands;
import com.aerodynamics4mc.runtime.AeroServerRuntime;
import com.github.razorplay.packet_handler.network.IPacket;
import dev.kikugie.fletching_table.annotation.fabric.Entrypoint;
import net.fabricmc.api.ModInitializer;
import net.fabricmc.fabric.api.command.v2.CommandRegistrationCallback;
import net.fabricmc.fabric.api.event.lifecycle.v1.ServerBlockEntityEvents;
import net.fabricmc.fabric.api.event.lifecycle.v1.ServerChunkEvents;
import net.fabricmc.fabric.api.event.lifecycle.v1.ServerLifecycleEvents;
import net.fabricmc.fabric.api.event.lifecycle.v1.ServerTickEvents;
import net.fabricmc.fabric.api.event.lifecycle.v1.ServerWorldEvents;
import net.fabricmc.fabric.api.networking.v1.S2CPlayChannelEvents;
import net.fabricmc.fabric.api.networking.v1.ServerPlayConnectionEvents;
import net.fabricmc.fabric.api.networking.v1.ServerPlayNetworking;
import net.minecraft.resources.Identifier;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.network.ServerGamePacketListenerImpl;
import java.util.Collection;
import java.util.HashSet;
import java.util.Set;

@Entrypoint("main")
public class FabricEntrypoint implements ModInitializer {
	private final AeroServerRuntime runtime = AeroServerRuntime.getInstance();
	private final Set<ServerGamePacketListenerImpl> waitingForChannel = new HashSet<>();

	@Override
	public void onInitialize() {
		ModTemplate.onInitialize();
		AeroContentBootstraps.registerBuiltinContent(ModTemplate.xplat().loader(), null);
		FabricCustomPayload.register();

		CommandRegistrationCallback.EVENT.register((dispatcher, registryAccess, environment) -> AeroCommands.register(dispatcher));
		ServerTickEvents.END_SERVER_TICK.register(runtime::onServerTick);
		ServerChunkEvents.CHUNK_LOAD.register(runtime::onChunkLoad);
		ServerChunkEvents.CHUNK_UNLOAD.register(runtime::onChunkUnload);
		ServerBlockEntityEvents.BLOCK_ENTITY_LOAD.register(runtime::onBlockEntityLoad);
		ServerBlockEntityEvents.BLOCK_ENTITY_UNLOAD.register(runtime::onBlockEntityUnload);
		ServerWorldEvents.UNLOAD.register((server, world) -> runtime.onWorldUnload(world));
		// Fabric can announce play channels during configuration or after the player joins.
		ServerPlayConnectionEvents.JOIN.register((handler, sender, server) -> {
			waitingForChannel.add(handler);
			handleChannels(handler, server, ServerPlayNetworking.getSendable(handler.player));
		});
		S2CPlayChannelEvents.REGISTER.register((handler, sender, server, channels) ->
				handleChannels(handler, server, channels));
		ServerPlayConnectionEvents.DISCONNECT.register((handler, server) -> {
			waitingForChannel.remove(handler);
			runtime.onPlayerDisconnected(handler.player);
			runtime.broadcastState(server);
		});
		ServerPlayNetworking.registerGlobalReceiver(FabricCustomPayload.CUSTOM_PAYLOAD_ID, (payload, context) ->
				context.server().execute(() -> {
					IPacket packet = payload.packet();
					switch (packet) {
						case AeroClientL2PreferencePacket pkt ->
								runtime.setClientLocalL2Preference(context.player(), pkt.isLocalL2Enabled());
						case AeroMesoscaleMapRequestPacket pkt ->
								runtime.sendMeteorologicalMapToPlayer(context.player(), pkt.getLayer(), pkt.isOpenScreen());
						default -> ModTemplate.LOGGER.info("Unknown client packet: {}", packet.getPacketId());
					}
				}));
		ServerLifecycleEvents.SERVER_STARTED.register(runtime::enableStreamingOnServerStart);
		ServerLifecycleEvents.SERVER_STOPPED.register(runtime::shutdownAll);
	}

	private void handleChannels(ServerGamePacketListenerImpl handler, MinecraftServer server, Collection<Identifier> channels) {
		boolean legacy = FabricCustomPayload.hasIncompatibleChannel(channels);
		if (!legacy && !channels.contains(FabricCustomPayload.CUSTOM_PAYLOAD_ID.id())) {
			return;
		}
		if (!waitingForChannel.remove(handler)) {
			return;
		}
		if (legacy) {
			handler.disconnect(FabricCustomPayload.VERSION_MISMATCH);
			return;
		}
		runtime.sendStateToPlayer(handler.player, server);
		runtime.sendFlowSnapshotToPlayer(handler.player, server);
	}
}
*///?}
