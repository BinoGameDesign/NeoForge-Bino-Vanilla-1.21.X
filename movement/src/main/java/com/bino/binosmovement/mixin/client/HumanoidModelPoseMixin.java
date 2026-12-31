package com.bino.binosmovement.mixin.client;

import com.bino.binosmovement.client.MovementHooks;
import com.bino.binosmovement.client.anim.Joint;
import com.bino.binosmovement.client.anim.Locomotion;
import com.bino.binosmovement.client.anim.PlayerLife;
import com.mojang.blaze3d.vertex.PoseStack;
import net.minecraft.client.model.HumanoidModel;
import net.minecraft.world.entity.HumanoidArm;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.player.Player;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

// Pose do jogador por cima da animacao do jogo: primeiro a vida no corpo (andar, correr, parado, no ar), depois o que
// outros mods registraram (golpes e rolamento do Combat).
// (o PlayerModel copia mangas/jaqueta depois deste ponto, entao elas acompanham)
@Mixin(HumanoidModel.class)
public abstract class HumanoidModelPoseMixin<T extends LivingEntity> {
    @Inject(method = "setupAnim(Lnet/minecraft/world/entity/LivingEntity;FFFFF)V", at = @At("TAIL"), require = 0)
    private void binosmovement$pose(T entity, float limbSwing, float limbSwingAmount, float ageInTicks, float netHeadYaw,
                                    float headPitch, CallbackInfo ci) {
        if (entity instanceof Player p) {
            HumanoidModel<?> m = (HumanoidModel<?>) (Object) this;
            // animacoes do dia a dia do Blockbench; sem elas (ou na guarda de combate), a vida procedural
            if (!Locomotion.pose(m, p, ageInTicks, netHeadYaw, headPitch)) {
                Joint.clear(m.body, m.rightArm, m.leftArm, m.rightLeg, m.leftLeg);
                // (30/11) sem a animacao do Blockbench (na agua, nadando, voando...): as posicoes que ela mexeu e que o
                // jogo nao zera (x/z do tronco e da cabeca, x das pernas) voltam ao lugar - antes, entrando na agua,
                // as pernas ficavam onde a ultima pose deixou e pareciam separadas do corpo
                m.body.x = 0f; m.body.z = 0f; m.head.x = 0f; m.head.z = 0f;
                m.rightLeg.x = -1.9f; m.leftLeg.x = 1.9f;
                PlayerLife.pose(m, p, limbSwing, limbSwingAmount, ageInTicks);
            }
            for (MovementHooks.BodyPoser poser : MovementHooks.POSERS) poser.pose(m, p);
            m.hat.copyFrom(m.head);   // a camada do cabelo/chapeu segue a cabeca (o jogo copia antes deste ponto)
        }
    }

    @Inject(method = "translateToHand", at = @At("TAIL"))
    private void binosmovement$hand(HumanoidArm side, PoseStack ps, CallbackInfo ci) {
        HumanoidModel<?> m = (HumanoidModel<?>) (Object) this;
        Joint.toHand(ps, side == HumanoidArm.RIGHT ? m.rightArm : m.leftArm);
    }
}
