package com.bino.binosnatural.client.blend;

import com.bino.binosnatural.BinosNatural;
import com.bino.binosnatural.NaturalConfig;
import com.bino.binosnatural.blend.Blends;
import it.unimi.dsi.fastutil.ints.IntOpenHashSet;
import it.unimi.dsi.fastutil.ints.IntSet;
import net.minecraft.client.Minecraft;
import net.minecraft.client.renderer.LevelRenderer;
import net.minecraft.client.renderer.RenderType;
import net.minecraft.client.renderer.block.BlockModelShaper;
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
import net.minecraft.world.level.ChunkPos;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.state.BlockState;
import net.neoforged.api.distmarker.Dist;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.fml.common.EventBusSubscriber;
import net.neoforged.fml.event.config.ModConfigEvent;
import net.neoforged.neoforge.client.ChunkRenderTypeSet;
import net.neoforged.neoforge.client.event.ModelEvent;
import net.neoforged.neoforge.client.model.BakedModelWrapper;
import net.neoforged.neoforge.client.model.data.ModelData;
import net.neoforged.neoforge.client.model.data.ModelProperty;
import net.neoforged.neoforge.event.level.ChunkEvent;
import net.neoforged.neoforge.event.level.LevelEvent;
import org.jetbrains.annotations.Nullable;

import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.concurrent.ConcurrentHashMap;

// Bloco natural ao lado de outro diferente (26/12): em cima de cada face vai a textura do vizinho, desfeita em pixels a
// partir da beirada (BlendSprites). Os dois lados da divisa fazem o mesmo, e a linha reta some. So geometria comum de
// bloco, entao luz, Sodium e shaderpacks tratam como qualquer outro.
@EventBusSubscriber(modid = BinosNatural.MOD_ID, value = Dist.CLIENT)
public final class BlendModel extends BakedModelWrapper<BakedModel> {
    private record Layer(TextureAtlasSprite sprite, int color) {}
    private record Skin(TextureAtlasSprite[] sprites, int tint) {}   // uma textura da face do vizinho, nas 16 versoes
    private static final ModelProperty<List<Layer>[]> LAYERS = new ModelProperty<>();   // uma lista por face
    private static final Direction[] DIRS = Direction.values();
    static final int[][] NB = {{-1, 0}, {1, 0}, {0, -1}, {0, 1}, {-1, -1}, {1, -1}, {-1, 1}, {1, 1}};   // (u, v) na textura
    private static final int STRIDE = 8;   // x y z cor u v luz normal

    private final Map<BlockState, Skin[][]> skins = new ConcurrentHashMap<>();   // some junto com o modelo quando as texturas recarregam

    private BlendModel(BakedModel base) { super(base); }

    @SubscribeEvent
    public static void bake(ModelEvent.ModifyBakingResult e) {
        for (Block b : Blends.NATURAL) for (BlockState st : b.getStateDefinition().getPossibleStates())
            e.getModels().computeIfPresent(BlockModelShaper.stateToModelLocation(st), (k, m) -> new BlendModel(m));
    }

    // para que lado do mundo o u e o v da textura crescem em cada face (a mesma conta do UV automatico do jogo)
    private static Direction u(Direction face) {
        return switch (face) { case DOWN, UP, SOUTH -> Direction.EAST; case NORTH -> Direction.WEST; case WEST -> Direction.SOUTH; case EAST -> Direction.NORTH; };
    }
    private static Direction v(Direction face) {
        return switch (face) { case UP -> Direction.SOUTH; case DOWN -> Direction.NORTH; default -> Direction.DOWN; };
    }

