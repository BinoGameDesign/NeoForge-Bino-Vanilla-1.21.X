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
        ps.mulPose(Axis.YP.rotationDegrees(180f - yaw));
        ps.mulPose(Axis.XP.rotationDegrees(-Mth.lerp(pt, e.tiltO, e.tilt)));
        float hurt = e.hurtTime() - pt;
        if (hurt > 0) ps.mulPose(Axis.ZP.rotationDegrees(Mth.sin(hurt) * hurt * 0.8f));
        ps.scale(SleighEntity.SCALE, SleighEntity.SCALE, SleighEntity.SCALE);
        ps.scale(-1f, -1f, 1f);
        ps.translate(0f, -1.501f, 0f);
        model.renderToBuffer(ps, buf.getBuffer(model.renderType(TEX)), light, OverlayTexture.NO_OVERLAY, -1);
        ps.popPose();

        // correias: da ponta da vara ate o peito de cada rena (com uma barriguinha)
        Vec3 origin = e.getPosition(pt);
        Vec3 tip = origin.add(SleighEntity.POLE_TIP.yRot(-yaw * Mth.DEG_TO_RAD));
        VertexConsumer vc = buf.getBuffer(RenderType.entityCutoutNoCull(STRAP));
        PoseStack.Pose pose = ps.last();
        for (ReindeerEntity r : e.reindeer()) {
            float s = r.isBaby() ? 0.55f : 1f;
            Vec3 chest = r.getPosition(pt).add(new Vec3(0, 0.95 * s, 0.55 * s).yRot(-yaw * Mth.DEG_TO_RAD));
            strap(vc, pose, new Catenary(tip, chest, 1.01), origin, light, 0.04);
        }
        // redeas: das maos de quem dirige ate a cabeca das renas (balancam um pouco; esticam no estalo)
        if (e.getControllingPassenger() instanceof net.minecraft.world.entity.player.Player driver && !e.reindeer().isEmpty()) {
            float flick = e.flick(pt);
            for (int side = -1; side <= 1; side += 2) {
                Vec3 hand = ReinPose.handWorld(driver, e, side, pt);
                for (ReindeerEntity r : e.reindeer()) {
                    float s = r.isBaby() ? 0.55f : 1f;
                    Vec3 head = r.getPosition(pt).add(new Vec3(side * 0.12 * s, 1.45 * s, 0.85 * s).yRot(-yaw * Mth.DEG_TO_RAD));
                    strap(vc, pose, new Catenary(hand, head, 1.02 - flick * 0.015), origin, light, 0.018);
                }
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
        final ModelPart root;
        Model(ModelPart root) { this.root = root; }
        @Override public void setupAnim(SleighEntity e, float a, float b, float c, float d, float f) { }
        @Override public void renderToBuffer(PoseStack ps, VertexConsumer vc, int light, int overlay, int color) { root.render(ps, vc, light, overlay, color); }
    }
}
