package com.bino.binoschristmas.mixin.client;

import com.bino.binoschristmas.client.ZiplineClient;
import net.minecraft.client.model.HumanoidModel;
import net.minecraft.client.model.geom.ModelPart;
import net.minecraft.util.Mth;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.player.Player;
import org.spongepowered.asm.mixin.Final;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

// Treno: bracos nas redeas. Tirolesa: bracos para cima segurando a bengala no cabo e pernas balancando (o PlayerModel copia para as mangas depois)
@Mixin(value = HumanoidModel.class, priority = 2000)
public abstract class HumanoidModelZiplineMixin {
    @Shadow @Final public ModelPart rightArm;
    @Shadow @Final public ModelPart leftArm;
    @Shadow @Final public ModelPart rightLeg;
    @Shadow @Final public ModelPart leftLeg;
    @Shadow @Final public ModelPart head;
    @Shadow @Final public ModelPart hat;

    @Inject(method = "setupAnim(Lnet/minecraft/world/entity/LivingEntity;FFFFF)V", at = @At("TAIL"))
    private void binoschristmas$zipline(LivingEntity e, float swing, float amount, float age, float yaw, float pitch, CallbackInfo ci) {
        if (!(e instanceof Player p)) return;
        if (p.getVehicle() instanceof com.bino.binoschristmas.sleigh.SleighEntity sl) {
            float pt = age - p.tickCount;
            float b = sl.boarding(p, pt);
            if (b < 1) { binoschristmas$board(b, age); return; }
        }
        if (p.getVehicle() instanceof com.bino.binoschristmas.sleigh.SleighEntity sl && sl.getControllingPassenger() == p) {
            float pt = age - p.tickCount;
            // dirigindo o treno: bracos nas redeas pelas animacoes do Blockbench (player_sleigh.bbmodel; ReinPose.poseArms).
            // As redeas saem da mao nessa mesma conta
            rightArm.xRot = rightArm.yRot = rightArm.zRot = leftArm.xRot = leftArm.yRot = leftArm.zRot = 0;
            com.bino.binoschristmas.client.sleigh.ReinPose.poseArms(p, sl, pt, rightArm, leftArm, false);
            return;
        }
        // (07/12) carregando a bola doce: braco da bengala erguido para tras da cabeca (pronto para arremessar)
        // (07/12) braco para a frente e um pouco para cima: assim a bengala fica EM PE, reta (com o braco la em cima ela
        // apontava para tras). No busto do visor do Vanilla+ nao (a bengala atravessava a cabeca)
        float k = com.bino.binoschristmas.client.CaneClient.inGui() ? 0f : com.bino.binoschristmas.client.CaneClient.raise(p);
        if (k > 0f) {
            rightArm.xRot = Mth.lerp(k, rightArm.xRot, -1.75f + Mth.sin(age * 0.3f) * 0.04f);
            rightArm.yRot = Mth.lerp(k, rightArm.yRot, -0.1f);
            rightArm.zRot = Mth.lerp(k, rightArm.zRot, 0f);
            leftArm.xRot = Mth.lerp(k, leftArm.xRot, -0.6f);
            leftArm.yRot = Mth.lerp(k, leftArm.yRot, 0.4f);
            return;
        }
        if (!ZiplineClient.riding(p)) return;
        binoschristmas$hangZipline(age);
    }

    // (18/12) subindo no treno (b = 0..1, mesmas fases do SleighEntity.boardPath): anda ate o patim com as maos na
    // lateral, levanta a perna por cima e senta (a ultima fase mistura com a pose de sentado do jogo).
    // O corpo vira de lado para o treno no SleighRiderPose.
    private void binoschristmas$board(float b, float age) {
        // animacao "board" do player_sleigh.bbmodel (comeca em pe e termina na pose de sentado do jogo)
        for (ModelPart m : new ModelPart[]{rightArm, leftArm, rightLeg, leftLeg}) m.xRot = m.yRot = m.zRot = 0;
        com.bino.binoschristmas.client.sleigh.BoneAnim.apply(com.bino.binoschristmas.client.sleigh.PlayerSleighAnimations.BOARD,
                b * com.bino.binoschristmas.client.sleigh.PlayerSleighAnimations.BOARD.lengthInSeconds(),
                n -> switch (n) { case "right_arm" -> rightArm; case "left_arm" -> leftArm; case "right_leg" -> rightLeg; case "left_leg" -> leftLeg; default -> null; }, 1f);
        head.yRot *= com.bino.binoschristmas.sleigh.SleighEntity.smooth((b - 0.7f) / 0.3f);   // de lado para o treno: olha para onde o corpo vai
        hat.copyFrom(head);
    }

    private void binoschristmas$hangZipline(float age) {
        // (07/12) as duas maos apontam para a haste da bengala (em cima da cabeca, um tiquinho para a esquerda)
        rightArm.xRot = (float) -Math.PI + 0.1f;
        rightArm.yRot = 0f;
        rightArm.zRot = 0.45f;
        leftArm.xRot = (float) -Math.PI + 0.15f;
        leftArm.yRot = 0f;
        leftArm.zRot = -0.3f;
        float sw = Mth.sin(age * 0.25f) * 0.18f;
        rightLeg.xRot = 0.25f + sw;
        leftLeg.xRot = 0.1f - sw;
        rightLeg.zRot = leftLeg.zRot = 0f;
    }
}
