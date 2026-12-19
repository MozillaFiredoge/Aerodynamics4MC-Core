package com.aerodynamics4mc.block;

/** A horizontal ground track and the natural wind component along it, both in m/s. */
record FlightWind(double speed, double along, boolean preview, Advice advice) {
    enum Advice { OPEN, TRIM, STOW, FAST }

    static FlightWind measure(double vx, double vz, double windX, double windZ, double bowX, double bowZ) {
        double speed = Math.hypot(vx, vz);
        double wind = Math.hypot(windX, windZ);
        if (!Double.isFinite(speed) || !Double.isFinite(wind)) return null;

        // At rest, predict a forward departure. Once moving, backing up reverses the track.
        boolean preview = speed < .2;
        double x = preview ? bowX : vx;
        double z = preview ? bowZ : vz;
        double length = preview ? Math.hypot(x, z) : speed;
        if (!Double.isFinite(length) || length < .01) return null;
        double along = windX * (x / length) + windZ * (z / length);

        Advice advice;
        if (speed >= 14) advice = Advice.FAST; // StructureWind fades out completely here.
        else if (wind < .1) advice = Advice.STOW;
        else if (Math.abs(along) < wind * .5) advice = Advice.TRIM;
        else advice = along > 0 ? Advice.OPEN : Advice.STOW;
        return new FlightWind(speed, along, preview, advice);
    }
}
