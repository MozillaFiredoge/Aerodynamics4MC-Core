package com.aerodynamics4mc.block;

import com.aerodynamics4mc.ModTemplate;
import com.aerodynamics4mc.vehicle.SailboatItem;
import net.minecraft.core.Registry;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.core.registries.Registries;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.Identifier;
import net.minecraft.resources.ResourceKey;
import net.minecraft.world.item.BlockItem;
import net.minecraft.world.item.CreativeModeTab;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.entity.BlockEntity;
import net.minecraft.world.level.block.entity.BlockEntityType;
import net.minecraft.world.level.block.state.BlockBehaviour;
//? neoforge {
import net.neoforged.neoforge.registries.DeferredRegister;
import net.neoforged.neoforge.registries.DeferredHolder;
import net.neoforged.neoforge.registries.DeferredBlock;
import net.neoforged.neoforge.registries.DeferredItem;
//?}

import java.util.function.Function;

public final class ModBlocks {
	//? neoforge {
	public static final DeferredRegister.Blocks BLOCKS =
			DeferredRegister.createBlocks(ModTemplate.MOD_ID);

	public static final DeferredRegister.Items ITEMS =
			DeferredRegister.createItems(ModTemplate.MOD_ID);

	public static final DeferredRegister<BlockEntityType<?>> BLOCK_ENTITIES =
			DeferredRegister.create(Registries.BLOCK_ENTITY_TYPE, ModTemplate.MOD_ID);

	public static final DeferredRegister<CreativeModeTab> CREATIVE_MODE_TABS =
			DeferredRegister.create(Registries.CREATIVE_MODE_TAB, ModTemplate.MOD_ID);
	//?}

	public static final Identifier FAN_ID = Identifier.fromNamespaceAndPath(ModTemplate.MOD_ID, "fan");
	public static final Identifier DUCT_ID = Identifier.fromNamespaceAndPath(ModTemplate.MOD_ID, "duct");
	public static final Identifier WIND_METER_ID = Identifier.fromNamespaceAndPath(ModTemplate.MOD_ID, "wind_meter");
	public static final Identifier METEOROLOGICAL_MAP_ID = Identifier.fromNamespaceAndPath(ModTemplate.MOD_ID, "meteorological_map");
	public static final Identifier SAILBOAT_ID = Identifier.fromNamespaceAndPath(ModTemplate.MOD_ID, "sailboat");
	public static final Identifier WIND_TURBINE_PROBE_ID = Identifier.fromNamespaceAndPath(ModTemplate.MOD_ID, "wind_turbine_probe");
	public static final Identifier WIND_VANE_ID = Identifier.fromNamespaceAndPath(ModTemplate.MOD_ID, "wind_vane");
	public static final Identifier WIND_CATCHER_ID = Identifier.fromNamespaceAndPath(ModTemplate.MOD_ID, "wind_catcher");
	public static final Identifier ROOM_GAUGE_ID = Identifier.fromNamespaceAndPath(ModTemplate.MOD_ID, "room_gauge");
	public static final Identifier WIND_DIAL_ID = Identifier.fromNamespaceAndPath(ModTemplate.MOD_ID, "wind_dial");


	//? neoforge {
	public static final DeferredItem<Item> WIND_METER_ITEM = ITEMS.registerItem(WIND_METER_ID.getPath(),
			properties -> new WindMeterItem(properties.stacksTo(1)));
	public static final DeferredItem<Item> METEOROLOGICAL_MAP_ITEM = ITEMS.registerItem(METEOROLOGICAL_MAP_ID.getPath(),
			properties -> new MeteorologicalMapItem(properties.stacksTo(1)));
	public static final DeferredItem<Item> SAILBOAT_ITEM = ITEMS.registerItem(SAILBOAT_ID.getPath(),
			properties -> new SailboatItem(properties.stacksTo(1)));

