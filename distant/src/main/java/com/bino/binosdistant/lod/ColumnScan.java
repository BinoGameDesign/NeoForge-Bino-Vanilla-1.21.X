package com.bino.binosdistant.lod;

import it.unimi.dsi.fastutil.longs.LongArrayList;
import net.minecraft.core.Holder;
import net.minecraft.tags.FluidTags;
import net.minecraft.world.level.biome.Biome;
import net.minecraft.world.level.block.BushBlock;
import net.minecraft.world.level.block.CarpetBlock;
import net.minecraft.world.level.block.SnowLayerBlock;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.chunk.LevelChunkSection;
import net.minecraft.world.level.material.FluidState;

// Le blocos de verdade e guarda so o que se ve de longe: copas, troncos, pontes, ilhas, agua e o chao.
// Cavernas ficam de fora: depois de `ground` blocos solidos seguidos, dali para baixo e' tudo chao.
public final class ColumnScan {
    static final int GROUND = 24;
    private static final int MAX_SPANS = 8, SURFACE = 2, REACH = 200;

    interface Blocks { BlockState at(int y); }

    private final Paint paint;
    private final int minY, ground;

    /** floating = mundo de ilhas no ar (End): nada vira chao ate o fundo */
    public ColumnScan(Paint paint, int minY, boolean floating) {
        this.paint = paint;
        this.minY = minY;
        this.ground = floating ? Integer.MAX_VALUE : GROUND;
    }

    /** as 256 colunas de um chunk, em ordem z * 16 + x */
    public long[][] chunk(LevelChunkSection[] sections, int cx, int cz) {
        long[][] out = new long[256][];
        int high = sections.length;
        while (high > 0 && (sections[high - 1] == null || sections[high - 1].hasOnlyAir())) high--;
        int top = minY + high * 16;
        for (int i = 0; i < 256; i++) {
            int x = i & 15, z = i >> 4;
            out[i] = column(y -> {
                LevelChunkSection s = sections[y - minY >> 4];
                return s == null ? net.minecraft.world.level.block.Blocks.AIR.defaultBlockState() : s.getBlockState(x, y & 15, z);
            }, y -> {
                LevelChunkSection s = sections[y - minY >> 4];
                Holder<Biome> b = s == null ? null : s.getNoiseBiome(x >> 2, (y & 15) >> 2, z >> 2);
                return b == null ? null : b.value();
            }, top, cx * 16 + x, cz * 16 + z);
        }
        return out;
    }

    /** top = primeira altura livre (tudo acima e' ar) */
    long[] column(Blocks blocks, java.util.function.IntFunction<Biome> biome, int top, int x, int z) {
        LongArrayList out = new LongArrayList(4);
        BlockState cover = null;       // neve fina ou tapete em cima do proximo bloco solido
        BlockState plant = null;       // capim ou flor logo em cima do proximo bloco solido
        int glow = 0, run = 0;         // run: 0 ar, 1 agua, 2 folhas, 3 solido, 4 tronco (separado do chao: senao a coluna inteira vira madeira)
        int start = 0, first = Integer.MIN_VALUE, surface = 0, below = 0;
        for (int y = top - 1; y >= minY; y--) {
            BlockState s = blocks.at(y);
            int now = type(s);
            if (now != run) {
                close(out, run, start, y + 1, surface, below, glow, x, z, biome);
                if (run != 0) glow = 0;
                run = now;
                start = y + 1;
                if (now != 0) {
                    if (now == 3 && plant != null && cover == null && out.isEmpty()) {   // so a que esta a ceu aberto
                        int m = Materials.id(plant);
                        out.add(Span.of(y + 2, y + 1, paint.color(m, biome.apply(y), x, y + 1, z), m, 0));
                    }
                    surface = below = Materials.id(now == 1 ? net.minecraft.world.level.block.Blocks.WATER.defaultBlockState() : now == 3 && cover != null ? cover : s);
                    cover = null;
                    if (first == Integer.MIN_VALUE) first = y;
                    if (out.size() >= MAX_SPANS) return out.toLongArray();
                }
            }
            glow = Math.max(glow, s.getLightEmission());   // tocha no chao: o bloco embaixo dela brilha de longe
            if (now == 0) {
                if (s.getBlock() instanceof SnowLayerBlock || s.getBlock() instanceof CarpetBlock) cover = s;
                plant = s.getBlock() instanceof BushBlock ? s : null;
                continue;
            }
            int depth = start - y;
            if (now == 3 && depth == SURFACE + 3) below = Materials.id(s);
            if (now == 3 && (depth >= ground || first - y > REACH && ground != Integer.MAX_VALUE)) {
                close(out, 3, start, minY, surface, below, glow, x, z, biome);
                return out.toLongArray();
            }
        }
        close(out, run, start, minY, surface, below, glow, x, z, biome);
        return out.isEmpty() ? Span.NONE : out.toLongArray();
    }

    private static int type(BlockState s) {
        if (s.isAir()) return 0;
        FluidState f = s.getFluidState();
        if (f.is(FluidTags.WATER)) return 1;
        if (!f.isEmpty()) return 3;   // lava
        if (Ground.leaves(s)) return 2;
        return Ground.trunk(s) ? 4 : s.blocksMotion() ? 3 : 0;
    }

    private void close(LongArrayList out, int run, int top, int bottom, int surface, int below, int glow, int x, int z, java.util.function.IntFunction<Biome> biome) {
        if (run == 0 || top <= bottom) return;
        Biome b = biome.apply(top - 1);
        int rgb = paint.color(surface, b, x, top - 1, z);
        if (run == 3 && top - bottom > SURFACE + 2) {
            out.add(Span.of(top, top - SURFACE, rgb, surface, glow));
            out.add(Span.of(top - SURFACE, bottom, below == surface ? rgb : paint.color(below, b, x, top - 5, z), below, 0));
        } else out.add(Span.of(top, bottom, rgb, surface, glow));
    }
}