    @Override
    public ModelData getModelData(BlockAndTintGetter level, BlockPos pos, BlockState state, ModelData data) {
        ModelData d = super.getModelData(level, pos, state, data);
        if (!NaturalConfig.blend() || Blends.offClient(pos)) return d;
        int seed = (int) (Mth.getSeed(pos) >> 16);
        List<Layer>[] all = null;
        BlockPos.MutableBlockPos p = new BlockPos.MutableBlockPos();
        for (Direction f : DIRS) {
            if (solid(level, p.setWithOffset(pos, f))) continue;   // face escondida
            Direction u = u(f), v = v(f);
            for (int k = 0; k < 8; k++) {
                int a = NB[k][0], b = NB[k][1];
                p.set(pos).move(u, a).move(v, b);
                BlockState n = level.getBlockState(p);
                if (n.is(state.getBlock()) || !Blends.NATURAL.contains(n.getBlock()) || Blends.offClient(p)) continue;
                BlockPos at = p.immutable();
                if (solid(level, p.move(f))) continue;   // a mesma face do vizinho esta tapada (degrau)
                if (k >= 4) {   // canto: so se os dois lados existem e nenhum ja traz esta textura
                    BlockState s1 = level.getBlockState(p.set(pos).move(u, a)), s2 = level.getBlockState(p.set(pos).move(v, b));
                    if (s1.is(n.getBlock()) || s2.is(n.getBlock()) || !Blends.NATURAL.contains(s1.getBlock()) || !Blends.NATURAL.contains(s2.getBlock())) continue;
                }
                if (all == null) all = newLists();
                layers(level, at, n, f, k, seed >> k & 1, all[f.ordinal()]);
            }
        }
        return all == null ? d : d.derive().with(LAYERS, all).build();
    }

    @SuppressWarnings("unchecked")
    private static List<Layer>[] newLists() {
        List<Layer>[] l = new List[6];
        for (int i = 0; i < 6; i++) l[i] = new ArrayList<>(2);
        return l;
    }

    private static boolean solid(BlockAndTintGetter level, BlockPos p) { return level.getBlockState(p).isSolidRender(level, p); }

    private void layers(BlockAndTintGetter level, BlockPos at, BlockState n, Direction f, int k, int variant, List<Layer> out) {
        for (Skin s : skins.computeIfAbsent(n, BlendModel::skins)[f.ordinal()]) {
            int c = s.tint == -1 ? -1 : Minecraft.getInstance().getBlockColors().getColor(n, level, at, s.tint);
            out.add(new Layer(s.sprites[k * 2 + variant], 0xFF000000 | (c & 255) << 16 | c & 0xFF00 | c >> 16 & 255));   // o vertice guarda ABGR
        }
    }

    // a face do vizinho pode ter mais de uma textura (lado da grama: terra e, por cima, o verde do bioma)
    private static Skin[][] skins(BlockState n) {
        Minecraft mc = Minecraft.getInstance();
        TextureAtlas atlas = mc.getModelManager().getAtlas(TextureAtlas.LOCATION_BLOCKS);
        BakedModel model = mc.getBlockRenderer().getBlockModel(n);
        Skin[][] all = new Skin[6][];
        for (Direction f : DIRS) {
            List<Skin> l = new ArrayList<>(2);
            for (BakedQuad q : model.getQuads(n, f, RandomSource.create(42), ModelData.EMPTY, null)) {
                TextureAtlasSprite[] s = new TextureAtlasSprite[16];
                for (int i = 0; i < 16; i++) s[i] = atlas.getSprite(BlendSprites.id(q.getSprite().contents().name(), i >> 1, i & 1));
                if (!s[0].contents().name().equals(MissingTextureAtlasSprite.getLocation())) l.add(new Skin(s, q.getTintIndex()));
            }
            all[f.ordinal()] = l.toArray(Skin[]::new);
        }
        return all;
    }

    @Override
    public ChunkRenderTypeSet getRenderTypes(BlockState state, RandomSource rand, ModelData data) {
        ChunkRenderTypeSet base = super.getRenderTypes(state, rand, data);
        return data.has(LAYERS) ? ChunkRenderTypeSet.union(base, ChunkRenderTypeSet.of(RenderType.cutoutMipped())) : base;
    }

