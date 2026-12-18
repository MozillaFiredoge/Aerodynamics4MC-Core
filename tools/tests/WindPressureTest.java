package com.aerodynamics4mc.block;

public final class WindPressureTest {
    private static void check(boolean ok) {
        if (!ok) throw new AssertionError("Wind pressure regression");
    }

    public static void main(String[] args) {
        double head = WindPressure.port(2) - WindPressure.port(-2);
        double bare = WindPressure.speed(head, 7, 0);
        double lined = WindPressure.speed(head, 7, 14);
        check(WindPressure.speed(0, 7, 14) == 0 && WindPressure.port(0) == 0);
        check(bare > 0 && bare < lined && lined < 2);
        check(WindPressure.speed(head, 12, 14) < lined);
        check(WindPressure.speed(-head, 7, 14) == -lined);
        check(WindPressure.speed(head - WindPressure.fan(4), 7, 14) < 0);
        check(WindPressure.signal(0.34) == 0 && WindPressure.signal(0.35) == 7);
        check(WindPressure.signal(1.24) == 7 && WindPressure.signal(1.25) == 15);
        System.out.println("WIND_PRESSURE_PASS calm, reversal, lining, length, powered backup, thresholds");
    }
}
