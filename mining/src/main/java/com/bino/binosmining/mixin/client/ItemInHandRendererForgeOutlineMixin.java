package com.bino.binosmining.mixin.client;

import com.bino.binosmining.client.MiningClientHooks;
import com.bino.binosmining.client.gear.ForgeOutline;
import net.minecraft.client.renderer.ItemInHandRenderer;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

// Desenho das maos em 1a pessoa (o jogo chama aqui; o Iris/shaderpack tambem, na passada dele; o Punchy por dentro).
//  - marca "estamos desenhando a mao": o contorno da forja usa o caminho da mao mesmo quando o item vem com contexto
//    de 3a pessoa (o Punchy faz isso);
//  - durante as cenas (Lapidacao, bancada, bigorna, bau) nao desenha nada: pega tambem o caminho do shaderpack,
//    que nao passa pelo GameRenderer.renderItemInHand.
// O fim (handsEnd) fica no ItemInHandRendererForgeOutlineEndMixin, com prioridade alta, para rodar DEPOIS do Punchy.
@Mixin(value = ItemInHandRenderer.class, priority = 100)
public class ItemInHandRendererForgeOutlineMixin {
    @Inject(method = "renderHandsWithItems", at = @At("HEAD"), cancellable = true, require = 0)
    private void binosmining$handsBegin(CallbackInfo ci) {
        if (MiningClientHooks.hideHands()) { ci.cancel(); return; }
        ForgeOutline.handsBegin();
    }
}
