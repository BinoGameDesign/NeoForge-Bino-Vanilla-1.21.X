package com.bino.binosdistant.lod;

import net.minecraft.core.BlockPos;
import net.minecraft.core.Holder;
import net.minecraft.util.Mth;
import net.minecraft.world.level.LevelHeightAccessor;
import net.minecraft.world.level.NoiseColumn;
import net.minecraft.world.level.biome.Biome;
import net.minecraft.world.level.chunk.ChunkGenerator;
import net.minecraft.world.level.levelgen.Heightmap;
import net.minecraft.world.level.levelgen.NoiseBasedChunkGenerator;
import net.minecraft.world.level.levelgen.RandomState;

import java.util.function.IntBinaryOperator;

// Terreno que ninguem visitou: pergunta ao gerador do mundo so a altura e o bioma de alguns pontos (a forma e' a de
// verdade, pela semente) e pinta o chao e a mata pela tabela Ground. Nao cria nem salva chunks.
public final class Guess {
    private final ChunkGenerator generator;
    private final RandomState random;
    private final LevelHeightAccessor level;
    private final Paint paint;
    private final int sea, minY;
    private final boolean floating;
    private final ColumnScan scan;
    private final ThreadLocal<IntBinaryOperator> heights;

    public Guess(ChunkGenerator generator, RandomState random, LevelHeightAccessor level, Paint paint) {
        this.generator = generator;
        this.random = random;
        this.level = level;
        this.paint = paint;
        sea = generator.getSeaLevel();
        minY = level.getMinBuildHeight();
        floating = sea <= minY;   // End e mundos de ilhas
        scan = new ColumnScan(paint, minY, floating);
        heights = ThreadLocal.withInitial(() -> generator instanceof NoiseBasedChunkGenerator n
                ? new Heights(random, n.generatorSettings().value().noiseSettings().clampToHeightAccessor(level))
                : (x, z) -> generator.getBaseHeight(x, z, Heightmap.Types.OCEAN_FLOOR_WG, level, random));   // superplano, gerador de mod
    }

    /** muda quando o gerador muda (outra versao do relevo, outro datapack) */
    public int stamp() {
        int s = 1;
        for (int i = 0; i < 24; i++) s = s * 31 + (floating ? 0 : heights.get().applyAsInt((i % 6 - 3) * 1732, (i / 6 - 2) * 1732));
        return s;
    }

    /** as 4096 colunas de um pedaco; so preenche onde want[i] == UNKNOWN */
    long[][] columns(int lod, int sx, int sz, byte[] want) {
        int cell = 1 << lod, x0 = sx * Section.SIZE * cell, z0 = sz * Section.SIZE * cell;
        int step = Math.max(4, cell * 2);   // 4 = o tamanho da malha do proprio gerador: abaixo disso nao ha detalhe novo
        int n = Section.SIZE * cell / step + 1;
        long[][] out = new long[Section.SIZE * Section.SIZE][];
        if (floating) islands(out, want, x0, z0, cell, step, n);
        else {
            IntBinaryOperator height = heights.get();
            float[] h = new float[n * n];
            for (int i = 0; i < h.length; i++)
                h[i] = height.applyAsInt(x0 + i % n * step, z0 + i / n * step);
            for (int i = 0; i < out.length; i++) {
                if (want[i] != Section.UNKNOWN) continue;
                int x = x0 + i % Section.SIZE * cell + cell / 2, z = z0 + i / Section.SIZE * cell + cell / 2;
                float fx = (x - x0) / (float) step, fz = (z - z0) / (float) step;
                int gx = Math.min((int) fx, n - 2), gz = Math.min((int) fz, n - 2), g = gz * n + gx;
                fx -= gx;
                fz -= gz;
                float a = h[g], b = h[g + 1], c = h[g + n], d = h[g + n + 1];
                float slope = Math.max(Math.abs(a - d), Math.abs(b - c)) / (step * 1.41f);
                out[i] = column(x, (int) Math.round(Mth.lerp2(fx, fz, a, b, c, d)), z, slope, cell);
            }
        }
        return out;
    }

    private Holder<Biome> biome(int x, int y, int z) {
        return generator.getBiomeSource().getNoiseBiome(x >> 2, y >> 2, z >> 2, random.sampler());
    }

