package com.bino.binoschristmas.mixin.client;

import com.bino.binoschristmas.client.golem.GolemClient;
import net.minecraft.client.model.SnowGolemModel;
import net.minecraft.client.model.geom.ModelPart;
import net.minecraft.world.entity.Entity;
import org.spongepowered.asm.mixin.Final;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

// Animacoes do Golem de Neve: zera a pose antes (o modelo do jogo nao zera sozinho o que nao usa)
// e soma as reacoes/sono depois.
@Mixin(SnowGolemModel.class)
public abstract class SnowGolemModelMixin {
    @Shadow @Final private ModelPart head;
    @Shadow @Final private ModelPart upperBody;
    @Shadow @Final private ModelPart leftArm;
    @Shadow @Final private ModelPart rightArm;

    @Inject(method = "setupAnim(Lnet/minecraft/world/entity/Entity;FFFFF)V", at = @At("HEAD"))
    private void binos$reset(Entity e, float limbSwing, float limbSwingAmount, float age, float yaw, float pitch, CallbackInfo ci) {
        head.resetPose(); upperBody.resetPose(); leftArm.resetPose(); rightArm.resetPose();
    }

    @Inject(method = "setupAnim(Lnet/minecraft/world/entity/Entity;FFFFF)V", at = @At("TAIL"))
    private void binos$anim(Entity e, float limbSwing, float limbSwingAmount, float age, float yaw, float pitch, CallbackInfo ci) {
        GolemClient.pose(e, age, head, upperBody, leftArm, rightArm);
    }
}
