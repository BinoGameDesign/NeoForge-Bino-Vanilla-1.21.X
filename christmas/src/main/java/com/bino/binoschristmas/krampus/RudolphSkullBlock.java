package com.bino.binoschristmas.krampus;

import com.bino.binoschristmas.ChristmasRegistry;
import com.mojang.serialization.MapCodec;
import net.minecraft.core.BlockPos;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.entity.EquipmentSlot;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.item.Equipable;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.context.BlockPlaceContext;
import net.minecraft.world.level.BlockGetter;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.BaseEntityBlock;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.Mirror;
import net.minecraft.world.level.block.RenderShape;
import net.minecraft.world.level.block.Rotation;
import net.minecraft.world.level.block.entity.BlockEntity;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.block.state.StateDefinition;
import net.minecraft.world.level.block.state.properties.BlockStateProperties;
import net.minecraft.world.level.block.state.properties.IntegerProperty;
import net.minecraft.world.level.block.state.properties.RotationSegment;
import net.minecraft.world.phys.shapes.CollisionContext;
import net.minecraft.world.phys.shapes.VoxelShape;

// Cranio do Rudolph: cai quando um creeper carregado mata o Rudolph (como as cabecas do jogo). Vai no chao, na cabeca ou em
// cima de 2 blocos de neve, onde chama o Krampus. O desenho vem do bbmodel/rudolph_skull_3d.bbmodel.
public class RudolphSkullBlock extends BaseEntityBlock implements Equipable {
    public static final MapCodec<RudolphSkullBlock> CODEC = simpleCodec(RudolphSkullBlock::new);
    public static final IntegerProperty ROTATION = BlockStateProperties.ROTATION_16;
    private static final VoxelShape SHAPE = box(4, 0, 3, 12, 8, 13);

    public RudolphSkullBlock(Properties p) { super(p); registerDefaultState(defaultBlockState().setValue(ROTATION, 0)); }

    @Override protected MapCodec<RudolphSkullBlock> codec() { return CODEC; }
    @Override protected void createBlockStateDefinition(StateDefinition.Builder<Block, BlockState> b) { b.add(ROTATION); }
    @Override public BlockState getStateForPlacement(BlockPlaceContext c) { return defaultBlockState().setValue(ROTATION, RotationSegment.convertToSegment(c.getRotation())); }
    @Override protected BlockState rotate(BlockState s, Rotation r) { return s.setValue(ROTATION, r.rotate(s.getValue(ROTATION), 16)); }
    @Override protected BlockState mirror(BlockState s, Mirror m) { return s.setValue(ROTATION, m.mirror(s.getValue(ROTATION), 16)); }
    @Override protected VoxelShape getShape(BlockState s, BlockGetter l, BlockPos p, CollisionContext c) { return SHAPE; }
    @Override protected RenderShape getRenderShape(BlockState s) { return RenderShape.ENTITYBLOCK_ANIMATED; }
    @Override public EquipmentSlot getEquipmentSlot() { return EquipmentSlot.HEAD; }
    @Override public BlockEntity newBlockEntity(BlockPos p, BlockState s) { return new Entity(p, s); }

    @Override
    public void setPlacedBy(Level level, BlockPos pos, BlockState s, LivingEntity by, ItemStack stack) {
        super.setPlacedBy(level, pos, s, by, stack);
        if (level instanceof ServerLevel sl) KrampusEvents.placed(sl, pos, by);
    }

    public static class Entity extends BlockEntity {   // sem dados: so existe para o desenho 3D
        public Entity(BlockPos p, BlockState s) { super(ChristmasRegistry.RUDOLPH_SKULL_BE.get(), p, s); }
    }
}
