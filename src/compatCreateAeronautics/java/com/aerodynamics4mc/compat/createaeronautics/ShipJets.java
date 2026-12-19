package com.aerodynamics4mc.compat.createaeronautics;

import com.aerodynamics4mc.runtime.AeroBlockBehaviors;
import com.aerodynamics4mc.runtime.AeroServerRuntime;
import com.aerodynamics4mc.runtime.FanAirflow;
import dev.ryanhcode.sable.api.sublevel.KinematicContraption;
import dev.ryanhcode.sable.api.sublevel.ServerSubLevelContainer;
import dev.ryanhcode.sable.companion.math.BoundingBox3i;
import dev.ryanhcode.sable.companion.math.Pose3d;
import dev.ryanhcode.sable.sublevel.ServerSubLevel;
import net.minecraft.core.BlockPos;
import net.minecraft.core.SectionPos;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.level.BlockGetter;
import net.minecraft.world.level.ChunkPos;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.Vec3;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import java.util.WeakHashMap;

/** A world-space snapshot taken before sampling any receivers, once per server tick. */
final class ShipJets {
	private static final int MAX_OUTLETS = 16;
	private static final int MAX_RIG_VOLUME = 2048;
	private final Map<ServerSubLevel, List<BlockPos>> fans = new WeakHashMap<>();
	private final Map<KinematicContraption, List<BlockPos>> rotating = new WeakHashMap<>();
	private final Map<Long, List<Jet>> sections = new HashMap<>();
	private int count;

	private record Jet(UUID owner, Vec3 origin, Vec3 axis, FanAirflow.Outlet outlet, double reach) {}

	void invalidate(ServerSubLevel body) {
		fans.remove(body);
	}

	int size() {
		return count;
	}

	void rebuild(ServerLevel world, ServerSubLevelContainer plots) {
		sections.clear();
		count = 0;
		for (ServerSubLevel body : plots.getAllSubLevels()) {
			if (body.isRemoved() || body.getMassTracker() == null || body.getMassTracker().isInvalid()) continue;
			int budget = MAX_OUTLETS;
			for (var pos : fans.computeIfAbsent(body, ShipJets::findFans)) {
				var chunk = plots.getChunk(new ChunkPos(pos));
				if (chunk == null) continue;
				var outlet = FanAirflow.outlet(world, pos, chunk.getBlockState(pos));
				if (outlet == null) continue;
				add(world, plots, body, pos, null, outlet);
				if (--budget == 0) break;
			}
			for (var rig : body.getPlot().getContraptions()) {
				if (budget <= 0) break;
				if (!rig.sable$isValid()) continue;
				var positions = rotating.computeIfAbsent(rig, ShipJets::findRotating);
				if (positions.isEmpty()) continue;
				var pose = rig.sable$getLocalPose(new Pose3d(), 1);
				for (var pos : positions) {
					// A Create fan disconnected from its shaft has no live AirCurrent.
					var blocks = rig.sable$blockGetter();
					var outlet = FanAirflow.freeJet(blocks.getBlockState(pos));
					if (outlet == null) continue;
					add(world, plots, body, pos, pose, rotatingOutlet(blocks, pos, outlet));
					if (--budget == 0) break;
				}
			}
		}
	}

	private static List<BlockPos> findFans(ServerSubLevel body) {
		List<BlockPos> result = new ArrayList<>();
		for (var holder : body.getPlot().getLoadedChunks()) {
			var chunk = holder.getChunk();
			if (chunk == null) continue;
			for (var entity : chunk.getBlockEntities().values()) {
				if (FanAirflow.isFanEntity(entity)) result.add(entity.getBlockPos());
			}
		}
		return List.copyOf(result);
	}

	private static List<BlockPos> findRotating(KinematicContraption rig) {
		var b = new BoundingBox3i();
		rig.sable$getLocalBounds(b);
		long volume = (1L + b.maxX - b.minX) * (1L + b.maxY - b.minY) * (1L + b.maxZ - b.minZ);
		if (volume <= 0 || volume > MAX_RIG_VOLUME) return List.of();
		List<BlockPos> result = new ArrayList<>();
		var blocks = rig.sable$blockGetter();
		for (var pos : BlockPos.betweenClosed(b.minX, b.minY, b.minZ, b.maxX, b.maxY, b.maxZ)) {
			if (AeroBlockBehaviors.isFan(blocks.getBlockState(pos))) result.add(pos.immutable());
		}
		return List.copyOf(result);
	}

