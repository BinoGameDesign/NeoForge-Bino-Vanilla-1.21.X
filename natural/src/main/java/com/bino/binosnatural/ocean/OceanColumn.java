package com.bino.binosnatural.ocean;

import net.minecraft.core.BlockPos;
import net.minecraft.tags.FluidTags;
import net.minecraft.world.level.BlockGetter;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.material.Fluids;

// Onde existe "mar aberto": uma coluna com agua parada no nivel do mar e so ar em cima (v3: qualquer profundidade - antes,
// as partes rasas ficavam com a agua do jogo e viravam manchas no meio do mar). So nessas colunas o mar novo e' desenhado (e a face de cima da agua do jogo some) e
// as ondas existem; a altura das ondas cresce com a profundidade (raso = calmo, fundo = onda inteira), entao o mar novo
// encontra a agua do jogo sem degrau na beira.
// A MESMA funcao e' usada pelo desenho dos chunks (escondendo a face), pela mascara da placa de video e pela fisica.
public final class OceanColumn {
    private OceanColumn() {}

    public static final int MIN_DEPTH = 1, FULL_DEPTH = 14, MAX_SCAN = 20;
    /** altura da superficie da agua parada do jogo (8/9 do bloco) */
    public static final double SURFACE = 8.0 / 9.0;

    /** profundidade da coluna (blocos de agua a partir da superficie) se for mar aberto; -1 se nao for */
    public static int depth(BlockGetter g, int x, int z, int seaLevel) {
        BlockPos.MutableBlockPos m = new BlockPos.MutableBlockPos(x, seaLevel - 1, z);
        if (g.getFluidState(m).getType() != Fluids.WATER) return -1;
        net.minecraft.world.level.block.Block top = g.getBlockState(m).getBlock();
        // (v3) agua com alga/grama marinha na superficie tambem (antes ficavam manchas da agua do jogo no meio do mar)
        if (top != Blocks.WATER && top != Blocks.KELP && top != Blocks.KELP_PLANT && top != Blocks.SEAGRASS && top != Blocks.TALL_SEAGRASS) return -1;
        m.setY(seaLevel);
        if (!g.getBlockState(m).isAir()) return -1;   // (02/12) so ar em cima: gelo, vitoria-regia etc. ficam com a agua do jogo
        int d = 1;
        for (; d < MAX_SCAN; d++) {
            m.setY(seaLevel - 1 - d);
            if (!g.getFluidState(m).is(FluidTags.WATER)) break;
        }
        return d >= MIN_DEPTH ? d : -1;
    }

    /** de 0 (beira do mar aberto) a 1 (fundo): quanto da onda existe nessa profundidade */
    public static double ampOf(int depth) {
        if (depth <= 1) return 0.0;
        double k = Math.min(1.0, (depth - 1) / (double) (FULL_DEPTH - 1));
        return k * k * (3 - 2 * k);
    }

    /** o desenho do chunk deve esconder a face de cima desta agua? (o mar novo desenha no lugar) */
    public static boolean hideTop(BlockGetter g, BlockPos pos) {
        if (!OceanState.hideVanillaTop) return false;
        int sea = OceanState.seaLevel;
        if (pos.getY() != sea - 1) return false;
        return depth(g, pos.getX(), pos.getZ(), sea) >= MIN_DEPTH;
    }
}
