package com.bino.binoschristmas.chimney;

import com.mojang.serialization.MapCodec;
import net.minecraft.core.BlockPos;
import net.minecraft.world.level.BlockGetter;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.phys.shapes.CollisionContext;
import net.minecraft.world.phys.shapes.VoxelShape;

// Tubo da chamine: empilha da lareira ate o topo
public class ChimneyPipeBlock extends Block {
    public static final MapCodec<ChimneyPipeBlock> CODEC = simpleCodec(ChimneyPipeBlock::new);
    private static final VoxelShape SHAPE = box(4, 0, 4, 12, 16, 12);   // (14/12) tubo mais fino
    public ChimneyPipeBlock(Properties p) { super(p); }
    @Override protected MapCodec<? extends Block> codec() { return CODEC; }
    @Override protected VoxelShape getShape(BlockState s, BlockGetter l, BlockPos p, CollisionContext c) { return SHAPE; }

    // (15/12) tubo e topo nao viram item: escolher o bloco (meio do mouse) da a lareira
    @Override
    public net.minecraft.world.item.ItemStack getCloneItemStack(net.minecraft.world.level.LevelReader l, BlockPos p, BlockState s) {
        return new net.minecraft.world.item.ItemStack(com.bino.binoschristmas.ChristmasRegistry.FIREPLACE_ITEM.get());
    }

    // (15/12) quebrar o tubo/topo desmonta a chamine inteira e devolve a lareira e os tijolos
    @Override
    public BlockState playerWillDestroy(net.minecraft.world.level.Level level, BlockPos pos, BlockState s, net.minecraft.world.entity.player.Player player) {
        ChimneyBuild.collapse(level, pos, player);
        return super.playerWillDestroy(level, pos, s, player);
    }
}
