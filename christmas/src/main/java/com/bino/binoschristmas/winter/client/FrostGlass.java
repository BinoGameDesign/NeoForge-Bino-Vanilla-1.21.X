package com.bino.binoschristmas.winter.client;

import com.bino.binoschristmas.winter.Winter;
import com.bino.binoschristmas.winter.WinterGate;
import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.blaze3d.vertex.VertexConsumer;
import net.minecraft.client.Minecraft;
import net.minecraft.client.renderer.LevelRenderer;
import net.minecraft.client.renderer.MultiBufferSource;
import net.minecraft.client.renderer.RenderType;
import net.minecraft.client.renderer.texture.OverlayTexture;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.LightLayer;
import net.minecraft.world.level.block.IronBarsBlock;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.phys.Vec3;
import net.neoforged.api.distmarker.Dist;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.fml.common.EventBusSubscriber;
import net.neoforged.neoforge.client.event.RenderLevelStageEvent;
import net.neoforged.neoforge.common.Tags;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;

// Gelo no vidro (refeito 04/12, pedido do Bino):
//  - LIGADO como no Connected Glass: vidros vizinhos formam uma janela so, e o gelo fica nas bordas e cantos da janela
//    inteira (nao em cada bloco). Cada face e dividida em 4 quartos; cada quarto escolhe um de 5 pedacos da textura
//    conforme os vizinhos (o jeito "CTM compacto"):
//      0 = canto de fora (sem vizinho do lado nem em cima/embaixo)   1 = meio (vizinhos em volta)
//      2 = borda de cima/embaixo (vizinho so do lado)                3 = borda do lado (vizinho so em cima/embaixo)
//      4 = canto de dentro (vizinhos dos dois lados, mas nao na diagonal)
//  - PROGRESSIVO em 5 estados: no frio, cada vidro vai congelando aos poucos (~1,5 min por estado; mais rapido nevando
//    e na nevasca); no calor (ou com luz forte perto, tipo tocha) derrete. A troca de um estado para o outro e suave.
//  - Texturas: textures/winter/frost_glass_0..4.png (estado 1 a 5), cada uma 80x16 = os 5 pedacos de 16x16 lado a lado.
//  - O quanto cada vidro congelou fica so na memoria do cliente (zera ao sair do mundo).
@EventBusSubscriber(modid = WinterGate.MODID, value = Dist.CLIENT)
public final class FrostGlass {
    private FrostGlass() {}

    static final int STAGES = 5, RADIUS = 12, MAX = 900;
    static final float STAGE_TICKS = 1800f, MELT_TICKS = 900f;
    static final ResourceLocation[] TEX = new ResourceLocation[STAGES];
    static { for (int i = 0; i < STAGES; i++) TEX[i] = Winter.id("textures/winter/frost_glass_" + i + ".png"); }

    // um lado de um vidro: centro, "direita" e "cima" (meio bloco cada), luz, e o pedaco (0..4) de cada quarto
    record Face(long key, Vec3 center, Vec3 right, Vec3 up, BlockPos light, int[] tiles) {}
    private static List<Face> faces = new ArrayList<>();
    private static final Map<Long, Float> LEVEL = new HashMap<>();   // vidro -> quanto congelou (0..5)
    private static long scanned;
    private static BlockPos scannedAt = BlockPos.ZERO;

    static void clear() { LEVEL.clear(); faces = new ArrayList<>(); scanned = 0; }

    private static boolean isBlock(BlockState s) { return s.is(Tags.Blocks.GLASS_BLOCKS); }
    private static boolean isPane(BlockState s) { return s.is(Tags.Blocks.GLASS_PANES) && s.getBlock() instanceof IronBarsBlock; }

    // o lado d deste vidro de bloco aparece? (nao encosta em outro vidro nem em bloco cheio)
    private static boolean exposed(Level level, BlockPos p, Direction d) {
        BlockPos n = p.relative(d);
        BlockState s = level.getBlockState(n);
        return !isBlock(s) && !s.isSolidRender(level, n);
    }

