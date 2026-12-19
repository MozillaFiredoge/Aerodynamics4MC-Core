package com.aerodynamics4mc.windworks;

import com.aerodynamics4mc.block.ModBlocks;
import com.simibubi.create.content.kinetics.base.RotatedPillarKineticBlock;
import com.simibubi.create.foundation.block.IBE;
import net.minecraft.ChatFormatting;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.network.chat.Component;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.ItemInteractionResult;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.TooltipFlag;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.LevelReader;
import net.minecraft.world.level.block.RenderShape;
import net.minecraft.world.level.block.entity.BlockEntityType;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.phys.BlockHitResult;

import java.util.List;

public final class WindFlywheelBlock extends RotatedPillarKineticBlock implements IBE<WindFlywheelBlockEntity> {
    static final String TEXT = "block.aerodynamics4mc.wind_flywheel.";

    public WindFlywheelBlock(Properties properties) {
        super(properties);
    }

    @Override
    public Class<WindFlywheelBlockEntity> getBlockEntityClass() {
        return WindFlywheelBlockEntity.class;
    }

    @Override
    public BlockEntityType<WindFlywheelBlockEntity> getBlockEntityType() {
        return Windworks.FLYWHEEL_ENTITY.get();
    }

    @Override
    public RenderShape getRenderShape(BlockState state) {
        return RenderShape.ENTITYBLOCK_ANIMATED;
    }

    @Override
    public boolean hasShaftTowards(LevelReader world, BlockPos pos, BlockState state, Direction side) {
        return side.getAxis() == getRotationAxis(state);
    }

    @Override
    public Direction.Axis getRotationAxis(BlockState state) {
        return state.getValue(AXIS);
    }

    @Override
    public void appendHoverText(ItemStack stack, Item.TooltipContext context, List<Component> lines, TooltipFlag flag) {
        super.appendHoverText(stack, context, lines, flag);
        lines.add(Component.translatable(TEXT + "build").withStyle(ChatFormatting.AQUA));
        lines.add(Component.translatable(TEXT + "control").withStyle(ChatFormatting.GRAY));
    }

    @Override
    protected ItemInteractionResult useItemOn(ItemStack stack, BlockState state, Level world, BlockPos pos,
                                              Player player, InteractionHand hand, BlockHitResult hit) {
        if ((stack.isEmpty() || stack.is(ModBlocks.WIND_METER_ITEM.get()))
                && world.getBlockEntity(pos) instanceof WindFlywheelBlockEntity wheel) {
            if (!world.isClientSide) player.displayClientMessage(wheel.reading(), true);
            return ItemInteractionResult.SUCCESS;
        }
        return super.useItemOn(stack, state, world, pos, player, hand, hit);
    }

    @Override
    protected boolean hasAnalogOutputSignal(BlockState state) {
        return true;
    }

    @Override
    protected int getAnalogOutputSignal(BlockState state, Level world, BlockPos pos) {
        return world.getBlockEntity(pos) instanceof WindFlywheelBlockEntity wheel ? wheel.signal() : 0;
    }
}
