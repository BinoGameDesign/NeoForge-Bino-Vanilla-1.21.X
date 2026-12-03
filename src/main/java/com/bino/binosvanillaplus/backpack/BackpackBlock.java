package com.bino.binosvanillaplus.backpack;

import com.bino.binosvanillaplus.inventory.BackSlot;
import com.bino.binosvanillaplus.inventory.ExtraSlots;
import com.mojang.serialization.MapCodec;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.network.chat.Component;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.sounds.SoundSource;
import net.minecraft.world.Containers;
import net.minecraft.world.InteractionResult;
import net.minecraft.world.SimpleMenuProvider;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.context.BlockPlaceContext;
import net.minecraft.world.level.BlockGetter;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.LevelReader;
import net.minecraft.world.level.block.BaseEntityBlock;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.HorizontalDirectionalBlock;
import net.minecraft.world.level.block.RenderShape;
import net.minecraft.world.level.block.entity.BlockEntity;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.block.state.StateDefinition;
import net.minecraft.world.phys.BlockHitResult;
import net.minecraft.world.phys.shapes.CollisionContext;
import net.minecraft.world.phys.shapes.VoxelShape;

// Mochila colocada no chao: botao direito abre; agachado + botao direito (mao vazia) pega de volta (veste se as costas
// estiverem livres); quebrar solta a mochila inteira (com os itens dentro).
public class BackpackBlock extends BaseEntityBlock {
    public static final MapCodec<BackpackBlock> CODEC = simpleCodec(BackpackBlock::new);
    private static final VoxelShape SHAPE = Block.box(2, 0, 3, 14, 16, 13);   // (03/12) modelo novo do Bino
    private static final VoxelShape SHAPE_X = Block.box(3, 0, 2, 13, 16, 14);

    public BackpackBlock(Properties p) {
        super(p);
        registerDefaultState(stateDefinition.any().setValue(HorizontalDirectionalBlock.FACING, Direction.NORTH));
    }

    @Override protected MapCodec<? extends BaseEntityBlock> codec() { return CODEC; }
    @Override protected RenderShape getRenderShape(BlockState s) { return RenderShape.MODEL; }

    @Override
    protected void createBlockStateDefinition(StateDefinition.Builder<Block, BlockState> b) { b.add(HorizontalDirectionalBlock.FACING); }

    @Override
    public BlockState getStateForPlacement(BlockPlaceContext ctx) {
        return defaultBlockState().setValue(HorizontalDirectionalBlock.FACING, ctx.getHorizontalDirection().getOpposite());
    }

    @Override
    protected VoxelShape getShape(BlockState s, BlockGetter level, BlockPos pos, CollisionContext ctx) {
        return s.getValue(HorizontalDirectionalBlock.FACING).getAxis() == Direction.Axis.X ? SHAPE_X : SHAPE;
    }

    @Override
    protected boolean canSurvive(BlockState s, LevelReader level, BlockPos pos) {
        return level.getBlockState(pos.below()).isFaceSturdy(level, pos.below(), Direction.UP);
    }

    @Override
    public BlockEntity newBlockEntity(BlockPos pos, BlockState state) { return new BackpackBlockEntity(pos, state); }

    @Override
    protected InteractionResult useWithoutItem(BlockState state, Level level, BlockPos pos, Player p, BlockHitResult hit) {
        if (!(level.getBlockEntity(pos) instanceof BackpackBlockEntity be)) return InteractionResult.PASS;
        if (level.isClientSide) return InteractionResult.SUCCESS;
        if (p.isShiftKeyDown()) {   // pegar de volta
            ItemStack s = be.pack().copy();
            be.setPack(ItemStack.EMPTY);
            level.removeBlock(pos, false);
            ExtraSlots slots = BackSlot.slots(p);
            if (slots.getStackInSlot(ExtraSlots.BACK).isEmpty()) slots.setStackInSlot(ExtraSlots.BACK, s);
            else if (!p.getInventory().add(s)) p.drop(s, false);
            level.playSound(null, pos, SoundEvents.ARMOR_EQUIP_LEATHER.value(), SoundSource.BLOCKS, 1f, 1f);
            return InteractionResult.CONSUME;
        }
        if (p instanceof ServerPlayer sp) {
            BackpackContainer c = new BackpackContainer(be::pack,
                    pl -> !be.isRemoved() && pl.distanceToSqr(pos.getX() + 0.5, pos.getY() + 0.5, pos.getZ() + 0.5) < 64,
                    be::setChanged);
            sp.openMenu(new SimpleMenuProvider((id, inv, pl) -> new BackpackMenu(id, inv, c), be.pack().getHoverName()));
            level.playSound(null, pos, SoundEvents.BUNDLE_DROP_CONTENTS, SoundSource.BLOCKS, 0.6f, 1.2f);
        }
        return InteractionResult.CONSUME;
    }

    @Override
    protected void onRemove(BlockState state, Level level, BlockPos pos, BlockState newState, boolean moved) {
        if (!state.is(newState.getBlock()) && level.getBlockEntity(pos) instanceof BackpackBlockEntity be && !be.pack().isEmpty()) {
            Containers.dropItemStack(level, pos.getX() + 0.5, pos.getY() + 0.3, pos.getZ() + 0.5, be.pack().copy());
            be.setPack(ItemStack.EMPTY);
        }
        super.onRemove(state, level, pos, newState, moved);
    }

    @Override
    public ItemStack getCloneItemStack(LevelReader level, BlockPos pos, BlockState state) {
        return level.getBlockEntity(pos) instanceof BackpackBlockEntity be && !be.pack().isEmpty() ? be.pack().copy() : super.getCloneItemStack(level, pos, state);
    }
}
