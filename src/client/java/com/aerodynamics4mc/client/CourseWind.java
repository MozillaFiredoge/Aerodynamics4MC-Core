package com.aerodynamics4mc.client;

/** Conditions on a straight track through the currently displayed wind layer. */
record CourseWind(String advice, double minimum, boolean caution) {
    @FunctionalInterface
    interface Field {
        double at(int x, int z);
    }

    static CourseWind read(int x, int z, int toX, int toZ, Field east, Field south) {
        int dx = toX-x, dz = toZ-z;
        int steps = 4*Math.max(Math.abs(dx),Math.abs(dz));
        if (steps == 0) throw new IllegalArgumentException("A route needs two distinct points");
        double distance = Math.hypot(dx,dz);
        double minimum = Double.POSITIVE_INFINITY;
        boolean head = false;
        double along = 0, strength = 0;
        for (int i=0; i<=steps; i++) {
            double px=x+dx*(i/(double)steps), pz=z+dz*(i/(double)steps);
            double u = sample(east,px,pz), v = sample(south,px,pz);
            double speed = Math.hypot(u,v), forward = (dx*u+dz*v)/distance;
            minimum = Math.min(minimum,speed);
            if (speed>=.2 && forward < -.5*speed) head = true;
            along += forward;
            strength += speed;
        }
        if (minimum < .5) return new CourseWind("paddle",minimum,true);
        if (head) return new CourseWind("head",minimum,true);
        return new CourseWind(along>.5*strength ? "tail" : "beam",minimum,false);
    }

    private static double sample(Field field, double x, double z) {
        int x0=(int)Math.floor(x), z0=(int)Math.floor(z);
        int x1=(int)Math.ceil(x), z1=(int)Math.ceil(z);
        double a=field.at(x0,z0), b=field.at(x1,z0);
        double c=field.at(x0,z1), d=field.at(x1,z1);
        return (a+(b-a)*(x-x0))*(1-(z-z0)) + (c+(d-c)*(x-x0))*(z-z0);
    }
}
