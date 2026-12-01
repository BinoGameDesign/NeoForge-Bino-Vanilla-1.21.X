package com.bino.binoscinema.mixin.client;

import com.bino.binoscinema.client.cam.CineCam;
import net.minecraft.client.renderer.GameRenderer;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

// Durante uma cena de camera a mao/item da primeira pessoa nao aparece.
@Mixin(GameRenderer.class)
public abstract class CinemaHandMixin {
    @Inject(method = "renderItemInHand", at = @At("HEAD"), cancellable = true, require = 0)
    private void binoscinema$hand(CallbackInfo ci) {
        if (CineCam.hideHand()) ci.cancel();
    }
}
