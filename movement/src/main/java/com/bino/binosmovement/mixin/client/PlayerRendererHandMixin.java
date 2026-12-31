package com.bino.binosmovement.mixin.client;

import com.mojang.blaze3d.vertex.PoseStack;
import net.minecraft.client.model.geom.ModelPart;
import net.minecraft.client.player.AbstractClientPlayer;
import net.minecraft.client.renderer.MultiBufferSource;
import net.minecraft.client.renderer.entity.player.PlayerRenderer;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

// O braco da primeira pessoa (mapa, cenas dos outros mods) sai do mesmo modelo do corpo: sem isto ele levava junto a
// posicao, a escala e a dobra da animacao. 0.1 = o giro que o jogo da ao braco parado.
@Mixin(PlayerRenderer.class)
public abstract class PlayerRendererHandMixin {
    @Inject(method = "renderHand", at = @At(value = "INVOKE", target = "Lnet/minecraft/client/model/PlayerModel;setupAnim(Lnet/minecraft/world/entity/LivingEntity;FFFFF)V", shift = At.Shift.AFTER))
    private void binosmovement$plainArm(PoseStack ps, MultiBufferSource buffer, int light, AbstractClientPlayer player, ModelPart arm,
                                        ModelPart sleeve, CallbackInfo ci) {
        arm.resetPose();
        arm.zRot = arm.x < 0f ? 0.1f : -0.1f;
        sleeve.resetPose();
        arm.y = sleeve.y = 2f;   // (o braco fino nasce em 2,5; o jogo desenha em 2)
        sleeve.zRot = arm.zRot;
    }
}
