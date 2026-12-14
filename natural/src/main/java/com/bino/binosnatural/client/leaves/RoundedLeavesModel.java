package com.bino.binosnatural.client.leaves;

import java.util.ArrayList;
import java.util.List;
import java.util.concurrent.atomic.AtomicReferenceArray;
import net.minecraft.client.renderer.RenderType;
import net.minecraft.client.renderer.block.model.BakedQuad;
import net.minecraft.client.renderer.texture.TextureAtlasSprite;
import net.minecraft.client.resources.model.BakedModel;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.util.RandomSource;
import net.minecraft.world.level.BlockAndTintGetter;
import net.minecraft.world.level.block.LeavesBlock;
import net.minecraft.world.level.block.state.BlockState;
import net.neoforged.neoforge.client.model.BakedModelWrapper;
import net.neoforged.neoforge.client.model.data.ModelData;
import net.neoforged.neoforge.client.model.data.ModelProperty;
import net.neoforged.neoforge.client.model.pipeline.QuadBakingVertexConsumer;
import org.jetbrains.annotations.Nullable;

// (14/12) COPIA do Christmas+ (binoschristmas). Com os dois mods, so o Christmas+ liga (LeavesModels).
// (14/12, pedido do Bino) Folha com cantos arredondados SO onde a copa termina.
// O cubo e dividido numa grade 3x3x3 (fatias de N, 16-2N e N px). Uma aresta e "arredondada" (a fatia some) quando
// os DOIS lados dela estao livres (sem folha e sem bloco solido). Um canto some quando qualquer aresta dele some.
// Folha no meio da copa: cubo inteiro, 6 faces, igual ao jogo. Os planos fofos (textura #bushy) vem do modelo JSON.
// A grade do cubo e gerada aqui; as faces do cubo do JSON (textura #all) sao trocadas por ela.
public class RoundedLeavesModel extends BakedModelWrapper<BakedModel> {
    public static final ModelProperty<Integer> OPEN = new ModelProperty<>();   // bit d.ordinal() = lado d livre
    private static final int N = 3;                                            // tamanho do arredondado (px)
    private static final float[] CUT = {0, N, 16 - N, 16};
    private static final Direction[] DIRS = Direction.values();

    private final TextureAtlasSprite sprite;
    private final int tint;
    // [mascara 0..63] -> 7 listas (6 lados + sem lado), montadas na primeira vez que a mascara aparece
    private final AtomicReferenceArray<List<BakedQuad>[]> cache = new AtomicReferenceArray<>(64);

    public RoundedLeavesModel(BakedModel base) {
        super(base);
        this.sprite = base.getParticleIcon(ModelData.EMPTY);
        int t = -1;
        for (Direction d : DIRS)
            for (BakedQuad q : base.getQuads(null, d, RandomSource.create(42L), ModelData.EMPTY, null))
                if (q.getSprite() == sprite) { t = q.getTintIndex(); break; }
        this.tint = t;
    }

    // livre = nao e folha e nao e bloco que tampa a face
    static boolean open(BlockAndTintGetter level, BlockPos pos, Direction d) {
        BlockPos n = pos.relative(d);
        BlockState s = level.getBlockState(n);
        return !(s.getBlock() instanceof LeavesBlock) && !s.isSolidRender(level, n);
    }

    @Override
    public ModelData getModelData(BlockAndTintGetter level, BlockPos pos, BlockState state, ModelData data) {
        int m = 0;
        for (Direction d : DIRS) if (open(level, pos, d)) m |= 1 << d.ordinal();
        return data.derive().with(OPEN, m).build();
    }

    @Override
    public List<BakedQuad> getQuads(@Nullable BlockState state, @Nullable Direction side, RandomSource rand, ModelData data, @Nullable RenderType rt) {
        Integer m = data.get(OPEN);
        List<BakedQuad> mine = quads(m == null ? 0 : m)[side == null ? 6 : side.ordinal()];
        // do JSON so ficam os planos fofos (o cubo do JSON tem a textura #all)
        List<BakedQuad> base = super.getQuads(state, side, rand, data, rt);
        if (base.isEmpty()) return mine;
        List<BakedQuad> out = new ArrayList<>(mine.size() + base.size());
        out.addAll(mine);
        for (BakedQuad q : base) if (q.getSprite() != sprite) out.add(q);
        return out;
    }

