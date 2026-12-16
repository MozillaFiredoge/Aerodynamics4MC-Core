package com.aerodynamics4mc.block;

import com.aerodynamics4mc.api.GameplayWindSample;
import com.aerodynamics4mc.api.minecraft.AeroMinecraftVectors;
import com.mojang.serialization.MapCodec;

import net.minecraft.ChatFormatting;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.network.chat.Component;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.InteractionResult;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.level.BlockGetter;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.BaseEntityBlock;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.RenderShape;
import net.minecraft.world.level.block.entity.BlockEntity;
import net.minecraft.world.level.block.entity.BlockEntityTicker;
import net.minecraft.world.level.block.entity.BlockEntityType;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.block.state.StateDefinition;
import net.minecraft.world.level.block.state.properties.BlockStateProperties;
import net.minecraft.world.level.block.state.properties.BooleanProperty;
import net.minecraft.world.level.block.state.properties.IntegerProperty;
import net.minecraft.world.phys.BlockHitResult;

import java.util.Locale;

public class WindTurbineProbeBlock extends BaseEntityBlock {
    public static final MapCodec<WindTurbineProbeBlock> CODEC = simpleCodec(WindTurbineProbeBlock::new);
    public static final BooleanProperty TUNNEL_MODE = BooleanProperty.create("tunnel_mode");
    public static final IntegerProperty POWER = BlockStateProperties.POWER;

    protected WindTurbineProbeBlock(Properties properties) {
        super(properties);
        registerDefaultState(defaultBlockState().setValue(TUNNEL_MODE, false).setValue(POWER, 0));
    }

    @Override
    protected void createBlockStateDefinition(StateDefinition.Builder<Block, BlockState> builder) {
        builder.add(TUNNEL_MODE, POWER);
    }

    @Override
    protected MapCodec<? extends BaseEntityBlock> codec() {
        return CODEC;
    }

    @Override
    public BlockEntity newBlockEntity(BlockPos blockPos, BlockState blockState) {
        return new WindTurbineProbeBlockEntity(blockPos, blockState);
    }

    @Override
    public <T extends BlockEntity> BlockEntityTicker<T> getTicker(Level level, BlockState blockState, BlockEntityType<T> blockEntityType) {
        if (level.isClientSide()) {
            return null;
        }
        return createTickerHelper(blockEntityType, ModBlocks.WIND_TURBINE_PROBE_BLOCK_ENTITY/*? neoforge{ */.get()/*?} */, WindTurbineProbeBlockEntity::tick);
    }

    @Override
    protected RenderShape getRenderShape(BlockState blockState) {
        return RenderShape.MODEL;
    }


    @Override
    protected InteractionResult useWithoutItem(BlockState blockState, Level level, BlockPos blockPos, Player player, BlockHitResult blockHitResult) {
        if (!player.getMainHandItem().isEmpty()) {
            return InteractionResult.PASS;
        }
        return showStatus(blockState, level, blockPos, player);
    }

    @Override
    protected boolean isSignalSource(BlockState blockState) {
        return true;
    }

    @Override
    protected int getSignal(BlockState blockState, BlockGetter blockGetter, BlockPos blockPos, Direction direction) {
        return blockState.getValue(POWER);
    }

    @Override
    protected int getDirectSignal(BlockState blockState, BlockGetter blockGetter, BlockPos blockPos, Direction direction) {
        return blockState.getValue(POWER);
    }

    private InteractionResult showStatus(BlockState state, Level world, BlockPos pos, Player player) {
        if (world.isClientSide()) {
            return InteractionResult.SUCCESS;
        }
        if (!(world instanceof ServerLevel serverWorld)) {
            return InteractionResult.PASS;
        }
        BlockEntity blockEntity = world.getBlockEntity(pos);
        if (!(blockEntity instanceof WindTurbineProbeBlockEntity probe)) {
            return InteractionResult.PASS;
        }
        if (player.isShiftKeyDown() && player.mayBuild()) {
            state = state.cycle(TUNNEL_MODE);
            world.setBlockAndUpdate(pos, state);
        }
        probe.sampleNow(serverWorld, state);
        if (state.getValue(TUNNEL_MODE)) {
            player.displayClientMessage(Component.translatable("message.aerodynamics4mc.wind_turbine_probe.tunnel",
                    format(probe.lastFanSpeed()), probe.redstonePower()).withStyle(ChatFormatting.AQUA), true);
            return InteractionResult.SUCCESS;
        }
        if (!probe.hasSample()) {
            player.displayClientMessage(Component.translatable("message.aerodynamics4mc.wind_turbine_probe.no_flow").withStyle(ChatFormatting.GRAY), false);
            return InteractionResult.SUCCESS;
        }

        GameplayWindSample sample = probe.lastSample();
        player.displayClientMessage(
                Component.translatable(
                        "message.aerodynamics4mc.wind_turbine_probe.status",
                        format(probe.lastPowerWatts()),
                        probe.redstonePower()
                ).withStyle(ChatFormatting.GOLD),
                false
        );
        player.displayClientMessage(
                Component.translatable(
                        "message.aerodynamics4mc.wind_turbine_probe.wind",
                        format(sample.effectiveSpeedMetersPerSecond()),
                        format(sample.meanSpeedMetersPerSecond()),
                        format(AeroMinecraftVectors.gustVelocity(sample).length()),
                        signed(sample.updraftMetersPerSecond())
                ).withStyle(ChatFormatting.AQUA),
                false
        );
        player.displayClientMessage(
                Component.translatable(
                        "message.aerodynamics4mc.wind_turbine_probe.source",
                        sample.sourceLevel().name(),
                        sample.authority().name(),
                        percent(sample.confidence()),
                        percent(sample.shelterFactor()),
                        format(sample.turbulenceIntensity())
                ).withStyle(ChatFormatting.GRAY),
                false
        );
        return InteractionResult.SUCCESS;
    }

    private static String format(double value) {
        return String.format(Locale.ROOT, "%.2f", value);
    }

    private static String signed(double value) {
        return String.format(Locale.ROOT, "%+.2f", value);
    }

    private static String percent(double value) {
        double clamped = Math.max(0.0, Math.min(1.0, Double.isFinite(value) ? value : 0.0));
        return String.format(Locale.ROOT, "%.0f%%", clamped * 100.0);
    }
}
