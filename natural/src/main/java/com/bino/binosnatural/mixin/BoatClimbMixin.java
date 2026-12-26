package com.bino.binosnatural.mixin;

import com.bino.binosnatural.water.Currents;
import net.minecraft.world.entity.vehicle.Boat;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

// Embaixo de agua corrente o barco do jogo afunda e derruba quem esta nele. Numa queda pequena ele boia, e assim sobe (26/12).
@Mixin(Boat.class)
public abstract class BoatClimbMixin {
    @Inject(method = "isUnderwater", at = @At("RETURN"), cancellable = true)
    private void binosnatural$climb(CallbackInfoReturnable<Boat.Status> cir) {
        Boat boat = (Boat) (Object) this;
        if (cir.getReturnValue() == Boat.Status.UNDER_FLOWING_WATER && Currents.smallFall(boat.level(), boat.blockPosition())) cir.setReturnValue(null);
    }
}
