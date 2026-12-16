package com.bino.binosvanillaplus.client.glass;

import com.bino.binosvanillaplus.BinosVanillaMod;
import net.minecraft.client.Minecraft;
import net.minecraft.client.renderer.RenderType;
import net.minecraft.client.renderer.block.model.BakedQuad;
import net.minecraft.client.renderer.texture.MissingTextureAtlasSprite;
import net.minecraft.client.renderer.texture.TextureAtlas;
import net.minecraft.client.renderer.texture.TextureAtlasSprite;
import net.minecraft.client.resources.model.BakedModel;
import net.minecraft.client.resources.model.ModelResourceLocation;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.util.RandomSource;
import net.minecraft.world.level.BlockAndTintGetter;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.state.BlockState;
import net.neoforged.api.distmarker.Dist;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.fml.common.EventBusSubscriber;
import net.neoforged.neoforge.client.event.ModelEvent;
import net.neoforged.neoforge.client.model.BakedModelWrapper;
import net.neoforged.neoforge.client.model.data.ModelData;
import net.neoforged.neoforge.client.model.data.ModelProperty;
import org.jetbrains.annotations.Nullable;

import java.util.ArrayList;
import java.util.IdentityHashMap;
import java.util.List;
import java.util.Map;
import java.util.concurrent.ConcurrentHashMap;

// Vidro conectado (16/12): blocos de vidro e paineis (de todas as cores, do jogo e de mods) sem a divisoria entre vizinhos.
// Como no gelo do vidro: cada face e dividida em 4 quartos e cada quarto escolhe uma das 5 versoes da textura
// (ConnectedGlassSprites) conforme os vizinhos do lado, de cima/baixo e da diagonal.
//  - bloco: liga com o mesmo vidro cuja mesma face tambem aparece (nao liga atraves de parede);
//  - painel: liga com o mesmo painel. As faces dos bracos do painel sao cortadas do mesmo jeito.
//  - leve: o desenho de cada combinacao de vizinhos e guardado e reaproveitado; so roda quando o chunk e montado.
@EventBusSubscriber(modid = BinosVanillaMod.MOD_ID, value = Dist.CLIENT, bus = EventBusSubscriber.Bus.MOD)
public class ConnectedGlassModel extends BakedModelWrapper<BakedModel> {
    public static final ModelProperty<Long> LINKS = new ModelProperty<>();   // 8 bits por direcao (6 direcoes)
    private static final int[][] NB = {{-1, 0}, {1, 0}, {0, -1}, {0, 1}, {-1, -1}, {1, -1}, {-1, 1}, {1, 1}};   // (lado, cima)

    private final boolean pane;
    private final Map<Object, Map<Long, List<BakedQuad>>> cache = new ConcurrentHashMap<>();
    private static final Object NO_TYPE = new Object();

    ConnectedGlassModel(BakedModel base, boolean pane) { super(base); this.pane = pane; }

    @SubscribeEvent
    public static void wrap(ModelEvent.ModifyBakingResult e) {
        var models = e.getModels();
        clearSprites();   // texturas recarregadas: os sprites mudam
        for (var en : new ArrayList<>(models.entrySet())) {
            ModelResourceLocation key = en.getKey();
            if ("inventory".equals(key.variant()) || key.variant().equals("standalone")) continue;
            ResourceLocation id = key.id();
            if (!BuiltInRegistries.BLOCK.containsKey(id)) continue;
            String p = id.getPath();
            boolean isPane = p.endsWith("glass_pane");
            if (!isPane && !p.endsWith("glass")) continue;
            models.put(key, new ConnectedGlassModel(en.getValue(), isPane));
        }
    }

    // eixos da face: "lado" e "cima" no plano da face
    static int[] right(Direction d) {
        return d.getAxis().isVertical() ? new int[]{1, 0, 0} : new int[]{-d.getStepZ(), 0, d.getStepX()};
    }
    static int[] up(Direction d) { return d.getAxis().isVertical() ? new int[]{0, 0, 1} : new int[]{0, 1, 0}; }

    @Override
    public ModelData getModelData(BlockAndTintGetter level, BlockPos pos, BlockState state, ModelData data) {
        ModelData d = super.getModelData(level, pos, state, data);
        long links = 0;
        Block block = state.getBlock();
        BlockPos.MutableBlockPos m = new BlockPos.MutableBlockPos();
        for (Direction dir : Direction.values()) {
            if (pane && dir.getAxis().isVertical()) continue;
            int[] r = right(dir), u = up(dir);
            for (int k = 0; k < 8; k++) {
                int a = NB[k][0], b = NB[k][1];
                m.set(pos.getX() + r[0] * a + u[0] * b, pos.getY() + r[1] * a + u[1] * b, pos.getZ() + r[2] * a + u[2] * b);
                BlockState ns = level.getBlockState(m);
                if (ns.getBlock() != block) continue;
                if (!pane) {   // bloco: a mesma face do vizinho tem que aparecer
                    m.move(dir);
                    if (level.getBlockState(m).getBlock() == block) continue;
                }
                links |= 1L << (dir.ordinal() * 8 + k);
            }
        }
        return links == 0 ? d : d.derive().with(LINKS, links).build();
    }

