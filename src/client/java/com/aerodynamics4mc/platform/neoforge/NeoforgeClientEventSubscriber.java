package com.aerodynamics4mc.platform.neoforge;

//? neoforge {

import com.aerodynamics4mc.ModTemplate;
import com.aerodynamics4mc.client.AeroClientCommands;
import com.aerodynamics4mc.client.AeroClientMod;
import com.aerodynamics4mc.client.WindLabCommands;
import com.aerodynamics4mc.network.ClientServerboundPacketSender;
import com.aerodynamics4mc.network.ForgeCustomPayload;
import net.minecraft.client.Minecraft;
import net.minecraft.commands.Commands;
import net.neoforged.api.distmarker.Dist;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.fml.common.EventBusSubscriber;
import net.neoforged.fml.event.lifecycle.FMLClientSetupEvent;
import net.neoforged.neoforge.client.event.ClientTickEvent;
import net.neoforged.neoforge.client.event.RegisterClientCommandsEvent;
import net.neoforged.neoforge.client.event.RenderLevelStageEvent;
import net.neoforged.neoforge.common.NeoForge;
import net.neoforged.neoforge.event.RegisterCommandsEvent;
import net.neoforged.neoforge.event.level.LevelEvent;

@EventBusSubscriber(modid = ModTemplate.MOD_ID, value = Dist.CLIENT)
public class NeoforgeClientEventSubscriber {

	@SubscribeEvent
	public static void onClientSetup(final FMLClientSetupEvent event) {
		ClientServerboundPacketSender.register(packet -> {
			if (Minecraft.getInstance().getConnection() != null) {
				Minecraft.getInstance().getConnection().send(new ForgeCustomPayload(packet));
			}
		});
		ModTemplate.onInitializeClient();
		AeroClientMod.getInstance().onInitializeClient();
		registerClientEvents();
	}

	private static void registerClientEvents() {
		// Client Tick
		NeoForge.EVENT_BUS.addListener((ClientTickEvent.Post event) -> {
			Minecraft minecraft = Minecraft.getInstance();
			AeroClientMod.getInstance().getLocalAirflowService().onClientTick(minecraft);
			if (!minecraft.isPaused()) {
				AeroClientMod.getInstance().getVisualizer().onClientTick();
			}
			AeroClientMod.getInstance().getIrisWindBridge().onClientTick(minecraft);
			AeroClientMod.getInstance().getWindAmbienceManager().onClientTick(minecraft);
			AeroClientMod.getInstance().getWindSurfaceRenderer().onClientTick(
					minecraft, AeroClientMod.getInstance().getIrisWindBridge().shaderPackActive());
		});

		// Client Disconnect
		NeoForge.EVENT_BUS.addListener((LevelEvent.Unload event) -> {
			if (event.getLevel().isClientSide()) {
				WindLabCommands.disconnect();
				AeroClientMod.getInstance().getLocalAirflowService().close();
				AeroClientMod.getInstance().getVisualizer().clearState();
				AeroClientMod.getInstance().getIrisWindBridge().clear();
				AeroClientMod.getInstance().getWindAmbienceManager().clear();
				AeroClientMod.getInstance().getMeteorologicalMapData().clear();
				AeroClientMod.getInstance().getWindSurfaceRenderer().clear();
				AeroClientMod.getInstance().getWindPennantRenderer().clear();
				AeroClientMod.getInstance().getWindEnvironment().clear();
				AeroClientMod.getInstance().getLocalWeatherData().clear();
			}
		});

		// Render events
		//? >=1.21.11 {
		NeoForge.EVENT_BUS.addListener((RenderLevelStageEvent.AfterTranslucentBlocks event) -> renderWind(event));
		NeoForge.EVENT_BUS.addListener((RenderLevelStageEvent.AfterLevel event) -> AeroClientMod.getInstance().getIrisWindBridge().onRenderFrame());
		//?} <1.21.11 {
		/*NeoForge.EVENT_BUS.addListener((RenderLevelStageEvent event) -> {
			if (event.getStage() == RenderLevelStageEvent.Stage.AFTER_TRANSLUCENT_BLOCKS) {
				renderWind(event);
			} else if (event.getStage() == RenderLevelStageEvent.Stage.AFTER_LEVEL) {
				AeroClientMod.getInstance().getIrisWindBridge().onRenderFrame();
			}
		});
		*///?}

		// Commands
		NeoForge.EVENT_BUS.addListener((RegisterClientCommandsEvent event) ->
				WindLabCommands.register(event.getDispatcher()));
		NeoForge.EVENT_BUS.addListener((RegisterCommandsEvent event) -> {
			if (event.getCommandSelection() != Commands.CommandSelection.DEDICATED) {
				AeroClientCommands.register(event.getDispatcher(), event.getBuildContext());
			}
		});
	}

	private static void renderWind(RenderLevelStageEvent event) {
		Minecraft client = Minecraft.getInstance();
		var mod = AeroClientMod.getInstance();
		mod.getWindSurfaceRenderer().render(client, event.getPoseStack(), client.renderBuffers().bufferSource());
		mod.getVisualizer().renderAtlasOverlay(event);
	}
}
//?}
