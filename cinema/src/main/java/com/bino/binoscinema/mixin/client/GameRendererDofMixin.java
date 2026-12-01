package com.bino.binoscinema.mixin.client;

import com.bino.binoscinema.client.DepthOfField;
import net.minecraft.client.DeltaTracker;
import net.minecraft.client.renderer.GameRenderer;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

// Profundidade de campo: aplicada depois do mundo (e do shaderpack, se houver) e antes da mao/item da primeira pessoa
// e do visor - a mao e o HUD ficam nitidos.
@Mixin(GameRenderer.class)
public abstract class GameRendererDofMixin {
    @Inject(method = "renderLevel", at = @At(value = "INVOKE",
            target = "Lnet/minecraft/client/renderer/GameRenderer;renderItemInHand(Lnet/minecraft/client/Camera;FLorg/joml/Matrix4f;)V"),
            require = 0)
    private void binoscinema$dof(DeltaTracker dt, CallbackInfo ci) {
        DepthOfField.apply(dt.getGameTimeDeltaPartialTick(false));
    }
}
