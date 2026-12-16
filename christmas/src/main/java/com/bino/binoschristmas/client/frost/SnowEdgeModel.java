package com.bino.binoschristmas.client.frost;

import java.util.ArrayList;
import java.util.List;
import net.minecraft.client.Minecraft;
import net.minecraft.client.renderer.RenderType;
import net.minecraft.client.renderer.block.model.BakedQuad;
import net.minecraft.client.renderer.texture.MissingTextureAtlasSprite;
import net.minecraft.client.renderer.texture.TextureAtlas;
import net.minecraft.client.renderer.texture.TextureAtlasSprite;
import net.minecraft.client.resources.model.BakedModel;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.util.Mth;
import net.minecraft.util.RandomSource;
import net.minecraft.world.level.BlockAndTintGetter;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.SnowLayerBlock;
import net.minecraft.world.level.block.state.BlockState;
import net.neoforged.neoforge.client.ChunkRenderTypeSet;
import net.neoforged.neoforge.client.model.BakedModelWrapper;
import net.neoforged.neoforge.client.model.data.ModelData;
import net.neoforged.neoforge.client.model.data.ModelProperty;
import net.neoforged.neoforge.client.model.pipeline.QuadBakingVertexConsumer;
import org.jetbrains.annotations.Nullable;

// (14/12, pedido do Bino) Neve "conectada": a camada de neve (e o bloco de neve) derrama uma borda irregular de neve
// por cima do chao vizinho que nao tem neve, como nos pacotes de textura conectada. Lados livres ganham uma faixa de
// ~2 a 6 px; cantos com os dois lados e a diagonal livres ganham um canto arredondado. A borda usa a propria textura
// de neve do jogo, recortada (FrostSprites.snowEdge), e vai na camada "cutout" (a neve normal fica na solida).
public class SnowEdgeModel extends BakedModelWrapper<BakedModel> {
    public static final ModelProperty<Integer> EDGES = new ModelProperty<>();   // bits 0-3: lados N,S,O,L; 4-7: cantos NO,NL,SO,SL
    private static final Direction[] SIDES = {Direction.NORTH, Direction.SOUTH, Direction.WEST, Direction.EAST};
    private static final float D = 8f / 16f;   // quanto a borda avanca no vizinho: metade de cima da mascara (16/12: o canto do Bino vai ate 8 px)
    private static final ChunkRenderTypeSet TYPES = ChunkRenderTypeSet.of(RenderType.solid(), RenderType.cutout());
    @SuppressWarnings("unchecked")
    private final List<BakedQuad>[] cache = new List[256 * FrostSprites.VARIANTS];
    private final boolean full;   // bloco de neve inteiro: a borda vai no topo do vizinho (altura 1)

    public SnowEdgeModel(BakedModel base, boolean full) { super(base); this.full = full; }

    // vizinho que recebe borda: chao firme sem neve na altura certa
    static boolean takes(BlockAndTintGetter l, BlockPos n, boolean full) {
        BlockState s = l.getBlockState(n);
        if (s.is(Blocks.SNOW) || s.is(Blocks.SNOW_BLOCK) || s.is(Blocks.POWDER_SNOW) || s.is(com.bino.binoschristmas.ChristmasRegistry.DRIFT_SNOW.get())) return false;
        if (full) {   // bloco de neve: vizinho e um bloco solido com ar em cima
            BlockState up = l.getBlockState(n.above());
            return s.isFaceSturdy(l, n, Direction.UP) && !up.is(Blocks.SNOW) && up.getCollisionShape(l, n.above()).isEmpty();
        }
        // camada de neve: vizinho sem colisao (ar, grama baixa, flor) em cima de chao firme
        return s.getCollisionShape(l, n).isEmpty() && l.getBlockState(n.below()).isFaceSturdy(l, n.below(), Direction.UP);
    }

