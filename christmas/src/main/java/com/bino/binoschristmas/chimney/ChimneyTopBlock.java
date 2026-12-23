package com.bino.binoschristmas.chimney;

import com.bino.binoschristmas.ChristmasRegistry;
import com.mojang.serialization.MapCodec;
import net.minecraft.core.BlockPos;
import net.minecraft.core.particles.ParticleTypes;
import net.minecraft.network.chat.Component;
import net.minecraft.util.RandomSource;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.ItemInteractionResult;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.BlockGetter;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.BaseEntityBlock;
import net.minecraft.world.level.block.RenderShape;
import net.minecraft.world.level.block.entity.BlockEntity;
import net.minecraft.world.level.block.entity.BlockEntityTicker;
import net.minecraft.world.level.block.entity.BlockEntityType;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.phys.BlockHitResult;
import net.minecraft.world.phys.shapes.CollisionContext;
import net.minecraft.world.phys.shapes.VoxelShape;
import org.jetbrains.annotations.Nullable;

// Topo da chamine (saida): solta a fumaca da lareira acesa e e por onde os presentes entram
public class ChimneyTopBlock extends BaseEntityBlock {
    public static final MapCodec<ChimneyTopBlock> CODEC = simpleCodec(ChimneyTopBlock::new);
    private static final VoxelShape SHAPE = box(2.5, 0, 2.5, 13.5, 15, 13.5);   // (14/12) topo mais fino
    public ChimneyTopBlock(Properties p) { super(p); }
    @Override protected MapCodec<? extends BaseEntityBlock> codec() { return CODEC; }
    @Override protected RenderShape getRenderShape(BlockState s) { return RenderShape.MODEL; }
    @Override protected VoxelShape getShape(BlockState s, BlockGetter l, BlockPos p, CollisionContext c) { return SHAPE; }
    @Nullable @Override public BlockEntity newBlockEntity(BlockPos pos, BlockState s) { return new ChimneyTopBlockEntity(pos, s); }

    @Nullable @Override
    public <T extends BlockEntity> BlockEntityTicker<T> getTicker(Level level, BlockState s, BlockEntityType<T> type) {
        return level.isClientSide ? null : createTickerHelper(type, ChristmasRegistry.CHIMNEY_TOP_BE.get(), ChimneyTopBlockEntity::serverTick);
    }

    // presente na mao: desce pela chamine
    @Override
    protected ItemInteractionResult useItemOn(ItemStack stack, BlockState s, Level level, BlockPos pos, Player player, InteractionHand hand, BlockHitResult hit) {
        if (!Chimney.isPresent(stack)) return ItemInteractionResult.PASS_TO_DEFAULT_BLOCK_INTERACTION;
        if (level.isClientSide) return ItemInteractionResult.SUCCESS;
        if (!Chimney.send(level, pos, stack)) {
            player.displayClientMessage(Component.translatable("block.binoschristmas.chimney_top.broken"), true);
            return ItemInteractionResult.FAIL;
        }
        if (player instanceof net.minecraft.server.level.ServerPlayer sp) com.bino.binoschristmas.missions.Missions.award(sp, com.bino.binoschristmas.missions.Missions.DELIVERY);   // missao
        if (!player.getAbilities().instabuild) stack.shrink(1);
        return ItemInteractionResult.CONSUME;
    }

    // fumaca saindo quando a lareira la embaixo esta acesa
    @Override
    public void animateTick(BlockState s, Level level, BlockPos pos, RandomSource r) {
        BlockPos fp = Chimney.fireplaceBelow(level, pos);
        if (fp == null || !level.getBlockState(fp).getValue(FireplaceBlock.LIT)) return;
        for (int i = 0; i < 2; i++)
            level.addAlwaysVisibleParticle(ParticleTypes.CAMPFIRE_COSY_SMOKE, true,
                    pos.getX() + 0.5 + (r.nextDouble() - 0.5) * 0.15, pos.getY() + 0.95, pos.getZ() + 0.5 + (r.nextDouble() - 0.5) * 0.15,
                    0, 0.06 + r.nextDouble() * 0.02, 0);
    }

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
