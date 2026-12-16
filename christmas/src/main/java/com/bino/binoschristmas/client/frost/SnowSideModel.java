package com.bino.binoschristmas.client.frost;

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
import net.minecraft.world.level.block.state.BlockState;
import net.neoforged.neoforge.client.ChunkRenderTypeSet;
import net.neoforged.neoforge.client.model.BakedModelWrapper;
import net.neoforged.neoforge.client.model.data.ModelData;
import net.neoforged.neoforge.client.model.data.ModelProperty;
import net.neoforged.neoforge.client.model.pipeline.QuadBakingVertexConsumer;
import org.jetbrains.annotations.Nullable;

import java.util.List;

// (16/12, pedido do Bino) Igual a grama com neve em cima: qualquer bloco cheio (pedra, tabua, tijolo, terra...) com neve
// em cima ganha uma faixa de neve no alto das laterais. A faixa e uma camada recortada (cutout) por cima da face, com a
// textura de neve do jogo no formato de textures/snow/side_mask.png (o Bino edita). So nas faces que aparecem.
public class SnowSideModel extends BakedModelWrapper<BakedModel> {
    public static final ModelProperty<Boolean> SNOWY = new ModelProperty<>();
    private static final Direction[] SIDES = {Direction.NORTH, Direction.SOUTH, Direction.WEST, Direction.EAST};
    private static volatile TextureAtlasSprite sprite;
    private static final BakedQuad[] QUADS = new BakedQuad[4];

    public SnowSideModel(BakedModel base) { super(base); }

    public static void reset() { sprite = null; java.util.Arrays.fill(QUADS, null); }

    static boolean snowAbove(BlockState up) { return up.is(Blocks.SNOW) || up.is(Blocks.SNOW_BLOCK) || up.is(Blocks.POWDER_SNOW) || up.is(com.bino.binoschristmas.ChristmasRegistry.DRIFT_SNOW.get()); }

    @Override
    public ModelData getModelData(BlockAndTintGetter level, BlockPos pos, BlockState state, ModelData data) {
        ModelData d = super.getModelData(level, pos, state, data);
        return snowAbove(level.getBlockState(pos.above())) ? d.derive().with(SNOWY, true).build() : d;
    }

    @Override
    public ChunkRenderTypeSet getRenderTypes(BlockState state, RandomSource rand, ModelData data) {
        ChunkRenderTypeSet base = super.getRenderTypes(state, rand, data);
        if (data.get(SNOWY) == null || base.contains(RenderType.cutout())) return base;
        return ChunkRenderTypeSet.union(base, ChunkRenderTypeSet.of(RenderType.cutout()));
    }

    @Override
    public List<BakedQuad> getQuads(@Nullable BlockState state, @Nullable Direction side, RandomSource rand, ModelData data, @Nullable RenderType rt) {
        if (rt == RenderType.cutout() && data.get(SNOWY) != null && !super.getRenderTypes(state, rand, data).contains(RenderType.cutout())) {
            if (side == null || side.getAxis().isVertical()) return List.of();
            BakedQuad q = quad(side);
            return q == null ? List.of() : List.of(q);
        }
        return super.getQuads(state, side, rand, data, rt);
    }

    private static BakedQuad quad(Direction d) {
        int i = d.get2DDataValue();
        BakedQuad q = QUADS[i];
        if (q != null) return q;
        TextureAtlasSprite s = sprite;
        if (s == null) {
            s = Minecraft.getInstance().getModelManager().getAtlas(TextureAtlas.LOCATION_BLOCKS).getSprite(FrostSprites.SNOW_SIDE);
            sprite = s;
        }
        if (s.contents().name().equals(MissingTextureAtlasSprite.getLocation())) return null;
        float o = 0.0015f;   // um tiquinho para fora da face
        float[][] p = switch (d) {   // mesma ordem de vertices das faces do jogo; uv: (0,0) no alto a esquerda
            case NORTH -> new float[][]{{1, 1, -o, 0, 0}, {1, 0, -o, 0, 1}, {0, 0, -o, 1, 1}, {0, 1, -o, 1, 0}};
            case SOUTH -> new float[][]{{0, 1, 1 + o, 0, 0}, {0, 0, 1 + o, 0, 1}, {1, 0, 1 + o, 1, 1}, {1, 1, 1 + o, 1, 0}};
            case WEST -> new float[][]{{-o, 1, 0, 0, 0}, {-o, 0, 0, 0, 1}, {-o, 0, 1, 1, 1}, {-o, 1, 1, 1, 0}};
            default -> new float[][]{{1 + o, 1, 1, 0, 0}, {1 + o, 0, 1, 0, 1}, {1 + o, 0, 0, 1, 1}, {1 + o, 1, 0, 1, 0}};
        };
        QuadBakingVertexConsumer b = new QuadBakingVertexConsumer();
        b.setSprite(s); b.setDirection(d); b.setTintIndex(-1); b.setShade(true);
        for (float[] v : p)
            b.addVertex(v[0], v[1], v[2]).setColor(-1).setUv(s.getU(v[3]), s.getV(v[4])).setNormal(d.getStepX(), 0, d.getStepZ());
        return QUADS[i] = b.bakeQuad();
    }
}
