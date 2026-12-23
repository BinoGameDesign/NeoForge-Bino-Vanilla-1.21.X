package com.bino.binoschristmas.client.golem;

import com.bino.binoschristmas.BinosChristmas;
import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.math.Axis;
import net.minecraft.client.renderer.MultiBufferSource;
import net.minecraft.client.renderer.entity.EntityRendererProvider;
import net.minecraft.client.renderer.entity.ItemRenderer;
import net.minecraft.client.renderer.entity.LivingEntityRenderer;
import net.minecraft.client.renderer.entity.MobRenderer;
import net.minecraft.client.renderer.entity.RenderLayerParent;
import net.minecraft.client.renderer.entity.layers.RenderLayer;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.entity.animal.SnowGolem;
import net.minecraft.world.item.ItemDisplayContext;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.block.Blocks;

// Desenho do Golem de Neve com o modelo e a textura do Bino. A abobora continua sendo o bloco do jogo, na cabeca.
public class SnowGolemRenderer extends MobRenderer<SnowGolem, SnowGolemModel> {
    static final ResourceLocation TEX = BinosChristmas.id("textures/entity/snow_golem.png");

    public SnowGolemRenderer(EntityRendererProvider.Context ctx) {
        super(ctx, new SnowGolemModel(ctx.bakeLayer(SnowGolemModel.LAYER)), 0.5f);
        addLayer(new Pumpkin(this, ctx.getItemRenderer()));
        addLayer(new RenderLayer<>(this) {   // (23/12) bonecos do Krampus: olhos vermelhos acesos
            @Override
            public void render(PoseStack ps, MultiBufferSource buf, int light, SnowGolem g, float limb, float limbAmt, float pt, float age, float yaw, float pitch) {
                if (!com.bino.binoschristmas.golem.GolemDuck.has(g, com.bino.binoschristmas.golem.GolemDuck.EVIL) || g.isInvisible()) return;
                ps.pushPose();
                getParentModel().toHead(ps);
                var vc = buf.getBuffer(net.minecraft.client.renderer.RenderType.eyes(ResourceLocation.withDefaultNamespace("textures/misc/white.png")));
                getParentModel().eyeL.render(ps, vc, 0xF000F0, net.minecraft.client.renderer.texture.OverlayTexture.NO_OVERLAY, 0xFFFF1A10);
                getParentModel().eyeR.render(ps, vc, 0xF000F0, net.minecraft.client.renderer.texture.OverlayTexture.NO_OVERLAY, 0xFFFF1A10);
                ps.popPose();
            }
        });
    }

    @Override public ResourceLocation getTextureLocation(SnowGolem g) { return TEX; }

    // a frente do modelo do Blockbench ficou para +Z: gira 180 graus para ele olhar para onde anda
    @Override
    protected void scale(SnowGolem g, PoseStack ps, float pt) { ps.mulPose(Axis.YP.rotationDegrees(180f)); }

    static final class Pumpkin extends RenderLayer<SnowGolem, SnowGolemModel> {
        private final ItemRenderer items;
        private final ItemStack stack = new ItemStack(Blocks.CARVED_PUMPKIN);
        Pumpkin(RenderLayerParent<SnowGolem, SnowGolemModel> parent, ItemRenderer items) { super(parent); this.items = items; }

        @Override
        public void render(PoseStack ps, MultiBufferSource buf, int light, SnowGolem g, float limb, float limbAmt, float pt, float age, float yaw, float pitch) {
            if (!g.hasPumpkin() || g.isInvisible()) return;
            ps.pushPose();
            getParentModel().toHead(ps);
            // abobora do tamanho do jogo (10 px), mesmo encaixe
            // (sem o giro de 180 do jogo: o modelo inteiro ja esta girado)
            ps.translate(0f, -0.34375f, 0f);
            ps.scale(0.625f, -0.625f, -0.625f);
            items.renderStatic(g, stack, ItemDisplayContext.HEAD, false, ps, buf, g.level(), light,
                    LivingEntityRenderer.getOverlayCoords(g, 0f), g.getId());
            ps.popPose();
        }
    }
}
