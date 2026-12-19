package com.aerodynamics4mc.compat.createaeronautics;

import com.aerodynamics4mc.runtime.MovingAir;
import dev.ryanhcode.sable.Sable;
import dev.ryanhcode.sable.sublevel.ServerSubLevel;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.level.Level;
import net.minecraft.world.phys.Vec3;
import org.joml.Vector3d;

final class ShipInstruments {
	private ShipInstruments() {}

	static MovingAir.Frame locate(Level world, Vec3 point, Entity rider) {
		// Blocks and some interactions are already expressed in the plot. A standing player's
		// eye is generally in world space. In either case Sable needs a plot point for omega x r.
		var body = Sable.HELPER.getContaining(world, point);
		boolean onPlot = body != null;
		if (!onPlot && rider != null) body = Sable.HELPER.getTrackingOrVehicleSubLevel(rider);
		if (body == null || body.isRemoved()) return null;
		var pose = body.logicalPose();
		Vec3 local = onPlot ? point : pose.transformPositionInverse(point);
		Vec3 position = onPlot ? pose.transformPosition(local) : point;
		Vec3 velocity = Sable.HELPER.getVelocity(world, body, local);
		Vec3 linear = velocity;
		if (body instanceof ServerSubLevel ship) {
			var v = ship.latestLinearVelocity;
			linear = new Vec3(v.x, v.y, v.z);
		}
		return new MovingAir.Frame(body.getUniqueId(), position, velocity, air -> {
			var v = new Vector3d(air.x, air.y, air.z);
			pose.transformNormalInverse(v, v);
			return new Vec3(v.x, v.y, v.z);
		}, linear);
	}
}
