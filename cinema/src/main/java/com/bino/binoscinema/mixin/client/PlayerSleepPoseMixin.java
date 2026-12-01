package com.bino.binoscinema.mixin.client;

import com.bino.binoscinema.client.cam.SleepVisual;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.Pose;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

// Fim da cena de dormir: enquanto o jogador local e' DESENHADO (so isso), ele "esta dormindo" na cama - o desenho do
// jogo deita o modelo na direcao da cama. Fora do desenho nada muda (fisica, tamanho, servidor).
@Mixin(Entity.class)
public abstract class PlayerSleepPoseMixin {
    @Inject(method = "getPose", at = @At("HEAD"), cancellable = true, require = 0)
    private void binoscinema$pose(CallbackInfoReturnable<Pose> cir) {
        if (SleepVisual.drawing && (Object) this == net.minecraft.client.Minecraft.getInstance().player) cir.setReturnValue(Pose.SLEEPING);
    }
}
