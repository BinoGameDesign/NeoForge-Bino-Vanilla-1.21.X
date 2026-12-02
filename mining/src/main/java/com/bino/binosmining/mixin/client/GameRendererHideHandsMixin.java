package com.bino.binosmining.mixin.client;

import com.bino.binosmining.client.MiningClientHooks;
import net.minecraft.client.renderer.GameRenderer;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

// Durante as cenas (Mesa de Lapidacao, bancada, bau) nao desenha nada da mao em primeira pessoa.
// O RenderHandEvent so pega a mao do jogo; mods como o Punchy desenham a mao por outro caminho,
// entao cortamos aqui, no comeco do desenho da mao inteira. Prioridade baixa = roda antes dos outros mods.
@Mixin(value = GameRenderer.class, priority = 100)
public class GameRendererHideHandsMixin {
    @Inject(method = "renderItemInHand", at = @At("HEAD"), cancellable = true, require = 0)
    private void binosmining$hideHandsInScene(CallbackInfo ci) {
        if (MiningClientHooks.hideHands()) ci.cancel();
    }
}
