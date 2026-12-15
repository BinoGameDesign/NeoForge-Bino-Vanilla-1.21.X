package com.bino.binoschristmas.chimney;

import com.bino.binoschristmas.ChristmasRegistry;
import com.mojang.serialization.MapCodec;
import net.minecraft.core.BlockPos;
import net.minecraft.sounds.SoundSource;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.ItemInteractionResult;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.BlockItem;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.BlockGetter;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.BaseEntityBlock;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.EntityBlock;
import net.minecraft.world.level.block.RenderShape;
import net.minecraft.world.level.block.entity.BlockEntity;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.block.state.StateDefinition;
import net.minecraft.world.level.block.state.properties.BooleanProperty;
import net.minecraft.world.level.material.FluidState;
import net.minecraft.world.phys.BlockHitResult;
import net.minecraft.world.phys.shapes.CollisionContext;
import net.minecraft.world.phys.shapes.Shapes;
import net.minecraft.world.phys.shapes.VoxelShape;
import org.jetbrains.annotations.Nullable;

// Tubo da chamine: empilha da lareira ate o topo.
// (15/12) Pode ser "coberto": clique direito com um bloco inteiro (tijolo, madeira, pedra...) e o tubo passa por dentro
// dele, como cano atravessando o telhado. O bloco fica guardado no ChimneyPipeBlockEntity e o desenho (PipeCoverModel)
// mostra o bloco com um furo em cima e embaixo por onde o tubo passa. Quebrar tira so a cobertura (ela volta);
// quebrar o tubo descoberto desmonta a chamine inteira.
public class ChimneyPipeBlock extends BaseEntityBlock {
    public static final MapCodec<ChimneyPipeBlock> CODEC = simpleCodec(ChimneyPipeBlock::new);
    public static final BooleanProperty COVERED = BooleanProperty.create("covered");
    private static final VoxelShape SHAPE = box(4, 0, 4, 12, 16, 12);   // (14/12) tubo mais fino

    public ChimneyPipeBlock(Properties p) {
        super(p);
        registerDefaultState(stateDefinition.any().setValue(COVERED, false));
    }

    @Override protected MapCodec<? extends BaseEntityBlock> codec() { return CODEC; }
    @Override protected void createBlockStateDefinition(StateDefinition.Builder<Block, BlockState> b) { b.add(COVERED); }
    @Override protected RenderShape getRenderShape(BlockState s) { return RenderShape.MODEL; }
    @Nullable @Override public BlockEntity newBlockEntity(BlockPos pos, BlockState s) { return new ChimneyPipeBlockEntity(pos, s); }
    @Override protected VoxelShape getShape(BlockState s, BlockGetter l, BlockPos p, CollisionContext c) { return s.getValue(COVERED) ? Shapes.block() : SHAPE; }

    // bloco que serve de cobertura: inteiro, sem bloco-entidade, nao e parte da chamine
    public static boolean canCover(BlockState st, BlockGetter l, BlockPos p) {
        return !st.hasBlockEntity() && st.isCollisionShapeFullBlock(l, p) && st.getRenderShape() == RenderShape.MODEL
                && !(st.getBlock() instanceof ChimneyPipeBlock) && !(st.getBlock() instanceof FireplaceBlock) && !(st.getBlock() instanceof ChimneyTopBlock);
    }

    @Override
    protected ItemInteractionResult useItemOn(ItemStack stack, BlockState s, Level level, BlockPos pos, Player player, InteractionHand hand, BlockHitResult hit) {
        if (s.getValue(COVERED) || !(stack.getItem() instanceof BlockItem bi)) return ItemInteractionResult.PASS_TO_DEFAULT_BLOCK_INTERACTION;
        BlockState cover = bi.getBlock().defaultBlockState();
        if (!canCover(cover, level, pos)) return ItemInteractionResult.PASS_TO_DEFAULT_BLOCK_INTERACTION;
        if (!level.isClientSide) {
            level.setBlock(pos, s.setValue(COVERED, true), 3);
            if (level.getBlockEntity(pos) instanceof ChimneyPipeBlockEntity be2) be2.setCover(cover);
            if (!player.getAbilities().instabuild) stack.shrink(1);
            var snd = cover.getSoundType(level, pos, player);
            level.playSound(null, pos, snd.getPlaceSound(), SoundSource.BLOCKS, (snd.getVolume() + 1f) / 2f, snd.getPitch() * 0.8f);
        }
        return ItemInteractionResult.sidedSuccess(level.isClientSide);
    }

    // quebrar: com cobertura, so a cobertura sai (e volta); sem, a chamine inteira desmonta
    @Override
    public boolean onDestroyedByPlayer(BlockState s, Level level, BlockPos pos, Player player, boolean willHarvest, FluidState fluid) {
        if (s.getValue(COVERED)) {
            if (!level.isClientSide) {
                BlockState cover = level.getBlockEntity(pos) instanceof ChimneyPipeBlockEntity be ? be.cover() : null;
                if (cover != null) {
                    level.levelEvent(2001, pos, Block.getId(cover));   // pedacinhos e som do bloco quebrando
                    if (!player.getAbilities().instabuild) Block.popResource(level, pos, new ItemStack(cover.getBlock()));
                }
                level.setBlock(pos, s.setValue(COVERED, false), 3);
                if (level.getBlockEntity(pos) instanceof ChimneyPipeBlockEntity be) be.setCover(null);
            }
            return false;
        }
        return super.onDestroyedByPlayer(s, level, pos, player, willHarvest, fluid);
    }

    // (15/12) tubo e topo nao viram item: escolher o bloco (meio do mouse) da a lareira
    @Override
    public ItemStack getCloneItemStack(net.minecraft.world.level.LevelReader l, BlockPos p, BlockState s) {
        return new ItemStack(ChristmasRegistry.FIREPLACE_ITEM.get());
    }

    // (15/12) quebrar o tubo/topo desmonta a chamine inteira e devolve a lareira e os tijolos
    @Override
    public BlockState playerWillDestroy(Level level, BlockPos pos, BlockState s, Player player) {
        ChimneyBuild.collapse(level, pos, player);
        return super.playerWillDestroy(level, pos, s, player);
    }
}