    private static boolean linked(Level level, BlockPos n, boolean pane, Direction d) {
        BlockState s = level.getBlockState(n);
        return pane ? isPane(s) : isBlock(s) && exposed(level, n, d);
    }

    private static void scan(Level level, BlockPos c, int dt) {
        List<Face> out = new ArrayList<>();
        for (BlockPos p : BlockPos.betweenClosed(c.offset(-RADIUS, -6, -RADIUS), c.offset(RADIUS, 6, RADIUS))) {
            BlockState s = level.getBlockState(p);
            boolean block = isBlock(s), pane = !block && isPane(s);
            if (!block && !pane) continue;
            long key = p.asLong();
            float lv = grow(level, p, key, dt);
            if (lv <= 0f || out.size() >= MAX) continue;
            for (Direction d : Direction.Plane.HORIZONTAL) {
                if (pane) {
                    // painel: so a placa do meio. Ligado no leste/oeste = placa virada para norte/sul (e vice-versa)
                    boolean alongX = s.getValue(IronBarsBlock.EAST) || s.getValue(IronBarsBlock.WEST);
                    boolean alongZ = s.getValue(IronBarsBlock.NORTH) || s.getValue(IronBarsBlock.SOUTH);
                    boolean facesZ = alongX || !alongZ, facesX = alongZ || !alongX;
                    if (d.getAxis() == Direction.Axis.Z ? !facesZ : !facesX) continue;
                } else if (!exposed(level, p, d)) continue;
                double off = pane ? 0.07 : 0.503;
                Vec3 center = Vec3.atCenterOf(p).add(d.getStepX() * off, 0, d.getStepZ() * off);
                BlockPos rStep = new BlockPos(-d.getStepZ(), 0, d.getStepX());
                Vec3 right = new Vec3(rStep.getX() * 0.5, 0, rStep.getZ() * 0.5), up = new Vec3(0, 0.5, 0);
                int[] tiles = new int[4];
                for (int q = 0; q < 4; q++) {   // q: 0 cima-esq, 1 cima-dir, 2 baixo-esq, 3 baixo-dir
                    int sx = (q & 1) == 1 ? 1 : -1, sy = q < 2 ? 1 : -1;
                    BlockPos side = p.offset(rStep.getX() * sx, 0, rStep.getZ() * sx), vert = p.above(sy);
                    boolean h = linked(level, side, pane, d), v = linked(level, vert, pane, d);
                    boolean diag = h && v && linked(level, side.above(sy), pane, d);
                    tiles[q] = !h && !v ? 0 : h && !v ? 2 : !h ? 3 : diag ? 1 : 4;
                }
                out.add(new Face(key, center, right, up, p.relative(d), tiles));
            }
        }
        faces = out;
        if (LEVEL.size() > 6000) LEVEL.entrySet().removeIf(en -> BlockPos.of(en.getKey()).distManhattan(c) > 64);
    }

    // congela no frio (mais rapido nevando), derrete no calor ou com luz forte (tocha, fogo) perto
    @SuppressWarnings("deprecation")
    private static float grow(Level level, BlockPos p, long key, int dt) {
        boolean cold = level.getBiome(p).value().coldEnoughToSnow(p) || WinterClient.airColdAt(level, p) >= 0.6f;
        int light = 0;
        for (Direction d : Direction.Plane.HORIZONTAL) light = Math.max(light, level.getBrightness(LightLayer.BLOCK, p.relative(d)));
        boolean heat = light >= 12;
        float lv = LEVEL.getOrDefault(key, 0f);
        if (cold && !heat) lv += dt / STAGE_TICKS * (1f + WinterClient.snow * 0.5f + WinterClient.blizzard);
        else lv -= dt / MELT_TICKS * (heat ? 3f : 1f);
        lv = Math.max(0f, Math.min(STAGES, lv));
        if (lv <= 0f) LEVEL.remove(key); else LEVEL.put(key, lv);
        return lv;
    }

