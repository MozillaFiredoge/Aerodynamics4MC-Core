package com.aerodynamics4mc.mixin;

import com.aerodynamics4mc.content.ArrowFlight;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.EntityType;
//? >=1.21.11 {
import net.minecraft.world.entity.projectile.arrow.AbstractArrow;
//?} else {
/*import net.minecraft.world.entity.projectile.AbstractArrow;
*///?}
import net.minecraft.world.item.Items;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.Unique;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

import java.util.function.Consumer;

@Mixin(AbstractArrow.class)
abstract class ArrowFlightMixin {
    //? >=1.21.11 {
    @Shadow protected abstract boolean isInGround();
    //?} else {
    /*@Shadow protected boolean inGround;
    *///?}
    @Unique private boolean a4mc$checked;
    @Unique private Consumer<Entity> a4mc$flight;

    @Inject(method = "tick", at = @At("HEAD"))
    private void a4mc$applyCrosswind(CallbackInfo ci) {
        AbstractArrow arrow = (AbstractArrow) (Object) this;
        if (!a4mc$checked) {
            a4mc$checked = true;
            if (arrow.tickCount <= 1 && !arrow.level().isClientSide() && arrow.getType() == EntityType.ARROW
                    && arrow.getWeaponItem() != null && arrow.getWeaponItem().is(Items.BOW)
                    && arrow.getPickupItemStackOrigin().is(Items.ARROW)
                    && arrow.getOwner() instanceof ServerPlayer player) {
                a4mc$flight = ArrowFlight.start(player);
            }
        }
        if (a4mc$flight == null) return;
        //? >=1.21.11 {
        boolean stuck = isInGround();
        //?} else {
        /*boolean stuck = inGround;
        *///?}
        if (arrow.tickCount >= 30 || stuck || arrow.isInWater() || arrow.isNoPhysics() || arrow.isNoGravity()) {
            a4mc$flight = null;
            return;
        }
        a4mc$flight.accept(arrow);
    }
}
