package com.bino.binosnatural.mixin.client;

import com.bino.binosnatural.client.AnimeSky;
import net.minecraft.client.DeltaTracker;
import net.minecraft.client.renderer.GameRenderer;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

// Fim do desenho do mundo (a imagem do shaderpack ja esta pronta, antes do visor): com shaderpack o ceu entra aqui.
@Mixin(GameRenderer.class)
public abstract class GameRendererSkyMixin {
    @Inject(method = "renderLevel", at = @At("RETURN"))
    private void binosnatural$sky(DeltaTracker delta, CallbackInfo ci) {
        AnimeSky.afterLevel();
        AnimeSky.drawRays();
    }
}
