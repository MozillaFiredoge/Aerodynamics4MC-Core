package com.aerodynamics4mc.client;

public final class CourseWindTest {
    private static void expect(String name, CourseWind value) {
        if (!name.equals(value.advice())) throw new AssertionError(value);
    }

    public static void main(String[] args) {
        // Seed 5, day 2 at 9024: a good northbound departure, a lull ahead.
        var weak = CourseWind.read(0,1,0,0,(x,z)->z==1?.1713:.0486,(x,z)->z==1?-.7877:-.0824);
        expect("paddle",weak);
        if (!weak.caution() || weak.minimum()>.1) throw new AssertionError("Missed river lull");
        expect("tail",CourseWind.read(0,0,8,0,(x,z)->1,(x,z)->0));
        expect("head",CourseWind.read(8,0,0,0,(x,z)->1,(x,z)->0));
        expect("beam",CourseWind.read(0,2,0,0,(x,z)->1,(x,z)->0));
        expect("paddle",CourseWind.read(0,0,1,1,(x,z)->x==0?1:-1,(x,z)->0));
        expect("head",CourseWind.read(0,0,3,0,(x,z)->x==1?-2:2,(x,z)->1));
        System.out.println("COURSE_PASS wind along track, reversed route, calm between opposing cells");
    }
}
