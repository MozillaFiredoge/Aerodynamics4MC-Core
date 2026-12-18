package com.aerodynamics4mc.officialcontent;

import com.aerodynamics4mc.ModTemplate;
import com.aerodynamics4mc.block.ChimneyDraft;
import com.aerodynamics4mc.block.FanBlock;
import com.aerodynamics4mc.block.FanBlockEntity;
import com.aerodynamics4mc.block.ModBlocks;
import com.aerodynamics4mc.block.RoomClimate;
import com.aerodynamics4mc.content.AeroContentBootstrap;
import com.aerodynamics4mc.content.AeroContentContext;
import com.aerodynamics4mc.particle.ModParticles;
import com.aerodynamics4mc.platform.Platform;
import com.aerodynamics4mc.runtime.AeroBlockBehaviors;
import com.aerodynamics4mc.vehicle.ModEntities;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.level.block.entity.BlockEntity;
import net.minecraft.world.level.block.state.BlockState;
//? neoforge {
import net.neoforged.bus.api.IEventBus;
//?}

public final class BuiltinAeroContentBootstrap implements AeroContentBootstrap {
	private static boolean behaviorProviderRegistered;

	@Override
	public void register(AeroContentContext context) {
		registerBlockBehaviors();
		if (context.loader() == Platform.ModLoader.FABRIC) {
			registerFabric();
		} else if (context.loader() == Platform.ModLoader.NEOFORGE) {
			registerNeoForge(context.modEventBus());
		}
	}

	private static synchronized void registerBlockBehaviors() {
		if (behaviorProviderRegistered) {
			return;
		}
		com.aerodynamics4mc.content.ItemAir.register(com.aerodynamics4mc.block.DropAir::new);
		com.aerodynamics4mc.content.ArrowFlight.register(com.aerodynamics4mc.vehicle.FlightAir::shot);
		AeroBlockBehaviors.register(new AeroBlockBehaviors.Provider() {
			@Override
			public void onChunkChanged(ServerLevel world, int x, int z) {
				RoomClimate.chunkChanged(world, x, z);
			}

			@Override
			public void onBlockChanged(ServerLevel world, BlockPos pos, BlockState previous, BlockState state) {
				RoomClimate.blockChanged(world, pos, previous, state);
			}

			@Override
			public void onCampfireTick(ServerLevel world, BlockPos pos) {
				ChimneyDraft.tick(world,pos);
				RoomClimate.tick(world, pos);
			}

			@Override
			public boolean isFan(BlockState state) {
				return state != null && state.is(ModBlocks.FAN_BLOCK) && state.getValue(FanBlock.ENABLED);
			}

			@Override
			public boolean isFanBlockEntity(BlockEntity blockEntity) {
				return blockEntity instanceof FanBlockEntity;
			}

			@Override
			public Direction fanFacing(BlockState state) {
				return state == null ? Direction.NORTH : state.getOptionalValue(FanBlock.FACING).orElse(Direction.NORTH);
			}

			@Override
			public boolean isDuct(BlockState state) {
				return state != null && state.is(ModBlocks.DUCT_BLOCK);
			}
		});
		behaviorProviderRegistered = true;
	}

	private static void registerFabric() {
		//? fabric {
		/*net.fabricmc.fabric.api.networking.v1.PayloadTypeRegistry.playS2C().register(
				com.aerodynamics4mc.vehicle.GlideSample.TYPE, com.aerodynamics4mc.vehicle.GlideSample.CODEC);
		net.fabricmc.fabric.api.networking.v1.PayloadTypeRegistry.playS2C().register(
				com.aerodynamics4mc.block.DropAirSample.TYPE, com.aerodynamics4mc.block.DropAirSample.CODEC);
		var type = com.aerodynamics4mc.vehicle.SailControl.TYPE;
		net.fabricmc.fabric.api.networking.v1.PayloadTypeRegistry.playC2S().register(type, com.aerodynamics4mc.vehicle.SailControl.CODEC);
		net.fabricmc.fabric.api.networking.v1.ServerPlayNetworking.registerGlobalReceiver(type,
				(control, context) -> context.server().execute(() -> control.handle(context.player())));
		ModEntities.register();
		ModBlocks.register();
		ModParticles.register();
		*///?}
	}

	private static void registerNeoForge(Object modEventBus) {
		//? neoforge {
		if (!(modEventBus instanceof IEventBus eventBus)) {
			ModTemplate.LOGGER.warn("Skipping builtin content registration because NeoForge mod event bus is unavailable");
			return;
		}
		ModEntities.register(eventBus);
		ModBlocks.register(eventBus);
		ModParticles.register(eventBus);
		//?}
	}
}
