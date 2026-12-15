package com.bino.binoschristmas.mixin.client;

import com.bino.binoschristmas.client.golem.GolemClient;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.animal.SnowGolem;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

// Recebe os numeros de animacao do Golem de Neve (90..99) que o servidor manda pelo "evento de entidade" do jogo.
@Mixin(LivingEntity.class)
public abstract class SnowGolemEventMixin {
    @Inject(method = "handleEntityEvent", at = @At("HEAD"), cancellable = true)
    private void binos$golemAnim(byte id, CallbackInfo ci) {
        if ((Object) this instanceof SnowGolem g && id >= 90 && id <= 99) {
            GolemClient.anim(g, id);
            ci.cancel();
        }
    }
}
