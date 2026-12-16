package com.bino.binoschristmas.client.leaves;

import net.minecraft.client.renderer.RenderType;
import net.minecraft.client.renderer.block.model.BakedQuad;
import net.minecraft.client.resources.model.BakedModel;
import net.minecraft.core.Direction;
import net.minecraft.util.RandomSource;
import net.minecraft.world.level.block.state.BlockState;
import net.neoforged.neoforge.client.ChunkRenderTypeSet;
import net.neoforged.neoforge.client.model.BakedModelWrapper;
import net.neoforged.neoforge.client.model.data.ModelData;
import org.jetbrains.annotations.Nullable;

import java.util.ArrayList;
import java.util.List;

// (16/12, pedido do Bino) Folhas caidas por cima da neve: desenha a camada de neve do jogo (n camadas) e as folhas
// por cima dela, levantadas 2 px por camada. A neve vai na camada solida; as folhas na delas (recortada).
public class LeavesOnSnowModel extends BakedModelWrapper<BakedModel> {
    private final BakedModel snow;
    private final BlockState snowState;
    private final float lift;
    @SuppressWarnings("unchecked")
    private final List<BakedQuad>[] lifted = new List[7];

    public LeavesOnSnowModel(BakedModel leaves, BakedModel snow, BlockState snowState, int layers) {
        super(leaves);
        this.snow = snow;
        this.snowState = snowState;
        this.lift = layers * 2f / 16f;
    }

    @Override
    public ChunkRenderTypeSet getRenderTypes(BlockState state, RandomSource rand, ModelData data) {
        return ChunkRenderTypeSet.union(super.getRenderTypes(state, rand, data), ChunkRenderTypeSet.of(RenderType.solid()));
    }

    @Override
    public List<BakedQuad> getQuads(@Nullable BlockState state, @Nullable Direction side, RandomSource rand, ModelData data, @Nullable RenderType rt) {
        if (rt == RenderType.solid()) return snow.getQuads(snowState, side, rand, ModelData.EMPTY, RenderType.solid());
        List<BakedQuad> leaves = up(side, super.getQuads(state, side, rand, data, rt));
        if (rt != null) return leaves;
        List<BakedQuad> all = new ArrayList<>(snow.getQuads(snowState, side, rand, ModelData.EMPTY, RenderType.solid()));
        all.addAll(leaves);
        return all;
    }

    // folhas levantadas (o lado de baixo nao tem mais face colada no chao: vai tudo para a lista "sem lado")
    private List<BakedQuad> up(@Nullable Direction side, List<BakedQuad> base) {
        if (base.isEmpty()) return base;
        int key = side == null ? 6 : side.ordinal();
        List<BakedQuad> got = lifted[key];
        if (got != null) return got;
        List<BakedQuad> out = new ArrayList<>(base.size());
        for (BakedQuad q : base) {
            int[] v = q.getVertices().clone();
            for (int i = 0; i < 4; i++) v[i * 8 + 1] = Float.floatToRawIntBits(Float.intBitsToFloat(v[i * 8 + 1]) + lift);
            out.add(new BakedQuad(v, q.getTintIndex(), q.getDirection(), q.getSprite(), q.isShade(), q.hasAmbientOcclusion()));
        }
        return lifted[key] = List.copyOf(out);
    }
}