	public static final DeferredBlock<Block> FAN_BLOCK = registerBlock(FAN_ID.getPath(), properties -> new FanBlock(properties.strength(1.5f)));
	public static final DeferredBlock<Block> DUCT_BLOCK = registerBlock(DUCT_ID.getPath(), properties -> new DuctBlock(properties.strength(1.0f)));
	public static final DeferredBlock<Block> WIND_TURBINE_PROBE_BLOCK = registerBlock(WIND_TURBINE_PROBE_ID.getPath(), properties -> new WindTurbineProbeBlock(properties.strength(1.5f)));
	public static final DeferredBlock<Block> WIND_VANE_BLOCK = registerBlock(WIND_VANE_ID.getPath(), properties -> new WindVaneBlock(properties.strength(0.8f).noOcclusion()));
	public static final DeferredBlock<Block> WIND_CATCHER_BLOCK = registerBlock(WIND_CATCHER_ID.getPath(), properties -> new WindCatcherBlock(properties.strength(1.5f).noOcclusion()));
	public static final DeferredBlock<Block> ROOM_GAUGE_BLOCK = registerBlock(ROOM_GAUGE_ID.getPath(), properties -> new RoomGaugeBlock(properties.strength(1.5f)));
	public static final DeferredBlock<Block> WIND_DIAL_BLOCK = registerBlock(WIND_DIAL_ID.getPath(), properties -> new WindDialBlock(properties.strength(1.5f)));

	public static final java.util.function.Supplier<BlockEntityType<FanBlockEntity>> FAN_BLOCK_ENTITY =
			BLOCK_ENTITIES.register(FAN_ID.getPath(), () ->
					//? >=1.21.11 {
					new BlockEntityType<>(FanBlockEntity::new, FAN_BLOCK.get())
					//?} <1.21.11 {
					/*new BlockEntityType<>(FanBlockEntity::new, java.util.Set.of(FAN_BLOCK.get()), null)
					*///?}
			);
	public static final java.util.function.Supplier<BlockEntityType<WindTurbineProbeBlockEntity>> WIND_TURBINE_PROBE_BLOCK_ENTITY =
			BLOCK_ENTITIES.register(WIND_TURBINE_PROBE_ID.getPath(), () ->
					//? >=1.21.11 {
					new BlockEntityType<>(WindTurbineProbeBlockEntity::new, WIND_TURBINE_PROBE_BLOCK.get())
					//?} <1.21.11 {
					/*new BlockEntityType<>(WindTurbineProbeBlockEntity::new, java.util.Set.of(WIND_TURBINE_PROBE_BLOCK.get()), null)
					*///?}
			);
	public static final java.util.function.Supplier<BlockEntityType<WindVaneBlockEntity>> WIND_VANE_BLOCK_ENTITY =
			BLOCK_ENTITIES.register(WIND_VANE_ID.getPath(), () ->
					//? >=1.21.11 {
					new BlockEntityType<>(WindVaneBlockEntity::new, WIND_VANE_BLOCK.get())
					//?} <1.21.11 {
					/*new BlockEntityType<>(WindVaneBlockEntity::new, java.util.Set.of(WIND_VANE_BLOCK.get()), null)
					*///?}
			);
	public static final java.util.function.Supplier<BlockEntityType<WindCatcherBlockEntity>> WIND_CATCHER_BLOCK_ENTITY =
			BLOCK_ENTITIES.register(WIND_CATCHER_ID.getPath(), () ->
					//? >=1.21.11 {
					new BlockEntityType<>(WindCatcherBlockEntity::new, WIND_CATCHER_BLOCK.get())
					//?} <1.21.11 {
					/*new BlockEntityType<>(WindCatcherBlockEntity::new, java.util.Set.of(WIND_CATCHER_BLOCK.get()), null)
					*///?}
			);
	public static final java.util.function.Supplier<BlockEntityType<RoomGaugeBlockEntity>> ROOM_GAUGE_BLOCK_ENTITY =
			BLOCK_ENTITIES.register(ROOM_GAUGE_ID.getPath(), () ->
					//? >=1.21.11 {
					new BlockEntityType<>(RoomGaugeBlockEntity::new, ROOM_GAUGE_BLOCK.get())
					//?} <1.21.11 {
					/*new BlockEntityType<>(RoomGaugeBlockEntity::new, java.util.Set.of(ROOM_GAUGE_BLOCK.get()), null)
					*///?}
			);
	public static final java.util.function.Supplier<BlockEntityType<WindDialBlockEntity>> WIND_DIAL_BLOCK_ENTITY =
			BLOCK_ENTITIES.register(WIND_DIAL_ID.getPath(), () ->
					//? >=1.21.11 {
					new BlockEntityType<>(WindDialBlockEntity::new, WIND_DIAL_BLOCK.get())
					//?} <1.21.11 {
					/*new BlockEntityType<>(WindDialBlockEntity::new, java.util.Set.of(WIND_DIAL_BLOCK.get()), null)
					*///?}
			);
	//?}

