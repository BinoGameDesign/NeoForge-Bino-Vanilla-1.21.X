package com.bino.binosmining.mixin.client;

import com.bino.binosmining.client.gear.ForgeOutline;
import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.blaze3d.vertex.VertexConsumer;
import net.minecraft.client.renderer.MultiBufferSource;
import net.minecraft.client.renderer.entity.ItemRenderer;
import net.minecraft.client.resources.model.BakedModel;
import net.minecraft.world.item.ItemDisplayContext;
import net.minecraft.world.item.ItemStack;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

// Contorno da forja (+4 a +10) em todo item desenhado em 3D: mao, chao, moldura (ver ForgeOutline).
// (02/12) Antes a gente recalculava a pose do item no HEAD do render; mods como o Punchy mudam a pose por dentro do
// render (e desenham o item da mao com o contexto de 3a pessoa), e o contorno saia em outro lugar (duas silhuetas).
// Agora: o render so ANOTA qual item/contexto esta sendo desenhado, e a silhueta sai no renderModelLists, com a pose
// FINAL que o jogo (ou outro mod) realmente usou.
@Mixin(ItemRenderer.class)
public abstract class ItemRendererForgeOutlineMixin {
    private static final String RENDER = "render(Lnet/minecraft/world/item/ItemStack;Lnet/minecraft/world/item/ItemDisplayContext;ZLcom/mojang/blaze3d/vertex/PoseStack;Lnet/minecraft/client/renderer/MultiBufferSource;IILnet/minecraft/client/resources/model/BakedModel;)V";

    @Inject(method = RENDER, at = @At("HEAD"), require = 0)
    private void binosmining$forgeOutlineBegin(ItemStack stack, ItemDisplayContext ctx, boolean leftHand, PoseStack ps,
                                               MultiBufferSource buf, int light, int overlay, BakedModel model, CallbackInfo ci) {
        ForgeOutline.begin(stack, ctx, buf);
    }

    @Inject(method = RENDER, at = @At("RETURN"), require = 0)
    private void binosmining$forgeOutlineEnd(ItemStack stack, ItemDisplayContext ctx, boolean leftHand, PoseStack ps,
                                             MultiBufferSource buf, int light, int overlay, BakedModel model, CallbackInfo ci) {
        ForgeOutline.end(stack);
    }

    @Inject(method = "renderModelLists(Lnet/minecraft/client/resources/model/BakedModel;Lnet/minecraft/world/item/ItemStack;IILcom/mojang/blaze3d/vertex/PoseStack;Lcom/mojang/blaze3d/vertex/VertexConsumer;)V",
            at = @At("HEAD"), require = 0)
    private void binosmining$forgeOutlineQuads(BakedModel model, ItemStack stack, int light, int overlay, PoseStack ps,
                                               VertexConsumer vc, CallbackInfo ci) {
        ForgeOutline.quads(model, stack, ps);
    }
}
