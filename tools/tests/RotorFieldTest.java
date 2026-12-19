package com.aerodynamics4mc.windworks;

import static com.aerodynamics4mc.windworks.RotorField.*;

public final class RotorFieldTest {
    private static final Wind EAST = new Wind(1, 0, 1, false);
    private static final Wind WEST = new Wind(-1, 0, 1, false);
    private static final Hub FRONT = new Hub(-8, 95, -1);
    private static final Hub REAR = new Hub(8, 95, -1);

    public static void main(String[] args) {
        var field = new RotorField();
        field.put(FRONT, 100, 52, EAST);
        var direct = field.sample(REAR, null, 100, 52, EAST);
        check(direct.loss() > .29 && direct.loss() < .32 && direct.distance() == 16, "aligned pair");
        check(field.sample(FRONT, FRONT, 100, 52, EAST).equals(Reading.CLEAR), "self");
        check(field.sample(REAR, FRONT, 100, 52, EAST).equals(Reading.CLEAR), "relocation");
        check(field.sample(REAR, null, 100, 52, WEST).loss() == 0, "opposite wind");
        check(field.sample(REAR, null, 100, 52, new Wind(0, 0, 0, false)).loss() == 0, "calm");
        check(field.sample(REAR, null, 141, 52, EAST).loss() == 0, "expired source");
        check(field.sample(REAR, null, 100, 128, EAST).loss() < direct.loss(), "partial disk");

        float previous = direct.loss();
        for (int offset = 1; offset <= 16; offset++) {
            float side = deficit(field, 16, offset, 0);
            check(side <= previous && side == deficit(field, 16, 0, offset), "crosswind / vertical offset");
            previous = side;
        }
        check(previous == 0 && deficit(field, -16, 0, 0) == 0, "staggered or upwind");
        previous = direct.loss();
        for (int d = 17; d <= RANGE + 4; d++) {
            float next = deficit(field, d, 0, 0);
            check(next <= previous, "recovery");
            previous = next;
        }
        check(previous == 0, "range limit");
        field.put(FRONT, 100, 16, EAST);
        check(deficit(field, 16, 0, 0) < direct.loss(), "smaller rotor replaces previous source");
        field.put(FRONT, 100, 52, WEST);
        check(deficit(field, 16, 0, 0) == 0, "changed direction");
        field.remove(FRONT);
        check(field.sample(FRONT, null, 100, 52, EAST).equals(Reading.CLEAR), "removed");

        var sea = new Wind(.5, -1, 1, false);
        field.put(new Hub(-7, 74, 71), 100, 52, sea);
        check(field.sample(new Hub(0, 74, 55), null, 100, 52, sea).loss() > .24, "oblique sea breeze");
        check(field.sample(new Hub(19, 74, 55), null, 100, 52, sea).loss() == 0, "control line");
        for (int i = 1; i <= 20; i++) field.put(new Hub(8 - i, 95, -1), 100, 52, EAST);
        check(deficit(field, 16, 0, 0) == .60f, "bounded overlap");
        System.out.println("ROTOR_FIELD_PASS alignment, oblique wind, recovery, spacing, overlap and expiry");
    }

    private static float deficit(RotorField field, int x, int y, int z) {
        return field.sample(new Hub(FRONT.x() + x, FRONT.y() + y, FRONT.z() + z), null, 100, 52, EAST).loss();
    }

    private static void check(boolean ok, String reason) {
        if (!ok) throw new AssertionError(reason);
    }
}
