package com.aerodynamics4mc.runtime;

import com.aerodynamics4mc.block.FanBlock;
import com.mojang.authlib.GameProfile;
import com.google.gson.JsonObject;
import com.mojang.serialization.JsonOps;
import java.util.UUID;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.network.chat.Component;
import net.minecraft.network.chat.contents.TranslatableContents;
import net.minecraft.server.level.ClientInformation;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.entity.item.ItemEntity;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.entity.BlockEntity;
import net.minecraft.world.level.block.entity.BlockEntityType;
import net.minecraft.world.level.block.entity.HopperBlockEntity;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.block.state.properties.BlockStateProperties;
import net.minecraft.world.phys.BlockHitResult;
import net.minecraft.world.phys.Vec3;
import net.neoforged.neoforge.common.util.FakePlayerFactory;

/** Craft, place and operate a wind tunnel through survival player interactions. */
public final class WindTunnelRuntimeTest {
    static class TestPlayer extends ServerPlayer {
        Component overlay;

        TestPlayer(ServerLevel level) {
            super(level.getServer(), level, new GameProfile(UUID.randomUUID(), "WindTester"), ClientInformation.createDefault());
            connection = FakePlayerFactory.getMinecraft(level).connection;
        }

        @Override
        public void displayClientMessage(Component message, boolean actionBar) {
            if (actionBar) overlay = message;
            super.displayClientMessage(message, actionBar);
        }
    }

    // Keep fixture entities in the spawn area even on maps whose spawn is far from (0, 0).
    static BlockPos fixture(ServerLevel world, int x, int y, int z) {
        var spawn = world.getSharedSpawnPos();
        return new BlockPos((spawn.getX() & ~15) + x, y, (spawn.getZ() & ~15) + z);
    }