    @Override
    public List<BakedQuad> getQuads(@Nullable BlockState state, @Nullable Direction side, RandomSource rand, ModelData data, @Nullable RenderType rt) {
        List<BakedQuad> base = super.getQuads(state, side, rand, data, rt);
        Long links = data.get(LINKS);
        if (links == null || base.isEmpty()) return base;
        long key = (links << 3) | (side == null ? 7 : side.ordinal());
        Map<Long, List<BakedQuad>> m = cache.computeIfAbsent(rt == null ? NO_TYPE : rt, k -> new ConcurrentHashMap<>());
        List<BakedQuad> got = m.get(key);
        if (got != null) return got;
        List<BakedQuad> out = new ArrayList<>(base.size() * 4);
        for (BakedQuad q : base) split(q, links, out);
        got = List.copyOf(out);
        if (m.size() < 4096) m.put(key, got);
        return got;
    }

    // ------------------------------------------------------------------ corte da face em quartos

    private static final Map<TextureAtlasSprite, TextureAtlasSprite[]> VARIANTS = new IdentityHashMap<>();

    private static synchronized TextureAtlasSprite[] variants(TextureAtlasSprite s) {
        TextureAtlasSprite[] v = VARIANTS.get(s);
        if (v != null) return v.length == 0 ? null : v;
        var atlas = Minecraft.getInstance().getModelManager().getAtlas(TextureAtlas.LOCATION_BLOCKS);
        ResourceLocation name = s.contents().name();
        v = new TextureAtlasSprite[5];
        v[0] = s;
        for (int k = 1; k <= 4; k++) {
            TextureAtlasSprite t = atlas.getSprite(ConnectedGlassSprites.variant(name, k));
            if (t.contents().name().equals(MissingTextureAtlasSprite.getLocation())) { VARIANTS.put(s, new TextureAtlasSprite[0]); return null; }
            v[k] = t;
        }
        VARIANTS.put(s, v);
        return v;
    }

    public static void clearSprites() { synchronized (ConnectedGlassModel.class) { VARIANTS.clear(); } }

    private static final int STRIDE = 8;   // x y z cor u v luz normal

    private static void split(BakedQuad q, long links, List<BakedQuad> out) {
        Direction d = q.getDirection();
        TextureAtlasSprite[] vs = variants(q.getSprite());
        if (vs == null) { out.add(q); return; }
        int[] v = q.getVertices();
        int[] r = right(d), u = up(d);
        float[] a = new float[4], b = new float[4], tu = new float[4], tv = new float[4];
        TextureAtlasSprite s = q.getSprite();
        for (int i = 0; i < 4; i++) {
            float x = Float.intBitsToFloat(v[i * STRIDE]), y = Float.intBitsToFloat(v[i * STRIDE + 1]), z = Float.intBitsToFloat(v[i * STRIDE + 2]);
            a[i] = frac(x * r[0] + y * r[1] + z * r[2], r);
            b[i] = y * u[1] + z * u[2];
            tu[i] = (Float.intBitsToFloat(v[i * STRIDE + 4]) - s.getU0()) / (s.getU1() - s.getU0());
            tv[i] = (Float.intBitsToFloat(v[i * STRIDE + 5]) - s.getV0()) / (s.getV1() - s.getV0());
        }
        float amin = min(a), amax = max(a), bmin = min(b), bmax = max(b);
        if (amax - amin < 1e-4 || bmax - bmin < 1e-4) { out.add(q); return; }
        // cantos do retangulo: indice do vertice em (amin,bmin), (amax,bmin), (amin,bmax), (amax,bmax)
        int i00 = find(a, b, amin, bmin), i10 = find(a, b, amax, bmin), i01 = find(a, b, amin, bmax), i11 = find(a, b, amax, bmax);
        if (i00 < 0 || i10 < 0 || i01 < 0 || i11 < 0) { out.add(q); return; }
        // a textura anda junto com o "lado" da face ou com o "cima"? (as versoes 2 e 3 trocam se estiver girada)
        boolean uAlongA = Math.abs(tu[i10] - tu[i00]) >= Math.abs(tv[i10] - tv[i00]);
        long dirLinks = links >>> (d.ordinal() * 8) & 0xFF;
        float[] ca = {amin, Math.max(amin, Math.min(amax, 0.5f)), amax}, cb = {bmin, Math.max(bmin, Math.min(bmax, 0.5f)), bmax};
        for (int qa = 0; qa < 2; qa++) for (int qb = 0; qb < 2; qb++) {
            float a0 = ca[qa], a1 = ca[qa + 1], b0 = cb[qb], b1 = cb[qb + 1];
            if (a1 - a0 < 1e-4 || b1 - b0 < 1e-4) continue;
            // quarto do bloco onde esse pedaco esta
            int sa = (a0 + a1) / 2 < 0.5f ? 0 : 1, sb = (b0 + b1) / 2 < 0.5f ? 0 : 1;
            boolean h = (dirLinks >> (sa == 0 ? 0 : 1) & 1) != 0;
            boolean vv = (dirLinks >> (sb == 0 ? 2 : 3) & 1) != 0;
            boolean diag = (dirLinks >> (4 + sa + sb * 2) & 1) != 0;
            int tile = !h && !vv ? 0 : h && !vv ? 2 : !h ? 3 : diag ? 1 : 4;
            if (!uAlongA && (tile == 2 || tile == 3)) tile = 5 - tile;
            out.add(piece(q, v, vs[tile], s, a, b, tu, tv, i00, i10, i01, i11, amin, amax, bmin, bmax, a0, a1, b0, b1, r, u, d));
        }
    }

