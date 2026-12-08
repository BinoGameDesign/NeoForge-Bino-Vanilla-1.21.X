package com.bino.binoschristmas.client;

import com.bino.binoschristmas.BinosChristmas;
import com.bino.binoschristmas.lights.Catenary;
import com.bino.binoschristmas.lights.LightsKnotEntity;
import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.blaze3d.vertex.VertexConsumer;
import net.minecraft.client.renderer.LevelRenderer;
import net.minecraft.client.renderer.LightTexture;
import net.minecraft.client.renderer.MultiBufferSource;
import net.minecraft.client.renderer.RenderType;
import net.minecraft.client.renderer.culling.Frustum;
import net.minecraft.client.renderer.entity.EntityRenderer;
import net.minecraft.client.renderer.entity.EntityRendererProvider;
import net.minecraft.client.renderer.texture.OverlayTexture;
import net.minecraft.core.BlockPos;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.level.Level;
import net.minecraft.world.phys.Vec3;
import org.joml.Quaternionf;
import org.joml.Vector3f;

import java.util.ArrayList;
import java.util.List;

// Desenha o no, os cabos (curva de catenaria) e as lampadas piscando. Tudo em codigo: o cabo nao tem modelo do Blockbench.
// Cores e jeitos de piscar: PALETTE e brightness(). Textura: textures/entity/lights.png (cabo, no e lampada).
public class LightsKnotRenderer extends EntityRenderer<LightsKnotEntity> {
    public static final ResourceLocation TEX = BinosChristmas.id("textures/entity/lights.png");
    public static final ResourceLocation GLOW = BinosChristmas.id("textures/entity/bulb_glow.png");

    static final double BULB_STEP = 0.5;   // uma lampada a cada meio bloco
    static final float CABLE_W = 0.028f;   // meia largura do fio
    static final int[][] PALETTE = {{255, 46, 46}, {46, 226, 80}, {60, 128, 255}, {255, 206, 44}, {255, 132, 28}};
    // cores do corante (indice = cor do cabo; 0 = colorido usa a PALETTE)
    static final int[][] DYED = {null, {255, 40, 40}, {255, 210, 50}, {50, 230, 80}, {60, 120, 255}, {255, 244, 226}};

    // pedacos da textura (16x16): fio (0-3, 0-3), no (4-7, 0-3), lampada (8-15, 0-7, branca para tingir)
    static final float CU0 = 0.5f / 16, CU1 = 3.5f / 16, KU0 = 4.5f / 16, KU1 = 7.5f / 16, BU0 = 8.5f / 16, BU1 = 15.5f / 16, V0 = 0.5f / 16, V1 = 3.5f / 16, BV1 = 7.5f / 16;

    public LightsKnotRenderer(EntityRendererProvider.Context ctx) { super(ctx); }

    @Override
    public ResourceLocation getTextureLocation(LightsKnotEntity e) { return TEX; }

    @Override
    public boolean shouldRender(LightsKnotEntity e, Frustum frustum, double x, double y, double z) {
        if (e.holderId() != -1) return true;   // cabo indo ate a mao de alguem
        return super.shouldRender(e, frustum, x, y, z);
    }