    static void run(ServerLevel world, TestPlayer player, ItemStack fan, ItemStack ducts, ItemStack probe, ItemStack meter) {
        BlockPos origin = fixture(world, 8, 260, 8);
        // Put the probe on its scheduled sample tick while the server-started event holds the clock still.
        origin = origin.above(Math.floorMod(-world.getGameTime() - origin.east(4).below().asLong(), 20));
        BlockPos point = origin.east(4);
        BlockPos instrument = point.below();
        for (int x = 0; x <= 4; x++) {
            for (int z = -1; z <= 1; z++) world.setBlockAndUpdate(origin.offset(x, -2, z), Blocks.STONE.defaultBlockState());
        }
        world.setBlockAndUpdate(origin.below(), Blocks.STONE.defaultBlockState());
        player.setPos(origin.getX() + 1.5, origin.getY() - 1, origin.getZ() + 3.0);
        player.setYRot(-90);
        player.setYHeadRot(-90);
        player.setXRot(0);
        place(world, player, origin, fan.copy());
        place(world, player, instrument, probe.copy());
        require(world.getBlockState(origin).getValue(BlockStateProperties.FACING) == Direction.EAST, "fan placement direction");
        player.setShiftKeyDown(true);
        use(world, player, instrument, Direction.UP, ItemStack.EMPTY);
        player.setShiftKeyDown(false);
        require(signal(world, instrument) == 6, "open tunnel signal");
        for (int i = 1; i <= 8; i++) {
            world.setBlockAndUpdate(instrument.south(i).below(), Blocks.STONE.defaultBlockState());
            world.setBlockAndUpdate(instrument.south(i), Blocks.REDSTONE_WIRE.defaultBlockState());
        }
        var goal = world.getServer().getAdvancements().get(BuiltInRegistries.ITEM.getKey(meter.getItem()).withPath("wind_tunnel/steady_flow"));
        require(goal != null, "missing tunnel advancement");
        measure(world, player, instrument, meter, "1.70");
        require(!player.getAdvancements().getOrStartProgress(goal).isDone(), "open jet awarded goal");
        require(signal(world, instrument.south(8)) == 0, "open jet reached end of wire");
        for (int x = 1; x <= 2; x++) {
            ItemStack ring = ducts.copy();
            for (int y = -1; y <= 1; y++) {
                for (int z = -1; z <= 1; z++) {
                    if (y != 0 || z != 0) place(world, player, origin.offset(x, y, z), ring);
                }
            }
            require(ring.isEmpty(), "ring should consume one batch of eight casings");
        }
        measure(world, player, instrument, meter, "2.58");
        use(world, player, instrument, Direction.UP, ItemStack.EMPTY);
        require(signal(world, instrument) == 10 && signal(world, instrument.south(8)) > 0, "ducted jet must power eight dust");
        require(player.getAdvancements().getOrStartProgress(goal).isDone(), "missing goal after measured improvement");
        BlockPos wall = origin.offset(2, 1, 0);
        var drops = Block.getDrops(world.getBlockState(wall), world, wall, null);
        require(drops.size() == 1 && drops.getFirst().is(ducts.getItem()), "survival casing drop");
        require(player.gameMode.destroyBlock(wall), "survival removal");
        measure(world, player, instrument, meter, "2.43");
        place(world, player, wall, drops.getFirst());
        BlockPos gate = origin.east(3);
        world.setBlockAndUpdate(gate, Blocks.STONE.defaultBlockState());
        measure(world, player, instrument, meter, "0.00");
        tickBlock(world, instrument);
        require(signal(world, instrument) == 0 && signal(world, instrument.south(1)) == 0, "blocked jet left redstone powered");
        world.setBlockAndUpdate(gate, Blocks.WATER.defaultBlockState());
        measure(world, player, instrument, meter, "0.00");
        world.setBlockAndUpdate(gate, Blocks.AIR.defaultBlockState());
        use(world, player, origin, Direction.SOUTH, ItemStack.EMPTY);
        measure(world, player, instrument, meter, "0.00");
        use(world, player, origin, Direction.SOUTH, ItemStack.EMPTY);
        measure(world, player, instrument, meter, "2.58");
        require(FanAirflow.sample(world, origin.west()).speed() == 0 && FanAirflow.sample(world, point.above()).speed() == 0, "off-axis or upstream jet");
        for (Direction facing : Direction.values()) {
            BlockPos isolated = origin.above(12);
            world.setBlockAndUpdate(isolated, Block.byItem(fan.getItem()).defaultBlockState().setValue(BlockStateProperties.FACING, facing));
            var jet = FanAirflow.sample(world, isolated.relative(facing));
            require(jet.velocity().equals(new Vec3(4 * facing.getStepX(), 4 * facing.getStepY(), 4 * facing.getStepZ())), "direction " + facing);
        }
        checkBoundaries(world, fan, probe, origin.above(18));
        checkWorkshop(world, player, fan, ducts);
        System.out.println("WIND_TUNNEL_PASS: open 1.70 / ducted 2.58 / missing wall 2.43 / blocked and stopped 0.00 m/s; wire 6 -> 10 -> 0; goal earned");
    }

    private static void tickBlock(ServerLevel world, BlockPos pos) {
        tickBlock(world, pos, world.getBlockEntity(pos).getType());
    }

    private static ItemEntity drop(ServerLevel world, BlockPos pos) {
        ItemEntity item = new ItemEntity(world, pos.getX() + 0.5, pos.getY() + 0.1, pos.getZ() + 0.5,
                new ItemStack(Items.GOLD_INGOT, 3), 0, 0, 0);
        require(world.addFreshEntity(item), "could not spawn workshop cargo");
        return item;
    }

