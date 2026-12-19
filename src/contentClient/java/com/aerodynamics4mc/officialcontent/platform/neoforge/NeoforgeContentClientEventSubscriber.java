package com.aerodynamics4mc.officialcontent.platform.neoforge;

//? neoforge {

import com.aerodynamics4mc.block.ModBlocks;
import com.aerodynamics4mc.officialcontent.client.FanRenderer;
import com.aerodynamics4mc.officialcontent.client.WindDialRenderer;
import com.aerodynamics4mc.officialcontent.AeroContentConstants;
import com.aerodynamics4mc.officialcontent.client.AeroContentClient;
import com.aerodynamics4mc.officialcontent.client.WindDriftParticle;
import com.aerodynamics4mc.particle.ModParticles;
import com.aerodynamics4mc.vehicle.ModEntities;
import net.minecraft.client.Minecraft;
import com.aerodynamics4mc.officialcontent.client.SailingClient;
import net.neoforged.neoforge.client.event.RegisterKeyMappingsEvent;
import net.neoforged.neoforge.client.event.RenderGuiEvent;
import com.aerodynamics4mc.officialcontent.client.SailboatRenderer;
import net.neoforged.api.distmarker.Dist;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.fml.common.EventBusSubscriber;
import net.neoforged.fml.event.lifecycle.FMLClientSetupEvent;
import net.neoforged.neoforge.client.event.ClientTickEvent;
import net.neoforged.neoforge.client.event.EntityRenderersEvent;
import net.neoforged.neoforge.client.event.RegisterParticleProvidersEvent;
import net.neoforged.neoforge.common.NeoForge;
import net.neoforged.neoforge.event.level.LevelEvent;

@EventBusSubscriber(modid = AeroContentConstants.CONTENT_MOD_ID, value = Dist.CLIENT)
public final class NeoforgeContentClientEventSubscriber {
	private static boolean clientEventsRegistered;

	private NeoforgeContentClientEventSubscriber() {
	}

	//? >=1.21.11 {
	@SubscribeEvent
	public static void registerPayloads(net.neoforged.neoforge.client.network.event.RegisterClientPayloadHandlersEvent event) {
		event.register(com.aerodynamics4mc.block.DropAirSample.TYPE,
				(drop, context) -> context.enqueueWork(() -> drop.receive(context.player())));
		event.register(com.aerodynamics4mc.vehicle.GlideSample.TYPE,
				(lift, context) -> context.enqueueWork(() -> lift.receive(context.player())));
	}
	//?}

	@SubscribeEvent
	public static void onClientSetup(final FMLClientSetupEvent event) {
		registerClientEvents();
	}

	@SubscribeEvent
	public static void registerKeys(RegisterKeyMappingsEvent event) {
		event.register(SailingClient.SHEET_IN);
		event.register(SailingClient.EASE);
	}

	@SubscribeEvent
	public static void registerParticleProviders(final RegisterParticleProvidersEvent event) {
		event.registerSpriteSet(ModParticles.SAND_DUST.get(), WindDriftParticle.Provider::new);
		event.registerSpriteSet(ModParticles.RED_SAND_DUST.get(), WindDriftParticle.Provider::new);
		event.registerSpriteSet(ModParticles.DIRT_DUST.get(), WindDriftParticle.Provider::new);
		event.registerSpriteSet(ModParticles.SNOW_DRIFT.get(), WindDriftParticle.Provider::new);
		event.registerSpriteSet(ModParticles.LEAF_MOTE.get(), WindDriftParticle.Provider::new);
		event.registerSpriteSet(ModParticles.GRASS_MOTE.get(), WindDriftParticle.Provider::new);
	}

	@SubscribeEvent
	public static void registerEntityRenderers(final EntityRenderersEvent.RegisterRenderers event) {
		//? <1.21.11 {
		/*if (net.neoforged.fml.ModList.get().isLoaded("create")) {
			com.aerodynamics4mc.windworks.client.WindworksClient.register(event);
		}
		*///?}
		event.registerEntityRenderer(ModEntities.sailboat(), SailboatRenderer::new);
		event.registerBlockEntityRenderer(ModBlocks.FAN_BLOCK_ENTITY.get(), FanRenderer::new);
		event.registerBlockEntityRenderer(ModBlocks.WIND_DIAL_BLOCK_ENTITY.get(), WindDialRenderer::new);
	}

	private static void registerClientEvents() {
		if (clientEventsRegistered) {
			return;
		}
		clientEventsRegistered = true;
		NeoForge.EVENT_BUS.addListener((RenderGuiEvent.Post event) ->
				AeroContentClient.getInstance().sailing().draw(event.getGuiGraphics()));
		NeoForge.EVENT_BUS.addListener((ClientTickEvent.Post event) ->
				AeroContentClient.getInstance().onClientTick(Minecraft.getInstance()));
		NeoForge.EVENT_BUS.addListener((LevelEvent.Unload event) -> {
			if (event.getLevel().isClientSide()) {
				AeroContentClient.getInstance().clear();
			}
		});
	}
}
//?}
