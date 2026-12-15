package com.bino.binoschristmas.chimney;

import com.bino.binoschristmas.ChristmasRegistry;
import com.mojang.serialization.MapCodec;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.core.particles.ParticleTypes;
import net.minecraft.network.chat.Component;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.sounds.SoundSource;
import net.minecraft.tags.ItemTags;
import net.minecraft.util.RandomSource;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.InteractionResult;
import net.minecraft.world.ItemInteractionResult;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.context.BlockPlaceContext;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.BaseEntityBlock;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.HorizontalDirectionalBlock;
import net.minecraft.world.level.block.RenderShape;
import net.minecraft.world.level.block.entity.BlockEntity;
import net.minecraft.world.level.block.entity.BlockEntityTicker;
import net.minecraft.world.level.block.entity.BlockEntityType;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.block.state.StateDefinition;
import net.minecraft.world.level.block.state.properties.BlockStateProperties;
import net.minecraft.world.level.block.state.properties.BooleanProperty;
import net.minecraft.world.level.block.state.properties.DirectionProperty;
import net.minecraft.world.phys.BlockHitResult;
import org.jetbrains.annotations.Nullable;

// Lareira (entrada da chamine): queima tabuas, esquenta em volta e e por onde os presentes saem.
public class FireplaceBlock extends BaseEntityBlock {
    public static final MapCodec<FireplaceBlock> CODEC = simpleCodec(FireplaceBlock::new);
    public static final DirectionProperty FACING = HorizontalDirectionalBlock.FACING;
    public static final BooleanProperty LIT = BlockStateProperties.LIT;

    public FireplaceBlock(Properties p) {
        super(p);
        registerDefaultState(stateDefinition.any().setValue(FACING, Direction.NORTH).setValue(LIT, false));
    }

    @Override protected MapCodec<? extends BaseEntityBlock> codec() { return CODEC; }
    @Override protected void createBlockStateDefinition(StateDefinition.Builder<Block, BlockState> b) { b.add(FACING, LIT); }
    @Override public BlockState getStateForPlacement(BlockPlaceContext c) { return defaultBlockState().setValue(FACING, c.getHorizontalDirection().getOpposite()); }
    @Override protected RenderShape getRenderShape(BlockState s) { return RenderShape.MODEL; }
    @Nullable @Override public BlockEntity newBlockEntity(BlockPos pos, BlockState s) { return new FireplaceBlockEntity(pos, s); }

    @Nullable @Override
    public <T extends BlockEntity> BlockEntityTicker<T> getTicker(Level level, BlockState s, BlockEntityType<T> type) {
        return level.isClientSide ? null : createTickerHelper(type, ChristmasRegistry.FIREPLACE_BE.get(), FireplaceBlockEntity::serverTick);
    }

    // tabua na mao: poe lenha (agachado: a pilha toda)
    @Override
    protected ItemInteractionResult useItemOn(ItemStack stack, BlockState s, Level level, BlockPos pos, Player player, InteractionHand hand, BlockHitResult hit) {
        if (!stack.is(ItemTags.PLANKS)) return ItemInteractionResult.PASS_TO_DEFAULT_BLOCK_INTERACTION;
        if (!(level.getBlockEntity(pos) instanceof FireplaceBlockEntity fire)) return ItemInteractionResult.FAIL;
        int n = fire.addFuel(player.isShiftKeyDown() ? stack.getCount() : 1);
        if (n <= 0) return ItemInteractionResult.FAIL;
        if (!level.isClientSide) {
            if (!player.getAbilities().instabuild) stack.shrink(n);
            level.playSound(null, pos, SoundEvents.WOOD_PLACE, SoundSource.BLOCKS, 0.8f, 0.9f);
            player.displayClientMessage(Component.translatable("block.binoschristmas.fireplace.fuel", fire.fuelMinutes()), true);
        }
        return ItemInteractionResult.sidedSuccess(level.isClientSide);
    }

    // (15/12) jogador quebrou a lareira: desmonta a chamine e devolve os tijolos (a lareira vem pelo drop normal)
    @Override
    public BlockState playerWillDestroy(Level level, BlockPos pos, BlockState s, Player player) {
        ChimneyBuild.collapse(level, pos, player);
        return super.playerWillDestroy(level, pos, s, player);
    }

