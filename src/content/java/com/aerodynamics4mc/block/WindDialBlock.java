package com.aerodynamics4mc.block;

import com.aerodynamics4mc.runtime.AeroServerRuntime;
import com.aerodynamics4mc.runtime.MovingAir;
import com.mojang.serialization.MapCodec;
import net.minecraft.ChatFormatting;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.network.chat.Component;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.InteractionResult;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.context.BlockPlaceContext;
import net.minecraft.world.level.BlockGetter;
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
import net.minecraft.world.phys.Vec3;

import java.util.Locale;

/** The dial faces the pilot. The top of the scale represents the bow. */
public final class WindDialBlock extends BaseEntityBlock {
    private static final MapCodec<WindDialBlock> CODEC = simpleCodec(WindDialBlock::new);
    public static final EnumProperty<Direction> FACING = BlockStateProperties.HORIZONTAL_FACING;
    public static final BooleanProperty APPARENT = BooleanProperty.create("apparent");
    public static final BooleanProperty PULSE = BooleanProperty.create("pulse");
    private static final String MESSAGE = "message.aerodynamics4mc.wind_dial.";

    public WindDialBlock(Properties properties) {
        // A kill switch on top must never feed both transmitters through the casing.
        super(properties.isRedstoneConductor((state, world, pos) -> false));
        registerDefaultState(defaultBlockState().setValue(FACING, Direction.NORTH)
                .setValue(APPARENT, true).setValue(PULSE, false));
    }

    @Override
    protected MapCodec<? extends BaseEntityBlock> codec() { return CODEC; }

    @Override
    protected void createBlockStateDefinition(StateDefinition.Builder<Block, BlockState> builder) {
        builder.add(FACING, APPARENT, PULSE);
    }

    @Override
    public BlockState getStateForPlacement(BlockPlaceContext ctx) {
        return defaultBlockState().setValue(FACING, ctx.getHorizontalDirection().getOpposite());
    }

    @Override
    public void setPlacedBy(Level level, BlockPos pos, BlockState state, LivingEntity owner, ItemStack stack) {
        super.setPlacedBy(level, pos, state, owner, stack);
        if (!level.isClientSide() && owner instanceof Player player) {
            player.displayClientMessage(Component.translatable(MESSAGE + "place"), true);
        }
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
        return new WindDialBlockEntity(pos, state);
    }

    @Override
    protected RenderShape getRenderShape(BlockState state) { return RenderShape.MODEL; }

    @Override
    public <T extends BlockEntity> BlockEntityTicker<T> getTicker(Level level, BlockState state, BlockEntityType<T> type) {
        return createTickerHelper(type, ModBlocks.WIND_DIAL_BLOCK_ENTITY/*? neoforge{ */.get()/*?} */, WindDialBlockEntity::tick);
    }

    @Override
    protected boolean isSignalSource(BlockState state) { return true; }

    @Override
    protected int getSignal(BlockState state, BlockGetter level, BlockPos pos, Direction direction) {
        // Vanilla passes the direction from the receiver to the source.
        return level.getBlockEntity(pos) instanceof WindDialBlockEntity dial ? dial.signal(direction.getOpposite()) : 0;
    }

    @Override
    protected boolean hasAnalogOutputSignal(BlockState state) { return true; }

    @Override
    protected int getAnalogOutputSignal(BlockState state, Level level, BlockPos pos
            /*? >=1.21.11 {*/, Direction direction/*?}*/) {
        return level.getBlockEntity(pos) instanceof WindDialBlockEntity dial ? dial.speedSignal() : 0;
    }

    @Override
    protected InteractionResult useWithoutItem(BlockState state, Level level, BlockPos pos, Player player, BlockHitResult hit) {
        if (!player.getMainHandItem().isEmpty()) return InteractionResult.PASS;
        if (level instanceof ServerLevel world && level.getBlockEntity(pos) instanceof WindDialBlockEntity dial) {
            if (player.mayBuild()) {
                state = state.cycle(player.isShiftKeyDown() ? PULSE : APPARENT);
                world.setBlockAndUpdate(pos, state);
            }
            dial.sampleNow(world, state);
            player.displayClientMessage(Component.translatable(MESSAGE + "reading",
                    Component.translatable(MESSAGE + (state.getValue(APPARENT) ? "apparent" : "ground")),
                    component(dial.forward(), "following", "head"), component(dial.right(), "right", "left"),
                    Component.translatable(MESSAGE + (dial.muted() ? "muted" : state.getValue(PULSE) ? "pulse" : "steady"))),
                    true);
        }
        return InteractionResult.SUCCESS;
    }

    private static Component component(double velocity, String positive, String negative) {
        return Component.translatable(MESSAGE + (velocity >= 0 ? positive : negative),
                String.format(Locale.ROOT, "%.2f", Math.abs(velocity)));
    }

    /** A single meter click samples the weather independently of fan jets and the relay mode. */
    static Component course(ServerLevel world, BlockPos pos, BlockState state) {
        var frame = MovingAir.at(world, Vec3.atCenterOf(pos.above()), null);
        if (frame == null) return null;
        var wind = AeroServerRuntime.sampleExposedWind(world, BlockPos.containing(frame.worldPoint()));
        Vec3 speed = frame.linearVelocity();
        // Project the dial's forward axis onto the world horizontal, even on a banked deck.
        Direction forward = state.getValue(FACING).getOpposite();
        Vec3 bow = new Vec3(forward.getStepX(), 0, forward.getStepZ());
        var reading = FlightWind.measure(speed.x, speed.z, wind.meanX(), wind.meanZ(),
                bow.dot(frame.toDeck().apply(new Vec3(1, 0, 0))),
                bow.dot(frame.toDeck().apply(new Vec3(0, 0, 1))));
        if (!wind.hasFlow() || reading == null) return Component.translatable("message.aerodynamics4mc.wind_meter.unavailable");
        var advice = Component.translatable(MESSAGE + reading.advice().name().toLowerCase(Locale.ROOT))
                .withStyle(switch (reading.advice()) {
                    case OPEN -> ChatFormatting.GREEN;
                    case TRIM -> ChatFormatting.AQUA;
                    case STOW, FAST -> ChatFormatting.GOLD;
                });
        var along = Math.abs(reading.along()) < .005 ? Component.literal("0.00")
                : component(reading.along(), "following", "head");
        return Component.translatable(MESSAGE + (reading.preview() ? "preview" : "course"),
                String.format(Locale.ROOT, "%.2f", reading.speed()), along, advice);
    }
}
