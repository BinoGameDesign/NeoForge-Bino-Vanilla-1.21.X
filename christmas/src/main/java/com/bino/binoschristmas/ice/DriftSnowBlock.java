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

    // (16/12) agua encostando leva a neve acumulada embora, como faz com as camadas
    @Override
    protected BlockState updateShape(BlockState state, Direction dir, BlockState other, net.minecraft.world.level.LevelAccessor level, BlockPos pos, BlockPos otherPos) {
        if (dir != Direction.DOWN && other.getFluidState().is(net.minecraft.tags.FluidTags.WATER)) level.scheduleTick(pos, this, 4);
        return state;
    }

    @Override
    public void onPlace(BlockState state, net.minecraft.world.level.Level level, BlockPos pos, BlockState old, boolean moving) {
        super.onPlace(state, level, pos, old, moving);
        if (touchesWater(level, pos)) level.scheduleTick(pos, this, 4);
    }

    static boolean touchesWater(net.minecraft.world.level.BlockGetter level, BlockPos pos) {
        for (Direction d : Direction.values())
            if (d != Direction.DOWN && level.getFluidState(pos.relative(d)).is(net.minecraft.tags.FluidTags.WATER)) return true;
        return false;
    }

    @Override
    protected void tick(BlockState state, ServerLevel level, BlockPos pos, RandomSource random) {
        if (!touchesWater(level, pos)) return;
        level.levelEvent(2001, pos, Block.getId(state));   // som e pedacos de neve
        level.removeBlock(pos, false);
    }

    @Override
    protected void randomTick(BlockState state, ServerLevel level, BlockPos pos, RandomSource random) {
        boolean warm = com.bino.binoschristmas.coat.SnowCoat.heat(level, pos) > 0
                || com.bino.binoschristmas.winter.ColdSnap.meltsHere(level, pos);
        if (!warm) for (Direction d : Direction.values())
            if (level.getBrightness(LightLayer.BLOCK, pos.relative(d)) > 11) { warm = true; break; }
        if (warm) level.setBlockAndUpdate(pos, Blocks.SNOW.defaultBlockState().setValue(SnowLayerBlock.LAYERS, 7));
    }
}