    @Override
    public void render(LightsKnotEntity e, float yaw, float pt, PoseStack ps, MultiBufferSource buf, int light) {
        Level level = e.level();
        Vec3 origin = e.position();
        float time = level.getGameTime() + pt;
        VertexConsumer solid = buf.getBuffer(RenderType.entityCutoutNoCull(TEX));
        PoseStack.Pose pose = ps.last();

        // no: modelo do Blockbench (lights_knot, feito 4x maior) ou, se faltar, o cubinho
        // (04/12) o no do Bino tem cubos girados em angulos que o json do jogo nao aceita: le direto o .bbmodel
        com.bino.binoschristmas.client.bb.BBModel knotModel = com.bino.binoschristmas.client.bb.BBModel.get("lights_knot");
        if (knotModel == null) cube(solid, pose, new Vec3(0, 0.15625, 0), 0.09f, 0.09f, 0.09f, 255, 255, 255, light, KU0, V0, KU1, V1);

        // primeiro tudo que e solido (fio e lampadas), depois o brilho: trocar de tipo de desenho no meio fecha o anterior
        List<Glow> glows = new ArrayList<>();
        int bulbIndex = 0;
        for (int i = 0; i < e.curves().size(); i++) bulbIndex = cable(e.curves().get(i), e.colorOf(i), origin, level, solid, pose, e.mode(), time, bulbIndex, glows);
        // cabo ainda na mao do jogador (mais frouxo)
        if (e.holderId() != -1 && level.getEntity(e.holderId()) instanceof Player p) {
            Catenary c = new Catenary(e.attach(), p.getRopeHoldPosition(pt), 1.08);
            cable(c, 0, origin, level, solid, pose, e.mode(), time, bulbIndex, glows);
        }
        // lampadas e no do Blockbench (textura no atlas de blocos)
        net.minecraft.client.resources.model.BakedModel bulbModel = ChristmasModels.get(ChristmasModels.BULB);
        if (bulbModel != null) {
            VertexConsumer atlas = buf.getBuffer(RenderType.entityCutoutNoCull(net.minecraft.client.renderer.texture.TextureAtlas.LOCATION_BLOCKS));
            for (Bulb b : bulbs) baked(atlas, ps, bulbModel, b.p.add(0, 0.075, 0), b.r, b.g, b.b, b.light);
        }
        if (knotModel != null) {
            ps.pushPose();
            ps.translate(0, 0.15625, 0);
            ps.scale(MODEL_SCALE / 16f, MODEL_SCALE / 16f, MODEL_SCALE / 16f);
            ps.translate(-8, -8, -8);
            // a parte "bloco" do no usa a textura do bloco onde ele esta preso (cerca, muro, tronco...)
            net.minecraft.world.level.block.state.BlockState held = level.getBlockState(e.anchor());
            net.minecraft.client.renderer.texture.TextureAtlasSprite blockTex = held.isAir() ? null
                    : net.minecraft.client.Minecraft.getInstance().getBlockRenderer().getBlockModel(held).getParticleIcon(net.neoforged.neoforge.client.model.data.ModelData.EMPTY);
            knotModel.render(ps, buf, light, OverlayTexture.NO_OVERLAY, i -> -1, null, blockTex);
            ps.popPose();
        }
        bulbs.clear();
        if (!glows.isEmpty()) {
            Quaternionf cam = entityRenderDispatcher.cameraOrientation();
            Vector3f right = cam.transform(new Vector3f(1, 0, 0)), up = cam.transform(new Vector3f(0, 1, 0));
            VertexConsumer glow = buf.getBuffer(RenderType.entityTranslucentEmissive(GLOW));
            for (Glow g : glows) billboard(glow, pose, g.p, right, up, 0.2f, g.col, g.alpha);
        }
        super.render(e, yaw, pt, ps, buf, light);
    }

    record Glow(Vec3 p, int[] col, int alpha) {}
    record Bulb(Vec3 p, float r, float g, float b, int light) {}
    private final List<Bulb> bulbs = new ArrayList<>();
    static final float MODEL_SCALE = 0.25f;   // a lampada e o no sao feitos 4x maiores no Blockbench

    // desenha um modelo do Blockbench com o ponto (8, 16, 8) da lampada / centro do no em "at"; faces com tint pegam a cor
    private static void baked(VertexConsumer vc, PoseStack ps, net.minecraft.client.resources.model.BakedModel m, Vec3 at, float r, float g, float b, int light) {
        ps.pushPose();
        ps.translate(at.x, at.y, at.z);
        ps.scale(MODEL_SCALE, MODEL_SCALE, MODEL_SCALE);
        boolean bulb = m == ChristmasModels.get(ChristmasModels.BULB);
        ps.translate(-0.5, bulb ? -1.0 : -0.5, -0.5);
        PoseStack.Pose pose = ps.last();
        net.minecraft.util.RandomSource rnd = net.minecraft.util.RandomSource.create(42);
        for (net.minecraft.core.Direction d : DIRS) {
            for (net.minecraft.client.renderer.block.model.BakedQuad q : m.getQuads(null, d, rnd)) {
                boolean t = q.isTinted();
                vc.putBulkData(pose, q, t ? r : 1f, t ? g : 1f, t ? b : 1f, 1f, light, OverlayTexture.NO_OVERLAY);
            }
        }
        ps.popPose();
    }

