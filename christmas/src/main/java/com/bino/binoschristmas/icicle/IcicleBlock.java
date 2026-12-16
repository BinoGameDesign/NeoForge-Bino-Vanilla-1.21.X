package com.bino.binoschristmas.icicle;

import com.mojang.serialization.MapCodec;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.core.particles.BlockParticleOption;
import net.minecraft.core.particles.ParticleTypes;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.sounds.SoundSource;
import net.minecraft.util.RandomSource;
import net.minecraft.world.damagesource.DamageSource;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.item.FallingBlockEntity;
import net.minecraft.world.entity.projectile.Projectile;
import net.minecraft.world.level.BlockGetter;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.LevelAccessor;
import net.minecraft.world.level.LevelReader;
import net.minecraft.world.level.LightLayer;
import net.minecraft.world.level.biome.Biome;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.Fallable;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.block.state.StateDefinition;
import net.minecraft.world.level.block.state.properties.IntegerProperty;
import net.minecraft.world.phys.BlockHitResult;
import net.minecraft.world.phys.shapes.CollisionContext;
import net.minecraft.world.phys.shapes.VoxelShape;

// (16/12, pedido do Bino) Pingente de gelo (brinicula): cresce embaixo de beiradas nas nevascas (IcicleGrowth) e cai como
// a estalactite do jogo: sem apoio em cima, acertado por projetil ou derretendo (de dia, sem neve, ou com fogo perto).
// Caindo, machuca quem estiver embaixo (mais quanto maior a queda) e se quebra em pedacinhos de gelo. Nao dropa nada.
// Menor que a estalactite: 3 tamanhos (6, 10 e 14 px de altura, 8 px de largura). Textura: a da estalactite do jogo,
// transformada em gelo azulado e translucido no carregamento (FrostSprites -> binoschristmas:icicle/*).
public class IcicleBlock extends Block implements Fallable {
    public static final MapCodec<IcicleBlock> CODEC = simpleCodec(IcicleBlock::new);
    public static final IntegerProperty SIZE = IntegerProperty.create("size", 0, 2);
    private static final VoxelShape[] SHAPES = {box(5, 10, 5, 11, 16, 11), box(5, 6, 5, 11, 16, 11), box(4, 2, 4, 12, 16, 12)};

    public IcicleBlock(Properties p) {
        super(p);
        registerDefaultState(stateDefinition.any().setValue(SIZE, 0));
    }

    @Override protected MapCodec<? extends Block> codec() { return CODEC; }
    @Override protected void createBlockStateDefinition(StateDefinition.Builder<Block, BlockState> b) { b.add(SIZE); }
    @Override protected VoxelShape getShape(BlockState s, BlockGetter l, BlockPos p, CollisionContext c) { return SHAPES[s.getValue(SIZE)]; }

    @Override
    protected boolean canSurvive(BlockState s, LevelReader level, BlockPos pos) {
        return level.getBlockState(pos.above()).isFaceSturdy(level, pos.above(), Direction.DOWN);
    }

    @Override
    protected BlockState updateShape(BlockState s, Direction d, BlockState other, LevelAccessor level, BlockPos pos, BlockPos otherPos) {
        if (d == Direction.UP && !canSurvive(s, level, pos)) level.scheduleTick(pos, this, 2);
        return s;
    }

    @Override
    protected void tick(BlockState s, ServerLevel level, BlockPos pos, RandomSource r) {
        if (!canSurvive(s, level, pos)) fall(level, pos, s);
    }

    @Override
    protected void onProjectileHit(Level level, BlockState s, BlockHitResult hit, Projectile p) {
        if (!level.isClientSide && p.mayInteract(level, hit.getBlockPos())) fall((ServerLevel) level, hit.getBlockPos(), s);
    }

    // derrete: de dia sem neve caindo, ou com fogo/tocha perto. Pinga e, de vez em quando, despenca.
    @Override
    protected void randomTick(BlockState s, ServerLevel level, BlockPos pos, RandomSource r) {
        boolean snowing = level.isRaining() && level.getBiome(pos).value().getPrecipitationAt(pos) == Biome.Precipitation.SNOW;
        boolean warm = level.getBrightness(LightLayer.BLOCK, pos) > 11
                || level.getBiome(pos).value().getPrecipitationAt(pos) != Biome.Precipitation.SNOW;
        if (!warm && (snowing || !level.isDay())) return;
        level.sendParticles(ParticleTypes.DRIPPING_WATER, pos.getX() + 0.5, pos.getY() + 0.1, pos.getZ() + 0.5, 1, 0, 0, 0, 0);
        if (r.nextInt(warm ? 3 : 8) == 0) fall(level, pos, s);
    }

    public static void fall(ServerLevel level, BlockPos pos, BlockState s) {
        if (!level.getBlockState(pos.below()).canBeReplaced()) {   // nada de espaco embaixo: so quebra
            shatter(level, pos);
            level.removeBlock(pos, false);
            return;
        }
        FallingBlockEntity fb = FallingBlockEntity.fall(level, pos, s);
        fb.setHurtsEntities(1.0f + s.getValue(SIZE) * 0.5f, 6 + s.getValue(SIZE) * 2);
        fb.disableDrop();
        level.playSound(null, pos, SoundEvents.POINTED_DRIPSTONE_DRIP_WATER, SoundSource.BLOCKS, 0.8f, 1.6f);
    }

    static void shatter(Level level, BlockPos pos) {
        level.playSound(null, pos, SoundEvents.GLASS_BREAK, SoundSource.BLOCKS, 0.7f, 1.4f + level.random.nextFloat() * 0.3f);
        if (level instanceof ServerLevel sl)
            sl.sendParticles(new BlockParticleOption(ParticleTypes.BLOCK, Blocks.ICE.defaultBlockState()), pos.getX() + 0.5, pos.getY() + 0.3, pos.getZ() + 0.5,
                    14, 0.25, 0.15, 0.25, 0.1);
    }

    // caiu e nao deu para ficar (precisa de teto): quebra no chao
    @Override
    public void onBrokenAfterFall(Level level, BlockPos pos, FallingBlockEntity fb) { shatter(level, pos); }

    @Override
    public void onLand(Level level, BlockPos pos, BlockState s, BlockState replaced, FallingBlockEntity fb) {
        shatter(level, pos);
        level.removeBlock(pos, false);
    }

    @Override
    public DamageSource getFallDamageSource(Entity e) { return e.damageSources().fallingStalactite(e); }
}
