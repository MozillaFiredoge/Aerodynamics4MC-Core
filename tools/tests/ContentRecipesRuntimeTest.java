package com.aerodynamics4mc.runtime;

import java.util.List;
import net.minecraft.advancements.CriteriaTriggers;
import net.minecraft.core.BlockPos;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.item.crafting.CraftingInput;
import net.minecraft.world.item.crafting.RecipeType;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.phys.AABB;

public final class ContentRecipesRuntimeTest {
    public static void run(ServerLevel level) {
        var player = new WindTunnelRuntimeTest.TestPlayer(level);
        var wool = new ItemStack(Items.WHITE_WOOL);
        var stick = new ItemStack(Items.STICK);
        var oak = new ItemStack(Items.OAK_PLANKS);
        var birch = new ItemStack(Items.BIRCH_PLANKS);
        var empty = ItemStack.EMPTY;
        ItemStack boat = craft(level, player, "sailboat", wool,
                List.of(empty, wool, empty, empty, stick, empty, oak, birch, oak));

        var feather = new ItemStack(Items.FEATHER);
        var compass = new ItemStack(Items.COMPASS);
        ItemStack meter = craft(level, player, "wind_meter", compass,
                List.of(feather, feather, feather, feather, compass, feather, feather, feather, feather));
        var paper = new ItemStack(Items.PAPER);
        craft(level, player, "meteorological_map", meter,
                List.of(paper, paper, paper, paper, meter, paper, paper, paper, paper));
        var iron = new ItemStack(Items.IRON_INGOT);
        var copper = new ItemStack(Items.COPPER_INGOT);
        var dust = new ItemStack(Items.REDSTONE);
        var torch = new ItemStack(Items.REDSTONE_TORCH);
        var nugget = new ItemStack(Items.IRON_NUGGET);
        var fan = craft(level, player, "fan", dust, List.of(empty, iron, empty, oak, dust, birch, empty, iron, empty));
        var ducts = craft(level, player, "duct", copper, List.of(empty, copper, empty, copper, empty, copper, empty, copper, empty));
        var duct = ducts.copyWithCount(1);
        craft(level, player, "wind_catcher", duct, List.of(copper, copper, copper, duct, empty, duct, empty, empty, empty));
        var glass = new ItemStack(Items.GLASS);
        craft(level, player, "room_gauge", glass, List.of(copper, glass, copper, copper, dust, copper, empty, empty, empty));
        var probe = craft(level, player, "wind_turbine_probe", torch, List.of(empty, torch, empty, copper, copper, copper, empty, empty, empty));
        var vane = craft(level, player, "wind_vane", feather, List.of(feather, nugget, nugget, empty, stick, empty, empty, empty, empty));
        craft(level, player, "wind_dial", vane, List.of(copper, glass, copper, dust, vane, dust, copper, copper, copper));
        launchSailboat(level, player, boat);
        WindTunnelRuntimeTest.run(level, player, fan, ducts, probe, meter);
        System.out.println("CONTENT_RECIPES_PASS: ten crafting outputs, recipe-book unlocks and survival boat placement");
    }

    private static ItemStack craft(ServerLevel level, ServerPlayer player, String name,
                                   ItemStack unlockItem, List<ItemStack> grid) {
        var input = CraftingInput.of(3, 3, grid);
        var holder = level.getServer().getRecipeManager().getRecipeFor(RecipeType.CRAFTING, input, level)
                .orElseThrow(() -> new AssertionError("No crafting recipe matched " + name));
        ItemStack result = holder.value().assemble(input, level.registryAccess());
        int expectedCount = name.equals("duct") ? 8 : name.equals("wind_catcher") ? 2 : 1;
        if (result.getCount() != expectedCount || !BuiltInRegistries.ITEM.getKey(result.getItem()).toString().equals("aerodynamics4mc:" + name)) {
            throw new AssertionError("Unexpected crafting output for " + name + ": " + result);
        }
        if (player.getRecipeBook().contains(holder.id())) {
            throw new AssertionError("Recipe unlocked before acquiring its ingredient: " + name);
        }
        player.getInventory().add(unlockItem.copy());
        CriteriaTriggers.INVENTORY_CHANGED.trigger(player, player.getInventory(), unlockItem);
        if (!player.getRecipeBook().contains(holder.id())) {
            throw new AssertionError("Ingredient did not unlock " + name);
        }
        return result;
    }

    private static void launchSailboat(ServerLevel level, ServerPlayer player, ItemStack boat) {
        BlockPos water = WindTunnelRuntimeTest.fixture(level, 0, 300, 0);
        level.setBlockAndUpdate(water, Blocks.WATER.defaultBlockState());
        player.setPos(water.getX() + 0.5, water.getY() + 1.5, water.getZ() + 0.5);
        player.setXRot(90);
        player.setItemInHand(InteractionHand.MAIN_HAND, boat);
        boat.getItem().use(level, player, InteractionHand.MAIN_HAND);
        var boats = level.getEntities(player, new AABB(water).inflate(3), entity ->
                BuiltInRegistries.ENTITY_TYPE.getKey(entity.getType()).toString().equals("aerodynamics4mc:sailboat"));
        if (!boat.isEmpty() || boats.size() != 1) {
            throw new AssertionError("Placing a crafted sailboat must consume it and spawn one boat");
        }
        SailingRuntimeTest.run((com.aerodynamics4mc.vehicle.SailboatEntity) boats.getFirst(), player);
    }
}