    private static final net.minecraft.core.Direction[] DIRS = {null, net.minecraft.core.Direction.UP, net.minecraft.core.Direction.DOWN,
            net.minecraft.core.Direction.NORTH, net.minecraft.core.Direction.SOUTH, net.minecraft.core.Direction.EAST, net.minecraft.core.Direction.WEST};

    private int cable(Catenary c, int color, Vec3 origin, Level level, VertexConsumer solid, PoseStack.Pose pose, int mode, float time, int idx, List<Glow> glows) {
        Vec3[] pts = c.pts;
        for (int i = 0; i < pts.length - 1; i++) {
            Vec3 p = pts[i].subtract(origin), q = pts[i + 1].subtract(origin);
            Vec3 t = q.subtract(p);
            if (t.lengthSqr() < 1e-8) continue;
            t = t.normalize();
            Vec3 side = Math.abs(t.y) > 0.98 ? new Vec3(1, 0, 0) : t.cross(new Vec3(0, 1, 0)).normalize();
            Vec3 up2 = side.cross(t).normalize();
            int l = LevelRenderer.getLightColor(level, BlockPos.containing(pts[i]));
            ribbon(solid, pose, p, q, side.scale(CABLE_W), l);
            ribbon(solid, pose, p, q, up2.scale(CABLE_W), l);
        }
        // lampadas
        for (double s = BULB_STEP * 0.5; s < c.total - 0.1; s += BULB_STEP, idx++) {
            Vec3 w = c.at(s);
            Vec3 p = w.subtract(origin).add(0, -0.075, 0);
            int[] col = color > 0 && color < DYED.length ? DYED[color] : PALETTE[idx % PALETTE.length];
            float b = brightness(mode, idx, time);
            float k = 0.28f + 0.72f * b;
            int l = b > 0.45f ? LightTexture.FULL_BRIGHT : LevelRenderer.getLightColor(level, BlockPos.containing(w));
            if (ChristmasModels.get(ChristmasModels.BULB) != null) bulbs.add(new Bulb(p, col[0] * k / 255f, col[1] * k / 255f, col[2] * k / 255f, l));
            else cube(solid, pose, p, 0.032f, 0.05f, 0.032f, (int) (col[0] * k), (int) (col[1] * k), (int) (col[2] * k), l, BU0, V0, BU1, BV1);
            if (b > 0.05f) glows.add(new Glow(p, col, (int) (150 * b)));
        }
        return idx;
    }

    // brilho de cada lampada (0 apagada .. 1 acesa) conforme o jeito de piscar do no
    static float brightness(int mode, int i, float t) {
        return switch (mode) {
            case 1 -> 1f;                                                                   // fixo
            case 2 -> Math.floorMod(i - (int) (t / 4), 3) == 0 ? 1f : 0.1f;                 // corrida
            case 3 -> {                                                                     // cintilante
                int slot = (int) (t / 12);
                float h = hash(i * 31 + slot * 7);
                float f = (t / 12) - slot;
                yield h < 0.65f ? 1f : 0.15f + 0.85f * Math.abs(f - 0.5f) * 2f * 0.3f;
            }
            case 4 -> 0.5f + 0.5f * (float) Math.sin(t * 0.09f + (i % 2) * Math.PI);        // respirando
            default -> ((int) (t / 14) + i) % 2 == 0 ? 1f : 0.12f;                          // alternado
        };
    }

    private static float hash(int n) {
        n = (n << 13) ^ n;
        return ((n * (n * n * 15731 + 789221) + 1376312589) & 0x7fffffff) / (float) 0x7fffffff;
    }

    // fio: uma fita entre p e q, larga na direcao w (duas fitas cruzadas formam o fio)
    private static void ribbon(VertexConsumer vc, PoseStack.Pose pose, Vec3 p, Vec3 q, Vec3 w, int light) {
        v(vc, pose, p.add(w), CU0, V0, 255, 255, 255, 255, light, 0, 1, 0);
        v(vc, pose, p.subtract(w), CU1, V0, 255, 255, 255, 255, light, 0, 1, 0);
        v(vc, pose, q.subtract(w), CU1, V1, 255, 255, 255, 255, light, 0, 1, 0);
        v(vc, pose, q.add(w), CU0, V1, 255, 255, 255, 255, light, 0, 1, 0);
    }

