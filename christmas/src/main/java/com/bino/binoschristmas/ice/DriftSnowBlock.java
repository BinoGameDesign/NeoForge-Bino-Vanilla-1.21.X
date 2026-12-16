package com.bino.binoschristmas.ice;

import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.util.RandomSource;
import net.minecraft.world.level.LightLayer;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.SnowLayerBlock;
import net.minecraft.world.level.block.state.BlockState;

// Neve acumulada (16/12): o bloco de neve que a nevasca forma (SnowDrifts.grow). Igual ao bloco de neve, mas derrete
// com calor como as camadas: fogo/fogueira/lareira/fornalha/lava perto, luz de bloco forte ou lugar quente.
// Derretendo vira camada de neve de 7 (que continua derretendo). O bloco de neve do mundo e o do jogador nao mudam.
public class DriftSnowBlock extends Block {
    public DriftSnowBlock(Properties p) { super(p); }

    @Override
    protected void randomTick(BlockState state, ServerLevel level, BlockPos pos, RandomSource random) {
        boolean warm = com.bino.binoschristmas.coat.SnowCoat.heat(level, pos) > 0
                || com.bino.binoschristmas.winter.ColdSnap.meltsHere(level, pos);
        if (!warm) for (Direction d : Direction.values())
            if (level.getBrightness(LightLayer.BLOCK, pos.relative(d)) > 11) { warm = true; break; }
        if (warm) level.setBlockAndUpdate(pos, Blocks.SNOW.defaultBlockState().setValue(SnowLayerBlock.LAYERS, 7));
    }
}
