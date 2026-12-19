package com.aerodynamics4mc.windworks;

import com.aerodynamics4mc.block.ModBlocks;
import com.simibubi.create.content.contraptions.bearing.WindmillBearingBlock;
import net.minecraft.ChatFormatting;
import net.minecraft.core.BlockPos;
import net.minecraft.network.chat.Component;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.ItemInteractionResult;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.TooltipFlag;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.entity.BlockEntityType;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.phys.BlockHitResult;

import java.util.List;

public final class WindPowerBearingBlock extends WindmillBearingBlock {
    static final String TEXT = "block.aerodynamics4mc.wind_power_bearing.";

    public WindPowerBearingBlock(Properties properties) {
        super(properties);
    }

    @Override
    public BlockEntityType<WindPowerBearingBlockEntity> getBlockEntityType() {
        return Windworks.ENTITY.get();
    }

    @Override
    public void appendHoverText(ItemStack stack, Item.TooltipContext context, List<Component> lines, TooltipFlag flag) {
        super.appendHoverText(stack, context, lines, flag);
        lines.add(Component.translatable(TEXT + "build").withStyle(ChatFormatting.AQUA));
        lines.add(Component.translatable(TEXT + "meter").withStyle(ChatFormatting.GRAY));
        lines.add(Component.translatable(TEXT + "survey").withStyle(ChatFormatting.GOLD));
    }

    @Override
    protected ItemInteractionResult useItemOn(ItemStack stack, BlockState state, Level world, BlockPos pos,
                                              Player player, InteractionHand hand, BlockHitResult hit) {
        if (stack.is(ModBlocks.WIND_METER_ITEM.get()) && world.getBlockEntity(pos) instanceof WindPowerBearingBlockEntity be) {
            if (!world.isClientSide) {
                var site = player.isSecondaryUseActive() ? be.survey() : null;
                player.displayClientMessage(site == null ? be.reading() : site.reading(), true);
            }
            return ItemInteractionResult.SUCCESS;
        }
        if (stack.isEmpty() && state.getValue(FACING).getAxis().isVertical()
                && world.getBlockEntity(pos) instanceof WindPowerBearingBlockEntity be && !be.isRunning()) {
            if (!world.isClientSide) player.displayClientMessage(Component.translatable(TEXT + "horizontal"), true);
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
        return world.getBlockEntity(pos) instanceof WindPowerBearingBlockEntity be ? be.signal() : 0;
    }
}
