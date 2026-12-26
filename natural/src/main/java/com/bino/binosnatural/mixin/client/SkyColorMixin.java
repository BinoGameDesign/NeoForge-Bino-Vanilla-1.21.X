package com.bino.binosnatural.mixin.client;

import com.bino.binosnatural.client.AnimeSky;
import net.minecraft.client.multiplayer.ClientLevel;
import net.minecraft.world.phys.Vec3;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

// Cor do ceu do jogo puxada para o azul do ceu de anime. O shaderpack usa essa cor na neblina e no reflexo da agua.
@Mixin(ClientLevel.class)
public abstract class SkyColorMixin {
    @Inject(method = "getSkyColor", at = @At("RETURN"), cancellable = true)
    private void binosnatural$skyColor(Vec3 pos, float pt, CallbackInfoReturnable<Vec3> cir) {
        cir.setReturnValue(AnimeSky.skyColor((ClientLevel) (Object) this, pt, cir.getReturnValue()));
    }

    // sol atras de uma nuvem: a luz do dia cai um pouco
    @Inject(method = "getSkyDarken", at = @At("RETURN"), cancellable = true)
    private void binosnatural$dimDay(float pt, CallbackInfoReturnable<Float> cir) {
        cir.setReturnValue(AnimeSky.dimDay((ClientLevel) (Object) this, cir.getReturnValue()));
    }
}
