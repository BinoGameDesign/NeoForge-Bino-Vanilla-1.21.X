package com.bino.binoschristmas.mixin.client;

import com.bino.binoschristmas.client.coat.SnowArmor;
import com.mojang.blaze3d.vertex.PoseStack;
import net.minecraft.client.renderer.MultiBufferSource;
import net.minecraft.client.renderer.entity.layers.HumanoidArmorLayer;
import net.minecraft.world.entity.LivingEntity;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

// (16/12) neve grudada por cima da armadura: desenha a armadura anotando as faces e depois a neve por cima
@Mixin(HumanoidArmorLayer.class)
public abstract class ArmorSnowMixin {
    @Inject(method = "render(Lcom/mojang/blaze3d/vertex/PoseStack;Lnet/minecraft/client/renderer/MultiBufferSource;ILnet/minecraft/world/entity/LivingEntity;FFFFFF)V",
            at = @At("HEAD"), cancellable = true)
    @SuppressWarnings({"unchecked", "rawtypes"})
    private void binos$snowOnArmor(PoseStack ps, MultiBufferSource buf, int light, LivingEntity e, float limb, float amount,
                                   float partial, float age, float yaw, float pitch, CallbackInfo ci) {
        if (SnowArmor.busy) return;
        SnowArmor.Tee tee = SnowArmor.begin(e, buf);
        if (tee == null) return;
        SnowArmor.busy = true;
        try {
            ((HumanoidArmorLayer) (Object) this).render(ps, tee, light, e, limb, amount, partial, age, yaw, pitch);
        } finally {
            SnowArmor.busy = false;
        }
        tee.flush(e, partial);
        ci.cancel();
    }
}
