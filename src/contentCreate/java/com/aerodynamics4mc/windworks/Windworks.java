package com.aerodynamics4mc.windworks;

import com.aerodynamics4mc.block.ModBlocks;
import net.minecraft.world.item.BlockItem;
import net.minecraft.world.level.block.SoundType;
import net.minecraft.world.level.block.entity.BlockEntityType;
import net.neoforged.bus.api.IEventBus;
import net.neoforged.neoforge.common.NeoForge;
import net.neoforged.neoforge.common.util.TriState;
import net.neoforged.neoforge.event.BuildCreativeModeTabContentsEvent;
import net.neoforged.neoforge.event.entity.player.PlayerInteractEvent;
import net.neoforged.neoforge.registries.DeferredBlock;
import net.neoforged.neoforge.registries.DeferredHolder;

import java.util.Set;

/** Loaded only by Content, only when Create is present. */
public final class Windworks {
    private static final String ID = "wind_power_bearing";
    private static final DeferredBlock<WindPowerBearingBlock> BEARING =
            ModBlocks.BLOCKS.registerBlock(ID, p -> new WindPowerBearingBlock(p.strength(3).sound(SoundType.WOOD)));
    public static final DeferredHolder<BlockEntityType<?>, BlockEntityType<WindPowerBearingBlockEntity>> ENTITY =
            ModBlocks.BLOCK_ENTITIES.register(ID, () ->
                    new BlockEntityType<>(WindPowerBearingBlockEntity::new, Set.of(BEARING.get()), null));

    private static final String FLYWHEEL_ID = "wind_flywheel";
    private static final DeferredBlock<WindFlywheelBlock> FLYWHEEL = ModBlocks.BLOCKS.registerBlock(
            FLYWHEEL_ID, p -> new WindFlywheelBlock(p.strength(3).sound(SoundType.COPPER).noOcclusion()));
    public static final DeferredHolder<BlockEntityType<?>, BlockEntityType<WindFlywheelBlockEntity>> FLYWHEEL_ENTITY =
            ModBlocks.BLOCK_ENTITIES.register(FLYWHEEL_ID, () ->
                    new BlockEntityType<>(WindFlywheelBlockEntity::new, Set.of(FLYWHEEL.get()), null));

    private Windworks() {}

    public static void register(IEventBus bus) {
        ModBlocks.ITEMS.registerItem(ID, p -> new BlockItem(BEARING.get(), p));
        ModBlocks.ITEMS.registerItem(FLYWHEEL_ID, p -> new BlockItem(FLYWHEEL.get(), p));
        // Sneaking normally sends the click to the meter's weather report, bypassing the block.
        NeoForge.EVENT_BUS.addListener((PlayerInteractEvent.RightClickBlock event) -> {
            if (event.getUseBlock().isDefault() && event.getEntity().isSecondaryUseActive()
                    && event.getItemStack().is(ModBlocks.WIND_METER_ITEM.get())
                    && event.getLevel().getBlockState(event.getPos()).is(BEARING.get())) {
                event.setUseBlock(TriState.TRUE);
            }
        });
        bus.addListener((BuildCreativeModeTabContentsEvent event) -> {
            if (event.getTab() == ModBlocks.CUSTOM_CREATIVE_TAB.get()) {
                event.accept(BEARING.get());
                event.accept(FLYWHEEL.get());
            }
        });
    }
}
