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
        return m == 0 ? d : d.derive().with(EDGES, m).build();
    }

    @Override
    public ChunkRenderTypeSet getRenderTypes(BlockState state, RandomSource rand, ModelData data) {
        return data.get(EDGES) == null ? super.getRenderTypes(state, rand, data) : TYPES;
    }

    @Override
    public List<BakedQuad> getQuads(@Nullable BlockState state, @Nullable Direction side, RandomSource rand, ModelData data, @Nullable RenderType rt) {
        Integer m = data.get(EDGES);
        if (rt == RenderType.cutout()) return m == null || side != null ? List.of() : edges(m);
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
