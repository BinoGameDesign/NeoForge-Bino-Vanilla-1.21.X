package com.bino.binoschristmas.tree;

import com.mojang.serialization.MapCodec;
import net.minecraft.core.BlockPos;
import net.minecraft.world.level.BlockGetter;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.phys.shapes.CollisionContext;
import net.minecraft.world.phys.shapes.VoxelShape;

// Estrela da arvore de Natal: brilha (luz 15) e fica no topo
public class StarBlock extends Block {
    public static final MapCodec<StarBlock> CODEC = simpleCodec(StarBlock::new);
    private static final VoxelShape SHAPE = box(3, 0, 6, 13, 14, 10);

    public StarBlock(Properties p) { super(p); }

    @Override protected MapCodec<? extends Block> codec() { return CODEC; }

    @Override
    protected VoxelShape getShape(BlockState s, BlockGetter level, BlockPos pos, CollisionContext ctx) { return SHAPE; }
}
