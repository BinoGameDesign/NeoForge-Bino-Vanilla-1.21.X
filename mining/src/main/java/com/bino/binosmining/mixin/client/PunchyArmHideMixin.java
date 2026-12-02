package com.bino.binosmining.mixin.client;

import com.bino.binosmining.client.MiningClientHooks;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Pseudo;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

// Compatibilidade com o Punchy (mod de outra pessoa, opcional): o braco dele nao aparece durante as nossas cenas.
// @Pseudo + require = 0: sem o Punchy instalado (ou se o nome mudar numa versao nova) isto so nao faz nada.
@Pseudo
@Mixin(targets = "punchy.client.render.PunchyArmRenderer", remap = false)
public class PunchyArmHideMixin {
    @Inject(method = "renderArm", at = @At("HEAD"), cancellable = true, require = 0, remap = false)
    private static void binosmining$hideInScene(CallbackInfo ci) {
        if (MiningClientHooks.hideHands()) ci.cancel();
    }
}
