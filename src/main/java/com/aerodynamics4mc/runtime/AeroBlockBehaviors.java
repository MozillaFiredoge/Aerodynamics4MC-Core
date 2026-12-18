package com.aerodynamics4mc.runtime;

import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.level.block.entity.BlockEntity;
import net.minecraft.world.level.block.state.BlockState;

import java.util.List;
import java.util.Objects;
import java.util.concurrent.CopyOnWriteArrayList;

public final class AeroBlockBehaviors {
	private static final List<Provider> PROVIDERS = new CopyOnWriteArrayList<>();

	private AeroBlockBehaviors() {
	}

	public static void register(Provider provider) {
		PROVIDERS.add(Objects.requireNonNull(provider, "provider"));
	}

	public static boolean isFan(BlockState state) {
		if (state == null) {
			return false;
		}
		for (Provider provider : PROVIDERS) {
			if (provider.isFan(state)) {
				return true;
			}
		}
		return false;
	}

	public static boolean isFanBlockEntity(BlockEntity blockEntity) {
		if (blockEntity == null) {
			return false;
		}
		for (Provider provider : PROVIDERS) {
			if (provider.isFanBlockEntity(blockEntity)) {
				return true;
			}
		}
		return isFan(blockEntity.getBlockState());
	}

	public static Direction fanFacing(BlockState state) {
		if (state == null) {
			return Direction.NORTH;
		}
		for (Provider provider : PROVIDERS) {
			if (provider.isFan(state)) {
				return provider.fanFacing(state);
			}
		}
		return Direction.NORTH;
	}

	public static boolean isDuct(BlockState state) {
		if (state == null) {
			return false;
		}
		for (Provider provider : PROVIDERS) {
			if (provider.isDuct(state)) {
				return true;
			}
		}
		return false;
	}

	public static void campfireTick(ServerLevel world, BlockPos pos) {
		if ((world.getGameTime() & 1) != 0) return;
		for (Provider provider : PROVIDERS) provider.onCampfireTick(world, pos);
	}

	public static void chunkChanged(ServerLevel world, int chunkX, int chunkZ) {
		for (Provider provider : PROVIDERS) provider.onChunkChanged(world, chunkX, chunkZ);
	}

	public static void blockChanged(ServerLevel world, BlockPos pos, BlockState previous, BlockState state) {
		for (Provider provider : PROVIDERS) provider.onBlockChanged(world, pos, previous, state);
	}

	public interface Provider {
		default void onChunkChanged(ServerLevel world, int chunkX, int chunkZ) {}

		default void onBlockChanged(ServerLevel world, BlockPos pos, BlockState previous, BlockState state) {}

		default void onCampfireTick(ServerLevel world, BlockPos pos) {}

		default boolean isFan(BlockState state) {
			return false;
		}

		default boolean isFanBlockEntity(BlockEntity blockEntity) {
			return isFan(blockEntity.getBlockState());
		}

		default Direction fanFacing(BlockState state) {
			return Direction.NORTH;
		}

		default boolean isDuct(BlockState state) {
			return false;
		}
	}
}
