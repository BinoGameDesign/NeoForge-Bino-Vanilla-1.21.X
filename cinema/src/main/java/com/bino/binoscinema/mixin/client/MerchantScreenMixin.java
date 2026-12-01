package com.bino.binoscinema.mixin.client;

import com.bino.binoscinema.CinemaConfig;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.client.gui.screens.inventory.MerchantScreen;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

// Camera de conversa (30/11): a tela de troca vai para a direita (a esquerda fica para o jogador e o aldeao).
// Truque: a tela "acha" que e' mais larga, entao o meio dela (onde a troca e' centrada) cai mais para a direita;
// tudo (desenho e cliques) usa a mesma conta, entao continua funcionando. O jogo refaz a largura a cada init.
@Mixin(MerchantScreen.class)
public abstract class MerchantScreenMixin {
    private static final int IMAGE_W = 276, MARGIN = 8;

    @Inject(method = "init", at = @At("HEAD"), require = 0)
    private void binoscinema$right(CallbackInfo ci) {
        if (!CinemaConfig.tradeCam()) return;
        Screen s = (Screen) (Object) this;
        int w = s.width;
        if (w >= IMAGE_W + 160) s.width = 2 * w - IMAGE_W - 2 * MARGIN;
    }
}
