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
import net.neoforged.neoforge.client.event.ClientTickEvent;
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
// Vidro embacado (15/12, pedido do Bino):
//  - DENTRO quente x FORA nevando: se de um lado do vidro e ambiente fechado (sem ceu) com fornalha/defumador/alto-forno/
//    fogueira/lareira acesa ou fogo a ate 6 blocos, e do outro lado esta nevando ao ar livre, o lado de dentro embaca
//    (~1 min) e depois "sua": gotinhas escorrendo (~mais 1 min). Sem essa diferenca, desembaca devagar.
//  - BAFO: perto do vidro frio, cada respirada do jogador deixa uma mancha embacada onde ele esta olhando, que some sozinha.
//  - Texturas proprias: glass_fog.png (5 pedacos ligados, igual ao gelo), glass_drops.png (8 quadros 16x16 em coluna),
//    breath_fog.png (16x16). Geradas por tools/textures/gen_glass_fog.py; o Bino edita por cima.
@EventBusSubscriber(modid = WinterGate.MODID, value = Dist.CLIENT)
public final class FrostGlass {
    private FrostGlass() {}

    static final int STAGES = 5, RADIUS = 12, MAX = 900;
    static final float STAGE_TICKS = 1800f, MELT_TICKS = 900f;
    static final ResourceLocation[] TEX = new ResourceLocation[STAGES];
    static { for (int i = 0; i < STAGES; i++) TEX[i] = Winter.id("textures/winter/frost_glass_" + i + ".png"); }
    static final ResourceLocation FOG_TEX = Winter.id("textures/winter/glass_fog.png"), DROPS_TEX = Winter.id("textures/winter/glass_drops.png"),
            BREATH_TEX = Winter.id("textures/winter/breath_fog.png");
    static final float FOG_TICKS = 1200f, UNFOG_TICKS = 900f;
    private static final Map<Long, Float> FOG = new HashMap<>();
    private static final Map<Long, long[]> WARM_MEMORY = new HashMap<>();   // vidro -> {lado quente, ate quando}
    static final long WARM_KEEP = 5400L;     // vidro -> embacado (0..1) e suando (1..2)
    private static List<Face> fogFaces = new ArrayList<>();
    // mancha do bafo: ponto, direita/cima (ja com o tamanho), quando nasceu
    record Breath(Vec3 at, Vec3 right, Vec3 up, BlockPos light, long born) {}
    private static final java.util.ArrayDeque<Breath> BREATHS = new java.util.ArrayDeque<>();
    static final int BREATH_LIFE = 200;

    // um lado de um vidro: centro, "direita" e "cima" (meio bloco cada), luz, e o pedaco (0..4) de cada quarto
    record Face(long key, Vec3 center, Vec3 right, Vec3 up, BlockPos light, int[] tiles) {}
    private static List<Face> faces = new ArrayList<>();
    private static final Map<Long, Float> LEVEL = new HashMap<>();   // vidro -> quanto congelou (0..5)
    private static long scanned;
    private static BlockPos scannedAt = BlockPos.ZERO;

    static void clear() { LEVEL.clear(); FOG.clear(); WARM_MEMORY.clear(); BREATHS.clear(); faces = new ArrayList<>(); fogFaces = new ArrayList<>(); scanned = 0; }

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
        List<Face> out = new ArrayList<>(), fogOut = new ArrayList<>();
        List<BlockPos> heat = null;
        for (BlockPos p : BlockPos.betweenClosed(c.offset(-RADIUS, -6, -RADIUS), c.offset(RADIUS, 6, RADIUS))) {
            BlockState s = level.getBlockState(p);
            boolean block = isBlock(s), pane = !block && isPane(s);
            if (!block && !pane) continue;
            long key = p.asLong();
            if (heat == null) heat = heatSources(level, c);
            // embacado: lado quente (fechado, com fogo perto) x lado frio (ar livre, nevando)
            Direction warm = warmSide(level, p, heat);
            // (15/12) o comodo guarda o calor: o lado quente continua valendo ~4,5 min depois que o fogo apaga
            long gt = level.getGameTime();
            if (warm != null) WARM_MEMORY.put(key, new long[]{warm.get3DDataValue(), gt + WARM_KEEP});
            else {
                long[] mem = WARM_MEMORY.get(key);
                if (mem != null && gt < mem[1]) {
                    Direction md = Direction.from3DDataValue((int) mem[0]);
                    BlockPos inside = p.relative(md), outside = p.relative(md.getOpposite());
                    if (open(level, inside) && !level.canSeeSky(inside) && snowingAt(level, outside)) warm = md;
                } else if (mem != null) WARM_MEMORY.remove(key);
            }
            float fog = FOG.getOrDefault(key, 0f);
            fog = warm != null ? Math.min(2f, fog + dt / FOG_TICKS) : fog - dt / UNFOG_TICKS;
            if (fog <= 0f) FOG.remove(key); else FOG.put(key, fog);
            if (fog > 0f && warm != null && fogOut.size() < MAX) fogOut.add(face(level, p, warm, pane, key));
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
        fogFaces = fogOut;
        if (WARM_MEMORY.size() > 6000) WARM_MEMORY.entrySet().removeIf(en -> BlockPos.of(en.getKey()).distManhattan(c) > 64);
        if (FOG.size() > 6000) FOG.entrySet().removeIf(en -> BlockPos.of(en.getKey()).distManhattan(c) > 64);
        if (LEVEL.size() > 6000) LEVEL.entrySet().removeIf(en -> BlockPos.of(en.getKey()).distManhattan(c) > 64);
    }

