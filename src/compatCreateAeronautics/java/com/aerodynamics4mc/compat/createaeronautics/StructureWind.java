package com.aerodynamics4mc.compat.createaeronautics;

import com.aerodynamics4mc.runtime.AeroBlockBehaviors;
import com.aerodynamics4mc.runtime.AeroServerRuntime;
import com.aerodynamics4mc.runtime.FanAirflow;
import dev.ryanhcode.sable.api.block.propeller.BlockEntitySubLevelPropellerActor;
import dev.ryanhcode.sable.api.physics.force.ForceTotal;
import dev.ryanhcode.sable.api.sublevel.ServerSubLevelContainer;
import dev.ryanhcode.sable.api.sublevel.SubLevelContainer;
import dev.ryanhcode.sable.companion.math.Pose3d;
import dev.ryanhcode.sable.sublevel.ServerSubLevel;
import dev.ryanhcode.sable.sublevel.system.SubLevelPhysicsSystem;
import net.minecraft.core.BlockPos;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.phys.Vec3;
import net.neoforged.neoforge.common.ModConfigSpec;
import org.joml.Vector3d;

import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import java.util.WeakHashMap;

/** Adds only the change due to moving air. Sable retains lift, propulsion, drag and networking. */
public final class StructureWind implements AeroBlockBehaviors.Provider {
	public static final StructureWind INSTANCE = new StructureWind();
	public static final ModConfigSpec CONFIG;
	private static final ModConfigSpec.BooleanValue ENABLED;
	static {
		var builder = new ModConfigSpec.Builder();
		ENABLED = builder.comment("Apply horizontal weather and fan currents to Sable structures.")
				.define("structureWind", true);
		CONFIG = builder.build();
	}

	private static final int BODIES_PER_TICK = 4;
	private static final int MAX_MOVING_SURFACES = 64;
	private static final int MAX_ACTORS = 128;
	private static final double MAX_ACCELERATION = 3.0;
	private final Map<ServerLevel, Fleet> fleets = new WeakHashMap<>();

	private record Air(Vec3 weather, Vec3 jet) {}

	private static final class Fleet {
		final ShipJets jets = new ShipJets();
		final Map<ServerSubLevel, Hull> hulls = new WeakHashMap<>();
		long tick = Long.MIN_VALUE;
		int cursor;
	}

	private static final class Hull {
		final CruiseAssist cruise = new CruiseAssist();
		final ForceTotal impulses = new ForceTotal();
		final Vector3d force = new Vector3d();
		final Vector3d impulse = new Vector3d();
		boolean applied;
		List<WindSurfaces.Face> faces;
		long sampleTick;
	}

	private StructureWind() {}

	void setEnabled(boolean value) {
		ENABLED.set(value);
		ENABLED.save();
		fleets.clear();
	}

	String status(ServerLevel world) {
		Fleet fleet = fleets.get(world);
		int sampled = 0, movingAir = 0;
		if (fleet != null) {
			for (Hull hull : fleet.hulls.values()) {
				if (hull.sampleTick != fleet.tick) continue;
				sampled++;
				if (hull.force.lengthSquared() > 0) movingAir++;
			}
		}
		return "Structure wind=" + ENABLED.get() + " sampled=" + sampled + " receivingWind=" + movingAir
				+ " mobileFans=" + (fleet == null ? 0 : fleet.jets.size());
	}

	FanAirflow.Measurement jetsAt(ServerLevel world, Vec3 point, UUID exclude) {
		Fleet fleet = fleets.get(world);
		if (fleet == null || !ENABLED.get()) return FanAirflow.Measurement.STILL;
		return fleet.jets.at(point.x, point.y, point.z, exclude);
	}

	@Override
	public void onBlockChanged(ServerLevel world, BlockPos pos, BlockState previous, BlockState state) {
		Fleet fleet = fleets.get(world);
		if (fleet == null) return;
		var container = SubLevelContainer.getContainer(world);
		if (container == null) return;
		var plot = container.getPlot(pos.getX() >> 4, pos.getZ() >> 4);
		if (plot != null && plot.getSubLevel() instanceof ServerSubLevel body) {
			fleet.hulls.remove(body);
			if (previous.getBlock() != state.getBlock()) fleet.jets.invalidate(body);
		}
	}

