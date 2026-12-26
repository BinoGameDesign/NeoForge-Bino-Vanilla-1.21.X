package com.bino.binosnatural.mixin.client;

import com.bino.binosnatural.client.AnimeSky;
import com.bino.binosnatural.client.OceanClient;
import net.minecraft.client.DeltaTracker;
import net.minecraft.client.renderer.GameRenderer;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

// Fim do desenho do mundo (a imagem do shaderpack ja esta pronta, antes do visor): com shaderpack o mar entra aqui.
@Mixin(GameRenderer.class)
public abstract class GameRendererOceanMixin {
    @Inject(method = "renderLevel", at = @At("RETURN"))
    private void binosnatural$ocean(DeltaTracker delta, CallbackInfo ci) {
        AnimeSky.afterLevel();   // antes do mar: o mar fica por cima do ceu
        OceanClient.afterLevel();
        AnimeSky.drawRays();
    }
}
