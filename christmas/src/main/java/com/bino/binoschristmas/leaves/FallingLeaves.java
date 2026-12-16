package com.bino.binoschristmas.leaves;

import com.bino.binoschristmas.BinosChristmas;
import com.bino.binoschristmas.ChristmasRegistry;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.util.RandomSource;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.levelgen.Heightmap;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.fml.common.EventBusSubscriber;
import net.neoforged.neoforge.event.tick.LevelTickEvent;

// (14/12, pedido do Bino) Folhas caindo e acumulando embaixo das arvores, em ciclo:
//   dias 1 a 3 de cada 5 (do jogo): as folhas vao se juntando no chao embaixo das copas (ate 4 camadas);
//   dias 4 e 5: vao sumindo aos poucos (FallenLeavesBlock.randomTick). E repete.
// No servidor: a cada segundo, perto de cada jogador, sorteia algumas colunas; se o topo da coluna e folha e o chao
// embaixo e firme, poe (ou engrossa) uma camada de folhas caidas. As folhinhas caindo no ar sao so desenho (cliente).
@EventBusSubscriber(modid = BinosChristmas.MOD_ID)
public final class FallingLeaves {
    private FallingLeaves() {}

    static final int CYCLE_DAYS = 5, PILE_DAYS = 3;
    static final int RADIUS = 40, TRIES = 3;

    public static boolean decaying(Level level) {
        long day = level.getDayTime() / 24000L;
        return Math.floorMod(day, CYCLE_DAYS) >= PILE_DAYS;
    }

    @SubscribeEvent
    public static void onTick(LevelTickEvent.Post e) {
        if (!(e.getLevel() instanceof ServerLevel level) || level.getGameTime() % 20 != 0 || decaying(level)) return;
        RandomSource r = level.random;
        for (ServerPlayer p : level.players()) {
            for (int i = 0; i < TRIES; i++) {
                int x = p.getBlockX() + r.nextInt(RADIUS * 2 + 1) - RADIUS, z = p.getBlockZ() + r.nextInt(RADIUS * 2 + 1) - RADIUS;
                if (!level.hasChunkAt(new BlockPos(x, 0, z))) continue;
                int top = level.getHeight(Heightmap.Types.MOTION_BLOCKING, x, z) - 1;
                int ground = level.getHeight(Heightmap.Types.MOTION_BLOCKING_NO_LEAVES, x, z);
                if (ground >= top) continue;
                LeafKind kind = LeafKind.of(level.getBlockState(new BlockPos(x, top, z)).getBlock());
                if (kind == null) continue;
                pile(level, new BlockPos(x, ground, z), kind, r);
            }
        }
    }

    static void pile(ServerLevel level, BlockPos pos, LeafKind kind, RandomSource r) {
        Block fallen = ChristmasRegistry.FALLEN_LEAVES.get();
        BlockState here = level.getBlockState(pos);
        // a camada de neve pode contar como "chao" para o mapa de alturas: entao as folhas vao no lugar dela
        if (here.isAir() && (level.getBlockState(pos.below()).is(net.minecraft.world.level.block.Blocks.SNOW) || level.getBlockState(pos.below()).is(fallen))) {
            pos = pos.below();
            here = level.getBlockState(pos);
        }
        if (here.is(fallen)) {
            int a = here.getValue(FallenLeavesBlock.AMOUNT);
            if (a < 4) level.setBlock(pos, here.setValue(FallenLeavesBlock.AMOUNT, a + 1), 2);
            return;
        }
        int snow = 0;
        if (here.is(net.minecraft.world.level.block.Blocks.SNOW)) {   // (16/12) cai por cima da neve: a neve fica embaixo das folhas
            snow = here.getValue(net.minecraft.world.level.block.SnowLayerBlock.LAYERS);
            if (snow >= 8) return;
        } else if (!here.isAir() || !level.getFluidState(pos).isEmpty()) return;
        BlockState st = fallen.defaultBlockState().setValue(FallenLeavesBlock.KIND, kind).setValue(FallenLeavesBlock.SNOW, snow)
                .setValue(FallenLeavesBlock.FACING, Direction.Plane.HORIZONTAL.getRandomDirection(r));
        if (st.canSurvive(level, pos)) level.setBlock(pos, st, 2);
    }

    // so cliente (chamado de dentro do bloco quando level.isClientSide)
    public static final class Client {
        private Client() {}
        public static void kick(BlockState s, Level level, BlockPos pos, Entity e) {
            com.bino.binoschristmas.client.leaves.LeafParticles.kick(s, level, pos, e);
        }
        public static void gust(BlockState s, Level level, BlockPos pos, RandomSource r) {
            com.bino.binoschristmas.client.leaves.LeafParticles.gust(s, level, pos, r);
        }
    }
}
