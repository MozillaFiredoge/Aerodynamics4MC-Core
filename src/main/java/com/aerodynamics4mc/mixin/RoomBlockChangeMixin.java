package com.aerodynamics4mc.mixin;

import com.aerodynamics4mc.runtime.AeroBlockBehaviors;
import net.minecraft.core.BlockPos;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.chunk.LevelChunk;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

/** Observe committed writes, including redstone and setBlock calls without neighbor updates. */
@Mixin(LevelChunk.class)
abstract class RoomBlockChangeMixin {
    @Inject(method = "setBlockState", at = @At("RETURN"))
    private void a4mc$roomChanged(BlockPos pos, BlockState state,
                                   //? >=1.21.11 {
                                   int flags,
                                   //?} else {
                                   /*boolean moving,
                                   *///?}
                                   CallbackInfoReturnable<BlockState> cir) {
        BlockState previous = cir.getReturnValue();
        if (previous != null && previous != state
                && ((LevelChunk) (Object) this).getLevel() instanceof ServerLevel world
                && world.getServer().isSameThread()) {
            AeroBlockBehaviors.blockChanged(world, pos, previous, state);
        }
    }
}
