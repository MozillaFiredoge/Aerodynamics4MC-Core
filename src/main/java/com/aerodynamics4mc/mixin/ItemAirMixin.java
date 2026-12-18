package com.aerodynamics4mc.mixin;

import com.aerodynamics4mc.content.ItemAir;
import net.minecraft.world.entity.item.ItemEntity;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Unique;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

@Mixin(ItemEntity.class)
abstract class ItemAirMixin implements ItemAir.Carrier {
    @Unique private ItemAir a4mc$motion;

    @Override
    public ItemAir a4mc$air() {
        return a4mc$motion;
    }

    @Override
    public void a4mc$air(ItemAir motion) {
        a4mc$motion = motion;
    }

    @Inject(method = "tick", at = @At("HEAD"))
    private void a4mc$windBeforeGravity(CallbackInfo ci) {
        ItemAir.tick((ItemEntity) (Object) this);
    }

    @Inject(method = "tick", at = @At("TAIL"))
    private void a4mc$rememberClientMotion(CallbackInfo ci) {
        if (a4mc$motion == null) return;
        ItemEntity item = (ItemEntity) (Object) this;
        if (item.level().isClientSide()) a4mc$motion.afterMove(item);
    }
}
