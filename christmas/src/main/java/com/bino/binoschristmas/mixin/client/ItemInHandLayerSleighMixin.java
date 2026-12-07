package com.bino.binoschristmas.mixin.client;

import com.bino.binoschristmas.sleigh.SleighEntity;
import com.mojang.blaze3d.vertex.PoseStack;
import net.minecraft.client.renderer.MultiBufferSource;
import net.minecraft.client.renderer.entity.layers.ItemInHandLayer;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.player.Player;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

// (04/12) Quem dirige o treno esta com as duas maos nas redeas: em 3a pessoa (F5 e para os outros) os itens da mao somem.
@Mixin(ItemInHandLayer.class)
public abstract class ItemInHandLayerSleighMixin {
    @Inject(method = "render(Lcom/mojang/blaze3d/vertex/PoseStack;Lnet/minecraft/client/renderer/MultiBufferSource;ILnet/minecraft/world/entity/LivingEntity;FFFFFF)V",
            at = @At("HEAD"), cancellable = true)
    private void binoschristmas$hideWhileDriving(PoseStack ps, MultiBufferSource buf, int light, LivingEntity e,
                                                 float a, float b, float c, float d, float f, float g, CallbackInfo ci) {
        if (e instanceof Player p && p.getVehicle() instanceof SleighEntity s && s.getControllingPassenger() == p && !s.reindeer().isEmpty()) ci.cancel();
        // (07/12) na tirolesa a bengala fica pendurada no cabo (ZiplineCane), nao na mao
        if (e instanceof Player p && com.bino.binoschristmas.client.ZiplineClient.riding(p)) ci.cancel();
    }
}
