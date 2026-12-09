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
    private static final VoxelShape SHAPE = box(2, 0, 2, 14, 16, 14);
    public ChimneyPipeBlock(Properties p) { super(p); }
    @Override protected MapCodec<? extends Block> codec() { return CODEC; }
    @Override protected VoxelShape getShape(BlockState s, BlockGetter l, BlockPos p, CollisionContext c) { return SHAPE; }
}