    @SuppressWarnings("unchecked")
    private List<BakedQuad>[] quads(int mask) {
        List<BakedQuad>[] q = cache.get(mask);
        if (q != null) return q;
        List<BakedQuad>[] lists = new List[7];
        for (int i = 0; i < 7; i++) lists[i] = new ArrayList<>();
        boolean[][][] fill = cells(mask);
        // folha sem nada arredondado: as 6 faces inteiras (igual ao cubo do jogo)
        boolean full = true;
        for (int x = 0; x < 3; x++) for (int y = 0; y < 3; y++) for (int z = 0; z < 3; z++) full &= fill[x][y][z];
        if (full) {
            for (Direction d : DIRS) lists[d.ordinal()].add(face(d, 0, 0, 0, 16, 16, 16));
        } else {
            for (int x = 0; x < 3; x++) for (int y = 0; y < 3; y++) for (int z = 0; z < 3; z++) {
                if (!fill[x][y][z]) continue;
                float x0 = CUT[x], x1 = CUT[x + 1], y0 = CUT[y], y1 = CUT[y + 1], z0 = CUT[z], z1 = CUT[z + 1];
                for (Direction d : DIRS) {
                    int nx = x + d.getStepX(), ny = y + d.getStepY(), nz = z + d.getStepZ();
                    boolean edge = nx < 0 || ny < 0 || nz < 0 || nx > 2 || ny > 2 || nz > 2;
                    if (!edge && fill[nx][ny][nz]) continue;   // face escondida por outra fatia
                    // na borda do bloco: vai na lista do lado (o jogo esconde se o vizinho tampar); por dentro: sem lado
                    lists[edge ? d.ordinal() : 6].add(face(d, x0, y0, z0, x1, y1, z1));
                }
            }
        }
        for (int i = 0; i < 7; i++) lists[i] = List.copyOf(lists[i]);
        cache.compareAndSet(mask, null, lists);
        return cache.get(mask);
    }

    // grade 3x3x3: centro e meio das faces sempre cheios; aresta some se os 2 lados estao livres; canto se alguma aresta some
    private static boolean[][][] cells(int mask) {
        boolean[][][] f = new boolean[3][3][3];
        for (int x = 0; x < 3; x++) for (int y = 0; y < 3; y++) for (int z = 0; z < 3; z++) {
            Direction dx = x == 0 ? Direction.WEST : x == 2 ? Direction.EAST : null;
            Direction dy = y == 0 ? Direction.DOWN : y == 2 ? Direction.UP : null;
            Direction dz = z == 0 ? Direction.NORTH : z == 2 ? Direction.SOUTH : null;
            boolean cut = both(mask, dx, dy) || both(mask, dx, dz) || both(mask, dy, dz);
            f[x][y][z] = !cut;
        }
        return f;
    }

    private static boolean both(int mask, @Nullable Direction a, @Nullable Direction b) {
        return a != null && b != null && (mask >> a.ordinal() & 1) != 0 && (mask >> b.ordinal() & 1) != 0;
    }

    // uma face da caixa (x0..x1, y0..y1, z0..z1) em pixels, na ordem de vertices do jogo e com UV pela posicao
    private BakedQuad face(Direction d, float x0, float y0, float z0, float x1, float y1, float z1) {
        float[][] v = switch (d) {
            case DOWN -> new float[][]{{x0, y0, z1}, {x0, y0, z0}, {x1, y0, z0}, {x1, y0, z1}};
            case UP -> new float[][]{{x0, y1, z0}, {x0, y1, z1}, {x1, y1, z1}, {x1, y1, z0}};
            case NORTH -> new float[][]{{x1, y1, z0}, {x1, y0, z0}, {x0, y0, z0}, {x0, y1, z0}};
            case SOUTH -> new float[][]{{x0, y1, z1}, {x0, y0, z1}, {x1, y0, z1}, {x1, y1, z1}};
            case WEST -> new float[][]{{x0, y1, z0}, {x0, y0, z0}, {x0, y0, z1}, {x0, y1, z1}};
            case EAST -> new float[][]{{x1, y1, z1}, {x1, y0, z1}, {x1, y0, z0}, {x1, y1, z0}};
        };
        QuadBakingVertexConsumer b = new QuadBakingVertexConsumer();
        b.setSprite(sprite);
        b.setDirection(d);
        b.setTintIndex(tint);
        b.setShade(true);
        for (float[] p : v) {
            float u, w;
            switch (d) {   // mesma conta do UV automatico do jogo
                case DOWN -> { u = p[0]; w = 16 - p[2]; }
                case UP -> { u = p[0]; w = p[2]; }
                case NORTH -> { u = 16 - p[0]; w = 16 - p[1]; }
                case SOUTH -> { u = p[0]; w = 16 - p[1]; }
                case WEST -> { u = p[2]; w = 16 - p[1]; }
                default -> { u = 16 - p[2]; w = 16 - p[1]; }
            }
            b.addVertex(p[0] / 16f, p[1] / 16f, p[2] / 16f)
                    .setColor(-1)
                    .setUv(sprite.getU(u / 16f), sprite.getV(w / 16f))
                    .setNormal(d.getStepX(), d.getStepY(), d.getStepZ());
        }
        return b.bakeQuad();
    }
}