	// Blocks assembled onto the same bearing have also left the plot.
	private static FanAirflow.Outlet rotatingOutlet(BlockGetter blocks, BlockPos pos, FanAirflow.Outlet outlet) {
		var cursor = pos.mutable();
		for (int step = 1; step <= AeroServerRuntime.DUCT_JET_RANGE; step++) {
			cursor.move(outlet.facing());
			var state = blocks.getBlockState(cursor);
			if (!state.isAir() && state.isCollisionShapeFullBlock(blocks, cursor)) {
				return new FanAirflow.Outlet(outlet.facing(), outlet.speed(), step - 1, false);
			}
		}
		return outlet;
	}

	private void add(ServerLevel world, ServerSubLevelContainer plots, ServerSubLevel body, BlockPos pos,
					 Pose3d bearing, FanAirflow.Outlet outlet) {
		Vec3 center = Vec3.atCenterOf(pos);
		var direction = outlet.facing();
		Vec3 facing = new Vec3(direction.getStepX(), direction.getStepY(), direction.getStepZ());
		if (bearing != null) {
			center = bearing.transformPosition(center);
			facing = bearing.transformNormal(facing);
		}
		Vec3 origin = body.logicalPose().transformPosition(center);
		Vec3 axis = body.logicalPose().transformNormal(facing).normalize();
		if (!Double.isFinite(origin.lengthSqr()) || !(axis.lengthSqr() > 0.99)) return;
		double range = Math.min(AeroServerRuntime.DUCT_JET_RANGE, outlet.range() + 0.5);
		// Create has already clipped its current inside the plot. An A4MC nozzle needs both checks.
		if (!outlet.create()) range = clip(world, plots, center, facing, range);
		if (range <= 0.5) return;
		range = clip(world, null, origin, axis, range);
		if (range <= 0.5) return;
		Jet jet = new Jet(body.getUniqueId(), origin, axis, outlet, range);
		var box = new AABB(origin, origin.add(axis.scale(range))).inflate(1);
		for (int x = section(box.minX); x <= section(box.maxX); x++)
			for (int y = section(box.minY); y <= section(box.maxY); y++)
				for (int z = section(box.minZ); z <= section(box.maxZ); z++)
					sections.computeIfAbsent(SectionPos.asLong(x, y, z), ignored -> new ArrayList<>()).add(jet);
		count++;
	}

	private static int section(double value) {
		return (int) Math.floor(value) >> 4;
	}

	/** Empty plot space is air. An unloaded world chunk is the end of the jet. */
	private static double clip(ServerLevel world, ServerSubLevelContainer plots, Vec3 origin, Vec3 axis, double range) {
		Vec3 start = origin.add(axis.scale(0.5001));
		Vec3 end = origin.add(axis.scale(range));
		return BlockGetter.traverseBlocks(start, end, range, (limit, pos) -> {
			var chunk = plots != null ? plots.getChunk(new ChunkPos(pos))
					: world.getChunkSource().getChunkNow(pos.getX() >> 4, pos.getZ() >> 4);
			if (chunk == null && plots != null) return null;
			if (chunk != null) {
				var state = chunk.getBlockState(pos);
				if (state.isAir() || (state.getFluidState().isEmpty() && !state.isCollisionShapeFullBlock(world, pos))) return null;
			}
			return new AABB(pos).clip(origin, end).map(origin::distanceTo).orElse(0.0);
		}, limit -> limit);
	}

	FanAirflow.Measurement at(double x, double y, double z, UUID exclude) {
		if (count == 0) return FanAirflow.Measurement.STILL;
		var nearby = sections.get(SectionPos.asLong(section(x), section(y), section(z)));
		if (nearby == null) return FanAirflow.Measurement.STILL;
		Vec3 velocity = Vec3.ZERO;
		boolean push = false, pull = false;
		for (Jet jet : nearby) {
			if (jet.owner.equals(exclude)) continue;
			double dx = x - jet.origin.x, dy = y - jet.origin.y, dz = z - jet.origin.z;
			double along = dx * jet.axis.x + dy * jet.axis.y + dz * jet.axis.z;
			if (along < 0.5 || along > jet.reach) continue;
			// A one-block outlet sweeps continuously across adjacent sail cells as the bearing turns.
			double radius2 = dx*dx + dy*dy + dz*dz - along*along;
			if (radius2 >= 1) continue;
			double speed = jet.outlet.speedAt(along) * (1 - Math.sqrt(Math.max(0, radius2)));
			velocity = velocity.add(jet.axis.scale(speed));
			push |= jet.outlet.create() && speed > 0;
			pull |= speed < 0;
		}
		if (velocity == Vec3.ZERO) return FanAirflow.Measurement.STILL;
		return FanAirflow.Measurement.external(velocity, push, pull);
	}
}