	//? fabric {
	/*public static Item WIND_METER_ITEM = register(WIND_METER_ID.getPath(), WindMeterItem::new, new Item.Properties().stacksTo(1));
	public static Item METEOROLOGICAL_MAP_ITEM = register(METEOROLOGICAL_MAP_ID.getPath(), MeteorologicalMapItem::new, new Item.Properties().stacksTo(1));
	public static Item SAILBOAT_ITEM = register(SAILBOAT_ID.getPath(), SailboatItem::new, new Item.Properties().stacksTo(1));

	public static Block FAN_BLOCK = register(FAN_ID.getPath(), FanBlock::new, Block.Properties.of().strength(1.5f), true);
	public static Block DUCT_BLOCK = register(DUCT_ID.getPath(), DuctBlock::new, Block.Properties.of().strength(1.0f), true);
	public static Block WIND_TURBINE_PROBE_BLOCK = register(WIND_TURBINE_PROBE_ID.getPath(), WindTurbineProbeBlock::new, Block.Properties.of().strength(1.5f), true);
	public static Block WIND_VANE_BLOCK = register(WIND_VANE_ID.getPath(), WindVaneBlock::new, Block.Properties.of().strength(0.8f).noOcclusion(), true);
	public static Block WIND_CATCHER_BLOCK = register(WIND_CATCHER_ID.getPath(), WindCatcherBlock::new, Block.Properties.of().strength(1.5f).noOcclusion(), true);
	public static Block ROOM_GAUGE_BLOCK = register(ROOM_GAUGE_ID.getPath(), RoomGaugeBlock::new, Block.Properties.of().strength(1.5f), true);
	public static Block WIND_DIAL_BLOCK = register(WIND_DIAL_ID.getPath(), WindDialBlock::new, Block.Properties.of().strength(1.5f), true);

	public static BlockEntityType<FanBlockEntity> FAN_BLOCK_ENTITY = register(FAN_ID.getPath(), FanBlockEntity::new, FAN_BLOCK);
	public static BlockEntityType<WindTurbineProbeBlockEntity> WIND_TURBINE_PROBE_BLOCK_ENTITY = register(WIND_TURBINE_PROBE_ID.getPath(), WindTurbineProbeBlockEntity::new, WIND_TURBINE_PROBE_BLOCK);
	public static BlockEntityType<WindVaneBlockEntity> WIND_VANE_BLOCK_ENTITY = register(WIND_VANE_ID.getPath(), WindVaneBlockEntity::new, WIND_VANE_BLOCK);
	public static BlockEntityType<WindCatcherBlockEntity> WIND_CATCHER_BLOCK_ENTITY = register(WIND_CATCHER_ID.getPath(), WindCatcherBlockEntity::new, WIND_CATCHER_BLOCK);
	public static BlockEntityType<RoomGaugeBlockEntity> ROOM_GAUGE_BLOCK_ENTITY = register(ROOM_GAUGE_ID.getPath(), RoomGaugeBlockEntity::new, ROOM_GAUGE_BLOCK);
	public static BlockEntityType<WindDialBlockEntity> WIND_DIAL_BLOCK_ENTITY = register(WIND_DIAL_ID.getPath(), WindDialBlockEntity::new, WIND_DIAL_BLOCK);
	*///?}

	//? fabric {
	/*public static final ResourceKey<CreativeModeTab> CUSTOM_CREATIVE_TAB_KEY = ResourceKey.create(
			BuiltInRegistries.CREATIVE_MODE_TAB.key(), Identifier.fromNamespaceAndPath(ModTemplate.MOD_ID, "creative_tab")
	);

	public static final CreativeModeTab CUSTOM_CREATIVE_TAB = net.fabricmc.fabric.api.itemgroup.v1.FabricItemGroup.builder()
			.icon(() -> new ItemStack(FAN_BLOCK))
			.title(Component.translatable("itemGroup." + ModTemplate.MOD_ID))
			.displayItems((params, output) -> {
				output.accept(FAN_BLOCK);
				output.accept(DUCT_BLOCK);
				output.accept(WIND_METER_ITEM);
				output.accept(METEOROLOGICAL_MAP_ITEM);
				output.accept(SAILBOAT_ITEM);
				output.accept(WIND_TURBINE_PROBE_BLOCK);
				output.accept(WIND_VANE_BLOCK);
				output.accept(WIND_CATCHER_BLOCK);
				output.accept(ROOM_GAUGE_BLOCK);
				output.accept(WIND_DIAL_BLOCK);
			})
			.build();
	*///?}

