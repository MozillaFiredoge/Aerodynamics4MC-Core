package com.aerodynamics4mc.officialcontent.platform.fabric;

//? fabric {

/*import com.aerodynamics4mc.officialcontent.client.AeroContentClient;
import com.aerodynamics4mc.officialcontent.client.WindDriftParticle;
import com.aerodynamics4mc.particle.ModParticles;
import com.aerodynamics4mc.vehicle.ModEntities;
import com.aerodynamics4mc.officialcontent.client.SailingClient;
import net.fabricmc.fabric.api.client.keybinding.v1.KeyBindingHelper;
import net.fabricmc.fabric.api.client.rendering.v1.hud.HudElementRegistry;
import net.fabricmc.api.ClientModInitializer;
import net.fabricmc.fabric.api.client.event.lifecycle.v1.ClientLifecycleEvents;
import net.fabricmc.fabric.api.client.event.lifecycle.v1.ClientTickEvents;
import net.fabricmc.fabric.api.client.networking.v1.ClientPlayConnectionEvents;
import net.fabricmc.fabric.api.client.particle.v1.ParticleFactoryRegistry;
import net.fabricmc.fabric.api.client.rendering.v1.EntityRendererRegistry;
import com.aerodynamics4mc.officialcontent.client.SailboatRenderer;
import com.aerodynamics4mc.block.ModBlocks;
import com.aerodynamics4mc.officialcontent.client.FanRenderer;
import com.aerodynamics4mc.officialcontent.client.WindDialRenderer;
import net.fabricmc.fabric.api.client.rendering.v1.BlockEntityRendererRegistry;

public final class FabricContentClientEntrypoint implements ClientModInitializer {
	@Override
	public void onInitializeClient() {
		net.fabricmc.fabric.api.client.networking.v1.ClientPlayNetworking.registerGlobalReceiver(
				com.aerodynamics4mc.block.DropAirSample.TYPE,
				(drop, context) -> context.client().execute(() -> drop.receive(context.player())));
		net.fabricmc.fabric.api.client.networking.v1.ClientPlayNetworking.registerGlobalReceiver(
				com.aerodynamics4mc.vehicle.GlideSample.TYPE,
				(lift, context) -> context.client().execute(() -> lift.receive(context.player())));
		KeyBindingHelper.registerKeyBinding(SailingClient.SHEET_IN);
		KeyBindingHelper.registerKeyBinding(SailingClient.EASE);
		HudElementRegistry.addLast(ModEntities.SAILBOAT_ID,
				(graphics, timer) -> AeroContentClient.getInstance().sailing().draw(graphics));
		ParticleFactoryRegistry.getInstance().register(ModParticles.SAND_DUST, WindDriftParticle.Provider::new);
		ParticleFactoryRegistry.getInstance().register(ModParticles.RED_SAND_DUST, WindDriftParticle.Provider::new);
		ParticleFactoryRegistry.getInstance().register(ModParticles.DIRT_DUST, WindDriftParticle.Provider::new);
		ParticleFactoryRegistry.getInstance().register(ModParticles.SNOW_DRIFT, WindDriftParticle.Provider::new);
		ParticleFactoryRegistry.getInstance().register(ModParticles.LEAF_MOTE, WindDriftParticle.Provider::new);
		ParticleFactoryRegistry.getInstance().register(ModParticles.GRASS_MOTE, WindDriftParticle.Provider::new);
		EntityRendererRegistry.register(ModEntities.sailboat(), SailboatRenderer::new);
		BlockEntityRendererRegistry.register(ModBlocks.FAN_BLOCK_ENTITY, FanRenderer::new);
		BlockEntityRendererRegistry.register(ModBlocks.WIND_DIAL_BLOCK_ENTITY, WindDialRenderer::new);
		ClientTickEvents.END_CLIENT_TICK.register(minecraft -> AeroContentClient.getInstance().onClientTick(minecraft));
		ClientPlayConnectionEvents.DISCONNECT.register((handler, client) -> AeroContentClient.getInstance().clear());
		ClientLifecycleEvents.CLIENT_STOPPING.register(client -> AeroContentClient.getInstance().clear());
	}
}
*///?}