    @Override
    public ModelData getModelData(BlockAndTintGetter level, BlockPos pos, BlockState state, ModelData data) {
        ModelData d = super.getModelData(level, pos, state, data);
        int m = 0;
        for (int i = 0; i < 4; i++) if (takes(level, pos.relative(SIDES[i]), full)) m |= 1 << i;
        // cantos: N/S (bit 0/1) x O/L (bit 2/3)
        int c = 0;
        for (int a = 0; a < 2; a++) for (int b = 2; b < 4; b++)
            if ((m >> a & 1) != 0 && (m >> b & 1) != 0 && takes(level, pos.relative(SIDES[a]).relative(SIDES[b]), full)) c |= 1 << (4 + (a * 2 + (b - 2)));
        m |= c;
        if (m != 0) m |= (int) (Mth.getSeed(pos) >>> 13 & 3) << 8;   // (16/12) qual variante da borda (cada lado gira a partir dela)
        ModelData.Builder bd = m == 0 ? null : d.derive().with(EDGES, m);
        // (16/12 v4) montinho arredondado: alturas dos 8 vizinhos (px); so quando algum e mais baixo que esta neve
        if (!full && state.hasProperty(SnowLayerBlock.LAYERS) && state.getValue(SnowLayerBlock.LAYERS) < 8) {
            int layers = state.getValue(SnowLayerBlock.LAYERS), H = layers * 2;
            long key = layers;
            boolean lower = false;
            for (int i = 0; i < 8; i++) {
                int[] o = AROUND[i];
                int nh = neighborHeight(level, pos.offset(o[0], 0, o[1]));
                if (nh < H || i < 4 && nh >= 17) lower = true;   // (16/12) mais baixo, ou bloco cheio do lado: escora
                key |= (long) nh << (4 + i * 5);
            }
            if (lower) {
                key |= (Mth.getSeed(pos) >>> 11 & 3L) << 44;   // (16/12) 4 jeitos de montinho, sorteados pela posicao
                if (bd == null) bd = d.derive();
                bd.with(DRIFT, key);
            }
        }
        // (16/12) rastro pisado (Footprints): fica no proprio bloco, como terreno (o shader le igual a neve em volta)
        long[] imp = com.bino.binoschristmas.winter.client.Footprints.levels(pos);
        if (imp != null) {
            if (bd == null) bd = d.derive();
            bd.with(IMPRINT, imp);
        }
        return bd == null ? d : bd.build();
    }

    public static final ModelProperty<long[]> IMPRINT = new ModelProperty<>();

    // celulas de 2x2 px pisadas (2 bits cada: 0 = nada, 1 = beira, 3 = fundo), um pouquinho acima da neve
    private List<BakedQuad> imprint(long[] imp, BlockState state, @Nullable Long drift) {
        int[][] hs = drift == null ? null : heights(drift);   // montinho: cada celula na altura dela
        var atlas = Minecraft.getInstance().getModelManager().getAtlas(TextureAtlas.LOCATION_BLOCKS);
        TextureAtlasSprite[] sp = {null, atlas.getSprite(FrostSprites.imprintId(1)), atlas.getSprite(FrostSprites.imprintId(2)), atlas.getSprite(FrostSprites.imprintId(3))};
        if (sp[1].contents().name().equals(MissingTextureAtlasSprite.getLocation())) return List.of();
        float y = full || !state.hasProperty(SnowLayerBlock.LAYERS) ? 1f : state.getValue(SnowLayerBlock.LAYERS) * 2 / 16f;
        y += 0.0015f;
        List<BakedQuad> out = new ArrayList<>();
        for (int k = 0; k < 64; k++) {
            int lv = (int) (imp[k >> 5] >>> ((k & 31) * 2) & 3);
            if (lv == 0) continue;
            float x0 = (k % 8) / 8f, z0 = (k / 8) / 8f, x1 = x0 + 0.125f, z1 = z0 + 0.125f;
            float cy = hs == null ? y : hs[k % 8][k / 8] / 16f + 0.0015f;
            out.add(flat(sp[lv], cy, new float[][]{{x0, z0}, {x0, z1}, {x1, z1}, {x1, z0}}, new float[][]{{x0, z0}, {x0, z1}, {x1, z1}, {x1, z0}}));
        }
        return out;
    }

    // vizinhos: N, S, O, L, NO, NL, SO, SL (dx, dz)
    private static final int[][] AROUND = {{0, -1}, {0, 1}, {-1, 0}, {1, 0}, {-1, -1}, {1, -1}, {-1, 1}, {1, 1}};
    public static final ModelProperty<Long> DRIFT = new ModelProperty<>();