    private static void checkWorkshop(ServerLevel world, TestPlayer player, ItemStack fan, ItemStack ducts) {
        BlockPos inlet = fixture(world, 9, 240, -7);
        BlockPos junction = inlet.east(7);
        BlockPos branch = junction.north();
        BlockPos straight = inlet.east(9).below();
        BlockPos turn = junction.south(4).below();
        var east = Block.byItem(fan.getItem()).defaultBlockState().setValue(FanBlock.FACING, Direction.EAST);
        var stone = Blocks.STONE.defaultBlockState();
        for (int x = 0; x < 9; x++) world.setBlockAndUpdate(inlet.east(x).below(), stone);
        for (int z = 1; z < 4; z++) world.setBlockAndUpdate(junction.south(z).below(), stone);
        world.setBlockAndUpdate(straight, Blocks.HOPPER.defaultBlockState());
        world.setBlockAndUpdate(turn, Blocks.HOPPER.defaultBlockState());
        world.setBlockAndUpdate(inlet, east);
        world.setBlockAndUpdate(branch, east.setValue(FanBlock.FACING, Direction.SOUTH)
                .setValue(FanBlock.REDSTONE, true).setValue(FanBlock.ENABLED, false));
        player.setPos(inlet.getX() + 0.5, inlet.getY() - 1, inlet.getZ() + 2.5);
        player.setShiftKeyDown(true);
        use(world, player, inlet, Direction.SOUTH, ItemStack.EMPTY);
        player.setShiftKeyDown(false);
        require(!world.getBlockState(inlet).getValue(FanBlock.ENABLED)
                && world.getBlockState(inlet).getValue(FanBlock.REDSTONE), "redstone mode should wait for power");
        use(world, player, inlet, Direction.SOUTH, ItemStack.EMPTY);
        require(!world.getBlockState(inlet).getValue(FanBlock.ENABLED), "manual click bypassed redstone");
        world.setBlockAndUpdate(inlet.west(), Blocks.REDSTONE_BLOCK.defaultBlockState());
        require(world.getBlockState(inlet).getValue(FanBlock.ENABLED), "power failed to start fan");
        // The server-started hook holds game time at tick zero. Simulate the same two-tick fan cadence.
        ItemEntity parcel = drop(world, inlet.east());
        world.setBlockAndUpdate(inlet.east(2), stone);
        ItemEntity behind = drop(world, inlet.east(3));
        ItemEntity outside = drop(world, inlet.east().north());
        tickBlock(world, inlet);
        require(parcel.getDeltaMovement().x > 0 && behind.getDeltaMovement().lengthSqr() == 0, "fan pushed through wall");
        require(outside.getDeltaMovement().lengthSqr() == 0, "fan pulled an off-axis item");
        behind.discard();
        outside.discard();
        world.removeBlock(inlet.east(2), false);
        for (int i = 0; i < 140; i++) {
            parcel.tick();
            if (i % 2 == 1) tickBlock(world, inlet);
        }
        require(parcel.blockPosition().equals(inlet.east(6)), "unconfined parcel stopped at " + parcel.position());
        for (int x = 2; x <= 4; x++) {
            for (int y = -1; y <= 1; y++) {
                for (int z = -1; z <= 1; z++) {
                    if (y != 0 || z != 0) world.setBlockAndUpdate(inlet.offset(x, y, z), Block.byItem(ducts.getItem()).defaultBlockState());
                }
            }
        }
        for (int x = 2; x <= 4; x++) {
            var glass = x == 3 ? Blocks.CYAN_STAINED_GLASS : Blocks.GLASS;
            world.setBlockAndUpdate(inlet.east(x).south(), glass.defaultBlockState());
        }
        require(Math.abs(FanAirflow.sample(world, inlet.east(5)).speed() - 2.5) < 1e-6, "sealed viewing ports");
        world.setBlockAndUpdate(inlet.east(2).south(), Blocks.GLASS_PANE.defaultBlockState());
        require(FanAirflow.sample(world, inlet.east(5)).speed() < 2.5, "pane sealed a duct");
        world.setBlockAndUpdate(inlet.east(2).south(), Blocks.GLASS.defaultBlockState());
        for (int path = 0; path <= 1; path++) {
            if (path == 1) {
                world.setBlockAndUpdate(branch.north(), Blocks.REDSTONE_BLOCK.defaultBlockState());
                parcel = drop(world, inlet.east());
                var a = FanAirflow.transportVelocity(world, junction, inlet);
                var b = FanAirflow.transportVelocity(world, junction, branch);
                require(a.add(b).equals(FanAirflow.sample(world, junction).velocity())
                        && (a.lengthSqr() == 0 ^ b.lengthSqr() == 0), "overlapping jets applied twice");
            }
            for (int i = 0; i < 200 && parcel.isAlive(); i++) {
                if (i % 2 == 0) {
                    tickBlock(world, inlet);
                    tickBlock(world, branch);
                }
                parcel.tick();
                tickBlock(world, straight);
                tickBlock(world, turn);
            }
            HopperBlockEntity target = (HopperBlockEntity) world.getBlockEntity(path == 0 ? straight : turn);
            require(!parcel.isAlive() && target.countItem(Items.GOLD_INGOT) == 3,
                    "cargo on path " + path + " missed hopper at " + parcel.position());
        }
        world.removeBlock(inlet.west(), false);
        require(!world.getBlockState(inlet).getValue(FanBlock.ENABLED), "power removal failed");
        player.setShiftKeyDown(true);
        use(world, player, inlet, Direction.SOUTH, ItemStack.EMPTY);
        player.setShiftKeyDown(false);
        use(world, player, inlet, Direction.SOUTH, ItemStack.EMPTY);
        require(world.getBlockState(inlet).equals(east), "return to manual control");

        var lift = inlet.south(9);
        world.setBlockAndUpdate(lift, east.setValue(FanBlock.FACING, Direction.UP));
        var rising = drop(world, lift.above());
        for (int i = 0; i < 12; i++) {
            if (i % 2 == 0) tickBlock(world, lift);
            rising.tick();
        }
        require(rising.getY() > lift.getY() + 2, "vertical lift failed");
        rising.discard();
        var collision = lift.east(3);
        world.setBlockAndUpdate(collision.west(), east);
        world.setBlockAndUpdate(collision.east(), east.setValue(FanBlock.FACING, Direction.WEST));
        var still = drop(world, collision);
        tickBlock(world, collision.east());
        tickBlock(world, collision.west());
        require(still.getDeltaMovement().lengthSqr() == 0, "opposing fans moved the cargo");
        world.removeBlock(collision.east(), false);
        world.setBlockAndUpdate(collision, Blocks.WATER.defaultBlockState());
        tickBlock(world, collision.west());
        require(still.getDeltaMovement().lengthSqr() == 0, "fan blew through water");
        still.discard();
        System.out.println("WORKSHOP_PASS: redstone, obstruction, duct recovery, split routes, two hoppers, lift");
    }

