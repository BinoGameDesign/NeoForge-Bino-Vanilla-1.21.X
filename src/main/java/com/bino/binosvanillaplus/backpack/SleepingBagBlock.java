package com.bino.binosvanillaplus.backpack;

import com.mojang.serialization.MapCodec;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.network.chat.Component;
import net.minecraft.world.InteractionResult;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.DyeColor;
import net.minecraft.world.level.BlockGetter;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.BedBlock;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.RenderShape;
import net.minecraft.world.level.block.entity.BlockEntity;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.phys.BlockHitResult;
import net.minecraft.world.phys.shapes.CollisionContext;
import net.minecraft.world.phys.shapes.VoxelShape;

// Saco de dormir (vem preso na mochila). E' uma "cama" de 2 blocos baixinha para o jogo deixar dormir nela, mas:
//  - nao muda o ponto de renascer (BackpackEvents cancela);
//  - nao explode no Nether/End: so avisa que nao da para dormir ali;
//  - some sozinho quando o jogador levanta (volta para a mochila) e nunca dropa nada.
public class SleepingBagBlock extends BedBlock {
    public static final MapCodec<BedBlock> CODEC = simpleCodec(p -> new SleepingBagBlock(p));
    private static final VoxelShape SHAPE = Block.box(0, 0, 0, 16, 3, 16);

    public SleepingBagBlock(Properties p) { super(DyeColor.BROWN, p); }

    @Override public MapCodec<BedBlock> codec() { return CODEC; }
    @Override protected RenderShape getRenderShape(BlockState s) { return RenderShape.MODEL; }
    @Override public BlockEntity newBlockEntity(BlockPos pos, BlockState state) { return null; }

    @Override
    protected VoxelShape getShape(BlockState s, BlockGetter level, BlockPos pos, CollisionContext ctx) { return SHAPE; }

    @Override
    protected InteractionResult useWithoutItem(BlockState state, Level level, BlockPos pos, Player p, BlockHitResult hit) {
        if (!BedBlock.canSetSpawn(level)) {
            if (!level.isClientSide) p.displayClientMessage(Component.translatable("block.binosvanillaplus.sleeping_bag.cant"), true);
            return InteractionResult.SUCCESS;
        }
        return super.useWithoutItem(state, level, pos, p, hit);
    }

    /** o pe e a cabeca a partir de onde a pessoa esta olhando */
    public static BlockPos headFrom(BlockPos foot, Direction facing) { return foot.relative(facing); }
}