	public void tick(SubLevelPhysicsSystem physics, double seconds) {
		if (!(seconds > 0) || !Double.isFinite(seconds) || !ENABLED.get()) return;
		ServerLevel world = physics.getLevel();
		ServerSubLevelContainer plots = SubLevelContainer.getContainer(world);
		if (plots == null || plots.getAllSubLevels().isEmpty()) {
			fleets.remove(world);
			return;
		}
		Fleet fleet = fleets.computeIfAbsent(world, ignored -> new Fleet());
		List<ServerSubLevel> bodies = plots.getAllSubLevels();
		long now = world.getGameTime();
		boolean firstStep = fleet.tick != now;
		fleet.tick = now;
		int count = bodies.size();
		int budget = Math.min(count, BODIES_PER_TICK);
		int start = fleet.cursor % count;
		if (firstStep) {
			fleet.cursor = (start + budget) % count;
			fleet.jets.rebuild(world, plots);
		}
		for (int i = 0; i < count; i++) {
			ServerSubLevel body = bodies.get((start+i) % count);
			if (body.isRemoved() || body.getMassTracker() == null || body.getMassTracker().isInvalid()) continue;
			Hull hull = fleet.hulls.get(body);
			if (firstStep && i < budget) {
				if (hull == null) {
					hull = new Hull();
					hull.faces = WindSurfaces.build(world, plots, body.getPlot().getBoundingBox(),
								body.getFloatingBlockController().needsTicking());
					fleet.hulls.put(body, hull);
				}
				hull.sampleTick = now;
				sample(world, body, hull, fleet.jets, physics.getPhysicsHandle(body).getLinearVelocity(new Vector3d()));
			}
			// Integrate over every physics substep, even on ticks allotted to other boats.
			if (hull == null || now - hull.sampleTick > (count-1)/BODIES_PER_TICK) continue;
			boolean active = hull.force.lengthSquared() > 1.0e-12;
			if (!active && !hull.applied) continue;
			// Submit one zero impulse on transition to calm to reset Sable's wake-up history.
			hull.applied = active;
			Vector3d impulse = hull.impulse.set(hull.force).mul(seconds);
			body.logicalPose().transformNormalInverse(impulse, impulse);
			hull.impulses.applyLinearImpulse(impulse);
			physics.getPhysicsHandle(body).applyForcesAndReset(hull.impulses);
		}
	}

	private static void sample(ServerLevel world, ServerSubLevel body, Hull hull, ShipJets jets, Vector3d velocity) {
		var pose = body.logicalPose();
		Vector3d force = hull.force.zero();
		// Leave fast vehicles to their own flight controls. No extra lift, torque or still-air drag.
		double speed = Math.hypot(velocity.x, velocity.z);
		double response = CruiseAssist.speedResponse(speed);
		if (response <= 0) return;
		boolean floating = body.getFloatingBlockController().needsTicking();
		Map<BlockPos, Air> samples = new HashMap<>();
		Vector3d normal = new Vector3d();
		Vector3d center = new Vector3d();
		double cruiseResponse = floating ? CruiseAssist.floatingResponse(speed) : 1;
		if (cruiseResponse > 0) sampleThrust(body, hull.cruise, velocity);
		else hull.cruise.begin(0, 0, 0, 0);
		for (var face : hull.faces) {
			normal.zero().setComponent(face.axis(), 1.0);
			pose.transformNormal(normal, normal);
			if (Math.abs(normal.y) > 0.9999) continue;
			BlockPos p = face.center();
			center.set(p.getX()+0.5, p.getY()+0.5, p.getZ()+0.5);
			pose.transformPosition(center, center);
			contribute(world, samples, jets, body.getUniqueId(), velocity, hull, center, normal, face.side(), face.area(), face.response(), floating);
		}

		// Once a bearing assembles, its sails leave the plot blocks. Sable exposes the
		// remaining lift providers in contraption space, with the bearing angle already applied.
		int budget = MAX_MOVING_SURFACES;
		Pose3d rigPose = null;
		for (var rig : body.getPlot().getContraptions()) {
			if (budget <= 0) break;
			if (!rig.sable$isValid() || rig.sable$liftProviders().isEmpty()) continue;
			if (rigPose == null) rigPose = new Pose3d();
			rig.sable$getLocalPose(rigPose, 1.0);
			for (var panel : rig.sable$liftProviders().values()) {
				if (budget-- <= 0) break;
				double drag = WindSurfaces.sailResponse(panel.state());
				if (drag <= 0) continue;
				normal.set(panel.dir().x, panel.dir().y, panel.dir().z);
				rigPose.transformNormal(normal, normal);
				pose.transformNormal(normal, normal);
				if (Math.abs(normal.y) > 0.9999) continue;
				BlockPos p = panel.pos();
				center.set(p.getX()+0.5, p.getY()+0.5, p.getZ()+0.5);
				rigPose.transformPosition(center, center);
				pose.transformPosition(center, center);
				contribute(world, samples, jets, body.getUniqueId(), velocity, hull, center, normal, 0, 1, drag, floating);
			}
		}
		double mass = body.getMassTracker().getMass();
		double assist = hull.cruise.force(mass) * cruiseResponse;
		force.add(assist * hull.cruise.east(), 0, assist * hull.cruise.south());
		force.y = 0;
		force.mul(response);
		double cap = mass * MAX_ACCELERATION;
		if (!force.isFinite()) force.zero();
		else if (force.lengthSquared() > cap*cap) force.normalize(cap);
	}

