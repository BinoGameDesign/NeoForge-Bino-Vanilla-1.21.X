package com.bino.binoschristmas.client.krampus;

import com.bino.binoschristmas.BinosChristmas;
import com.bino.binoschristmas.client.bb.BBModel;
import com.bino.binoschristmas.client.golem.SnowGolemModel;
import com.bino.binoschristmas.krampus.KrampusEntity;
import com.bino.binoschristmas.krampus.KrampusEntity.Act;
import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.math.Axis;
import net.minecraft.client.renderer.MultiBufferSource;
import net.minecraft.client.renderer.RenderType;
import net.minecraft.client.renderer.entity.EntityRendererProvider;
import net.minecraft.client.renderer.entity.MobRenderer;
import net.minecraft.client.renderer.entity.layers.RenderLayer;
import net.minecraft.client.renderer.texture.OverlayTexture;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.util.Mth;

// Desenho do Krampus. No comeco da chegada ele ainda e o boneco de neve com o cranio do Rudolph (o golem do Bino tremendo).
public class KrampusRenderer extends MobRenderer<KrampusEntity, KrampusModel> {
    static final ResourceLocation TEX = BinosChristmas.id("textures/entity/krampus.png"), GLOW = BinosChristmas.id("textures/entity/krampus_glow.png");
    static final int BURST = 88;   // tick da chegada em que a neve cobre o boneco
    private final SnowGolemModel snowman;

    public KrampusRenderer(EntityRendererProvider.Context ctx) {
        super(ctx, new KrampusModel(ctx.getResourceManager()), 1.6f);
        snowman = new SnowGolemModel(ctx.bakeLayer(SnowGolemModel.LAYER));
        addLayer(new RenderLayer<>(this) {   // brilho azul (olhos, peito, brasas): apaga quando ele desmorona
            @Override
            public void render(PoseStack ps, MultiBufferSource buf, int light, KrampusEntity e, float limb, float amount, float pt, float age, float yaw, float pitch) {
                float k = e.act == Act.DEATH ? Mth.clamp(1 - (e.actAge + pt - 50) / 20f, 0, 1) : e.act == Act.ARRIVAL ? Mth.clamp((e.actAge + pt - 126) / 10f, 0, 1) : 1;
                if (k <= 0.01f || e.isInvisible()) return;
                int c = (int) (k * 255);
                getParentModel().renderToBuffer(ps, buf.getBuffer(RenderType.eyes(GLOW)), 0xF000F0, OverlayTexture.NO_OVERLAY, 0xFF000000 | c / 6 << 16 | c * 5 / 9 << 8 | c * 9 / 10);   // tinta azul: somado com a textura, branco puro estourava
            }
        });
    }

    @Override public ResourceLocation getTextureLocation(KrampusEntity e) { return TEX; }
    @Override protected void scale(KrampusEntity e, PoseStack ps, float pt) { ps.scale(KrampusEntity.SCALE, KrampusEntity.SCALE, KrampusEntity.SCALE); }
    @Override protected float getFlipDegrees(KrampusEntity e) { return 0; }
    @Override protected float getShadowRadius(KrampusEntity e) { return super.getShadowRadius(e) * (e.act == Act.ARRIVAL ? Mth.clamp((e.actAge - 110) / 16f, 0, 1) : 1); }

    @Override
    public void render(KrampusEntity e, float yaw, float pt, PoseStack ps, MultiBufferSource buf, int light) {
        if (e.act == Act.ARRIVAL && e.actAge < BURST) snowman(e, e.actAge + pt, pt, ps, buf, light);
        else super.render(e, yaw, pt, ps, buf, light);
    }

    private void snowman(KrampusEntity e, float t, float pt, PoseStack ps, MultiBufferSource buf, int light) {
        float shake = Mth.clamp(t / 50f, 0.1f, 1f), swell = 1 + 0.12f * Mth.clamp((t - 55) / 33f, 0, 1);
        ps.pushPose();
        ps.mulPose(Axis.YP.rotationDegrees(180 - Mth.rotLerp(pt, e.yBodyRotO, e.yBodyRot)));
        ps.mulPose(Axis.ZP.rotationDegrees(Mth.sin(t * 2.9f) * 2.6f * shake));
        ps.mulPose(Axis.XP.rotationDegrees(Mth.sin(t * 2.3f + 1) * 2.0f * shake));
        ps.scale(-swell, -swell, swell);
        ps.translate(0, -1.501f, 0);
        ps.mulPose(Axis.YP.rotationDegrees(180));   // a frente do golem no Blockbench ficou para tras (SnowGolemRenderer)
        snowman.renderHeadless(ps, buf, light);
        snowman.toHead(ps);
        ps.translate(0, 0.06, 0);
        ps.mulPose(Axis.YP.rotationDegrees(Mth.sin(t * 3.7f) * 5 * shake));
        skull(ps, buf, light, 1.5f, t > 30);
        ps.popPose();
    }

    /** cranio do Rudolph apoiado no ponto atual do PoseStack (eixos de entidade: y para baixo) */
    static void skull(PoseStack ps, MultiBufferSource buf, int light, float size, boolean eyes) {
        BBModel m = BBModel.get("rudolph_skull_3d");
        if (m == null) return;
        ps.scale(size / 16f, -size / 16f, -size / 16f);
        ps.translate(-8, 0, -8);
        m.render(ps, buf, eyes ? 0xF000F0 : light, OverlayTexture.NO_OVERLAY, i -> -1, (g, p) -> { if (g.equals("olhos") && !eyes) p.scale(0, 0, 0); });
    }
}
