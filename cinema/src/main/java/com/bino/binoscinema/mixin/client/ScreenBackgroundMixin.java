package com.bino.binoscinema.mixin.client;

import com.bino.binoscinema.client.cam.CineCam;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.client.gui.screens.inventory.MerchantScreen;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

// Camera de conversa: sem o escurecido/desfoque atras da tela de troca (a cena aparece inteira).
@Mixin(Screen.class)
public abstract class ScreenBackgroundMixin {
    @Inject(method = "renderTransparentBackground", at = @At("HEAD"), cancellable = true, require = 0)
    private void binoscinema$noDark(GuiGraphics g, CallbackInfo ci) {
        if ((Object) this instanceof MerchantScreen && CineCam.live()) ci.cancel();
    }

    @Inject(method = "renderBlurredBackground", at = @At("HEAD"), cancellable = true, require = 0)
    private void binoscinema$noBlur(float pt, CallbackInfo ci) {
        if ((Object) this instanceof MerchantScreen && CineCam.live()) ci.cancel();
    }
}
