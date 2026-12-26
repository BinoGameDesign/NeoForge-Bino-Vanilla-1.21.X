package com.bino.binosnatural.mixin.client;

import com.bino.binosnatural.client.AnimeSky;
import net.minecraft.client.CloudStatus;
import net.minecraft.client.Options;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

// Sem as nuvens de bloco do jogo na frente do ceu de anime. Na consulta (e nao no desenho) vale tambem com o Sodium,
// e a opcao do jogador nao muda.
@Mixin(Options.class)
public abstract class CloudsOffMixin {
    @Inject(method = "getCloudsType", at = @At("RETURN"), cancellable = true)
    private void binosnatural$noClouds(CallbackInfoReturnable<CloudStatus> cir) {
        if (AnimeSky.hideClouds) cir.setReturnValue(CloudStatus.OFF);
    }
}
