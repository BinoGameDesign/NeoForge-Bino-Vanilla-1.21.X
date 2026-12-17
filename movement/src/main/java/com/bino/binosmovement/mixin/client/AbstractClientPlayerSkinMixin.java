package com.bino.binosmovement.mixin.client;

import com.bino.binosmovement.client.skin.HdSkins;
import net.minecraft.client.player.AbstractClientPlayer;
import net.minecraft.client.resources.PlayerSkin;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

// skins HD locais (client/skin/HdSkins)
@Mixin(AbstractClientPlayer.class)
public abstract class AbstractClientPlayerSkinMixin {
    @Inject(method = "getSkin", at = @At("RETURN"), cancellable = true)
    private void binosmovement$hdSkin(CallbackInfoReturnable<PlayerSkin> cir) {
        cir.setReturnValue(HdSkins.apply(((AbstractClientPlayer) (Object) this).getGameProfile().getName(), cir.getReturnValue()));
    }
}
