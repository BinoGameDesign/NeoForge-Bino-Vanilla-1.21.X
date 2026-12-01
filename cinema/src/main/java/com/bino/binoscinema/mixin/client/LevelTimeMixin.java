package com.bino.binoscinema.mixin.client;

import com.bino.binoscinema.client.cam.TimeLapse;
import net.minecraft.world.level.Level;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

// "Tempo passando" ao dormir: so no mundo do cliente, a hora usada para desenhar o ceu e a luz vira a hora de mentira
// do TimeLapse (o servidor e a hora de verdade nao mudam).
@Mixin(Level.class)
public abstract class LevelTimeMixin {
    @Inject(method = "dayTime", at = @At("HEAD"), cancellable = true, require = 0)
    private void binoscinema$lapse(CallbackInfoReturnable<Long> cir) {
        if (TimeLapse.active && ((Level) (Object) this).isClientSide()) cir.setReturnValue(TimeLapse.fake);
    }
}
