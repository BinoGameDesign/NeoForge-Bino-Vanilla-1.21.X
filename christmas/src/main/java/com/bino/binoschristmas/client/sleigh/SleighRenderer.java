package com.bino.binoschristmas.client.sleigh;

import com.bino.binoschristmas.BinosChristmas;
import com.bino.binoschristmas.lights.Catenary;
import com.bino.binoschristmas.reindeer.ReindeerEntity;
import com.bino.binoschristmas.sleigh.SleighEntity;
import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.blaze3d.vertex.VertexConsumer;
import com.mojang.math.Axis;
import net.minecraft.client.model.EntityModel;
import net.minecraft.client.model.geom.ModelLayerLocation;
import net.minecraft.client.model.geom.ModelPart;
import net.minecraft.client.renderer.MultiBufferSource;
import net.minecraft.client.renderer.RenderType;
import net.minecraft.client.renderer.entity.EntityRenderer;
import net.minecraft.client.renderer.entity.EntityRendererProvider;
import net.minecraft.client.renderer.texture.OverlayTexture;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.util.Mth;
import net.minecraft.world.phys.Vec3;

// Desenho do treno (modelo do Blockbench: SleighModelData) e das correias ate cada rena atrelada
public class SleighRenderer extends EntityRenderer<SleighEntity> {
    public static final ModelLayerLocation LAYER = new ModelLayerLocation(BinosChristmas.id("sleigh"), "main");
    static final ResourceLocation TEX = BinosChristmas.id("textures/entity/sleigh.png");
    static final ResourceLocation STRAP = BinosChristmas.id("textures/entity/harness.png");

    private final Model model;

    public SleighRenderer(EntityRendererProvider.Context ctx) {
        super(ctx);
        model = new Model(ctx.bakeLayer(LAYER));
        shadowRadius = 1.4f;
    }

    @Override
    public ResourceLocation getTextureLocation(SleighEntity e) { return TEX; }

    @Override
    public void render(SleighEntity e, float yaw, float pt, PoseStack ps, MultiBufferSource buf, int light) {
        ps.pushPose();
        ps.translate(0f, e.shakeY(pt), 0f);                  // (18/12) tremor (chao, degrau, pouso, balanco no ar)
        ps.mulPose(Axis.YP.rotationDegrees(180f - yaw));
        ps.mulPose(Axis.XP.rotationDegrees(-e.pitch(pt) - e.shakePitch(pt)));   // nariz para cima/baixo (voando)
        ps.mulPose(Axis.ZP.rotationDegrees(-e.bank(pt) - e.shakeRoll(pt)));     // inclina de lado nas curvas
        float hurt = e.hurtTime() - pt;
        if (hurt > 0) ps.mulPose(Axis.ZP.rotationDegrees(Mth.sin(hurt) * hurt * 0.8f));
        ps.scale(SleighEntity.SCALE * SleighEntity.WIDE, SleighEntity.SCALE, SleighEntity.SCALE);
        ps.scale(-1f, -1f, 1f);
        ps.translate(0f, -1.501f, 0f);
        model.pose(e.door(0, pt), e.door(1, pt), e.lid(pt));
        model.renderToBuffer(ps, buf.getBuffer(model.renderType(TEX)), light, OverlayTexture.NO_OVERLAY, -1);
        ps.popPose();

        // correias: da ponta da vara ate o peito de cada rena (com uma barriguinha). Tudo segue a inclinacao do treno
        Vec3 origin = e.getPosition(pt);
        Vec3 tip = e.at(SleighEntity.POLE_TIP, pt);
        VertexConsumer vc = buf.getBuffer(RenderType.entityCutoutNoCull(STRAP));
        PoseStack.Pose pose = ps.last();
        for (ReindeerEntity r : e.reindeer()) {
            float s = r.isBaby() ? 0.55f : 1f;
            Vec3 chest = r.getPosition(pt).add(e.rot(new Vec3(0, 0.95 * s, 0.55 * s), pt));
            strap(vc, pose, new Catenary(tip, chest, 1.01), origin, light, 0.04);
        }
        // redeas: das maos de quem dirige, por cima do painel da frente (guia), ate a cabeca das renas.
        // (04/12) antes iam reto e atravessavam o treno
        // (18/12) subindo no treno: as redeas so aparecem depois de sentar
        if (e.getControllingPassenger() instanceof net.minecraft.world.entity.player.Player driver && !e.reindeer().isEmpty() && e.boarding(driver, pt) >= 1) {
            float flick = e.flick(pt), pull = e.pull(pt);
            // (09/12) cada mao leva as redeas das renas do seu lado (mao esquerda = coluna +X; a rena sozinha do meio
            // recebe das duas), passando por uma guia no painel bem na frente de quem dirige. Antes as duas maos iam
            // para todas as renas e as tiras se cruzavam.
            double seatX = e.localOffset(driver).x;
            Vec3 g = SleighEntity.REIN_GUIDE;
            for (int side = -1; side <= 1; side += 2) {
                Vec3 hand = ReinPose.handWorld(driver, e, side, pt);
                Vec3 guide = e.at(new Vec3(seatX + side * g.x, g.y, g.z), pt);
                strap(vc, pose, new Catenary(hand, guide, 1.0015 - flick * 0.001), origin, light, 0.018);   // (24/12) quase esticada: com barriga afundava na borda do painel
                // (18/12) da guia ate a ponta da vara (onde saem as correias), e nao mais ate a cabeca de cada rena:
                // ligadas nas renas as tiras atravessavam tudo e ficavam tremendo
                // (24/12) passam por cima da frente do treno antes de descer ate a vara (antes desciam atravessando a frente)
                Vec3 nose = e.at(new Vec3(seatX * 0.3 + side * g.x, g.y + 0.08, SleighEntity.FRONT + 0.15), pt);
                Vec3 tip2 = e.at(SleighEntity.POLE_TIP.add(side * 0.12, 0, 0), pt);
                strap(vc, pose, new Catenary(guide, nose, 1.0015), origin, light, 0.018);
                strap(vc, pose, new Catenary(nose, tip2, 1.01 - flick * 0.006 - pull * 0.005), origin, light, 0.018);
            }
        }
        super.render(e, yaw, pt, ps, buf, light);
    }

