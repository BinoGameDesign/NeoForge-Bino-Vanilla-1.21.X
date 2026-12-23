package com.bino.binoschristmas.ice;

import com.bino.binoschristmas.ChristmasRegistry;
import net.minecraft.core.BlockPos;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.sounds.SoundSource;
import net.minecraft.util.RandomSource;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.LightLayer;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.IceBlock;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.block.state.StateDefinition;
import net.minecraft.world.level.block.state.properties.IntegerProperty;
import net.minecraft.world.phys.AABB;

// Agua congelando em 4 estados (16/12, pedido do Bino), cada um de uma cor:
//  0 gelo fino   (escuro, da para ver a agua): quebra na hora se alguem subir;
//  1 gelo novo   (azul claro): quem ficar em cima muito tempo (~5 s) faz rachar e quebrar;
//  2 gelo firme  (quase branco): racha e quebra se 2 ou mais ficarem em cima (no bloco e em volta);
//  3 gelo do jogo (o que ja existe): aguenta tudo.
// Novo e firme racham antes (as rachaduras do jogo, de quebrar bloco) e se ninguem estiver em cima a rachadura fecha.
// Quebrou: vira agua. Frio faz subir de estado (SnowDrifts.freeze); calor/luz forte/lugar quente faz voltar.
public class StageIceBlock extends IceBlock {
    public static final IntegerProperty STRESS = IntegerProperty.create("stress", 0, 7);
    public final int stage;

    public StageIceBlock(Properties p, int stage) {
        super(p);
        this.stage = stage;
        registerDefaultState(stateDefinition.any().setValue(STRESS, 0));
    }

    @Override
    protected void createBlockStateDefinition(StateDefinition.Builder<Block, BlockState> b) { b.add(STRESS); }

    @Override
    public void stepOn(Level level, BlockPos pos, BlockState state, Entity e) {
        super.stepOn(level, pos, state, e);
        if (level.isClientSide() || !(e instanceof LivingEntity) || e.isSpectator()) return;
        if (stage == 0) {
            breakIce(level, pos, state);
            if (e instanceof net.minecraft.server.level.ServerPlayer sp) com.bino.binoschristmas.missions.Missions.award(sp, com.bino.binoschristmas.missions.Secrets.THIN_ICE);   // missao secreta
            return;
        }
        if (!level.getBlockTicks().hasScheduledTick(pos, this)) level.scheduleTick(pos, this, period());
    }

    int period() { return stage == 1 ? 12 : 8; }   // 8 rachaduras: novo ~5 s, firme ~3 s

    @Override
    protected void tick(BlockState state, ServerLevel level, BlockPos pos, RandomSource random) {
        int on = load(level, pos);
        boolean heavy = stage == 1 ? on >= 1 : on >= 2;
        int s = state.getValue(STRESS) + (heavy ? 1 : -1);
        if (s > 7) { breakIce(level, pos, state); return; }
        s = Math.max(0, s);
        if (s != state.getValue(STRESS)) level.setBlock(pos, state.setValue(STRESS, s), Block.UPDATE_CLIENTS);
        level.destroyBlockProgress(crackId(pos), pos, s == 0 ? -1 : s + 1);
        if (heavy) level.playSound(null, pos, SoundEvents.GLASS_HIT, SoundSource.BLOCKS, 0.5f + s * 0.07f, 0.6f + random.nextFloat() * 0.2f);
        if (s > 0 || on > 0) level.scheduleTick(pos, this, period());
    }

    // quem esta em pe em cima (gelo firme: conta tambem os blocos em volta)
    int load(Level level, BlockPos pos) {
        int r = stage == 2 ? 1 : 0;
        AABB box = new AABB(pos.getX() - r, pos.getY() + 0.9, pos.getZ() - r, pos.getX() + 1 + r, pos.getY() + 1.4, pos.getZ() + 1 + r);
        return level.getEntitiesOfClass(LivingEntity.class, box, le -> le.isAlive() && !le.isSpectator() && le.onGround()).size();
    }

    static int crackId(BlockPos p) { return 0x1CE00000 ^ (int) p.asLong(); }

    public static void breakIce(Level level, BlockPos pos, BlockState state) {
        level.destroyBlockProgress(crackId(pos), pos, -1);
        level.levelEvent(2001, pos, Block.getId(state));   // som e pedacos de gelo quebrando
        level.setBlockAndUpdate(pos, Blocks.WATER.defaultBlockState());
    }

    // calor: volta um estado (firme -> novo -> fino -> agua)
    @Override
    protected void randomTick(BlockState state, ServerLevel level, BlockPos pos, RandomSource random) {
        boolean warm = level.getBrightness(LightLayer.BLOCK, pos) > 11 - state.getLightBlock(level, pos)
                || com.bino.binoschristmas.coat.SnowCoat.heat(level, pos) > 0
                || !level.getBiome(pos).value().coldEnoughToSnow(pos) && !com.bino.binoschristmas.winter.ColdSnap.active();
        if (!warm) return;
        if (stage == 0) { melt(state, level, pos); return; }
        level.setBlockAndUpdate(pos, block(stage - 1).defaultBlockState());
    }

    public static Block block(int stage) {
        return switch (stage) {
            case 0 -> ChristmasRegistry.THIN_ICE.get();
            case 1 -> ChristmasRegistry.FRESH_ICE.get();
            case 2 -> ChristmasRegistry.FIRM_ICE.get();
            default -> Blocks.ICE;
        };
    }

    /** proximo estado congelando (gelo firme -> gelo do jogo) */
    public BlockState next() { return block(stage + 1).defaultBlockState(); }

}
