package com.aerodynamics4mc.compat.createaeronautics;

import dev.ryanhcode.sable.api.block.BlockSubLevelLiftProvider;
import dev.ryanhcode.sable.api.sublevel.ServerSubLevelContainer;
import dev.ryanhcode.sable.companion.math.BoundingBox3ic;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.level.ChunkPos;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.chunk.LevelChunk;

import java.util.ArrayList;
import java.util.List;

/** Plot-local silhouette. A solid column only presents one face to a given wind direction. */
final class WindSurfaces {
	private static final Direction.Axis[] AXES = {Direction.Axis.X, Direction.Axis.Y, Direction.Axis.Z};
	private static final int STRIPS = 4;
	// A bearing taking the top row off a small airship must not make the four
	// silhouette samples miss all of its fixed side sails. Resolve each deck vertically.
	private static final int AIRSHIP_LAYERS = 16;
	private static final int MAX_DEPTH = 48;
	private static final double HULL = 0.18;

	// side +1 accepts positive flow along axis, -1 negative, 0 either (a single thin surface).
	record Face(BlockPos center, int axis, int side, double area, double response) {}

	private WindSurfaces() {}

	static List<Face> build(ServerLevel world, ServerSubLevelContainer plots, BoundingBox3ic box, boolean floating) {
		int[] min = {box.minX(), box.minY(), box.minZ()};
		int[] size = {box.maxX()-min[0]+1, box.maxY()-min[1]+1, box.maxZ()-min[2]+1};
		if (size[0] <= 0 || size[1] <= 0 || size[2] <= 0) return List.of();
		List<Face> faces = new ArrayList<>();
		int[] xyz = new int[3];
		for (int axis = 0; axis < 3; axis++) {
			int u = (axis+1)%3, v = (axis+2)%3;
			int columns = Math.min(floating && u == 1 ? AIRSHIP_LAYERS : STRIPS, size[u]);
			int rows = Math.min(floating && v == 1 ? AIRSHIP_LAYERS : STRIPS, size[v]);
			for (int i = 0; i < columns; i++) {
				int left = i*size[u]/columns, right = (i+1)*size[u]/columns;
				xyz[u] = min[u] + (left+right)/2;
				for (int j = 0; j < rows; j++) {
					int bottom = j*size[v]/rows, top = (j+1)*size[v]/rows;
					xyz[v] = min[v] + (bottom+top)/2;
					double area = (double)(right-left)*(top-bottom);
					Face low = trace(world, plots, xyz, axis, min[axis], size[axis], 1, area);
					Face high = trace(world, plots, xyz, axis, min[axis]+size[axis]-1, size[axis], -1, area);
					if (low != null && high != null && low.center.equals(high.center)) {
						faces.add(new Face(low.center, axis, 0, area, low.response));
					} else {
						if (low != null) faces.add(low);
						if (high != null) faces.add(high);
					}
				}
			}
		}
		return faces;
	}

	static double sailResponse(BlockState state) {
		if (!(state.getBlock() instanceof BlockSubLevelLiftProvider lift)) return 0;
		var id = BuiltInRegistries.BLOCK.getKey(state.getBlock());
		return (id.getNamespace().equals("create") || id.getNamespace().equals("simulated"))
				&& id.getPath().endsWith("_sail") ? lift.sable$getParallelDragScalar() : 0;
	}

	private static Face trace(ServerLevel world, ServerSubLevelContainer plots, int[] xyz, int axis,
							  int start, int length, int step, double area) {
		var pos = new BlockPos.MutableBlockPos();
		LevelChunk chunk = null;
		int chunkX = Integer.MIN_VALUE, chunkZ = Integer.MIN_VALUE;
		for (int i = 0; i < Math.min(length, MAX_DEPTH); i++) {
			xyz[axis] = start + step*i;
			pos.set(xyz[0], xyz[1], xyz[2]);
			if (chunkX != (xyz[0] >> 4) || chunkZ != (xyz[2] >> 4)) {
				chunkX = xyz[0] >> 4;
				chunkZ = xyz[2] >> 4;
				chunk = plots.getChunk(new ChunkPos(chunkX, chunkZ));
			}
			if (chunk == null) continue;
			var state = chunk.getBlockState(pos);
			if (state.isAir()) continue;
			var block = state.getBlock();
			// NACA wings already sample relative wind in their own lift provider.
			if (block instanceof AirfoilWingBlock) return null;
			if (block instanceof BlockSubLevelLiftProvider lift) {
				double response = sailResponse(state);
				if (response == 0) return null;
				Direction.Axis normal = lift.sable$getNormal(state).getAxis();
				if (normal != AXES[axis]) continue;
				return new Face(pos.immutable(), axis, step, area, response);
			}
			if (!state.getCollisionShape(world, pos).isEmpty()) {
				return new Face(pos.immutable(), axis, step, area, HULL);
			}
		}
		return null;
	}
}
