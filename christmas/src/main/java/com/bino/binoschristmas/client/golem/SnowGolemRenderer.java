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
            getParentModel().head.translateAndRotate(ps);
            // abobora um pouco menor que a do jogo (9 px em vez de 10), apoiada no mesmo ponto: 0,5 px acima do pescoco
            // (sem o giro de 180 do jogo: o modelo inteiro ja esta girado)
            ps.translate(0f, -0.3125f, 0f);
            ps.scale(0.5625f, -0.5625f, -0.5625f);
            items.renderStatic(g, stack, ItemDisplayContext.HEAD, false, ps, buf, g.level(), light,
                    LivingEntityRenderer.getOverlayCoords(g, 0f), g.getId());
            ps.popPose();
        }
    }
}