	// Read the same signed thrust as Sable, once per sample. Ignore partial
	// totals on very complex builds so opposing propellers always cancel.
	private static void sampleThrust(ServerSubLevel body, CruiseAssist cruise, Vector3d velocity) {
		Vector3d thrust = new Vector3d();
		int budget = MAX_ACTORS;
		for (var actor : body.getPlot().getBlockEntityActors()) {
			if (--budget < 0) {
				thrust.zero();
				break;
			}
			if (!(actor instanceof BlockEntitySubLevelPropellerActor motor)) continue;
			var propeller = motor.getPropeller();
			if (!propeller.isActive()) continue;
			var axis = propeller.getBlockDirection();
			double power = propeller.getScaledThrust();
			thrust.add(axis.getStepX() * power, axis.getStepY() * power, axis.getStepZ() * power);
		}
		body.logicalPose().transformNormal(thrust, thrust);
		cruise.begin(thrust.x, thrust.z, velocity.x, velocity.z);
	}

	private static void contribute(ServerLevel world, Map<BlockPos, Air> samples, ShipJets jets, UUID owner, Vector3d velocity,
								   Hull hull, Vector3d center, Vector3d normal, int side, double area, double response, boolean floating) {
		BlockPos pos = BlockPos.containing(center.x, center.y, center.z);
		if (world.isOutsideBuildHeight(pos)) return;
		var chunk = world.getChunkSource().getChunkNow(pos.getX() >> 4, pos.getZ() >> 4);
		if (chunk == null) return;
		// Sample only the portion above the waterline, including a low floating wooden hull.
		double exposed = 1;
		double height = center.y - pos.getY();
		if (!chunk.getFluidState(pos).isEmpty()) {
			if (height <= 0.5 || !chunk.getFluidState(pos.above()).isEmpty()) return;
			exposed = height - 0.5;
			pos = pos.above();
		} else if (height < 0.5 && !chunk.getFluidState(pos.below()).isEmpty()) {
			exposed = 0.5 + height;
		}
		Air air = samples.computeIfAbsent(pos, key -> airAt(world, key));
		// A single axial fan covers one block even when a large face stands for many blocks.
		Vec3 moving = jets.at(center.x, center.y, center.z, owner).velocity();
		double east = air.weather.x + (air.jet.x + moving.x) / area;
		double south = air.weather.z + (air.jet.z + moving.z) / area;
		double speed2 = east*east + south*south;
		if (speed2 < 0.05*0.05) return;
		double through = normal.x*east + normal.z*south;
		if (side*through < 0) return;
		double remaining;
		if (floating) {
			// Levitite already damps motion. Resolve wind on each face so that outrunning
			// a quartering tailwind never switches off the pressure on the craft's side.
			if (Math.abs(through) < 1e-8) return;
			double travel = velocity.x * normal.x + velocity.z * normal.z;
			remaining = Math.clamp(1 - travel / through, 0, 1);
			// Represent partial relief of the native drag in a following wind. Keep
			// fan jets bounded by their own speed and leave still-air flight unchanged.
			double weather = air.weather.x * normal.x + air.weather.z * normal.z;
			double fraction = Math.clamp(weather / through, 0, 1);
			remaining = Math.max(remaining, 0.35 * fraction) * (1 + 0.65 * fraction);
		} else {
			remaining = Math.clamp(1 - (velocity.x*east + velocity.z*south)/speed2, 0, 1);
		}
		double effectiveArea = response * area * exposed;
		hull.force.fma(through * remaining * effectiveArea, normal);
		// A low-response hull catches some wind, but cloth is much more efficient
		// at turning the intercepted flow into useful cruise thrust.
		double catchArea = effectiveArea * Math.min(1, response);
		hull.cruise.receive(air.weather.x, air.weather.z, normal.x, normal.z, catchArea);
	}

	private static Air airAt(ServerLevel world, BlockPos pos) {
		var wind = AeroServerRuntime.sampleExposedWind(world, pos);
		// World coordinates deliberately exclude onboard fans stored in the plot.
		return new Air(new Vec3(wind.meanX(), 0, wind.meanZ()), FanAirflow.measureFixed(world, pos).velocity());
	}
}
