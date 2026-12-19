package com.aerodynamics4mc.compat.createaeronautics;

/**
 * Bounded gameplay model of drag relief on a powered structure. Sable already
 * supplies propulsion and still-air drag. Only the natural wind intercepted
 * along the thrust axis can improve cruise, even when the craft outruns it.
 */
final class CruiseAssist {
	private static final double MAX_SHARE = 0.35;
	private static final double HALF_LOAD_PER_MASS = 0.18;
	private static final double CRUISE_SPEED = 0.75;
	private static final double POWER_LIMIT_SPEED = 2.0;

	private double east, south, available, load;

	void begin(double thrustX, double thrustZ, double velocityX, double velocityZ) {
		available = load = 0;
		double thrust = Math.hypot(thrustX, thrustZ);
		if (!(thrust > 1e-6) || !Double.isFinite(thrust)) return;
		east = thrustX / thrust;
		south = thrustZ / thrust;
		// Fade in after launch. Flipping the propellers to brake must not add a kick.
		double forward = velocityX * east + velocityZ * south;
		if (!(forward > 0)) return;
		double speed = Math.hypot(velocityX, velocityZ);
		available = thrust * MAX_SHARE * Math.min(1, forward / Math.max(CRUISE_SPEED, speed));
		// Bound additional power (force times forward speed) on fast vehicles.
		if (forward > POWER_LIMIT_SPEED) available *= POWER_LIMIT_SPEED / forward;
	}

	void receive(double windX, double windZ, double normalX, double normalZ, double effectiveArea) {
		if (available == 0) return;
		double tail = windX * east + windZ * south;
		if (tail <= 0) return;
		double facing = normalX * east + normalZ * south;
		double across = windX * normalX + windZ * normalZ;
		// Project both the incoming flow and the panel force. A quartering wind
		// cannot be counted as a full tailwind by turning a panel into the crosswind.
		load += effectiveArea * Math.max(0, Math.min(tail * facing * facing, across * facing));
	}

	double force(double mass) {
		if (!(mass > 0 && load > 0) || !Double.isFinite(load)) return 0;
		return available * (load / (load + mass * HALF_LOAD_PER_MASS));
	}

	double east() { return east; }
	double south() { return south; }

	// Levitite transitions to a much lower-drag regime. Keep the extra thrust
	// below that transition, without limiting native speed or ordinary wind pressure.
	static double floatingResponse(double speed) {
		return fade(speed, 1.8, 2.5);
	}

	static double speedResponse(double speed) {
		return fade(speed, 6, 14);
	}

	private static double fade(double speed, double start, double end) {
		double t = Math.min(1, Math.max(0, (end - speed) / (end - start)));
		return t * t * (3 - 2 * t);
	}
}
