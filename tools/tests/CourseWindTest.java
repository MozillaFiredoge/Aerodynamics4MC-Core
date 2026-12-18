package com.aerodynamics4mc.client;

public final class CourseWindTest {
    private static void expect(String out, String back, String lull, CourseWind wind) {
        if (!out.equals(wind.outward()) || !back.equals(wind.returning()) || !lull.equals(wind.lullLocation())) {
            throw new AssertionError(wind.outward() + " / " + wind.returning() + " / " + wind.lullLocation());
        }
    }

    public static void main(String[] args) {
        // Seed 5, day 2 at 9024: a good northbound departure, a lull ahead.
        var weak = CourseWind.read(0,1,0,0,(x,z)->z==1?.1713:.0486,(x,z)->z==1?-.7877:-.0824);
        expect("tail","head","end",weak);
        if (!weak.hasLull() || weak.minimum()>.1 || weak.weakAt(0) || !weak.weakAt(1)) {
            throw new AssertionError("Missed river lull");
        }
        expect("tail","head","none",CourseWind.read(0,0,8,0,(x,z)->1,(x,z)->0));
        expect("head","tail","none",CourseWind.read(8,0,0,0,(x,z)->1,(x,z)->0));
        expect("beam","beam","none",CourseWind.read(0,2,0,0,(x,z)->.5,(x,z)->0));
        var opposed = CourseWind.read(0,0,1,1,(x,z)->x==0?1:-1,(x,z)->0);
        expect("close","close","middle",opposed);
        // The return can still be sailed straight into quartering wind.
        expect("tail","close","none",CourseWind.read(0,0,1,0,(x,z)->1,(x,z)->1));
        expect("head","tail","none",CourseWind.read(1,0,0,0,(x,z)->1,(x,z)->.6));
        expect("close","tail","none",CourseWind.read(1,0,0,0,(x,z)->1,(x,z)->.65));
        if (!opposed.weakAt(.5) || opposed.weakAt(0) || opposed.weakAt(1)) throw new AssertionError("Wrong gap");
        expect("head","head","none",CourseWind.read(0,0,3,0,(x,z)->x==1?-2:2,(x,z)->1));
        expect("paddle","paddle","all",CourseWind.read(0,0,1,0,(x,z)->.499,(x,z)->0));
        expect("tail","head","several",CourseWind.read(-2,0,2,0,(x,z)->Math.abs(x)==1?0:1,(x,z)->0));
        expect("tail","head","most",CourseWind.read(0,0,3,0,(x,z)->x==0?1:0,(x,z)->0));

        CourseWind.Field east = (x,z) -> x < 1 ? 1 : .12;
        CourseWind.Field south = (x,z) -> 0;
        var there = CourseWind.read(-2,-1,1,0,east,south);
        var home = CourseWind.read(1,0,-2,-1,east,south);
        expect("tail","head","end",there);
        expect("head","tail","start",home);
        for (int i=0; i<=12; ++i) {
            if (there.weakAt(i/12.0) != home.weakAt((12-i)/12.0)) throw new AssertionError("Moved lull");
        }
        try {
            CourseWind.read(3,5,3,5,east,south);
            throw new AssertionError("Zero length course");
        } catch (IllegalArgumentException expected) {}
        System.out.println("COURSE_PASS paired headings, reverse geometry, calm, gaps and weak sections");
    }
}
