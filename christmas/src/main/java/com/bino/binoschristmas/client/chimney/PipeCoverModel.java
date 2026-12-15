package com.bino.binoschristmas.client.chimney;

import com.bino.binoschristmas.chimney.ChimneyPipeBlockEntity;
import java.util.ArrayList;
import java.util.List;
import net.minecraft.client.Minecraft;
import net.minecraft.client.renderer.RenderType;
import net.minecraft.client.renderer.block.model.BakedQuad;
import net.minecraft.client.renderer.texture.TextureAtlasSprite;
import net.minecraft.client.resources.model.BakedModel;
import net.minecraft.core.Direction;
import net.minecraft.util.RandomSource;
import net.minecraft.world.level.block.state.BlockState;
import net.neoforged.neoforge.client.ChunkRenderTypeSet;
import net.neoforged.neoforge.client.model.BakedModelWrapper;
import net.neoforged.neoforge.client.model.data.ModelData;
import net.neoforged.neoforge.client.model.pipeline.QuadBakingVertexConsumer;
import org.jetbrains.annotations.Nullable;

// (15/12) Tubo coberto: desenha o bloco da cobertura (ex.: telhado de tabuas) com um furo de 8x8 no meio em cima e
// embaixo (as faces de cima/baixo viram uma moldura de 4 pedacos), e o tubo passando por dentro.
public class PipeCoverModel extends BakedModelWrapper<BakedModel> {
    private static final float A = 4 / 16f, B = 12 / 16f;   // furo do tubo (x e z de 4 a 12 px)

    public PipeCoverModel(BakedModel pipe) { super(pipe); }

    @Nullable private static BlockState cover(ModelData d) { return d.get(ChimneyPipeBlockEntity.COVER); }

    @Override
    public ChunkRenderTypeSet getRenderTypes(BlockState state, RandomSource rand, ModelData data) {
        BlockState c = cover(data);
        ChunkRenderTypeSet pipe = super.getRenderTypes(state, rand, data);
        if (c == null) return pipe;
        return ChunkRenderTypeSet.union(pipe, Minecraft.getInstance().getBlockRenderer().getBlockModel(c).getRenderTypes(c, rand, ModelData.EMPTY));
    }

    @Override
    public List<BakedQuad> getQuads(@Nullable BlockState state, @Nullable Direction side, RandomSource rand, ModelData data, @Nullable RenderType rt) {
        BlockState c = cover(data);
        if (c == null) return super.getQuads(state, side, rand, data, rt);
        List<BakedQuad> out = new ArrayList<>();
        if (rt == null || super.getRenderTypes(state, rand, data).contains(rt)) out.addAll(super.getQuads(state, side, rand, data, rt));
        BakedModel cm = Minecraft.getInstance().getBlockRenderer().getBlockModel(c);
        if (rt == null || cm.getRenderTypes(c, rand, ModelData.EMPTY).contains(rt)) {
            for (BakedQuad q : cm.getQuads(c, side, rand, ModelData.EMPTY, rt)) {
                Direction d = q.getDirection();
                if (d == Direction.UP || d == Direction.DOWN) frame(q, out);
                else out.add(q);
            }
        }
        return out;
    }

    // face de cima/baixo inteira -> moldura em volta do furo (4 pedacos), com a mesma textura e cor
    private static void frame(BakedQuad q, List<BakedQuad> out) {
        float y = Float.intBitsToFloat(q.getVertices()[1]);
        float[][] rects = {{0, 0, 1, A}, {0, B, 1, 1}, {0, A, A, B}, {B, A, 1, B}};
        for (float[] r : rects) out.add(flat(q, y, r[0], r[1], r[2], r[3]));
    }

    private static BakedQuad flat(BakedQuad q, float y, float x0, float z0, float x1, float z1) {
        TextureAtlasSprite s = q.getSprite();
        boolean up = q.getDirection() == Direction.UP;
        QuadBakingVertexConsumer b = new QuadBakingVertexConsumer();
        b.setSprite(s); b.setDirection(q.getDirection()); b.setTintIndex(q.getTintIndex()); b.setShade(q.isShade());
        // ordem do jogo: cima (x0,z0)(x0,z1)(x1,z1)(x1,z0); baixo (x0,z1)(x0,z0)(x1,z0)(x1,z1); UV pela posicao
        float[][] v = up ? new float[][]{{x0, z0}, {x0, z1}, {x1, z1}, {x1, z0}} : new float[][]{{x0, z1}, {x0, z0}, {x1, z0}, {x1, z1}};
        for (float[] p : v) {
            float u = p[0], w = up ? p[1] : 1 - p[1];
            b.addVertex(p[0], y, p[1]).setColor(-1).setUv(s.getU(u), s.getV(w)).setNormal(0, up ? 1 : -1, 0);
        }
        return b.bakeQuad();
    }
}
