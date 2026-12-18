package com.aerodynamics4mc.block;

import com.mojang.serialization.MapCodec;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.network.chat.Component;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.InteractionResult;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.context.BlockPlaceContext;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.BaseEntityBlock;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.Mirror;
import net.minecraft.world.level.block.RenderShape;
import net.minecraft.world.level.block.Rotation;
import net.minecraft.world.level.block.entity.BlockEntity;
import net.minecraft.world.level.block.entity.BlockEntityTicker;
import net.minecraft.world.level.block.entity.BlockEntityType;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.block.state.StateDefinition;
import net.minecraft.world.level.block.state.properties.BlockStateProperties;
import net.minecraft.world.level.block.state.properties.BooleanProperty;
import net.minecraft.world.level.block.state.properties.EnumProperty;
import net.minecraft.world.level.block.state.properties.IntegerProperty;
import net.minecraft.world.phys.BlockHitResult;

public final class RoomGaugeBlock extends BaseEntityBlock {
    private static final MapCodec<RoomGaugeBlock> CODEC = simpleCodec(RoomGaugeBlock::new);
    public static final EnumProperty<Direction> FACING = BlockStateProperties.HORIZONTAL_FACING;
    public static final BooleanProperty THERMOSTAT = BooleanProperty.create("thermostat");
    // Zero means no room. Readings 1..16 encode comparator levels 0..15.
    public static final IntegerProperty READING = IntegerProperty.create("reading", 0, 16);

    public RoomGaugeBlock(Properties properties) {
        super(properties);
        registerDefaultState(defaultBlockState().setValue(FACING, Direction.NORTH).setValue(READING, 0).setValue(THERMOSTAT, false));
    }

    @Override
    protected MapCodec<? extends BaseEntityBlock> codec() { return CODEC; }

    @Override
    protected void createBlockStateDefinition(StateDefinition.Builder<Block, BlockState> builder) {
        builder.add(FACING, READING, THERMOSTAT);
    }

    @Override
    public BlockState getStateForPlacement(BlockPlaceContext ctx) {
        return defaultBlockState().setValue(FACING, ctx.getHorizontalDirection().getOpposite());
    }

    @Override
    public void setPlacedBy(Level level, BlockPos pos, BlockState state, LivingEntity owner, ItemStack stack) {
        super.setPlacedBy(level, pos, state, owner, stack);
        if (!level.isClientSide() && owner instanceof Player player) {
            player.displayClientMessage(Component.translatable("message.aerodynamics4mc.room_gauge.place"), true);
        }
    }

    @Override
    protected BlockState rotate(BlockState state, Rotation rotation) {
        return state.setValue(FACING, rotation.rotate(state.getValue(FACING))).setValue(READING, 0);
    }

    @Override
    protected BlockState mirror(BlockState state, Mirror mirror) {
        return rotate(state, mirror.getRotation(state.getValue(FACING)));
    }

    @Override
    public BlockEntity newBlockEntity(BlockPos pos, BlockState state) {
        return new RoomGaugeBlockEntity(pos, state);
    }

    @Override
    protected RenderShape getRenderShape(BlockState state) { return RenderShape.MODEL; }

    @Override
    public <T extends BlockEntity> BlockEntityTicker<T> getTicker(Level level, BlockState state, BlockEntityType<T> type) {
        if (level.isClientSide()) return null;
        return createTickerHelper(type, ModBlocks.ROOM_GAUGE_BLOCK_ENTITY/*? neoforge{ */.get()/*?} */, RoomGaugeBlockEntity::tick);
    }

    @Override
    protected boolean hasAnalogOutputSignal(BlockState state) { return true; }

    @Override
    protected int getAnalogOutputSignal(BlockState state, Level level, BlockPos pos
            /*? >=1.21.11 {*/, Direction direction/*?}*/) {
        return Math.max(0, state.getValue(READING) - 1);
    }

    static int reading(BlockState state, RoomClimate.Reading room) {
        if (room == null) return 0;
        if (!state.getValue(THERMOSTAT)) return room.signal() + 1;
        // Store the latch in the block state so it survives a save inside the dead band.
        boolean open = state.getValue(READING) == 16;
        return (open ? room.insideK() > 293.15 : room.insideK() >= 300.15) ? 16 : 1;
    }

    static void showMode(Player player, BlockState state, boolean overlay) {
        String mode = state.getValue(THERMOSTAT) ? "thermostat" : "analog";
        player.displayClientMessage(Component.translatable("message.aerodynamics4mc.room_gauge." + mode,
                Math.max(0, state.getValue(READING) - 1)), overlay);
    }

    static BlockPos interior(BlockPos pos, BlockState state) {
        return pos.relative(state.getValue(FACING).getOpposite());
    }

    @Override
    protected InteractionResult useWithoutItem(BlockState state, Level level, BlockPos pos, Player player, BlockHitResult hit) {
        if (!player.getMainHandItem().isEmpty()) return InteractionResult.PASS;
        if (level instanceof ServerLevel world) {
            var room = RoomClimate.measure(world, interior(pos, state));
            if (player.isShiftKeyDown() && player.mayBuild()) {
                var next = state.cycle(THERMOSTAT).setValue(READING, 0);
                next = next.setValue(READING, reading(next, room));
                world.setBlockAndUpdate(pos, next);
                showMode(player, next, true);
            } else {
                WindMeterItem.showRoom(player, room, false);
                if (state.getValue(THERMOSTAT)) showMode(player, state, false);
            }
        }
        return InteractionResult.SUCCESS;
    }
}