    @SubscribeEvent
    public static void onRender(RenderLevelStageEvent e) {
        if (e.getStage() != RenderLevelStageEvent.Stage.AFTER_TRANSLUCENT_BLOCKS || !WinterGate.active()) return;
        Minecraft mc = Minecraft.getInstance();
        if (mc.level == null || mc.player == null) return;
        long now = mc.level.getGameTime();
        if (now - scanned >= 40 || mc.player.blockPosition().distManhattan(scannedAt) > 4) {
            int dt = scanned == 0 ? 40 : (int) Math.min(200, Math.max(0, now - scanned));
            scanned = now;
            scannedAt = mc.player.blockPosition();
            scan(mc.level, scannedAt, dt);
        }
        if (faces.isEmpty()) return;
        Vec3 cam = e.getCamera().getPosition();
        PoseStack ps = e.getPoseStack();
        ps.pushPose();
        ps.translate(-cam.x, -cam.y, -cam.z);
        MultiBufferSource.BufferSource buf = mc.renderBuffers().bufferSource();
        PoseStack.Pose pose = ps.last();
        // estado cheio por baixo; o proximo estado aparecendo por cima conforme congela (troca suave)
        for (int st = 0; st < STAGES; st++) {
            RenderType rt = RenderType.entityTranslucent(TEX[st]);
            VertexConsumer vc = null;
            for (Face f : faces) {
                float lv = LEVEL.getOrDefault(f.key, 0f);
                int base = (int) lv;
                float a = st < base ? (st == base - 1 ? 1f : 0f) : st == base ? lv - base : 0f;
                if (a < 0.02f) continue;
                if (vc == null) vc = buf.getBuffer(rt);
                int light = LevelRenderer.getLightColor(mc.level, f.light);
                int alpha = (int) (235 * a);
                for (int q = 0; q < 4; q++) quarter(vc, pose, f, q, alpha, light);
            }
            if (vc != null) buf.endBatch(rt);
        }
        ps.popPose();
    }

    // um quarto da face com o pedaco certo da textura (5 pedacos de 16 px lado a lado = 80 px)
    private static void quarter(VertexConsumer vc, PoseStack.Pose pose, Face f, int q, int alpha, int light) {
        int qx = q & 1, qy = q >> 1;   // qx 0 = esquerda, 1 = direita; qy 0 = cima, 1 = baixo
        Vec3 x0 = f.right.scale(qx == 0 ? -1 : 0), x1 = f.right.scale(qx == 0 ? 0 : 1);
        Vec3 y0 = f.up.scale(qy == 0 ? 0 : -1), y1 = f.up.scale(qy == 0 ? 1 : 0);   // y0 = embaixo, y1 = em cima
        float u0 = (f.tiles[q] * 16 + qx * 8) / 80f, u1 = u0 + 8 / 80f;
        float v0 = qy * 0.5f, v1 = v0 + 0.5f;   // v0 = em cima, v1 = embaixo
        Vec3 c = f.center;
        Vec3 n = f.right.cross(f.up).normalize();
        v(vc, pose, c.add(x0).add(y0), u0, v1, alpha, light, n);
        v(vc, pose, c.add(x1).add(y0), u1, v1, alpha, light, n);
        v(vc, pose, c.add(x1).add(y1), u1, v0, alpha, light, n);
        v(vc, pose, c.add(x0).add(y1), u0, v0, alpha, light, n);
    }

    private static void v(VertexConsumer vc, PoseStack.Pose pose, Vec3 p, float u, float v, int a, int light, Vec3 n) {
        vc.addVertex(pose, (float) p.x, (float) p.y, (float) p.z).setColor(255, 255, 255, a).setUv(u, v)
                .setOverlay(OverlayTexture.NO_OVERLAY).setLight(light).setNormal(pose, (float) n.x, (float) n.y, (float) n.z);
    }
}
