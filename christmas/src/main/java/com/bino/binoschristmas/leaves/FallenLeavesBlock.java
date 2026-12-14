package com.bino.binoschristmas.leaves;

import com.mojang.serialization.MapCodec;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.util.RandomSource;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.item.context.BlockPlaceContext;
import net.minecraft.world.level.BlockGetter;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.LevelAccessor;
import net.minecraft.world.level.LevelReader;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.HorizontalDirectionalBlock;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.block.state.StateDefinition;
import net.minecraft.world.level.block.state.properties.EnumProperty;
import net.minecraft.world.level.block.state.properties.IntegerProperty;
import net.minecraft.world.phys.shapes.CollisionContext;
import net.minecraft.world.phys.shapes.VoxelShape;

// (14/12, pedido do Bino) Folhas caidas no chao embaixo das arvores. 1 a 4 camadas (AMOUNT), cor pela arvore (KIND).
// Aparecem sozinhas e somem sozinhas num ciclo (FallingLeaves). Sem colisao; andar por cima levanta folhinhas;
// na chuva/tempestade o vento arranca algumas. Nao dropa nada.
public class FallenLeavesBlock extends HorizontalDirectionalBlock {
    public static final MapCodec<FallenLeavesBlock> CODEC = simpleCodec(FallenLeavesBlock::new);
    public static final IntegerProperty AMOUNT = IntegerProperty.create("amount", 1, 4);
    public static final EnumProperty<LeafKind> KIND = EnumProperty.create("kind", LeafKind.class);
    private static final VoxelShape SHAPE = box(0, 0, 0, 16, 1, 16);

    public FallenLeavesBlock(Properties p) {
        super(p);
        registerDefaultState(stateDefinition.any().setValue(FACING, Direction.NORTH).setValue(AMOUNT, 1).setValue(KIND, LeafKind.OAK));
    }

    @Override protected MapCodec<? extends HorizontalDirectionalBlock> codec() { return CODEC; }
    @Override protected void createBlockStateDefinition(StateDefinition.Builder<Block, BlockState> b) { b.add(FACING, AMOUNT, KIND); }
    @Override protected VoxelShape getShape(BlockState s, BlockGetter l, BlockPos p, CollisionContext c) { return SHAPE; }
    @Override protected boolean canBeReplaced(BlockState s, BlockPlaceContext c) { return true; }
    @Override protected boolean isRandomlyTicking(BlockState s) { return true; }

    @Override
    protected boolean canSurvive(BlockState s, LevelReader level, BlockPos pos) {
        BlockPos below = pos.below();
        return level.getBlockState(below).isFaceSturdy(level, below, Direction.UP);
    }

    @Override
    protected BlockState updateShape(BlockState s, Direction d, BlockState other, LevelAccessor level, BlockPos pos, BlockPos otherPos) {
        return d == Direction.DOWN && !canSurvive(s, level, pos) ? net.minecraft.world.level.block.Blocks.AIR.defaultBlockState() : s;
    }

    // ciclo: na fase de sumir, cada camada vai embora aos poucos
    @Override
    protected void randomTick(BlockState s, ServerLevel level, BlockPos pos, RandomSource r) {
        if (!FallingLeaves.decaying(level) || r.nextFloat() > 0.25f) return;
        int a = s.getValue(AMOUNT);
        if (a <= 1) level.removeBlock(pos, false);
        else level.setBlock(pos, s.setValue(AMOUNT, a - 1), 2);
    }

    // passos: quem anda por cima levanta folhinhas (so o desenho, no cliente)
    @Override
    protected void entityInside(BlockState s, Level level, BlockPos pos, Entity e) {
        if (level.isClientSide) FallingLeaves.Client.kick(s, level, pos, e);
    }

    // vento de chuva/tempestade arranca folhinhas do chao
    @Override
    public void animateTick(BlockState s, Level level, BlockPos pos, RandomSource r) {
        if (level.isRaining() && level.canSeeSky(pos)) FallingLeaves.Client.gust(s, level, pos, r);
    }
}