	//? neoforge {
	public static final DeferredHolder<CreativeModeTab, CreativeModeTab> CUSTOM_CREATIVE_TAB =
			CREATIVE_MODE_TABS.register("creative_tab", () -> CreativeModeTab.builder()
					.icon(() -> new ItemStack(FAN_BLOCK.get()))
					.title(Component.translatable("itemGroup." + ModTemplate.MOD_ID))
					.displayItems((params, output) -> {
						output.accept(FAN_BLOCK.get());
						output.accept(DUCT_BLOCK.get());
						output.accept(WIND_METER_ITEM.get());
						output.accept(METEOROLOGICAL_MAP_ITEM.get());
						output.accept(SAILBOAT_ITEM.get());
						output.accept(WIND_TURBINE_PROBE_BLOCK.get());
						output.accept(WIND_VANE_BLOCK.get());
						output.accept(WIND_CATCHER_BLOCK.get());
						output.accept(ROOM_GAUGE_BLOCK.get());
						output.accept(WIND_DIAL_BLOCK.get());
					})
					.build()
			);
	//?}

	private ModBlocks() {
		// []
	}

	public static void register(/*? neoforge { */net.neoforged.bus.api.IEventBus modEventBus/*?} */) {
		//? fabric {
		/*Registry.register(BuiltInRegistries.CREATIVE_MODE_TAB, CUSTOM_CREATIVE_TAB_KEY, CUSTOM_CREATIVE_TAB);
		 *///?}
		//? neoforge {
		BLOCKS.register(modEventBus);
		ITEMS.register(modEventBus);
		BLOCK_ENTITIES.register(modEventBus);
		CREATIVE_MODE_TABS.register(modEventBus);
		//?}
	}

	//? fabric{
	/*public static <T extends Item> T register(String name, Function<Item.Properties, T> itemFactory, Item.Properties settings) {
		ResourceKey<Item> itemKey = keyOfItem(name);
		T item = itemFactory.apply(settings.setId(itemKey));
		Registry.register(BuiltInRegistries.ITEM, itemKey, item);
		return item;
	}

	private static Block register(String name, Function<BlockBehaviour.Properties, Block> blockFactory, BlockBehaviour.Properties settings, boolean shouldRegisterItem) {
		ResourceKey<Block> blockKey = keyOfBlock(name);
		Block block = blockFactory.apply(settings.setId(blockKey));

		if (shouldRegisterItem) {
			ResourceKey<Item> itemKey = keyOfItem(name);
			BlockItem blockItem = new BlockItem(block, new Item.Properties().setId(itemKey).useBlockDescriptionPrefix());
			Registry.register(BuiltInRegistries.ITEM, itemKey, blockItem);
		}

		return Registry.register(BuiltInRegistries.BLOCK, blockKey, block);
	}

	private static ResourceKey<Block> keyOfBlock(String name) {
		return ResourceKey.create(Registries.BLOCK, Identifier.fromNamespaceAndPath(ModTemplate.MOD_ID, name));
	}

	private static ResourceKey<Item> keyOfItem(String name) {
		return ResourceKey.create(Registries.ITEM, Identifier.fromNamespaceAndPath(ModTemplate.MOD_ID, name));
	}

	private static <T extends BlockEntity> BlockEntityType<T> register(
			String name,
			net.fabricmc.fabric.api.object.builder.v1.block.entity.FabricBlockEntityTypeBuilder.Factory<? extends T> entityFactory,
			Block... blocks
	) {
		Identifier id = Identifier.fromNamespaceAndPath(ModTemplate.MOD_ID, name);
		return Registry.register(BuiltInRegistries.BLOCK_ENTITY_TYPE, id, net.fabricmc.fabric.api.object.builder.v1.block.entity.FabricBlockEntityTypeBuilder.<T>create(entityFactory, blocks).build());
	}
	*///?} neoforge{
	private static <T extends Block> DeferredBlock<T> registerBlock(String name, Function<BlockBehaviour.Properties, T> function) {
		DeferredBlock<T> toReturn = BLOCKS.registerBlock(name, function);
		registerBlockItem(name, toReturn);
		return toReturn;
	}

	private static <T extends Block> void registerBlockItem(String name, DeferredBlock<T> block) {
		ITEMS.registerItem(name, properties -> new BlockItem(block.get(), properties/*? if >=1.21.11 {*/.useBlockDescriptionPrefix()/*?}*/));
	}
	//?}
}