    // altura da neve do vizinho em px: camada = 2 x camadas; bloco de neve ou parede = 16 (encosta reto); resto = 0
    private static int neighborHeight(BlockAndTintGetter l, BlockPos n) {
        BlockState s = l.getBlockState(n);
        if (s.is(Blocks.SNOW)) return s.getValue(SnowLayerBlock.LAYERS) * 2;
        if (s.hasProperty(com.bino.binoschristmas.leaves.FallenLeavesBlock.SNOW)) return s.getValue(com.bino.binoschristmas.leaves.FallenLeavesBlock.SNOW) * 2;   // folhas em cima da neve
        if (s.is(Blocks.POWDER_SNOW)) return 16;
        if (s.is(Blocks.SNOW_BLOCK) || s.isSolidRender(l, n)) return 17;   // 17 = bloco cheio de verdade (a neve pode escorar nele)
        return 0;
    }

    @Override
    public ChunkRenderTypeSet getRenderTypes(BlockState state, RandomSource rand, ModelData data) {
        return data.get(EDGES) == null && data.get(IMPRINT) == null ? super.getRenderTypes(state, rand, data) : TYPES;
    }

    @Override
    public List<BakedQuad> getQuads(@Nullable BlockState state, @Nullable Direction side, RandomSource rand, ModelData data, @Nullable RenderType rt) {
        Integer m = data.get(EDGES);
        if (rt == RenderType.cutout()) {
            if (side != null) return List.of();
            long[] imp = data.get(IMPRINT);
            if (imp == null) return m == null ? List.of() : edges(m & 0x3FF);
            List<BakedQuad> all = new ArrayList<>(imprint(imp, state, data.get(DRIFT)));
            if (m != null) all.addAll(edges(m & 0x3FF));
            return all;
        }
        // (16/12 v4) neve mais alta que algum vizinho: montinho arredondado (so caixas retas, sem rampas)
        Long drift = data.get(DRIFT);
        if (drift != null && (rt == null || rt == RenderType.solid())) return side != null ? List.of() : drift(drift);
        return super.getQuads(state, side, rand, data, rt == RenderType.cutout() ? null : rt);
    }

    private List<BakedQuad> edges(int m) {
        List<BakedQuad> q = cache[m];
        if (q != null) return q;
        var atlas = Minecraft.getInstance().getModelManager().getAtlas(TextureAtlas.LOCATION_BLOCKS);
        int v = m >> 8 & 3;
        TextureAtlasSprite[] es = new TextureAtlasSprite[4], cs = new TextureAtlasSprite[4];
        for (int k = 0; k < 4; k++) {   // cada lado/canto usa uma variante diferente, a partir da sorteada para o bloco
            es[k] = atlas.getSprite(FrostSprites.edgeId((v + k) & 3));
            cs[k] = atlas.getSprite(FrostSprites.cornerId((v + k * 3) & 3));
        }
        if (es[0].contents().name().equals(MissingTextureAtlasSprite.getLocation())) return cache[m] = List.of();
        List<BakedQuad> out = new ArrayList<>();
        float y = (full ? 1f : 0f) + 0.003f;
        // lados: faixa de 1 x D encostada no lado; v=0 fica junto do bloco de neve
        if ((m & 1) != 0) out.add(flat(es[0], y, new float[][]{{1, -D}, {0, -D}, {0, 0}, {1, 0}}, new float[][]{{1, D}, {0, D}, {0, 0}, {1, 0}}));   // norte
        if ((m & 2) != 0) out.add(flat(es[1], y, new float[][]{{0, 1 + D}, {1, 1 + D}, {1, 1}, {0, 1}}, new float[][]{{0, D}, {1, D}, {1, 0}, {0, 0}}));   // sul
        if ((m & 4) != 0) out.add(flat(es[2], y, new float[][]{{-D, 0}, {-D, 1}, {0, 1}, {0, 0}}, new float[][]{{0, D}, {1, D}, {1, 0}, {0, 0}}));   // oeste
        if ((m & 8) != 0) out.add(flat(es[3], y, new float[][]{{1 + D, 1}, {1 + D, 0}, {1, 0}, {1, 1}}, new float[][]{{0, D}, {1, D}, {1, 0}, {0, 0}}));   // leste
        // cantos: quadrado D x D na diagonal; (0,0) do sprite fica no canto do bloco de neve
        float[][] cuv = {{D, D}, {0, D}, {0, 0}, {D, 0}};
        if ((m & 16) != 0) out.add(flat(cs[0], y, new float[][]{{-D, -D}, {-D, 0}, {0, 0}, {0, -D}}, new float[][]{{D, D}, {D, 0}, {0, 0}, {0, D}}));   // NO
        if ((m & 32) != 0) out.add(flat(cs[1], y, new float[][]{{1, -D}, {1, 0}, {1 + D, 0}, {1 + D, -D}}, new float[][]{{0, D}, {0, 0}, {D, 0}, {D, D}}));   // NL
        if ((m & 64) != 0) out.add(flat(cs[2], y, new float[][]{{-D, 1}, {-D, 1 + D}, {0, 1 + D}, {0, 1}}, new float[][]{{D, 0}, {D, D}, {0, D}, {0, 0}}));   // SO
        if ((m & 128) != 0) out.add(flat(cs[3], y, new float[][]{{1, 1}, {1, 1 + D}, {1 + D, 1 + D}, {1 + D, 1}}, cuv.length == 4 ? new float[][]{{0, 0}, {0, D}, {D, D}, {D, 0}} : cuv));   // SL
        return cache[m] = List.copyOf(out);
    }

