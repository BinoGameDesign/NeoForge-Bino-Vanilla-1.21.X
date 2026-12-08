package com.bino.binoschristmas.client.reindeer;

import com.bino.binoschristmas.BinosChristmas;
import com.bino.binoschristmas.reindeer.ReindeerEntity;
import com.mojang.blaze3d.vertex.PoseStack;
import net.minecraft.client.renderer.MultiBufferSource;
import net.minecraft.client.renderer.RenderType;
import net.minecraft.client.renderer.entity.EntityRendererProvider;
import net.minecraft.client.renderer.entity.MobRenderer;
import net.minecraft.client.renderer.entity.RenderLayerParent;
import net.minecraft.client.renderer.entity.layers.RenderLayer;
import net.minecraft.client.renderer.texture.OverlayTexture;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.util.FastColor;

// Desenho da rena: pelagem por individuo (marrom, cinza, clara), Rudolph com textura propria e o nariz brilhando por cima
public class ReindeerRenderer extends MobRenderer<ReindeerEntity, ReindeerModel> {
    static final ResourceLocation[] COATS = {tex("reindeer_brown"), tex("reindeer_grey"), tex("reindeer_pale")};
    static final ResourceLocation[] COATS_MALE = {tex("reindeer_male_brown"), tex("reindeer_male_grey"), tex("reindeer_male_pale")};
    static final ResourceLocation RUDOLPH = tex("rudolph"), RUDOLPH_GLOW = tex("rudolph_glow");
    static final ResourceLocation RUDOLPH_MALE = tex("rudolph_male"), RUDOLPH_MALE_GLOW = tex("rudolph_male_glow");

    // femea e macho sao modelos diferentes (o macho tem a galhada maior); cada um com a sua textura
    final ReindeerModel female, maleModel;

    static ResourceLocation tex(String n) { return BinosChristmas.id("textures/entity/reindeer/" + n + ".png"); }

    public ReindeerRenderer(EntityRendererProvider.Context ctx) {
        super(ctx, new ReindeerModel(ctx.bakeLayer(ReindeerModel.LAYER)), 0.6f);
        female = model;
        maleModel = new ReindeerModel(ctx.bakeLayer(ReindeerModel.LAYER_MALE), -2.42f, 4.91f, 4.45f);
        addLayer(new NoseGlow(this));
    }

    @Override
    public ResourceLocation getTextureLocation(ReindeerEntity e) {
        if (e.male()) return e.isRudolph() ? RUDOLPH_MALE : COATS_MALE[e.coat()];
        return e.isRudolph() ? RUDOLPH : COATS[e.coat()];
    }

    @Override
    public void render(ReindeerEntity e, float yaw, float pt, PoseStack ps, MultiBufferSource buf, int light) {
        model = e.male() ? maleModel : female;
        super.render(e, yaw, pt, ps, buf, light);
    }

    // atrelada ao treno: inclina junto com ele (nariz para cima/baixo e de lado nas curvas)
    @Override
    protected void setupRotations(ReindeerEntity e, PoseStack ps, float bob, float bodyYaw, float pt, float scale) {
        super.setupRotations(e, ps, bob, bodyYaw, pt, scale);
        if (e.getVehicle() instanceof com.bino.binoschristmas.sleigh.SleighEntity sl) {
            ps.mulPose(com.mojang.math.Axis.XP.rotationDegrees(-sl.pitch(pt)));
            ps.mulPose(com.mojang.math.Axis.ZP.rotationDegrees(-sl.bank(pt)));
        }
    }

    @Override
    protected void scale(ReindeerEntity e, PoseStack ps, float pt) {
        float s = e.isBaby() ? 0.55f : e.male() ? 1.04f : 0.96f;
        ps.scale(s, s, s);
    }

    // nariz do Rudolph: brilha por cima (mais forte a noite e na nevasca)
    static class NoseGlow extends RenderLayer<ReindeerEntity, ReindeerModel> {
        NoseGlow(RenderLayerParent<ReindeerEntity, ReindeerModel> p) { super(p); }

        @Override
        public void render(PoseStack ps, MultiBufferSource buf, int light, ReindeerEntity e, float swing, float amount, float pt, float age, float yaw, float pitch) {
            if (!e.isRudolph() || e.isInvisible()) return;
            float g = e.noseGlow(pt);
            int c = FastColor.ARGB32.colorFromFloat(1f, g, g, g);
            getParentModel().renderToBuffer(ps, buf.getBuffer(RenderType.eyes(e.male() ? RUDOLPH_MALE_GLOW : RUDOLPH_GLOW)), 0xF00000, OverlayTexture.NO_OVERLAY, c);
        }
    }
}
