package com.bino.binoschristmas.client.present;

import com.bino.binoschristmas.BinosChristmas;
import com.bino.binoschristmas.present.PresentBlockEntity;
import com.bino.binoschristmas.present.PresentSize;
import com.bino.binoschristmas.present.Wrap;
import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.blaze3d.vertex.VertexConsumer;
import com.mojang.math.Axis;
import net.minecraft.client.Minecraft;
import net.minecraft.client.renderer.MultiBufferSource;
import net.minecraft.client.renderer.RenderType;
import net.minecraft.client.renderer.blockentity.BlockEntityRenderer;
import net.minecraft.client.renderer.blockentity.BlockEntityRendererProvider;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.util.Mth;
import net.minecraft.world.item.DyeColor;
import net.minecraft.world.item.ItemDisplayContext;
import net.minecraft.world.phys.AABB;

import java.util.ArrayList;
import java.util.List;

// Desenho do presente (tudo em codigo, para o tamanho mudar com o conteudo):
// caixa + tampa no papel (cor do papel), a estampa por cima (cor da estampa), duas fitas cruzadas e o laco.
// Abrindo: o laco some, a tampa voa e gira, e o item sobe girando de dentro da caixa.
// Vazio: caixa aberta com a tampa encostada do lado (esperando um item).
public class PresentRenderer implements BlockEntityRenderer<PresentBlockEntity> {
    public static final ResourceLocation PAPER = BinosChristmas.id("textures/entity/present/paper.png");
    public static final ResourceLocation RIBBON = BinosChristmas.id("textures/entity/present/ribbon.png");
    public static ResourceLocation pattern(int i) { return BinosChristmas.id("textures/entity/present/pattern_" + Wrap.PATTERNS[i] + ".png"); }

    public PresentRenderer(BlockEntityRendererProvider.Context ctx) { }

    record Box(float x0, float y0, float z0, float x1, float y1, float z1) {}

    public static int color(int dye) { return DyeColor.byId(Math.floorMod(dye, 16)).getTextureDiffuseColor() | 0xFF000000; }

    @Override
    public void render(PresentBlockEntity be, float pt, PoseStack ps, MultiBufferSource buf, int light, int overlay) {
        PresentSize sz = be.size();
        float w = sz.w, h = sz.h, d = sz.d;
        if (be.vertical()) { float t = h; h = d; d = t; }
        Wrap wrap = be.wrap().clamp();
        boolean empty = be.contents().isEmpty();
        float open = be.openStart < 0 ? 0 : Mth.clamp((Minecraft.getInstance().level.getGameTime() - be.openStart + pt) / PresentBlockEntity.OPEN_TICKS, 0, 1);

        ps.pushPose();
        ps.translate(0.5, 0, 0.5);
        ps.mulPose(Axis.YP.rotationDegrees(-be.yaw() * 90f));
        ps.scale(1 / 16f, 1 / 16f, 1 / 16f);

        float lidH = Math.max(1.2f, h * 0.2f);
        float rb = Mth.clamp(Math.min(w, d) * 0.18f, 0.8f, 3f);
        List<Box> body = new ArrayList<>(), lid = new ArrayList<>(), ribbon = new ArrayList<>();
        body.add(new Box(-w / 2, 0, -d / 2, w / 2, h - lidH, d / 2));
        Box lidBox = new Box(-w / 2 - 0.4f, h - lidH, -d / 2 - 0.4f, w / 2 + 0.4f, h, d / 2 + 0.4f);
        if (!empty || open > 0) {
            ribbon.add(new Box(-w / 2 - 0.45f, -0.02f, -rb / 2, w / 2 + 0.45f, h - lidH + 0.05f, rb / 2));
            ribbon.add(new Box(-rb / 2, -0.02f, -d / 2 - 0.45f, rb / 2, h - lidH + 0.05f, d / 2 + 0.45f));
        }

        // caixa (papel + estampa) e fitas de baixo
        draw(ps, buf, PAPER, body, color(wrap.paper()), light, overlay, 0);
        if (wrap.pattern() > 0) draw(ps, buf, pattern(wrap.pattern()), body, color(wrap.patternColor()), light, overlay, 0.02f);
        draw(ps, buf, RIBBON, ribbon, color(wrap.ribbon()), light, overlay, 0);

        // tampa (com as fitas e o laco por cima)
        ps.pushPose();
        if (empty && open == 0) {   // vazio: tampa encostada do lado da caixa
            ps.translate(w / 2 + 0.6f, 0, 0);
            ps.mulPose(Axis.ZP.rotationDegrees(-75f));
            ps.translate(0, -(h - lidH), 0);
        } else if (open > 0) {      // abrindo: a tampa sobe e gira
            float e = 1 - (1 - open) * (1 - open);
            ps.translate(0, e * 14f, e * 6f);
            ps.mulPose(Axis.XP.rotationDegrees(e * 70f));
            ps.mulPose(Axis.YP.rotationDegrees(e * 40f));
        }
        List<Box> l = List.of(lidBox);
        draw(ps, buf, PAPER, l, color(wrap.paper()), light, overlay, 0);
        if (wrap.pattern() > 0) draw(ps, buf, pattern(wrap.pattern()), l, color(wrap.patternColor()), light, overlay, 0.02f);
        if (!empty || open > 0) {
            List<Box> top = new ArrayList<>();
            top.add(new Box(-w / 2 - 0.5f, h - lidH - 0.05f, -rb / 2, w / 2 + 0.5f, h + 0.06f, rb / 2));
            top.add(new Box(-rb / 2, h - lidH - 0.05f, -d / 2 - 0.5f, rb / 2, h + 0.06f, d / 2 + 0.5f));
            draw(ps, buf, RIBBON, top, color(wrap.ribbon()), light, overlay, 0);
            if (open < 0.25f) bow(ps, buf, h, rb, color(wrap.ribbon()), light, overlay);
        }
        ps.popPose();

        // abrindo: o item sobe girando de dentro da caixa
        if (open > 0 && !empty) {
            ps.pushPose();
            float e = Mth.clamp(open * 1.3f, 0, 1);
            ps.translate(0, (h - lidH) * 0.5f + e * 14f, 0);
            ps.scale(16f, 16f, 16f);
            ps.mulPose(Axis.YP.rotationDegrees((Minecraft.getInstance().level.getGameTime() + pt) * 12f));
            ps.scale(0.6f + e * 0.3f, 0.6f + e * 0.3f, 0.6f + e * 0.3f);
            Minecraft.getInstance().getItemRenderer().renderStatic(be.contents(), ItemDisplayContext.GROUND, light, overlay, ps, buf, be.getLevel(), 0);
            ps.popPose();
        }
        ps.popPose();
    }