    private static void checkBoundaries(ServerLevel world, ItemStack fan, ItemStack probe, BlockPos point) {
        BlockState oldFan = oldState(fan);
        require(!oldFan.getValue(FanBlock.REDSTONE) && oldFan.getValue(BlockStateProperties.ENABLED) && oldFan.getValue(BlockStateProperties.FACING) == Direction.WEST,
                "legacy fan must retain its facing and start enabled");
        var oldProbe = oldState(probe);
        var mode = oldProbe.getBlock().getStateDefinition().getProperty("tunnel_mode");
        require(oldProbe.getValue(BlockStateProperties.POWER) == 0
                && Boolean.FALSE.equals(oldProbe.getValues().get(mode)),
                "legacy probe must start in weather mode");
        world.setBlockAndUpdate(point.east(), oldFan.setValue(BlockStateProperties.FACING, Direction.WEST));
        world.setBlockAndUpdate(point.west(), oldFan.setValue(BlockStateProperties.FACING, Direction.EAST));
        var cancelled = FanAirflow.sample(world, point);
        require(cancelled.nearestFanDistance() == 1 && cancelled.speed() == 0.0, "opposing jets must cancel");

        BlockPos high = point.north(4).above(4);
        world.setBlockAndUpdate(high, oldFan.setValue(BlockStateProperties.FACING, Direction.DOWN));
        require(FanAirflow.sample(world, high.below(20)).nearestFanDistance() == 20, "last reachable block");
        require(FanAirflow.sample(world, high.below(21)).speed() == 0.0, "jet extended beyond range");
        BlockPos edge = new BlockPos(160015, point.getY(), 160008);
        world.getChunkAt(edge);
        int adjacentX = (edge.getX() >> 4) + 1;
        int chunkZ = edge.getZ() >> 4;
        require(!world.hasChunk(adjacentX, chunkZ), "edge fixture already loaded");
        FanAirflow.sample(world, edge);
        require(!world.hasChunk(adjacentX, chunkZ), "reading pulled an adjacent chunk into memory");
    }

