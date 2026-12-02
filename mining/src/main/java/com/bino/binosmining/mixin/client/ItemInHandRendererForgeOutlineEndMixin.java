package com.bino.binosmining.mixin.client;

import com.bino.binosmining.client.gear.ForgeOutline;
import net.minecraft.client.renderer.ItemInHandRenderer;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

// Fim do desenho das maos. Prioridade alta = aplicado por ultimo = roda depois dos outros no RETURN
// (o Punchy desenha o braco e o item dele justamente no RETURN do renderHandsWithItems).
@Mixin(value = ItemInHandRenderer.class, priority = 3000)
public class ItemInHandRendererForgeOutlineEndMixin {
    @Inject(method = "renderHandsWithItems", at = @At("RETURN"), require = 0)
    private void binosmining$handsEnd(CallbackInfo ci) {
        ForgeOutline.handsEnd();
    }
}
