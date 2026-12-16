package com.aerodynamics4mc.mixin;

import com.aerodynamics4mc.runtime.AeroServerRuntime;
import net.minecraft.core.BlockPos;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.biome.Biome;
import net.minecraft.world.level.block.state.BlockState;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Unique;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

import java.util.ArrayDeque;

@Mixin(Level.class)
abstract class ServerWorldBlockStateMixin {
    @Unique
    private static final ThreadLocal<ArrayDeque<ChangeContext>> A4MC_BLOCK_CHANGE_STACK =
            ThreadLocal.withInitial(ArrayDeque::new);

    //? >=1.21.11 {
    @Inject(method = "precipitationAt", at = @At("HEAD"), cancellable = true)
    private void a4mc$useLocalPrecipitation(BlockPos pos, CallbackInfoReturnable<Biome.Precipitation> cir) {
        Biome.Precipitation precipitation = a4mc$localPrecipitation(pos);
        if (precipitation != null) {
            cir.setReturnValue(precipitation);
        }
    }
    //?} <1.21.11 {
    /*@Inject(method = "isRainingAt", at = @At("HEAD"), cancellable = true)
    private void a4mc$useLocalRain(BlockPos pos, CallbackInfoReturnable<Boolean> cir) {
        Biome.Precipitation precipitation = a4mc$localPrecipitation(pos);
        if (precipitation != null) {
            cir.setReturnValue(precipitation == Biome.Precipitation.RAIN);
        }
    }
    *///?}

    @Unique
    private Biome.Precipitation a4mc$localPrecipitation(BlockPos pos) {
        return (Object) this instanceof ServerLevel world
                ? AeroServerRuntime.getInstance().localPrecipitationAt(world, pos) : null;
    }

    @Inject(
            method = "setBlockAndUpdate(Lnet/minecraft/core/BlockPos;Lnet/minecraft/world/level/block/state/BlockState;)Z",
            at = @At("HEAD")
    )
    private void a4mc$captureOldState(
            BlockPos blockPos, BlockState blockState, CallbackInfoReturnable<Boolean> cir
    ) {
        if (!((Object) this instanceof ServerLevel world)) {
            return;
        }
        A4MC_BLOCK_CHANGE_STACK.get().push(new ChangeContext(blockPos.immutable(), world.getBlockState(blockPos)));
    }

    @Inject(
            method = "setBlockAndUpdate(Lnet/minecraft/core/BlockPos;Lnet/minecraft/world/level/block/state/BlockState;)Z",
            at = @At("RETURN")
    )
    private void a4mc$notifyBlockChange(
            BlockPos blockPos, BlockState blockState, CallbackInfoReturnable<Boolean> cir
    ) {
        ArrayDeque<ChangeContext> stack = A4MC_BLOCK_CHANGE_STACK.get();
        ChangeContext context = stack.isEmpty() ? null : stack.pop();
        if (stack.isEmpty()) {
            A4MC_BLOCK_CHANGE_STACK.remove();
        }
        if (context == null || !cir.getReturnValueZ()) {
            return;
        }
        if (!((Object) this instanceof ServerLevel world)) {
            return;
        }
        AeroServerRuntime.notifyBlockStateChanged(world, context.pos(), context.oldState(), world.getBlockState(context.pos()));
    }

    @Unique
    private record ChangeContext(BlockPos pos, BlockState oldState) {
    }
}
