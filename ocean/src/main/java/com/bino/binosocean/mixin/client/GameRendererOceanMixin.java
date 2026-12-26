package com.bino.binosocean.mixin.client;

import com.bino.binosocean.client.OceanClient;
import net.minecraft.client.DeltaTracker;
import net.minecraft.client.renderer.GameRenderer;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

// Fim do desenho do mundo (a imagem do shaderpack ja esta pronta, antes do visor): com shaderpack o mar entra aqui.
// Prioridade maior que a do Natural+: o mar fica por cima do ceu de anime.
@Mixin(value = GameRenderer.class, priority = 1100)
public abstract class GameRendererOceanMixin {
    @Inject(method = "renderLevel", at = @At("RETURN"))
    private void binosocean$ocean(DeltaTracker delta, CallbackInfo ci) {
        OceanClient.afterLevel();
    }
}
