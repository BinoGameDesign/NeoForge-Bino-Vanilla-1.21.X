package com.bino.binoscinema.mixin.client;

import com.bino.binoscinema.client.cam.PhotoMoment;
import net.minecraft.client.gui.components.toasts.AdvancementToast;
import net.minecraft.client.gui.components.toasts.Toast;
import net.minecraft.client.gui.components.toasts.ToastComponent;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

// Foto da conquista: o aviso de conquista dispara o clique da camera.
@Mixin(ToastComponent.class)
public abstract class ToastPhotoMixin {
    @Inject(method = "addToast", at = @At("HEAD"), require = 0)
    private void binoscinema$photo(Toast toast, CallbackInfo ci) {
        if (toast instanceof AdvancementToast) PhotoMoment.trigger();
    }
}