    // uma face de vidro virada para d (o lado quente), com os pedacos ligados aos vizinhos
    private static Face face(Level level, BlockPos p, Direction d, boolean pane, long key) {
        double off = pane ? 0.08 : 0.505;
        Vec3 center = Vec3.atCenterOf(p).add(d.getStepX() * off, 0, d.getStepZ() * off);
        BlockPos rStep = new BlockPos(-d.getStepZ(), 0, d.getStepX());
        Vec3 right = new Vec3(rStep.getX() * 0.5, 0, rStep.getZ() * 0.5), up = new Vec3(0, 0.5, 0);
        int[] tiles = new int[4];
        for (int q = 0; q < 4; q++) {
            int sx = (q & 1) == 1 ? 1 : -1, sy = q < 2 ? 1 : -1;
            BlockPos side = p.offset(rStep.getX() * sx, 0, rStep.getZ() * sx), vert = p.above(sy);
            boolean h = linked(level, side, pane, d), v = linked(level, vert, pane, d);
            boolean diag = h && v && linked(level, side.above(sy), pane, d);
            tiles[q] = !h && !v ? 0 : h && !v ? 2 : !h ? 3 : diag ? 1 : 4;
        }
        return new Face(key, center, right, up, p.relative(d), tiles);
    }

    // fornalhas/defumadores/alto-fornos/fogueiras/lareiras acesas e fogo perto do jogador (lido uma vez por varredura)
    private static List<BlockPos> heatSources(Level level, BlockPos c) {
        List<BlockPos> out = new ArrayList<>();
        int r = RADIUS + 6;
        for (BlockPos p : BlockPos.betweenClosed(c.offset(-r, -8, -r), c.offset(r, 8, r))) {
            BlockState s = level.getBlockState(p);
            if (s.isAir()) continue;
            boolean lit = s.hasProperty(net.minecraft.world.level.block.state.properties.BlockStateProperties.LIT)
                    && s.getValue(net.minecraft.world.level.block.state.properties.BlockStateProperties.LIT);
            var b = s.getBlock();
            boolean hot = lit && (b instanceof net.minecraft.world.level.block.AbstractFurnaceBlock || b instanceof net.minecraft.world.level.block.CampfireBlock
                    || net.minecraft.core.registries.BuiltInRegistries.BLOCK.getKey(b).getPath().contains("fireplace"))
                    || s.is(net.minecraft.tags.BlockTags.FIRE);
            if (hot) { out.add(p.immutable()); if (out.size() > 64) break; }
        }
        return out;
    }

    // de que lado do vidro esta o quente (ambiente fechado com fogo a ate 6 blocos), se do outro lado estiver nevando ao ar livre
    @javax.annotation.Nullable
    private static Direction warmSide(Level level, BlockPos p, List<BlockPos> heat) {
        if (heat.isEmpty()) return null;
        for (Direction d : Direction.Plane.HORIZONTAL) {
            BlockPos in = p.relative(d), out = p.relative(d.getOpposite());
            if (!open(level, in) || !open(level, out)) continue;
            if (level.canSeeSky(in) || !snowingAt(level, out)) continue;
            for (BlockPos h : heat) if (h.distSqr(in) <= 36) return d;
        }
        return null;
    }

    private static boolean open(Level level, BlockPos p) {
        BlockState s = level.getBlockState(p);
        return !s.isSolidRender(level, p) && !isBlock(s);
    }

    private static boolean snowingAt(Level level, BlockPos p) {
        if (!level.canSeeSky(p)) return false;
        boolean snowBiome = level.getBiome(p).value().getPrecipitationAt(p) == net.minecraft.world.level.biome.Biome.Precipitation.SNOW;
        return level.isRaining() && snowBiome || WinterClient.snow > 0.2f;
    }

