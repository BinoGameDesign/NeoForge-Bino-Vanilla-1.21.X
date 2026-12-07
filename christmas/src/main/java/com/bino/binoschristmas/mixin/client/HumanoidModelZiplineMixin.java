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

    @Inject(method = "setupAnim(Lnet/minecraft/world/entity/LivingEntity;FFFFF)V", at = @At("TAIL"))
    private void binoschristmas$zipline(LivingEntity e, float swing, float amount, float age, float yaw, float pitch, CallbackInfo ci) {
        if (!(e instanceof Player p)) return;
        if (p.getVehicle() instanceof com.bino.binoschristmas.sleigh.SleighEntity sl && sl.getControllingPassenger() == p) {
            // dirigindo o treno: bracos para a frente segurando as redeas, balancando com o trote e sacudindo no estalo
            float pt = age - p.tickCount;
            float flick = sl.flick(pt);
            float bob = Mth.sin(age * 0.35f) * 0.06f * (float) Math.min(1, sl.visualSpeed() * 5 + 0.2);
            float x = -0.95f + bob - flick * 0.55f;
            rightArm.xRot = x; rightArm.yRot = -0.2f; rightArm.zRot = 0.05f;
            leftArm.xRot = x; leftArm.yRot = 0.2f; leftArm.zRot = -0.05f;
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