    // ------------------------------------------------------------------ montinho arredondado (16/12 v4)
    // Grade 8x8 (celulas de 2 px). A altura de cada celula e limitada pela altura do vizinho mais baixo + a distancia ate
    // ele (1,1 px de altura por px de distancia, cantos pela distancia ate a quina): vira um monte redondo em degraus de 1 px.
    // So caixas retas com as faces na ordem do jogo (a versao com rampas dava buraco e parte escura).
    // Guardado por (camadas + alturas dos 8 vizinhos): campos de neve repetem muito, entao quase tudo vem pronto.
    private static final java.util.Map<Long, List<BakedQuad>> DRIFTS = new java.util.concurrent.ConcurrentHashMap<>();
    static final float SLOPE = 1.1f;
    static final float[] SLOPES = {0.85f, 1.05f, 1.25f, 1.5f};   // monte mais espalhado ... mais redondinho

    public static void clearDrifts() { DRIFTS.clear(); HEIGHTS.clear(); }

    private static final java.util.Map<Long, int[][]> HEIGHTS = new java.util.concurrent.ConcurrentHashMap<>();

    // alturas (px) das celulas 8x8 do montinho
    static int[][] heights(long key) {
        int[][] got = HEIGHTS.get(key);
        if (got != null) return got;
        int H = (int) (key & 15) * 2, variant = (int) (key >>> 44 & 3);
        float SLOPE = SLOPES[variant];
        int[] nh = new int[8];
        for (int i = 0; i < 8; i++) nh[i] = (int) (key >>> (4 + i * 5) & 31);
        int G = 8;
        int[][] h = new int[G][G];
        int floor = Math.min(H, Math.min(Math.min(nh[0], nh[1]), Math.min(nh[2], nh[3])));   // nunca abaixo do vizinho mais baixo dos lados
        for (int x = 0; x < G; x++) for (int z = 0; z < G; z++) {
            float cx = x * 2 + 1, cz = z * 2 + 1;
            float lim = H;
            lim = Math.min(lim, nh[0] + SLOPE * cz);          // norte
            lim = Math.min(lim, nh[1] + SLOPE * (16 - cz));   // sul
            lim = Math.min(lim, nh[2] + SLOPE * cx);          // oeste
            lim = Math.min(lim, nh[3] + SLOPE * (16 - cx));   // leste
            lim = Math.min(lim, nh[4] + SLOPE * (float) Math.hypot(cx, cz));
            lim = Math.min(lim, nh[5] + SLOPE * (float) Math.hypot(16 - cx, cz));
            lim = Math.min(lim, nh[6] + SLOPE * (float) Math.hypot(cx, 16 - cz));
            lim = Math.min(lim, nh[7] + SLOPE * (float) Math.hypot(16 - cx, 16 - cz));
            // quinas com os dois lados mais baixos: arredonda com raio de meio bloco
            lim = Math.min(lim, corner(nh[0], nh[2], H, cz, cx, SLOPE));
            lim = Math.min(lim, corner(nh[0], nh[3], H, cz, 16 - cx, SLOPE));
            lim = Math.min(lim, corner(nh[1], nh[2], H, 16 - cz, cx, SLOPE));
            lim = Math.min(lim, corner(nh[1], nh[3], H, 16 - cz, 16 - cx, SLOPE));
            if (lim < H - 0.5f) lim += (hash(x, z, variant * 17 + 3) - 0.5f) * 1.4f;   // contorno irregular so na descida (no alto, buraquinho nao)
            int v = Math.max(Math.max(1, floor), Math.min(H, Math.round(lim)));   // nunca 0: o chao embaixo da neve nao e desenhado
            // na beira, nunca mais baixo que a neve vizinha (a lateral dela, virada para ca, o jogo nao desenha)
            if (z == 0 && nh[0] < 16) v = Math.max(v, Math.min(H, nh[0]));
            if (z == G - 1 && nh[1] < 16) v = Math.max(v, Math.min(H, nh[1]));
            if (x == 0 && nh[2] < 16) v = Math.max(v, Math.min(H, nh[2]));
            if (x == G - 1 && nh[3] < 16) v = Math.max(v, Math.min(H, nh[3]));
            h[x][z] = v;
        }
        // (16/12) escorada: com bloco cheio do lado (parede, bloco de neve), a neve sobe encostada nele.
        // 4 jeitos (o mesmo sorteio do montinho): alcance 5/7/9/12 px, subida ate 4/6/6/8 px, curva reta/funda/cheia
        // (16/12 v2) mais baixa (nao vira parede) e so em bloco cheio de verdade (nao em camada de 8, folhas...)
        int[] reach = {4, 6, 8, 10}, rise = {3, 4, 5, 6};
        float[] pw = {1.0f, 1.6f, 0.7f, 1.2f};
        for (int x = 0; x < G; x++) for (int z = 0; z < G; z++) {
            float cx = x * 2 + 1, cz = z * 2 + 1, lean = 0;
            float[] dist = {cz, 16 - cz, cx, 16 - cx};
            for (int sd = 0; sd < 4; sd++) {
                if (nh[sd] < 17) continue;
                float t = 1 - dist[sd] / reach[variant];
                if (t > 0) lean = Math.max(lean, rise[variant] * (float) Math.pow(t, pw[variant]));
            }
            if (lean > 0) {
                lean += (hash(x, z, variant * 31 + 7) - 0.5f) * 0.8f;   // um pouco irregular
                h[x][z] = Math.max(h[x][z], Math.min(Math.min(14, H + 6), Math.round(H + lean)));
            }
        }
        // sem buraquinhos: celula mais baixa que todos os vizinhos sobe ate o mais baixo deles (neve de verdade nao tem)
        for (int pass = 0; pass < 2; pass++)
            for (int x = 0; x < G; x++) for (int z = 0; z < G; z++) {
                int lo = Integer.MAX_VALUE;
                if (x > 0) lo = Math.min(lo, h[x - 1][z]);
                if (x < G - 1) lo = Math.min(lo, h[x + 1][z]);
                if (z > 0) lo = Math.min(lo, h[x][z - 1]);
                if (z < G - 1) lo = Math.min(lo, h[x][z + 1]);
                boolean edgeCell = x == 0 || z == 0 || x == G - 1 || z == G - 1;
                if (!edgeCell && lo != Integer.MAX_VALUE && h[x][z] < lo) h[x][z] = lo;
            }
        if (HEIGHTS.size() < 20000) HEIGHTS.put(key, h);
        return h;
    }