    private long[] column(int x, int h, int z, float slope, int cell) {
        if (h <= minY) return Span.NONE;
        Holder<Biome> holder = biome(x, Math.max(h, sea), z);
        Biome biome = holder.value();
        if (h < sea) {
            int bed = sea - h > 12 ? Ground.GRAVEL : Ground.SAND;
            long floor = Span.of(h, minY, paint.color(bed, biome, x, h, z), bed, 0);
            if (biome.coldEnoughToSnow(new BlockPos(x, sea, z)))
                return h == sea - 1 ? new long[]{Span.of(sea, h, paint.color(Ground.ICE, biome, x, sea, z), Ground.ICE, 0), floor}
                        : new long[]{Span.of(sea, sea - 1, paint.color(Ground.ICE, biome, x, sea, z), Ground.ICE, 0), Span.of(sea - 1, h, paint.color(Materials.WATER, biome, x, sea, z), Materials.WATER, 0), floor};
            return new long[]{Span.of(sea, h, paint.color(Materials.WATER, biome, x, sea, z), Materials.WATER, 0), floor};
        }
        Ground g = Ground.of(holder);
        boolean cliff = slope > 1.3f;
        int top = cliff ? g.under() : biome.coldEnoughToSnow(new BlockPos(x, h, z)) ? Ground.SNOW : g.top();
        long surface = Span.of(h, Math.max(minY, h - 2), paint.color(top, biome, x, h, z), top, 0);
        long under = Span.of(h - 2, minY, paint.color(g.under(), biome, x, h - 5, z), g.under(), 0);
        long[] ground = h - 2 > minY ? new long[]{surface, under} : new long[]{surface};
        if (cell == 1 && top == GRASS_BLOCK && (hash(x, z) & 1023) < 330) {   // capim, como nos chunks de verdade
            long[] wild = new long[ground.length + 1];
            wild[0] = Span.of(h + 1, h, paint.color(Ground.GRASS, biome, x, h, z), Ground.GRASS, 0);
            System.arraycopy(ground, 0, wild, 1, ground.length);
            if (g.trees() == 0 || canopy(g, x, z) == NO_TREE) return wild;
        }
        if (cliff || g.trees() == 0) return Section.fit(ground, cell);
        // quanto da celula tem copa: olhar so o meio dela fazia de uma arvore solta um cubo do tamanho da celula
        int side = Mth.clamp(cell / 2, 1, 4), hits = 0, leaf = 0;
        for (int i = 0; i < side * side; i++) {
            int c = canopy(g, x + (2 * (i % side) + 1 - side) * cell / (2 * side), z + (2 * (i / side) + 1 - side) * cell / (2 * side));
            if (c == NO_TREE) continue;
            hits++;
            leaf += c;
        }
        int leafRgb = paint.color(g.leaf(), biome, x, h + g.height(), z);
        if (hits * 8 < side * side * 3) {   // pouca copa: so escurece o chao
            if (hits > 0) ground[0] = Span.withRgb(ground[0], mix(Span.rgb(ground[0]), leafRgb, hits / (float) (side * side)));
            return Section.fit(ground, cell);
        }
        leaf /= hits;
        boolean trunk = cell <= 2 && trunk(x, z, cell);
        long[] col = new long[ground.length + (trunk ? 2 : 1)];
        System.arraycopy(ground, 0, col, col.length - ground.length, ground.length);
        col[0] = Span.of(h + leaf, h + (g.pointed() ? 2 : Math.max(2, Math.min(leaf - 2, g.height() - 4))), leafRgb, g.leaf(), 0);
        if (trunk) col[1] = Span.of(Span.bottom(col[0]), h, paint.color(g.trunk(), biome, x, h, z), g.trunk(), 0);
        return Section.fit(col, cell);
    }

    private static int mix(int a, int b, float k) {
        return (int) Mth.lerp(k, a >> 16, b >> 16) << 16 | (int) Mth.lerp(k, a >> 8 & 255, b >> 8 & 255) << 8 | (int) Mth.lerp(k, a & 255, b & 255);
    }

    private static final int GRASS_BLOCK = Materials.id(net.minecraft.world.level.block.Blocks.GRASS_BLOCK.defaultBlockState());
    private static final int NO_TREE = Integer.MIN_VALUE;

    private static float trunkX(int i, int r) { return i * 7 + 1 + (r >> 10 & 7) * 0.7f; }
    private static float trunkZ(int j, int r) { return j * 7 + 1 + (r >> 13 & 7) * 0.7f; }

    /** ha um tronco nesta celula? So perguntar onde ha copa. O tronco nunca sai da casa de 7 x 7 da arvore */
    private static boolean trunk(int x, int z, int cell) {
        int i = Math.floorDiv(x, 7), j = Math.floorDiv(z, 7), r = hash(i, j);
        return Math.floorDiv((int) trunkX(i, r), cell) == Math.floorDiv(x, cell) && Math.floorDiv((int) trunkZ(j, r), cell) == Math.floorDiv(z, cell);
    }

    /** altura da copa acima do chao neste ponto, ou NO_TREE. As arvores ficam nos mesmos lugares em todos os niveis */
    private static int canopy(Ground g, int x, int z) {
        int cx = Math.floorDiv(x, 7), cz = Math.floorDiv(z, 7), best = NO_TREE;
        for (int i = cx - 1; i <= cx + 1; i++)
            for (int j = cz - 1; j <= cz + 1; j++) {
                int r = hash(i, j);
                if ((r & 1023) >= g.trees() * 1024) continue;
                float px = trunkX(i, r), pz = trunkZ(j, r), size = 0.8f + (r >> 16 & 15) / 37f;
                float d = Mth.sqrt((x - px) * (x - px) + (z - pz) * (z - pz)) / (g.radius() * size);
                if (d >= 1) continue;
                float h = g.height() * size;
                best = Math.max(best, Math.round(g.pointed() ? 3 + (h - 3) * (1 - d) : h - 2.5f * d * d));
            }
        return best;
    }

    private static int hash(int x, int z) {
        int n = x * 374761393 + z * 668265263;
        n = (n ^ n >>> 13) * 1274126177;
        return n ^ n >>> 16;
    }

    private void islands(long[][] out, byte[] want, int x0, int z0, int cell, int step, int n) {
        long[][] grid = new long[n * n][];
        int top = level.getMaxBuildHeight();
        for (int i = 0; i < grid.length; i++) {
            int x = x0 + i % n * step, z = z0 + i / n * step;
            NoiseColumn c = generator.getBaseColumn(x, z, level, random);
            grid[i] = Section.fit(scan.column(c::getBlock, y -> biome(x, y, z).value(), top, x, z), cell);
        }
        for (int i = 0; i < out.length; i++)
            if (want[i] == Section.UNKNOWN) out[i] = grid[(i / Section.SIZE * cell + step / 2) / step * n + (i % Section.SIZE * cell + step / 2) / step];
    }
}