    // (15/12) colocou a lareira: o jogador que colocou ve o projeto da chamine (cliente)
    @Override
    public void setPlacedBy(Level level, BlockPos pos, BlockState s, @Nullable net.minecraft.world.entity.LivingEntity who, ItemStack stack) {
        super.setPlacedBy(level, pos, s, who, stack);
        if (level.isClientSide && who instanceof Player) com.bino.binoschristmas.client.chimney.ChimneyPlanner.start(pos);
    }

    // mao vazia: mostra quanto tempo de lenha ainda tem; agachado e sem chamine: abre o projeto da chamine de novo
    @Override
    protected InteractionResult useWithoutItem(BlockState s, Level level, BlockPos pos, Player player, BlockHitResult hit) {
        if (player.isShiftKeyDown() && !ChimneyBuild.hasChimney(level, pos)) {
            if (level.isClientSide) com.bino.binoschristmas.client.chimney.ChimneyPlanner.start(pos);
            return InteractionResult.sidedSuccess(level.isClientSide);
        }
        if (!level.isClientSide && level.getBlockEntity(pos) instanceof FireplaceBlockEntity fire)
            player.displayClientMessage(fire.fuelMinutes() > 0 ? Component.translatable("block.binoschristmas.fireplace.fuel", fire.fuelMinutes())
                    : Component.translatable("block.binoschristmas.fireplace.empty"), true);
        return InteractionResult.sidedSuccess(level.isClientSide);
    }

    @Override
    protected void onRemove(BlockState s, Level level, BlockPos pos, BlockState now, boolean moved) {
        if (!s.is(now.getBlock()) && level.getBlockEntity(pos) instanceof FireplaceBlockEntity fire) fire.dropQueued();
        if (!s.is(now.getBlock()) && !level.isClientSide && !ChimneyBuild.collapsing()) ChimneyBuild.demolish(level, pos);   // explosao etc.: a chamine vai junto
        super.onRemove(s, level, pos, now, moved);
    }

    // fogo crepitando e fumacinha na boca
    @Override
    public void animateTick(BlockState s, Level level, BlockPos pos, RandomSource r) {
        if (!s.getValue(LIT)) return;
        Direction f = s.getValue(FACING);
        double x = pos.getX() + 0.5 - f.getStepX() * 0.1, z = pos.getZ() + 0.5 - f.getStepZ() * 0.1;
        // (14/12) estalo da madeira: som + punhado de faiscas pulando para fora da boca
        if (r.nextInt(10) == 0) {
            level.playLocalSound(x, pos.getY() + 0.3, z, SoundEvents.CAMPFIRE_CRACKLE, SoundSource.BLOCKS, 0.6f + r.nextFloat(), r.nextFloat() * 0.7f + 0.6f, false);
            int n = 3 + r.nextInt(5);
            for (int i = 0; i < n; i++) {
                double out = 0.06 + r.nextDouble() * 0.08, sideV = (r.nextDouble() - 0.5) * 0.08;
                level.addParticle(com.bino.binoschristmas.ChristmasRegistry.FIREPLACE_SPARK.get(),
                        x + (r.nextDouble() - 0.5) * 0.3, pos.getY() + 0.3 + r.nextDouble() * 0.15, z + (r.nextDouble() - 0.5) * 0.3,
                        f.getStepX() * out + f.getStepZ() * sideV, 0.08 + r.nextDouble() * 0.1, f.getStepZ() * out + f.getStepX() * sideV);
            }
        }
        // faisca solta de vez em quando
        if (r.nextInt(4) == 0)
            level.addParticle(com.bino.binoschristmas.ChristmasRegistry.FIREPLACE_SPARK.get(), x + (r.nextDouble() - 0.5) * 0.3, pos.getY() + 0.35, z + (r.nextDouble() - 0.5) * 0.3,
                    f.getStepX() * 0.03, 0.06 + r.nextDouble() * 0.05, f.getStepZ() * 0.03);
        // foguinho (particula propria, o Bino edita as texturas)
        for (int i = 0; i < 2; i++)
            level.addParticle(com.bino.binoschristmas.ChristmasRegistry.FIREPLACE_FLAME.get(), x + (r.nextDouble() - 0.5) * 0.45, pos.getY() + 0.25 + r.nextDouble() * 0.2, z + (r.nextDouble() - 0.5) * 0.3, 0, 0.01, 0);
        if (r.nextInt(3) == 0) level.addParticle(ParticleTypes.SMOKE, x, pos.getY() + 0.6, z, 0, 0.02, 0);
    }
}
