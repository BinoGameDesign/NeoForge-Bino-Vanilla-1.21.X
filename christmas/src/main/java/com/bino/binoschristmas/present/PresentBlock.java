package com.bino.binoschristmas.present;

import com.bino.binoschristmas.ChristmasRegistry;
import com.mojang.serialization.MapCodec;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.sounds.SoundSource;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.InteractionResult;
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
import net.minecraft.world.phys.shapes.Shapes;
import net.minecraft.world.phys.shapes.VoxelShape;
import org.jetbrains.annotations.Nullable;

// Presente no mundo.
//   vazio (caixa aberta): clique direito com um item poe 1 dele dentro e fecha o presente
//   mao vazia: gira o presente para o seu lado; clicando por cima, deita/levanta (horizontal/vertical)
//   agachado + mao vazia: abre (animacao, o item salta para fora)
// O desenho e todo do PresentRenderer (tamanho conforme o conteudo).
public class PresentBlock extends BaseEntityBlock {
    public static final MapCodec<PresentBlock> CODEC = simpleCodec(PresentBlock::new);

    public PresentBlock(Properties p) { super(p); }

    @Override protected MapCodec<? extends BaseEntityBlock> codec() { return CODEC; }
    @Override protected RenderShape getRenderShape(BlockState s) { return RenderShape.ENTITYBLOCK_ANIMATED; }

    @Nullable
    @Override
    public BlockEntity newBlockEntity(BlockPos pos, BlockState s) { return new PresentBlockEntity(pos, s); }

    @Nullable
    @Override
    public <T extends BlockEntity> BlockEntityTicker<T> getTicker(Level level, BlockState s, BlockEntityType<T> type) {
        return level.isClientSide ? null : createTickerHelper(type, ChristmasRegistry.PRESENT_BE.get(), PresentBlockEntity::serverTick);
    }

    // caixa do tamanho do presente (no maximo o bloco)
    @Override
    protected VoxelShape getShape(BlockState s, BlockGetter level, BlockPos pos, CollisionContext ctx) {
        if (!(level.getBlockEntity(pos) instanceof PresentBlockEntity be)) return Shapes.block();
        PresentSize z = be.size();
        double w = z.w, h = z.h, d = z.d;
        if (be.vertical()) { double t = h; h = d; d = t; }
        if ((be.yaw() & 1) == 1) { double t = w; w = d; d = t; }
        w = Math.min(16, w); d = Math.min(16, d); h = Math.min(16, h);
        return box(8 - w / 2, 0, 8 - d / 2, 8 + w / 2, h, 8 + d / 2);
    }

    @Override
    protected ItemInteractionResult useItemOn(ItemStack stack, BlockState s, Level level, BlockPos pos, Player player, InteractionHand hand, BlockHitResult hit) {
        if (!(level.getBlockEntity(pos) instanceof PresentBlockEntity be) || !be.contents.isEmpty() || be.opening()
                || stack.getItem() instanceof PresentItem) return ItemInteractionResult.PASS_TO_DEFAULT_BLOCK_INTERACTION;
        if (!level.isClientSide) {
            be.contents = stack.copyWithCount(1);
            if (!player.getAbilities().instabuild) stack.shrink(1);
            be.changed();
            level.playSound(null, pos, SoundEvents.BOOK_PAGE_TURN, SoundSource.BLOCKS, 1f, 1.3f);
            level.playSound(null, pos, SoundEvents.BUNDLE_INSERT, SoundSource.BLOCKS, 1f, 1f);
        }
        return ItemInteractionResult.sidedSuccess(level.isClientSide);
    }

    @Override
    protected InteractionResult useWithoutItem(BlockState s, Level level, BlockPos pos, Player player, BlockHitResult hit) {
        if (!(level.getBlockEntity(pos) instanceof PresentBlockEntity be) || be.opening()) return InteractionResult.PASS;
        if (level.isClientSide) return InteractionResult.SUCCESS;
        if (!player.isSecondaryUseActive() && !be.contents.isEmpty()) {   // (13/12) mao vazia: abrir; agachado: girar
            be.startOpening(player);
            return InteractionResult.CONSUME;
        }
        if (hit.getDirection() == Direction.UP) be.vertical = !be.vertical;            // agachado (ou caixa vazia), por cima: deita/levanta
        else be.yaw = player.getDirection().getOpposite().get2DDataValue();           // pelo lado: vira para o jogador
        be.changed();
        level.playSound(null, pos, SoundEvents.BOOK_PAGE_TURN, SoundSource.BLOCKS, 0.6f, 1.6f);
        return InteractionResult.CONSUME;
    }
}