    // bafo: a cada respirada no frio, mancha embacada no vidro para onde o jogador olha (ate 1,6 blocos)
    @SubscribeEvent
    public static void onTick(ClientTickEvent.Post e) {
        Minecraft mc = Minecraft.getInstance();
        if (!WinterGate.active() || mc.level == null || mc.player == null || mc.isPaused()) return;
        long now = mc.level.getGameTime();
        while (!BREATHS.isEmpty() && now - BREATHS.peekFirst().born > BREATH_LIFE) BREATHS.pollFirst();
        if ((now + mc.player.getId()) % 50 != 0 || mc.player.isUnderWater() || mc.player.isSpectator()) return;
        Vec3 eye = mc.player.getEyePosition(), look = mc.player.getLookAngle();
        var hit = mc.level.clip(new net.minecraft.world.level.ClipContext(eye, eye.add(look.scale(1.6)),
                net.minecraft.world.level.ClipContext.Block.OUTLINE, net.minecraft.world.level.ClipContext.Fluid.NONE, mc.player));
        if (hit.getType() != net.minecraft.world.phys.HitResult.Type.BLOCK || !hit.getDirection().getAxis().isHorizontal()) return;
        BlockPos gp = hit.getBlockPos();
        BlockState gs = mc.level.getBlockState(gp);
        if (!isBlock(gs) && !isPane(gs)) return;
        // so embaca vidro frio: congelado, em bioma de neve ou com o ar gelado
        boolean cold = LEVEL.containsKey(gp.asLong()) || mc.level.getBiome(gp).value().coldEnoughToSnow(gp) || WinterClient.airColdAt(mc.level, gp) >= 0.4f;
        if (!cold) return;
        Direction d = hit.getDirection();
        float size = 0.22f + mc.level.random.nextFloat() * 0.08f;
        Vec3 right = new Vec3(-d.getStepZ() * size, 0, d.getStepX() * size), up = new Vec3(0, size, 0);
        Vec3 at = hit.getLocation().add(d.getStepX() * 0.008, 0, d.getStepZ() * 0.008);
        BREATHS.addLast(new Breath(at, right, up, gp.relative(d), now));
        if (BREATHS.size() > 40) BREATHS.pollFirst();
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
        if (faces.isEmpty() && fogFaces.isEmpty() && BREATHS.isEmpty()) return;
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
        renderFog(mc, buf, pose, now, e.getPartialTick().getGameTimeDeltaPartialTick(false));
        ps.popPose();
    }

    // neblina (ligada entre vidros) + gotas escorrendo quando ja "suou" + manchas do bafo
    private static void renderFog(Minecraft mc, MultiBufferSource.BufferSource buf, PoseStack.Pose pose, long now, float pt) {
        if (!fogFaces.isEmpty()) {
            RenderType rt = RenderType.entityTranslucent(FOG_TEX);
            VertexConsumer vc = buf.getBuffer(rt);
            for (Face f : fogFaces) {
                float fog = Math.min(1f, FOG.getOrDefault(f.key, 0f));
                if (fog < 0.02f) continue;
                int light = LevelRenderer.getLightColor(mc.level, f.light);
                for (int q = 0; q < 4; q++) quarter(vc, pose, f, q, (int) (255 * fog), light);
            }
            buf.endBatch(rt);
            RenderType dt = RenderType.entityTranslucent(DROPS_TEX);
            VertexConsumer dv = null;
            for (Face f : fogFaces) {
                float sweat = FOG.getOrDefault(f.key, 0f) - 1f;
                if (sweat < 0.02f) continue;
                if (dv == null) dv = buf.getBuffer(dt);
                int light = LevelRenderer.getLightColor(mc.level, f.light);
                int frame = (int) ((now / 5 + (f.key * 31 & 7)) % 8);   // 8 quadros, 4 por segundo
                float v0 = frame / 8f, v1 = v0 + 1 / 8f;
                Vec3 n = f.right.cross(f.up).normalize(), c = f.center.add(n.scale(0.002));
                int a = (int) (255 * Math.min(1f, sweat));
                v(dv, pose, c.subtract(f.right).subtract(f.up), 0, v1, a, light, n);
                v(dv, pose, c.add(f.right).subtract(f.up), 1, v1, a, light, n);
                v(dv, pose, c.add(f.right).add(f.up), 1, v0, a, light, n);
                v(dv, pose, c.subtract(f.right).add(f.up), 0, v0, a, light, n);
            }
            if (dv != null) buf.endBatch(dt);
        }
        if (!BREATHS.isEmpty()) {
            RenderType bt = RenderType.entityTranslucent(BREATH_TEX);
            VertexConsumer bv = buf.getBuffer(bt);
            for (Breath b : BREATHS) {
                float age = (now - b.born + pt) / BREATH_LIFE;
                float grow = Math.min(1f, age * 12f);                  // aparece rapido
                float a = grow * (age < 0.3f ? 1f : 1f - (age - 0.3f) / 0.7f);   // e some devagar
                if (a <= 0.01f) continue;
                float sc = 0.7f + 0.3f * grow + age * 0.3f;            // espalha um pouquinho
                Vec3 r = b.right.scale(sc), u = b.up.scale(sc), n = r.cross(u).normalize();
                int light = LevelRenderer.getLightColor(mc.level, b.light);
                int al = (int) (255 * a);
                v(bv, pose, b.at.subtract(r).subtract(u), 0, 1, al, light, n);
                v(bv, pose, b.at.add(r).subtract(u), 1, 1, al, light, n);
                v(bv, pose, b.at.add(r).add(u), 1, 0, al, light, n);
                v(bv, pose, b.at.subtract(r).add(u), 0, 0, al, light, n);
            }
            buf.endBatch(bt);
        }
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