    private static BlockState oldState(ItemStack stack) {
        JsonObject saved = new JsonObject();
        var id = BuiltInRegistries.ITEM.getKey(stack.getItem());
        saved.addProperty("Name", id.toString());
        if (id.getPath().equals("fan")) {
            JsonObject properties = new JsonObject();
            properties.addProperty("facing", "west");
            saved.add("Properties", properties);
        }
        return BlockState.CODEC.parse(JsonOps.INSTANCE, saved).getOrThrow();
    }

    private static <T extends BlockEntity> void tickBlock(ServerLevel world, BlockPos pos, BlockEntityType<T> type) {
        var state = world.getBlockState(pos);
        var ticker = state.getTicker(world, type);
        if (ticker != null) ticker.tick(world, pos, state, type.getBlockEntity(world, pos));
    }

    private static void measure(ServerLevel world, TestPlayer player, BlockPos probe, ItemStack meter, String expected) {
        for (int i = 0; i < 10; i++) player.getCooldowns().tick();
        player.overlay = null;
        use(world, player, probe, Direction.UP, meter);
        require(player.overlay != null && player.overlay.getContents() instanceof TranslatableContents, "meter action bar");
        var text = (TranslatableContents) player.overlay.getContents();
        require(text.getKey().equals("message.aerodynamics4mc.wind_meter.reading"), "meter click was intercepted");
        var fan = (Component) text.getArgs()[0];
        String speed = fan.getContents() instanceof TranslatableContents velocity ? velocity.getArgs()[0].toString() : fan.getString().split(" ")[0];
        require(speed.equals(expected), "meter showed " + speed + " m/s; expected " + expected);
    }

    private static void place(ServerLevel world, TestPlayer player, BlockPos pos, ItemStack stack) {
        Block block = Block.byItem(stack.getItem());
        for (Direction side : Direction.values()) {
            BlockPos support = pos.relative(side);
            if (!world.getBlockState(support).isAir()) {
                use(world, player, support, side.getOpposite(), stack);
                require(world.getBlockState(pos).is(block), "could not place " + block + " at " + pos);
                return;
            }
        }
        throw new AssertionError("Missing placement support at " + pos);
    }

    static void use(ServerLevel world, TestPlayer player, BlockPos pos, Direction face, ItemStack stack) {
        player.setItemInHand(InteractionHand.MAIN_HAND, stack);
        Vec3 hit = Vec3.atCenterOf(pos).add(face.getStepX() * 0.5, face.getStepY() * 0.5, face.getStepZ() * 0.5);
        player.gameMode.useItemOn(player, world, stack, InteractionHand.MAIN_HAND, new BlockHitResult(hit, face, pos, false));
    }

    private static int signal(ServerLevel world, BlockPos pos) {
        return world.getBlockState(pos).getValue(BlockStateProperties.POWER);
    }

    private static void require(boolean ok, String message) {
        if (!ok) throw new AssertionError(message);
    }
}
