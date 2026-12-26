package com.bino.binosdistant.mixin.client;

import com.bino.binosdistant.DistantConfig;
import com.bino.binosdistant.client.LodRenderer;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Pseudo;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

// "far", a distancia que o Iris informa ao shaderpack: quase todo pack fecha a nevoa nela.
@Pseudo
@Mixin(targets = "net.irisshaders.iris.uniforms.CameraUniforms", remap = false)
public abstract class IrisFarMixin {
    @Inject(method = "getRenderDistanceInBlocks", at = @At("RETURN"), cancellable = true, remap = false)
    private static void binosdistant$far(CallbackInfoReturnable<Integer> cir) {
        if (DistantConfig.packFar() && LodRenderer.active()) cir.setReturnValue(Math.max(cir.getReturnValue(), DistantConfig.blocks()));
    }
}