    // caixinha centrada em c (meias medidas hx, hy, hz)
    static void cube(VertexConsumer vc, PoseStack.Pose pose, Vec3 c, float hx, float hy, float hz, int r, int g, int b, int light,
                     float u0, float v0, float u1, float v1) {
        double x0 = c.x - hx, x1 = c.x + hx, y0 = c.y - hy, y1 = c.y + hy, z0 = c.z - hz, z1 = c.z + hz;
        quad(vc, pose, x0, y1, z0, x0, y1, z1, x1, y1, z1, x1, y1, z0, r, g, b, light, u0, v0, u1, v1, 0, 1, 0);    // cima
        quad(vc, pose, x0, y0, z1, x0, y0, z0, x1, y0, z0, x1, y0, z1, r, g, b, light, u0, v0, u1, v1, 0, -1, 0);   // baixo
        quad(vc, pose, x0, y1, z0, x1, y1, z0, x1, y0, z0, x0, y0, z0, r, g, b, light, u0, v0, u1, v1, 0, 0, -1);   // norte
        quad(vc, pose, x1, y1, z1, x0, y1, z1, x0, y0, z1, x1, y0, z1, r, g, b, light, u0, v0, u1, v1, 0, 0, 1);    // sul
        quad(vc, pose, x0, y1, z1, x0, y1, z0, x0, y0, z0, x0, y0, z1, r, g, b, light, u0, v0, u1, v1, -1, 0, 0);   // oeste
        quad(vc, pose, x1, y1, z0, x1, y1, z1, x1, y0, z1, x1, y0, z0, r, g, b, light, u0, v0, u1, v1, 1, 0, 0);    // leste
    }

    private static void quad(VertexConsumer vc, PoseStack.Pose pose, double ax, double ay, double az, double bx, double by, double bz,
                             double cx, double cy, double cz, double dx, double dy, double dz, int r, int g, int b, int light,
                             float u0, float v0, float u1, float v1, float nx, float ny, float nz) {
        v(vc, pose, new Vec3(ax, ay, az), u0, v0, r, g, b, 255, light, nx, ny, nz);
        v(vc, pose, new Vec3(bx, by, bz), u0, v1, r, g, b, 255, light, nx, ny, nz);
        v(vc, pose, new Vec3(cx, cy, cz), u1, v1, r, g, b, 255, light, nx, ny, nz);
        v(vc, pose, new Vec3(dx, dy, dz), u1, v0, r, g, b, 255, light, nx, ny, nz);
    }

    // brilho em volta da lampada: um quadrado sempre virado para a camera
    static void billboard(VertexConsumer vc, PoseStack.Pose pose, Vec3 c, Vector3f right, Vector3f up, float s, int[] col, int alpha) {
        Vec3 r = new Vec3(right.x() * s, right.y() * s, right.z() * s), u = new Vec3(up.x() * s, up.y() * s, up.z() * s);
        int l = LightTexture.FULL_BRIGHT;
        v(vc, pose, c.subtract(r).subtract(u), 0, 1, col[0], col[1], col[2], alpha, l, 0, 0, 1);
        v(vc, pose, c.add(r).subtract(u), 1, 1, col[0], col[1], col[2], alpha, l, 0, 0, 1);
        v(vc, pose, c.add(r).add(u), 1, 0, col[0], col[1], col[2], alpha, l, 0, 0, 1);
        v(vc, pose, c.subtract(r).add(u), 0, 0, col[0], col[1], col[2], alpha, l, 0, 0, 1);
    }

    static void v(VertexConsumer vc, PoseStack.Pose pose, Vec3 p, float u, float vv, int r, int g, int b, int a, int light, float nx, float ny, float nz) {
        vc.addVertex(pose, (float) p.x, (float) p.y, (float) p.z).setColor(r, g, b, a).setUv(u, vv)
                .setOverlay(OverlayTexture.NO_OVERLAY).setLight(light).setNormal(pose, nx, ny, nz);
    }

}
