package com.aerodynamics4mc.runtime;

import com.aerodynamics4mc.content.ItemAir;
import net.minecraft.core.BlockPos;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.entity.item.ItemEntity;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.phys.Vec3;

/** Exercise real drop ticks with the same wind field as the pressure-line fixture. */
public final class FeatherRuntimeTest {
    private static void check(boolean value, String message) {
        if (!value) throw new AssertionError(message);
    }

    public static void run(ServerLevel world) {
        var origin = WindTunnelRuntimeTest.fixture(world, 8, 286, 7);
        var grid = WindLineRuntimeTest.grid();
        var old = AeroServerRuntime.mesoscaleMetGrids.put(world.dimension(), grid);
        try {
            WindLineRuntimeTest.wind(world, origin, grid, 2);
            for (int x = 0; x <= 4; x++) for (int z = -6; z <= 6; z++) {
                world.setBlockAndUpdate(origin.offset(x, -1, z), Blocks.STONE.defaultBlockState());
            }
            var feather = drop(world, origin, Items.FEATHER);
            var paper = drop(world, origin, Items.PAPER);
            var ingot = drop(world, origin, Items.COPPER_INGOT);
            var fixed = drop(world, origin, Items.FEATHER);
            fixed.setNoGravity(true);
            double start = feather.getZ();
            for (int tick = 0; tick < 60; tick++) {
                feather.tick();
                paper.tick();
                ingot.tick();
                fixed.tick();
                if (tick == 10) {
                    check(!feather.hasImpulse && feather.getZ() > start + .4, "wind should not force a sync");
                    check(feather.getY() > paper.getY() + 1, "missing slow fall");
                }
            }
            double travel = feather.getZ() - start;
            check(feather.onGround() && travel > 2 && travel < 5, "open drift " + travel);
            check(paper.getZ() == start && ingot.getZ() == start && fixed.getZ() == start, "other items drifted");
            for (var item : new ItemEntity[] {feather, paper, ingot, fixed}) {
                check(((ItemAir.Carrier) item).a4mc$air() == null, "idle drop kept active state");
            }

            var thrown = drop(world, origin, Items.FEATHER);
            thrown.setPos(thrown.getX(), origin.getY() + 1.32, start);
            double fromX = thrown.getX();
            thrown.setDeltaMovement(.3, .1, 0);
            for (int i = 0; i < 35; i++) thrown.tick();
            check(thrown.getX() - fromX > 1.6 && thrown.getZ() - start > .8 && thrown.onGround(),
                    "sideways throw must clear the player and then turn " + thrown.position());

            WindLineRuntimeTest.wind(world, origin, grid, -2);
            var reversed = drop(world, origin, Items.FEATHER);
            for (int i = 0; i < 60; i++) {
                feather.tick();
                reversed.tick();
            }
            check(Math.abs(feather.getZ() - start - travel) < .005, "grounded feather relaunched");
            check(reversed.getZ() < start - 2, "wind reversal did not reverse drift");
            var cliff = drop(world, origin.above(12), Items.FEATHER);
            for (int i = 0; i < 100; i++) cliff.tick();
            check(!cliff.onGround() && start - cliff.getZ() < 5
                    && cliff.getDeltaMovement().horizontalDistance() < .001, "unbounded carry");

            for (int x = -2; x <= 2; x++) for (int y = 0; y <= 4; y++) {
                world.setBlockAndUpdate(origin.offset(x, y, 1), Blocks.STONE.defaultBlockState());
            }
            var sheltered = drop(world, origin, Items.FEATHER);
            for (int i = 0; i < 60; i++) sheltered.tick();
            check(sheltered.onGround() && sheltered.getZ() == start, "wind leaked through wall");
            var wet = drop(world, origin, Items.FEATHER);
            wet.setPos(wet.getX(), origin.getY() + .1, wet.getZ());
            world.setBlockAndUpdate(origin, Blocks.WATER.defaultBlockState());
            try {
                wet.tick();
                wet.tick();
                check(wet.isInWater() && ((ItemAir.Carrier) wet).a4mc$air() == null,
                        "water did not take over feather movement");
            } finally {
                world.removeBlock(origin, false);
            }
            checkCorrection(drop(world, origin, Items.FEATHER));
            System.out.println("Feather drift open=" + travel + " sheltered=" + (sheltered.getZ() - start));
        } finally {
            if (old == null) AeroServerRuntime.mesoscaleMetGrids.remove(world.dimension());
            else AeroServerRuntime.mesoscaleMetGrids.put(world.dimension(), old);
            grid.close();
        }
    }

    private static ItemEntity drop(ServerLevel world, BlockPos origin, Item kind) {
        return new ItemEntity(world, origin.getX() + .5, origin.getY() + 2.6, origin.getZ() + .5,
                new ItemStack(kind), 0, 0, 0);
    }

    private static void checkCorrection(ItemEntity item) {
        item.tick();
        var air = ((ItemAir.Carrier) item).a4mc$air();
        air.afterMove(item);
        Vec3 previous = item.position();
        Vec3 corrected = previous.add(.3, 0, 0);
        item.setPos(corrected);
        item.xOld = item.xo = corrected.x;
        item.yOld = item.yo = corrected.y;
        item.zOld = item.zo = corrected.z;
        air.afterMove(item);
        check(corrected.add(ItemAir.renderOffset(item, 0)).distanceTo(previous) < 1e-6, "visible snap");
        double first = ItemAir.renderOffset(item, 1).length();
        check(first > 0 && first < .3 && item.position().equals(corrected), "correction changed simulation");
        for (int i = 0; i < 12; i++) air.afterMove(item);
        check(ItemAir.renderOffset(item, 1).length() < .001, "correction did not converge");
        item.setPos(corrected.add(5, 0, 0));
        check(ItemAir.renderOffset(item, 0).equals(Vec3.ZERO), "teleport was blended");
    }
}
