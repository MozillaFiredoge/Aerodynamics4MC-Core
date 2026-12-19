package com.aerodynamics4mc.block;

import com.mojang.serialization.MapCodec;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.core.particles.ParticleTypes;
import net.minecraft.network.chat.Component;
import net.minecraft.util.RandomSource;
import net.minecraft.world.InteractionResult;
import net.minecraft.world.entity.player.Player;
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
import net.minecraft.world.phys.BlockHitResult;

public class FanBlock extends BaseEntityBlock {
    public static final MapCodec<FanBlock> CODEC = simpleCodec(FanBlock::new);
    public static final EnumProperty<Direction> FACING = BlockStateProperties.FACING;
    public static final BooleanProperty ENABLED = BlockStateProperties.ENABLED;
    public static final BooleanProperty REDSTONE = BooleanProperty.create("redstone_controlled");

    public FanBlock(Properties settings) {
        super(settings);
        registerDefaultState(getStateDefinition().any().setValue(FACING, Direction.NORTH).setValue(ENABLED, true).setValue(REDSTONE, false));
    }

    public FanBlock() {
        this(Properties.of().strength(1.5f));
    }

    @Override
    protected MapCodec<? extends BaseEntityBlock> codec() {
        return CODEC;
    }

    @Override
    protected BlockState rotate(BlockState state, Rotation rotation) {
        return state.setValue(FACING, rotation.rotate(state.getValue(FACING)));
    }

    @Override
    protected BlockState mirror(BlockState state, Mirror mirror) {
        return rotate(state, mirror.getRotation(state.getValue(FACING)));
    }

    @Override
    public BlockEntity newBlockEntity(BlockPos pos, BlockState state) {
        return new FanBlockEntity(pos, state);
    }

    @Override
    public <T extends BlockEntity> BlockEntityTicker<T> getTicker(Level level, BlockState state, BlockEntityType<T> type) {
        if (!state.getValue(ENABLED)) return null;
        return createTickerHelper(type, ModBlocks.FAN_BLOCK_ENTITY/*? neoforge{ */.get()/*?} */, FanBlockEntity::tick);
    }

    @Override
    protected void neighborChanged(BlockState state, Level level, BlockPos pos, Block block,
                                   //? >=1.21.11 {
                                   net.minecraft.world.level.redstone.Orientation orientation,
                                   //?} else {
                                   /*BlockPos sourcePos,
                                   *///?}
                                   boolean moving) {
        if (level.isClientSide() || !state.getValue(REDSTONE)) return;
        boolean active = level.hasNeighborSignal(pos);
        if (active != state.getValue(ENABLED)) {
            level.setBlockAndUpdate(pos, state.setValue(ENABLED, active));
        }
    }

    @Override
    public BlockState getStateForPlacement(BlockPlaceContext ctx) {
        Direction facing = ctx.getNearestLookingDirection();
        return defaultBlockState().setValue(FACING, facing);
    }

    @Override
    protected InteractionResult useWithoutItem(BlockState state, Level world, BlockPos pos, Player player, BlockHitResult hit) {
        if (!player.getMainHandItem().isEmpty() || !player.mayBuild()) {
            return InteractionResult.PASS;
        }
        if (!world.isClientSide()) {
            BlockState next = state;
            if (player.isShiftKeyDown()) {
                next = state.cycle(REDSTONE);
                if (next.getValue(REDSTONE)) next = next.setValue(ENABLED, world.hasNeighborSignal(pos));
            } else if (!state.getValue(REDSTONE)) {
                next = state.cycle(ENABLED);
            }
            if (next != state) world.setBlockAndUpdate(pos, next);
            String mode = next.getValue(REDSTONE) ? "redstone." : "";
            player.displayClientMessage(Component.translatable("message.aerodynamics4mc.fan." + mode
                    + (next.getValue(ENABLED) ? "on" : "off")), true);
        }
        return InteractionResult.SUCCESS;
    }

    @Override
    public void animateTick(BlockState state, Level world, BlockPos pos, RandomSource random) {
        if (!state.getValue(ENABLED)) {
            return;
        }
        Direction facing = state.getValue(FACING);
        BlockPos outlet = pos.relative(facing);
        BlockState next = world.getBlockState(outlet);
        if (!next.getFluidState().isEmpty() || !next.getCollisionShape(world, outlet).isEmpty()) {
            return;
        }
        double x = pos.getX() + 0.5 + facing.getStepX() * 0.62;
        double y = pos.getY() + 0.5 + facing.getStepY() * 0.62;
        double z = pos.getZ() + 0.5 + facing.getStepZ() * 0.62;
        world.addParticle(ParticleTypes.POOF, x, y, z,
                facing.getStepX() * 0.18, facing.getStepY() * 0.18, facing.getStepZ() * 0.18);
    }

    @Override
    public RenderShape getRenderShape(BlockState state) {
        return RenderShape.MODEL;
    }

    @Override
    protected void createBlockStateDefinition(StateDefinition.Builder<Block, BlockState> builder) {
        builder.add(FACING, ENABLED, REDSTONE);
    }
}
