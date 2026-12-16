package com.aerodynamics4mc.mixin;

import com.aerodynamics4mc.runtime.AeroBlockBehaviors;
import net.minecraft.core.BlockPos;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.level.block.entity.CampfireBlockEntity;
import net.minecraft.world.level.block.state.BlockState;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

/** Vanilla already ticks each loaded, lit campfire. No separate world or block entity scan. */
@Mixin(CampfireBlockEntity.class)
abstract class CampfireDraftMixin {
    @Inject(method = "cookTick", at = @At("TAIL"))
    private static void a4mc$draft(
            //? >=1.21.11 {
            ServerLevel world, BlockPos pos, BlockState state, CampfireBlockEntity fire,
            net.minecraft.world.item.crafting.RecipeManager.CachedCheck<?, ?> recipes,
            //?} else {
            /*net.minecraft.world.level.Level world, BlockPos pos, BlockState state, CampfireBlockEntity fire,
            *///?}
            CallbackInfo ci) {
        //? >=1.21.11 {
        AeroBlockBehaviors.campfireTick(world,pos);
        //?} else {
        /*if (world instanceof ServerLevel server) AeroBlockBehaviors.campfireTick(server,pos);
        *///?}
    }
}
