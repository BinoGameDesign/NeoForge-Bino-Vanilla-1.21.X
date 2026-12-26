package com.bino.binosdistant.mixin.client;

import com.bino.binosdistant.DistantConfig;
import com.bino.binosdistant.client.Haze;
import com.bino.binosdistant.client.LodRenderer;
import net.minecraft.client.DeltaTracker;
import net.minecraft.client.renderer.GameRenderer;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

// O jogo corta tudo que passa de 4 vezes a distancia dele: o corte vai para depois do terreno distante.
// prioridade maior que a do Natural+: a nevoa entra depois do ceu dele
@Mixin(value = GameRenderer.class, priority = 1100)
public abstract class GameRendererMixin {
    @Inject(method = "renderLevel", at = @At("RETURN"))
    private void binosdistant$haze(DeltaTracker delta, CallbackInfo ci) { Haze.afterLevel(); }

    @Inject(method = "getDepthFar", at = @At("RETURN"), cancellable = true)
    private void binosdistant$far(CallbackInfoReturnable<Float> cir) {
        if (LodRenderer.active()) cir.setReturnValue(Math.max(cir.getReturnValue(), DistantConfig.blocks() * 4f));
    }
}