    private static List<BakedQuad> drift(long key) {
        List<BakedQuad> got = DRIFTS.get(key);
        if (got != null) return got;
        var atlas = Minecraft.getInstance().getModelManager().getAtlas(TextureAtlas.LOCATION_BLOCKS);
        TextureAtlasSprite snow = atlas.getSprite(net.minecraft.resources.ResourceLocation.withDefaultNamespace("block/snow"));
        int G = 8;
        int[] nh = new int[8];
        for (int i = 0; i < 8; i++) nh[i] = (int) (key >>> (4 + i * 5) & 31);
        int[][] h = heights(key);
        List<BakedQuad> out = new ArrayList<>();
        for (int z = 0; z < G; z++) {   // topos (junta celulas iguais na linha)
            int x = 0;
            while (x < G) {
                int hh = h[x][z], x1 = x + 1;
                while (x1 < G && h[x1][z] == hh) x1++;
                if (hh > 0) out.add(box(snow, Direction.UP, x * 2, hh, z * 2, x1 * 2, hh, z * 2 + 2));
                x = x1;
            }
        }
        for (int x = 0; x < G; x++) for (int z = 0; z < G; z++) {   // degraus e beiradas
            int hh = h[x][z];
            if (hh == 0) continue;
            int n = z > 0 ? h[x][z - 1] : Math.min(hh, nh[0]);
            int so = z < G - 1 ? h[x][z + 1] : Math.min(hh, nh[1]);
            int w = x > 0 ? h[x - 1][z] : Math.min(hh, nh[2]);
            int e = x < G - 1 ? h[x + 1][z] : Math.min(hh, nh[3]);
            if (n < hh) out.add(box(snow, Direction.NORTH, x * 2, n, z * 2, x * 2 + 2, hh, z * 2));
            if (so < hh) out.add(box(snow, Direction.SOUTH, x * 2, so, z * 2 + 2, x * 2 + 2, hh, z * 2 + 2));
            if (w < hh) out.add(box(snow, Direction.WEST, x * 2, w, z * 2, x * 2, hh, z * 2 + 2));
            if (e < hh) out.add(box(snow, Direction.EAST, x * 2 + 2, e, z * 2, x * 2 + 2, hh, z * 2 + 2));
        }
        got = List.copyOf(out);
        if (DRIFTS.size() < 20000) DRIFTS.put(key, got);
        return got;
    }

