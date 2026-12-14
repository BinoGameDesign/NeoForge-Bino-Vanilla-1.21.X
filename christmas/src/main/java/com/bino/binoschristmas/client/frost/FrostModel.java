package com.bino.binoschristmas.client.frost;

import java.util.ArrayList;
import java.util.List;
import java.util.concurrent.ConcurrentHashMap;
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
import net.minecraft.world.level.LightLayer;
import net.minecraft.world.level.block.state.BlockState;
import net.neoforged.neoforge.client.model.BakedModelWrapper;
import net.neoforged.neoforge.client.model.data.ModelData;
import net.neoforged.neoforge.client.model.data.ModelProperty;
import org.jetbrains.annotations.Nullable;
import org.joml.Vector3f;

// (14/12) Planta congelando na nevasca: por cima de cada face, uma copia com a camada de gelo (FrostSprites) no nivel
// atual (FrostClient), um fio para fora (sem piscar) e sem a cor do bioma (o gelo fica branco). So ao ar livre em bioma
// onde neva. Nivel 0: so o modelo normal.
public class FrostModel extends BakedModelWrapper<BakedModel> {
    public static final ModelProperty<Integer> LEVEL = new ModelProperty<>();
    private static final float LIFT = 0.0025f;
    private final ConcurrentHashMap<BakedQuad, BakedQuad[]> cache = new ConcurrentHashMap<>();

    public FrostModel(BakedModel base) { super(base); }

    @Override
    public ModelData getModelData(BlockAndTintGetter level, BlockPos pos, BlockState state, ModelData data) {
        ModelData d = super.getModelData(level, pos, state, data);
        int lv = FrostClient.levelAt(level, pos);
        return lv == 0 ? d : d.derive().with(LEVEL, lv).build();
    }

    @Override
    public List<BakedQuad> getQuads(@Nullable BlockState state, @Nullable Direction side, RandomSource rand, ModelData data, @Nullable RenderType rt) {
        List<BakedQuad> base = super.getQuads(state, side, rand, data, rt);
        Integer lv = data.get(LEVEL);
        if (lv == null || lv <= 0 || base.isEmpty()) return base;
        List<BakedQuad> out = new ArrayList<>(base.size() * 2);
        out.addAll(base);
        for (BakedQuad q : base) {
            // de cima para baixo no bloco: face de cima congela 1 nivel antes; face de baixo, 1 depois
            Direction d = q.getDirection();
            int ql = Math.min(FrostSprites.LEVELS, lv + (d == Direction.UP ? 1 : d == Direction.DOWN ? -1 : 0));
            if (ql <= 0) continue;
            BakedQuad f = frosted(q, ql);
            if (f != null) out.add(f);
        }
        return out;
    }

    @Nullable
    private BakedQuad frosted(BakedQuad q, int lv) {
        BakedQuad[] arr = cache.computeIfAbsent(q, k -> new BakedQuad[FrostSprites.LEVELS + 1]);
        BakedQuad f = arr[lv];
        if (f == null) {
            f = make(q, lv);
            arr[lv] = f == null ? q : f;   // q = "nao tem gelo para esta textura"
        }
        return f == q ? null : f;
    }

    @Nullable
    private static BakedQuad make(BakedQuad q, int lv) {
        TextureAtlasSprite src = q.getSprite();
        if (!FrostSprites.plant(src.contents().name().getPath())) return null;
        TextureAtlasSprite fs = Minecraft.getInstance().getModelManager().getAtlas(TextureAtlas.LOCATION_BLOCKS)
                .getSprite(FrostSprites.frostId(src.contents().name(), lv));
        if (fs.contents().name().equals(MissingTextureAtlasSprite.getLocation())) return null;
        int[] v = q.getVertices().clone();
        int stride = v.length / 4;
        // normal da face pelos vertices (vale para as plantas em X tambem)
        Vector3f p0 = pos(v, 0, stride), p1 = pos(v, 1, stride), p2 = pos(v, 2, stride);
        Vector3f n = new Vector3f(p1).sub(p0).cross(new Vector3f(p2).sub(p0));
        if (n.lengthSquared() < 1e-12f) return null;
        n.normalize().mul(LIFT);   // ordem dos vertices do jogo: o produto aponta para fora
        for (int i = 0; i < 4; i++) {
            int o = i * stride;
            v[o] = Float.floatToRawIntBits(Float.intBitsToFloat(v[o]) + n.x);
            v[o + 1] = Float.floatToRawIntBits(Float.intBitsToFloat(v[o + 1]) + n.y);
            v[o + 2] = Float.floatToRawIntBits(Float.intBitsToFloat(v[o + 2]) + n.z);
            v[o + 3] = -1;   // cor branca
            float u = Float.intBitsToFloat(v[o + 4]), w = Float.intBitsToFloat(v[o + 5]);
            float fu = (u - src.getU0()) / (src.getU1() - src.getU0()), fv = (w - src.getV0()) / (src.getV1() - src.getV0());
            v[o + 4] = Float.floatToRawIntBits(fs.getU(fu));
            v[o + 5] = Float.floatToRawIntBits(fs.getV(fv));
        }
        return new BakedQuad(v, -1, q.getDirection(), fs, q.isShade());
    }

    private static Vector3f pos(int[] v, int i, int stride) {
        int o = i * stride;
        return new Vector3f(Float.intBitsToFloat(v[o]), Float.intBitsToFloat(v[o + 1]), Float.intBitsToFloat(v[o + 2]));
    }
}