    @Override
    public List<BakedQuad> getQuads(@Nullable BlockState state, @Nullable Direction side, RandomSource rand, ModelData data, @Nullable RenderType rt) {
        List<Layer>[] all = data.get(LAYERS);
        if (all == null || rt == null) return super.getQuads(state, side, rand, data, rt);
        // o bloco solido tambem e' chamado na camada recortada: ali so vai a transicao
        boolean base = super.getRenderTypes(state, RandomSource.create(42), data).contains(rt);
        List<BakedQuad> own = base || rt == RenderType.cutoutMipped() ? super.getQuads(state, side, rand, data, base ? rt : null) : List.of();
        if (rt != RenderType.cutoutMipped() || side == null || own.isEmpty() || all[side.ordinal()].isEmpty()) return base ? own : List.of();
        List<BakedQuad> out = new ArrayList<>(base ? own : List.of());
        for (Layer l : all[side.ordinal()]) out.add(over(own.getFirst(), side, l));
        return out;
    }

    // os mesmos 4 vertices da face do bloco (mesma profundidade: nao pisca), com a textura e a cor do vizinho
    private static BakedQuad over(BakedQuad q, Direction face, Layer l) {
        int[] v = q.getVertices().clone();
        for (int i = 0; i < 4; i++) {
            int o = i * STRIDE;
            v[o + 3] = l.color;
            v[o + 4] = Float.floatToRawIntBits(l.sprite.getU(along(v, o, u(face))));
            v[o + 5] = Float.floatToRawIntBits(l.sprite.getV(along(v, o, v(face))));
        }
        return new BakedQuad(v, -1, face, l.sprite, q.isShade(), q.hasAmbientOcclusion());
    }

    private static float along(int[] v, int o, Direction d) {
        float c = Float.intBitsToFloat(v[o + d.getAxis().ordinal()]);
        return d.getAxisDirection() == Direction.AxisDirection.POSITIVE ? c : 1 - c;
    }

    // ------------------------------------------------------------------ blocos de fora, que chegam do servidor

    public static void receive(Blends.Packet p) {
        long key = ChunkPos.asLong(p.x(), p.z());
        IntSet now = new IntOpenHashSet(p.off());
        IntSet before = now.isEmpty() ? Blends.CLIENT.remove(key) : Blends.CLIENT.put(key, now);
        IntSet old = before == null ? IntSet.of() : before;
        LevelRenderer lr = Minecraft.getInstance().levelRenderer;
        for (int m : now) if (!old.contains(m)) dirty(lr, p, m);
        for (int m : old) if (!now.contains(m)) dirty(lr, p, m);
    }

    // a opcao mudou na tela de configuracao: refaz os chunks
    private static boolean shown = true;

    @SubscribeEvent
    public static void onConfig(ModConfigEvent.Reloading e) {
        if (e.getConfig().getSpec() != NaturalConfig.CLIENT_SPEC || shown == NaturalConfig.blend()) return;
        shown = !shown;
        Minecraft.getInstance().execute(() -> Minecraft.getInstance().levelRenderer.allChanged());
    }

    @SubscribeEvent
    public static void onConfig(ModConfigEvent.Loading e) {
        if (e.getConfig().getSpec() == NaturalConfig.CLIENT_SPEC) shown = NaturalConfig.blend();
    }

    private static void dirty(LevelRenderer lr, Blends.Packet p, int m) {
        int x = (p.x() << 4) + (m & 15), y = m >> 8, z = (p.z() << 4) + (m >> 4 & 15);
        lr.setBlocksDirty(x, y, z, x, y, z);   // o jogo ja inclui os vizinhos
    }

    @SubscribeEvent
    public static void onUnload(ChunkEvent.Unload e) {
        if (e.getLevel().isClientSide()) Blends.CLIENT.remove(e.getChunk().getPos().toLong());
    }

    @SubscribeEvent
    public static void onLevelUnload(LevelEvent.Unload e) {
        if (e.getLevel().isClientSide()) Blends.CLIENT.clear();
    }
}