    private static void strap(VertexConsumer vc, PoseStack.Pose pose, Catenary c, Vec3 origin, int light, double w) {
        for (int i = 0; i < c.pts.length - 1; i++) {
            Vec3 p = c.pts[i].subtract(origin), q = c.pts[i + 1].subtract(origin);
            Vec3 t = q.subtract(p);
            if (t.lengthSqr() < 1e-8) continue;
            Vec3 side = t.cross(new Vec3(0, 1, 0));
            side = side.lengthSqr() < 1e-8 ? new Vec3(w, 0, 0) : side.normalize().scale(w);
            Vec3 up = side.cross(t).normalize().scale(w);
            quad(vc, pose, p.add(side), p.subtract(side), q.subtract(side), q.add(side), light);
            quad(vc, pose, p.add(up), p.subtract(up), q.subtract(up), q.add(up), light);
        }
    }

    private static void quad(VertexConsumer vc, PoseStack.Pose pose, Vec3 a, Vec3 b, Vec3 c, Vec3 d, int light) {
        for (Vec3 v : new Vec3[]{a, b, c, d}) {
            vc.addVertex(pose, (float) v.x, (float) v.y, (float) v.z).setColor(255, 255, 255, 255).setUv(v == a || v == d ? 0 : 1, v == a || v == b ? 0 : 1)
                    .setOverlay(OverlayTexture.NO_OVERLAY).setLight(light).setNormal(pose, 0, 1, 0);
        }
    }

    static class Model extends EntityModel<SleighEntity> {
        final ModelPart root, doorR, doorL, lid;
        Model(ModelPart root) {
            this.root = root;
            ModelPart body = root.getChild("root").getChild("body");   // a raiz do layer tem o osso "root" do Blockbench
            doorR = body.getChild("door_r"); doorL = body.getChild("door_l"); lid = body.getChild("chest").getChild("chest_lid");
        }
        // angulos em graus do Blockbench (as animacoes do Bino); no jogo X e Y vem com o sinal trocado
        void pose(float doorRight, float doorLeft, float lidDeg) {
            doorR.yRot = -doorRight * Mth.DEG_TO_RAD;
            doorL.yRot = doorLeft * Mth.DEG_TO_RAD;    // espelho
            lid.xRot = -lidDeg * Mth.DEG_TO_RAD;
        }
        @Override public void setupAnim(SleighEntity e, float a, float b, float c, float d, float f) { }
        @Override public void renderToBuffer(PoseStack ps, VertexConsumer vc, int light, int overlay, int color) { root.render(ps, vc, light, overlay, color); }
    }
}