    private static float hash(int x, int y, int seed) {
        int h = x * 374761393 + y * 668265263 + seed * 982451653;
        h = (h ^ (h >>> 13)) * 1274126177;
        return ((h ^ (h >>> 16)) & 0xFFFF) / 65535f;
    }

    private static float corner(int na, int nb, int H, float a, float b, float slope) {
        if (na >= H || nb >= H) return 99;
        float r = 8f;
        if (a >= r || b >= r) return 99;
        return Math.min(na, nb) + slope * (r - (float) Math.hypot(r - a, r - b));
    }

    // uma face de um retangulo em px (0..16), na ordem de vertices das faces do jogo; textura da neve no mesmo lugar do bloco
    private static BakedQuad box(TextureAtlasSprite s, Direction dir, float x0, float y0, float z0, float x1, float y1, float z1) {
        float[][] p = switch (dir) {
            case UP -> new float[][]{{x0, y1, z0}, {x0, y1, z1}, {x1, y1, z1}, {x1, y1, z0}};
            case NORTH -> new float[][]{{x1, y1, z0}, {x1, y0, z0}, {x0, y0, z0}, {x0, y1, z0}};
            case SOUTH -> new float[][]{{x0, y1, z1}, {x0, y0, z1}, {x1, y0, z1}, {x1, y1, z1}};
            case WEST -> new float[][]{{x0, y1, z0}, {x0, y0, z0}, {x0, y0, z1}, {x0, y1, z1}};
            default -> new float[][]{{x1, y1, z1}, {x1, y0, z1}, {x1, y0, z0}, {x1, y1, z0}};
        };
        QuadBakingVertexConsumer b = new QuadBakingVertexConsumer();
        b.setSprite(s); b.setDirection(dir); b.setTintIndex(-1); b.setShade(true);
        for (float[] v : p) {
            float u, vv;
            if (dir == Direction.UP) { u = v[0]; vv = v[2]; }
            else if (dir.getAxis() == Direction.Axis.Z) { u = dir == Direction.NORTH ? 16 - v[0] : v[0]; vv = 16 - v[1]; }
            else { u = dir == Direction.EAST ? 16 - v[2] : v[2]; vv = 16 - v[1]; }
            b.addVertex(v[0] / 16f, v[1] / 16f, v[2] / 16f).setColor(-1).setUv(s.getU(u / 16f), s.getV(vv / 16f))
                    .setNormal(dir.getStepX(), dir.getStepY(), dir.getStepZ());
        }
        return b.bakeQuad();
    }

    // quad deitado virado para cima: xz em blocos, uv em fracao do sprite (0..1; D = 8/16 do sprite)
    private static BakedQuad flat(TextureAtlasSprite s, float y, float[][] xz, float[][] uv) {
        QuadBakingVertexConsumer b = new QuadBakingVertexConsumer();
        b.setSprite(s); b.setDirection(Direction.UP); b.setTintIndex(-1); b.setShade(true);
        // a ordem de vertices do jogo para "cima" e anti-horaria vista de cima; acerta aqui pela area com sinal
        float area = 0;
        for (int i = 0; i < 4; i++) { float[] a = xz[i], c = xz[(i + 1) % 4]; area += a[0] * c[1] - c[0] * a[1]; }
        int[] order = area < 0 ? new int[]{0, 1, 2, 3} : new int[]{3, 2, 1, 0};
        for (int i : order)
            b.addVertex(xz[i][0], y, xz[i][1]).setColor(-1).setUv(s.getU(uv[i][0]), s.getV(uv[i][1])).setNormal(0, 1, 0);
        return b.bakeQuad();
    }
}