    // a coordenada "lado" medida de 0 a 1 dentro do bloco (o eixo pode apontar para o lado negativo)
    private static float frac(float raw, int[] r) {
        boolean neg = r[0] + r[1] + r[2] < 0;
        return neg ? 1f + raw : raw;
    }

    private static BakedQuad piece(BakedQuad q, int[] v, TextureAtlasSprite to, TextureAtlasSprite from, float[] a, float[] b, float[] tu, float[] tv,
                                   int i00, int i10, int i01, int i11, float amin, float amax, float bmin, float bmax,
                                   float a0, float a1, float b0, float b1, int[] r, int[] u, Direction d) {
        int[] nv = v.clone();
        // os 4 vertices novos, na mesma ordem dos originais: cada original vai para o canto do pedaco do mesmo lado
        for (int i = 0; i < 4; i++) {
            float na = a[i] <= (amin + amax) / 2 ? a0 : a1, nb = b[i] <= (bmin + bmax) / 2 ? b0 : b1;
            float s = (na - amin) / (amax - amin), t = (nb - bmin) / (bmax - bmin);
            float fu = lerp2(tu[i00], tu[i10], tu[i01], tu[i11], s, t), fv = lerp2(tv[i00], tv[i10], tv[i01], tv[i11], s, t);
            // posicao: anda so no plano da face
            float x = Float.intBitsToFloat(v[i * STRIDE]), y = Float.intBitsToFloat(v[i * STRIDE + 1]), z = Float.intBitsToFloat(v[i * STRIDE + 2]);
            float da = na - a[i], db = nb - b[i];
            x += r[0] * da + u[0] * db; y += r[1] * da + u[1] * db; z += r[2] * da + u[2] * db;
            nv[i * STRIDE] = Float.floatToRawIntBits(x);
            nv[i * STRIDE + 1] = Float.floatToRawIntBits(y);
            nv[i * STRIDE + 2] = Float.floatToRawIntBits(z);
            nv[i * STRIDE + 4] = Float.floatToRawIntBits(to.getU0() + (to.getU1() - to.getU0()) * fu);
            nv[i * STRIDE + 5] = Float.floatToRawIntBits(to.getV0() + (to.getV1() - to.getV0()) * fv);
        }
        return new BakedQuad(nv, q.getTintIndex(), d, to, q.isShade(), q.hasAmbientOcclusion());
    }

    private static float lerp2(float p00, float p10, float p01, float p11, float s, float t) {
        return (p00 * (1 - s) + p10 * s) * (1 - t) + (p01 * (1 - s) + p11 * s) * t;
    }

    private static int find(float[] a, float[] b, float av, float bv) {
        for (int i = 0; i < 4; i++) if (Math.abs(a[i] - av) < 1e-4 && Math.abs(b[i] - bv) < 1e-4) return i;
        return -1;
    }
    private static float min(float[] f) { return Math.min(Math.min(f[0], f[1]), Math.min(f[2], f[3])); }
    private static float max(float[] f) { return Math.max(Math.max(f[0], f[1]), Math.max(f[2], f[3])); }

}
