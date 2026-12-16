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
    private final List<BakedQuad>[] cache = new List[256];
    private final boolean full;   // bloco de neve inteiro: a borda vai no topo do vizinho (altura 1)

    public SnowEdgeModel(BakedModel base, boolean full) { super(base); this.full = full; }

    // vizinho que recebe borda: chao firme sem neve na altura certa
    static boolean takes(BlockAndTintGetter l, BlockPos n, boolean full) {
        BlockState s = l.getBlockState(n);
        if (s.is(Blocks.SNOW) || s.is(Blocks.SNOW_BLOCK) || s.is(Blocks.POWDER_SNOW)) return false;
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
        ModelData.Builder bd = null;
        if (m != 0) bd = d.derive().with(EDGES, m);
        // (16/12, v2) toda camada de neve (1 a 7) vira superficie ondulada: montinhos pelo mundo todo
        if (!full && state.hasProperty(SnowLayerBlock.LAYERS) && state.getValue(SnowLayerBlock.LAYERS) < 8) {
            int skirt = 0;   // lados onde vale desenhar a "parede" do montinho (vizinho nao e bloco cheio)
            for (int i = 0; i < 4; i++) {
                BlockPos n = pos.relative(SIDES[i]);
                BlockState ns = level.getBlockState(n);
                if (!ns.isSolidRender(level, n) && !(ns.hasProperty(SnowLayerBlock.LAYERS) && ns.getValue(SnowLayerBlock.LAYERS) == 8)) skirt |= 1 << i;
            }
            if (bd == null) bd = d.derive();
            bd.with(SHAPE, new Shape(pos.getX(), pos.getZ(), state.getValue(SnowLayerBlock.LAYERS), m & 15, skirt));
        }
        return bd == null ? d : bd.build();
    }

    public record Shape(int x, int z, int layers, int open, int skirt) {}
    public static final ModelProperty<Shape> SHAPE = new ModelProperty<>();

    @Override
    public ChunkRenderTypeSet getRenderTypes(BlockState state, RandomSource rand, ModelData data) {
        return data.get(EDGES) == null ? super.getRenderTypes(state, rand, data) : TYPES;   // (montinho sozinho: solida, igual a neve)
    }

    @Override
    public List<BakedQuad> getQuads(@Nullable BlockState state, @Nullable Direction side, RandomSource rand, ModelData data, @Nullable RenderType rt) {
        Integer m = data.get(EDGES);
        if (rt == RenderType.cutout()) return m == null || side != null ? List.of() : edges(m & 0xFF);
        // (16/12) camada de neve: superficie ondulada (montinhos) no lugar da caixa reta
        Shape sh = data.get(SHAPE);
        if (sh != null && (rt == null || rt == RenderType.solid()))
            return side != null ? List.of() : drift(sh);
        return super.getQuads(state, side, rand, data, rt == RenderType.cutout() ? null : rt);
    }

    private List<BakedQuad> edges(int m) {
        List<BakedQuad> q = cache[m];
        if (q != null) return q;
        var atlas = Minecraft.getInstance().getModelManager().getAtlas(TextureAtlas.LOCATION_BLOCKS);
        TextureAtlasSprite edge = atlas.getSprite(FrostSprites.SNOW_EDGE), corner = atlas.getSprite(FrostSprites.SNOW_CORNER);
        if (edge.contents().name().equals(MissingTextureAtlasSprite.getLocation())) return cache[m] = List.of();
        List<BakedQuad> out = new ArrayList<>();
        float y = (full ? 1f : 0f) + 0.003f;
        // lados: faixa de 1 x D encostada no lado; v=0 fica junto do bloco de neve
        if ((m & 1) != 0) out.add(flat(edge, y, new float[][]{{1, -D}, {0, -D}, {0, 0}, {1, 0}}, new float[][]{{1, D}, {0, D}, {0, 0}, {1, 0}}));   // norte
        if ((m & 2) != 0) out.add(flat(edge, y, new float[][]{{0, 1 + D}, {1, 1 + D}, {1, 1}, {0, 1}}, new float[][]{{0, D}, {1, D}, {1, 0}, {0, 0}}));   // sul
        if ((m & 4) != 0) out.add(flat(edge, y, new float[][]{{-D, 0}, {-D, 1}, {0, 1}, {0, 0}}, new float[][]{{0, D}, {1, D}, {1, 0}, {0, 0}}));   // oeste
        if ((m & 8) != 0) out.add(flat(edge, y, new float[][]{{1 + D, 1}, {1 + D, 0}, {1, 0}, {1, 1}}, new float[][]{{0, D}, {1, D}, {1, 0}, {0, 0}}));   // leste
        // cantos: quadrado D x D na diagonal; (0,0) do sprite fica no canto do bloco de neve
        float[][] cuv = {{D, D}, {0, D}, {0, 0}, {D, 0}};
        if ((m & 16) != 0) out.add(flat(corner, y, new float[][]{{-D, -D}, {-D, 0}, {0, 0}, {0, -D}}, new float[][]{{D, D}, {D, 0}, {0, 0}, {0, D}}));   // NO
        if ((m & 32) != 0) out.add(flat(corner, y, new float[][]{{1, -D}, {1, 0}, {1 + D, 0}, {1 + D, -D}}, new float[][]{{0, D}, {0, 0}, {D, 0}, {D, D}}));   // NL
        if ((m & 64) != 0) out.add(flat(corner, y, new float[][]{{-D, 1}, {-D, 1 + D}, {0, 1 + D}, {0, 1}}, new float[][]{{D, 0}, {D, D}, {0, D}, {0, 0}}));   // SO
        if ((m & 128) != 0) out.add(flat(corner, y, new float[][]{{1, 1}, {1, 1 + D}, {1 + D, 1 + D}, {1 + D, 1}}, cuv.length == 4 ? new float[][]{{0, 0}, {0, D}, {D, D}, {D, 0}} : cuv));   // SL
        return cache[m] = List.copyOf(out);
    }

    // ------------------------------------------------------------------ montinhos (16/12 v2, desenho do Bino)
    // A camada de neve vira uma superficie ondulada: a altura em cada ponto vem de um "ruido" do MUNDO (x,z do mundo), entao
    // emenda certinho com a neve vizinha e forma montinhos de 3 a 6 blocos de largura pelo campo todo (de -1,5 a +3 px em
    // cima da altura das camadas). Nos lados livres (sem neve) a superficie desce arredondada ate o chao, como um monte.
    // Leve: bloco no meio do campo = 4 quadradinhos inclinados; bloco de beira = 16. Paredinha so onde o vizinho e mais baixo.
    // A colisao continua a do jogo (o pe pode afundar/flutuar 1 ou 2 px).
    static float bump(float wx, float wz) {
        return 4.6f * (noise(wx / 4.5f, wz / 4.5f, 11) - 0.33f) + 1.4f * (noise(wx / 1.7f, wz / 1.7f, 23) - 0.5f);
    }

    private static float noise(float x, float z, int seed) {
        int x0 = Mth.floor(x), z0 = Mth.floor(z);
        float fx = x - x0, fz = z - z0;
        fx = fx * fx * (3 - 2 * fx); fz = fz * fz * (3 - 2 * fz);
        float a = hash(x0, z0, seed), b = hash(x0 + 1, z0, seed), c = hash(x0, z0 + 1, seed), d = hash(x0 + 1, z0 + 1, seed);
        return Mth.lerp(fz, Mth.lerp(fx, a, b), Mth.lerp(fx, c, d));
    }

    private static List<BakedQuad> drift(Shape sh) {
        var atlas = Minecraft.getInstance().getModelManager().getAtlas(TextureAtlas.LOCATION_BLOCKS);
        TextureAtlasSprite snow = atlas.getSprite(net.minecraft.resources.ResourceLocation.withDefaultNamespace("block/snow"));
        int n = sh.open != 0 ? 4 : 2;   // grade: 4x4 na beira, 2x2 no meio do campo
        float base = sh.layers * 2f;
        float[][] h = new float[n + 1][n + 1];   // altura em px nos pontos da grade
        for (int i = 0; i <= n; i++) for (int k = 0; k <= n; k++) {
            float fx = i / (float) n, fz = k / (float) n;
            float v = Mth.clamp(base + bump(sh.x + fx, sh.z + fz), 0.6f, 15.4f);
            // lados livres: desce ate o chao (arredondado nos cantos)
            float dist = 1f;
            if ((sh.open & 1) != 0) dist = Math.min(dist, fz);
            if ((sh.open & 2) != 0) dist = Math.min(dist, 1 - fz);
            if ((sh.open & 4) != 0) dist = Math.min(dist, fx);
            if ((sh.open & 8) != 0) dist = Math.min(dist, 1 - fx);
            if ((sh.open & 5) == 5) dist = Math.min(dist, corner(fx, fz));
            if ((sh.open & 9) == 9) dist = Math.min(dist, corner(1 - fx, fz));
            if ((sh.open & 6) == 6) dist = Math.min(dist, corner(fx, 1 - fz));
            if ((sh.open & 10) == 10) dist = Math.min(dist, corner(1 - fx, 1 - fz));
            if (dist < 1f) {
                float t = Mth.clamp(dist / 0.5f, 0f, 1f);
                v = Math.max(0.15f, v * (float) Math.sqrt(t * (2 - t)));   // perfil de monte (quarto de circulo)
            }
            h[i][k] = v;
        }
        List<BakedQuad> out = new ArrayList<>();
        float c = 16f / n;
        for (int i = 0; i < n; i++) for (int k = 0; k < n; k++)
            out.add(top(snow, i * c, k * c, (i + 1) * c, (k + 1) * c, h[i][k], h[i][k + 1], h[i + 1][k + 1], h[i + 1][k]));
        // paredinhas nos 4 lados (so aparece onde o vizinho e mais baixo; lado livre ja chega quase no chao)
        for (int s = 0; s < 4; s++) {
            if ((sh.skirt >> s & 1) == 0) continue;
            for (int j = 0; j < n; j++) {
                float t0 = j * c, t1 = (j + 1) * c;
                switch (s) {
                    case 0 -> out.add(wall(snow, Direction.NORTH, t1, 0, t0, 0, h[j + 1][0], h[j][0]));
                    case 1 -> out.add(wall(snow, Direction.SOUTH, t0, 16, t1, 16, h[j][n], h[j + 1][n]));
                    case 2 -> out.add(wall(snow, Direction.WEST, 0, t0, 0, t1, h[0][j], h[0][j + 1]));
                    default -> out.add(wall(snow, Direction.EAST, 16, t1, 16, t0, h[n][j + 1], h[n][j]));
                }
            }
        }
        return out;
    }

    private static float corner(float a, float b) {   // distancia ate o canto livre, em blocos, com raio 0,4
        float r = 0.4f;
        if (a >= r || b >= r) return 1f;
        return r - (float) Math.sqrt((r - a) * (r - a) + (r - b) * (r - b));
    }

    private static float hash(int x, int y, int seed) {
        int h = x * 374761393 + y * 668265263 + seed * 982451653;
        h = (h ^ (h >>> 13)) * 1274126177;
        return ((h ^ (h >>> 16)) & 0xFFFF) / 65535f;
    }

    // topo inclinado: (x0,z0) (x0,z1) (x1,z1) (x1,z0) em px, alturas em px nessa ordem
    private static BakedQuad top(TextureAtlasSprite s, float x0, float z0, float x1, float z1, float h00, float h01, float h11, float h10) {
        QuadBakingVertexConsumer b = new QuadBakingVertexConsumer();
        b.setSprite(s); b.setDirection(Direction.UP); b.setTintIndex(-1); b.setShade(true);
        float[][] p = {{x0, h00, z0}, {x0, h01, z1}, {x1, h11, z1}, {x1, h10, z0}};
        // normal pela inclinacao (para a luz do jogo/shader)
        float nx = ((h00 + h01) - (h10 + h11)) / (2 * (x1 - x0)), nz = ((h00 + h10) - (h01 + h11)) / (2 * (z1 - z0));
        float len = (float) Math.sqrt(nx * nx + 1 + nz * nz);
        for (float[] v : p)
            b.addVertex(v[0] / 16f, v[1] / 16f, v[2] / 16f).setColor(-1).setUv(s.getU(v[0] / 16f), s.getV(v[2] / 16f))
                    .setNormal(nx / len, 1 / len, nz / len);
        return b.bakeQuad();
    }

    // paredinha vertical de (a0,b0) a (a1,b1) no chao, subindo ate ha/hb (px); ja na ordem certa para o lado "dir"
    private static BakedQuad wall(TextureAtlasSprite s, Direction dir, float xa, float za, float xb, float zb, float ha, float hb) {
        QuadBakingVertexConsumer b = new QuadBakingVertexConsumer();
        b.setSprite(s); b.setDirection(dir); b.setTintIndex(-1); b.setShade(true);
        float ua = dir.getAxis() == Direction.Axis.X ? za : xa, ub = dir.getAxis() == Direction.Axis.X ? zb : xb;
        if (dir == Direction.NORTH || dir == Direction.EAST) { ua = 16 - ua; ub = 16 - ub; }
        float[][] p = {{xa, ha, za, ua, 16 - ha}, {xa, 0, za, ua, 16}, {xb, 0, zb, ub, 16}, {xb, hb, zb, ub, 16 - hb}};
        for (float[] v : p)
            b.addVertex(v[0] / 16f, v[1] / 16f, v[2] / 16f).setColor(-1).setUv(s.getU(v[3] / 16f), s.getV(v[4] / 16f))
                    .setNormal(dir.getStepX(), 0, dir.getStepZ());
        return b.bakeQuad();
    }

    public static void clearMounds() { }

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