    // laco: duas alcas inclinadas e o no no meio
    private static void bow(PoseStack ps, MultiBufferSource buf, float h, float rb, int col, int light, int overlay) {
        VertexConsumer vc = buf.getBuffer(RenderType.entityCutoutNoCull(RIBBON));
        float s = Math.max(1f, rb);
        for (int side = -1; side <= 1; side += 2) {
            ps.pushPose();
            ps.translate(0, h, 0);
            ps.mulPose(Axis.YP.rotationDegrees(side * 35f));
            ps.mulPose(Axis.ZP.rotationDegrees(side * -30f));
            cube(vc, ps.last(), new Box(side > 0 ? 0 : -s * 1.7f, 0, -s * 0.3f, side > 0 ? s * 1.7f : 0, s * 1.3f, s * 0.3f), col, light, overlay);
            ps.popPose();
        }
        cube(vc, ps.last(), new Box(-s * 0.45f, h, -s * 0.45f, s * 0.45f, h + s * 0.8f, s * 0.45f), col, light, overlay);
    }

    private static void draw(PoseStack ps, MultiBufferSource buf, ResourceLocation tex, List<Box> boxes, int col, int light, int overlay, float grow) {
        if (boxes.isEmpty()) return;
        VertexConsumer vc = buf.getBuffer(RenderType.entityCutoutNoCull(tex));
        for (Box b : boxes) cube(vc, ps.last(), grow == 0 ? b : new Box(b.x0 - grow, b.y0 - grow, b.z0 - grow, b.x1 + grow, b.y1 + grow, b.z1 + grow), col, light, overlay);
    }

    // caixa com a textura repetindo a cada 16 px (o papel nao estica nos presentes grandes)
    static void cube(VertexConsumer vc, PoseStack.Pose pose, Box b, int col, int light, int overlay) {
        float x0 = b.x0, y0 = b.y0, z0 = b.z0, x1 = b.x1, y1 = b.y1, z1 = b.z1;
        float uw = (x1 - x0) / 16f, uh = (y1 - y0) / 16f, ud = (z1 - z0) / 16f;
        quad(vc, pose, x0, y1, z0, x0, y1, z1, x1, y1, z1, x1, y1, z0, uw, ud, col, light, overlay, 0, 1, 0);
        quad(vc, pose, x0, y0, z1, x0, y0, z0, x1, y0, z0, x1, y0, z1, uw, ud, col, light, overlay, 0, -1, 0);
        quad(vc, pose, x1, y1, z0, x1, y0, z0, x0, y0, z0, x0, y1, z0, uw, uh, col, light, overlay, 0, 0, -1);
        quad(vc, pose, x0, y1, z1, x0, y0, z1, x1, y0, z1, x1, y1, z1, uw, uh, col, light, overlay, 0, 0, 1);
        quad(vc, pose, x0, y1, z0, x0, y0, z0, x0, y0, z1, x0, y1, z1, ud, uh, col, light, overlay, -1, 0, 0);
        quad(vc, pose, x1, y1, z1, x1, y0, z1, x1, y0, z0, x1, y1, z0, ud, uh, col, light, overlay, 1, 0, 0);
    }

    private static void quad(VertexConsumer vc, PoseStack.Pose pose, float ax, float ay, float az, float bx, float by, float bz,
                             float cx, float cy, float cz, float dx, float dy, float dz, float u, float v, int col, int light, int overlay,
                             float nx, float ny, float nz) {
        vc.addVertex(pose, ax, ay, az).setColor(col).setUv(0, 0).setOverlay(overlay).setLight(light).setNormal(pose, nx, ny, nz);
        vc.addVertex(pose, bx, by, bz).setColor(col).setUv(0, v).setOverlay(overlay).setLight(light).setNormal(pose, nx, ny, nz);
        vc.addVertex(pose, cx, cy, cz).setColor(col).setUv(u, v).setOverlay(overlay).setLight(light).setNormal(pose, nx, ny, nz);
        vc.addVertex(pose, dx, dy, dz).setColor(col).setUv(u, 0).setOverlay(overlay).setLight(light).setNormal(pose, nx, ny, nz);
    }

    @Override
    public AABB getRenderBoundingBox(PresentBlockEntity be) { return new AABB(be.getBlockPos()).inflate(1.2, 1.5, 1.2); }
}
