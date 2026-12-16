package com.bino.binoschristmas.icicle;

import com.bino.binoschristmas.BinosChristmas;
import com.bino.binoschristmas.ChristmasRegistry;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.level.biome.Biome;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.levelgen.Heightmap;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.fml.common.EventBusSubscriber;
import net.neoforged.neoforge.event.tick.LevelTickEvent;

// (16/12) Pingentes crescem nas nevascas (neve + trovoada), embaixo de beiradas: o bloco mais alto da coluna (telhado,
// pedra que avanca) com ar embaixo e ar livre do lado (a beirada). De vez em quando nasce um pequeno ou um cresce.
// Leve: 20 colunas por segundo perto de cada jogador, so durante nevasca.
@EventBusSubscriber(modid = BinosChristmas.MOD_ID)
public final class IcicleGrowth {
    private IcicleGrowth() {}

    public static final int TRIES = 20, RADIUS = 40;

    @SubscribeEvent
    public static void tick(LevelTickEvent.Post e) {
        if (!(e.getLevel() instanceof ServerLevel level) || level.getGameTime() % 20 != 0 || !level.isRaining() || !level.isThundering()) return;
        var r = level.random;
        BlockState icicle = ChristmasRegistry.ICICLE.get().defaultBlockState();
        for (ServerPlayer pl : level.players()) {
            for (int i = 0; i < TRIES; i++) {
                int x = pl.getBlockX() + r.nextInt(RADIUS * 2 + 1) - RADIUS, z = pl.getBlockZ() + r.nextInt(RADIUS * 2 + 1) - RADIUS;
                if (!level.isLoaded(new BlockPos(x, 0, z))) continue;
                BlockPos roof = level.getHeightmapPos(Heightmap.Types.MOTION_BLOCKING_NO_LEAVES, new BlockPos(x, 0, z)).below();
                // desce pela neve em cima do telhado
                for (int k = 0; k < 2 && !level.getBlockState(roof).isFaceSturdy(level, roof, Direction.DOWN); k++) roof = roof.below();
                if (!level.getBlockState(roof).isFaceSturdy(level, roof, Direction.DOWN)) continue;
                if (level.getBiome(roof.above()).value().getPrecipitationAt(roof.above()) != Biome.Precipitation.SNOW) continue;
                BlockPos at = roof.below();
                BlockState here = level.getBlockState(at);
                if (here.is(icicle.getBlock())) {   // cresce
                    int sz = here.getValue(IcicleBlock.SIZE);
                    if (sz < 2 && r.nextFloat() < 0.35f && level.getBlockState(at.below()).isAir()) level.setBlockAndUpdate(at, here.setValue(IcicleBlock.SIZE, sz + 1));
                    continue;
                }
                if (!here.isAir() || !level.getBlockState(at.below()).isAir()) continue;
                boolean eave = false;   // beirada: do lado tem ar que ve o ceu
                for (Direction d : Direction.Plane.HORIZONTAL) if (level.getBlockState(at.relative(d)).isAir() && level.canSeeSky(at.relative(d))) { eave = true; break; }
                if (!eave || r.nextFloat() > 0.4f) continue;
                level.setBlockAndUpdate(at, icicle);
            }
        }
    }
}
