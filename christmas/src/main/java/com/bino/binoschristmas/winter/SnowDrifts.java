package com.bino.binoschristmas.winter;

import net.minecraft.core.BlockPos;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.util.Mth;
import net.minecraft.world.level.biome.Biome;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.SnowLayerBlock;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.levelgen.Heightmap;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.fml.common.EventBusSubscriber;
import net.neoforged.neoforge.event.tick.LevelTickEvent;

// Montinhos de neve de verdade (16/12, pedido do Bino): enquanto neva, a neve acumula em alturas diferentes conforme um
// "mapa de montinhos" do mundo (ruido em x,z), formando montes de 1 a 4 camadas com 3 a 6 blocos de largura.
// Encostado numa parede sobe uma camada a mais (neve empilha no vento). Usa as camadas de neve do proprio jogo:
// nada de desenho novo (a versao com superficie inclinada dava buracos e partes escuras e foi tirada).
//  - leve: a cada segundo, 16 colunas sorteadas perto de cada jogador; cada acerto sobe no maximo 1 camada.
//  - so ao ar livre, onde esta nevando (inclusive na onda de frio); nao mexe em neve que ja passou da altura do montinho.
@EventBusSubscriber(modid = WinterGate.MODID)
public final class SnowDrifts {
    private SnowDrifts() {}

    public static final int MAX_LAYERS = 4, TRIES = 16, RADIUS = 48;

    /** quantas camadas o montinho tem nesse ponto (1..4) */
    public static int target(ServerLevel level, BlockPos p) {
        float n = 0.7f * noise(p.getX() / 5f, p.getZ() / 5f, 5) + 0.3f * noise(p.getX() / 2f, p.getZ() / 2f, 9);
        int t = 1 + (int) Math.floor(Math.pow(Math.max(0f, n), 1.6) * 4.2f);
        for (var d : net.minecraft.core.Direction.Plane.HORIZONTAL)   // encostado em parede: um pouco mais
            if (level.getBlockState(p.relative(d)).isSolidRender(level, p.relative(d))) { t++; break; }
        return Mth.clamp(t, 1, MAX_LAYERS);
    }

    @SubscribeEvent
    public static void tick(LevelTickEvent.Post e) {
        if (!(e.getLevel() instanceof ServerLevel level) || !WinterGate.active() || level.getGameTime() % 20 != 0) return;
        var rnd = level.random;
        for (ServerPlayer pl : level.players()) {
            if (pl.isSpectator()) continue;
            freeze(level, pl, rnd);
            if (!level.isRaining()) continue;
            for (int i = 0; i < TRIES; i++) {
                int x = pl.getBlockX() + rnd.nextInt(RADIUS * 2 + 1) - RADIUS, z = pl.getBlockZ() + rnd.nextInt(RADIUS * 2 + 1) - RADIUS;
                if (!level.isLoaded(new BlockPos(x, 0, z))) continue;
                BlockPos top = level.getHeightmapPos(Heightmap.Types.MOTION_BLOCKING, new BlockPos(x, 0, z));
                BlockState s = level.getBlockState(top);
                BlockPos at = top;
                if (!s.is(Blocks.SNOW)) {   // o heightmap pode parar em cima da camada
                    at = top.below();
                    s = level.getBlockState(at);
                    if (!s.is(Blocks.SNOW)) continue;
                }
                if (!level.canSeeSky(at.above()) && !level.canSeeSky(at)) continue;
                if (level.getBiome(at).value().getPrecipitationAt(at) != Biome.Precipitation.SNOW) continue;
                int layers = s.getValue(SnowLayerBlock.LAYERS);
                if (layers >= target(level, at)) continue;
                BlockState next = s.setValue(SnowLayerBlock.LAYERS, layers + 1);
                if (next.canSurvive(level, at)) level.setBlockAndUpdate(at, next);
            }
        }
    }

    // (16/12) agua congela no frio: a partir da beira (gelo ou chao do lado), para dentro, aos poucos.
    // Onde neva (bioma frio ou onda de frio), ao ar livre; mais rapido de noite e nevando. O gelo derrete como o do jogo.
    public static final int FREEZE_TRIES = 12;

    private static void freeze(ServerLevel level, ServerPlayer pl, net.minecraft.util.RandomSource rnd) {
        float chance = 0.35f + (level.isNight() ? 0.25f : 0f) + (level.isRaining() ? 0.25f : 0f);
        for (int i = 0; i < FREEZE_TRIES; i++) {
            int x = pl.getBlockX() + rnd.nextInt(RADIUS * 2 + 1) - RADIUS, z = pl.getBlockZ() + rnd.nextInt(RADIUS * 2 + 1) - RADIUS;
            if (!level.isLoaded(new BlockPos(x, 0, z))) continue;
            BlockPos at = level.getHeightmapPos(Heightmap.Types.MOTION_BLOCKING, new BlockPos(x, 0, z)).below();
            BlockState s = level.getBlockState(at);
            if (!s.is(Blocks.WATER) || !s.getFluidState().isSource()) continue;
            if (level.getBiome(at).value().getPrecipitationAt(at) != Biome.Precipitation.SNOW || !level.canSeeSky(at.above())) continue;
            if (level.getBrightness(net.minecraft.world.level.LightLayer.BLOCK, at.above()) > 10) continue;   // tocha/fogo perto nao deixa
            boolean edge = false;
            for (var d : net.minecraft.core.Direction.Plane.HORIZONTAL) {
                BlockState n = level.getBlockState(at.relative(d));
                if (n.is(Blocks.ICE) || !n.getFluidState().is(net.minecraft.tags.FluidTags.WATER)) { edge = true; break; }
            }
            if (edge && rnd.nextFloat() < chance) level.setBlockAndUpdate(at, Blocks.ICE.defaultBlockState());
        }
    }

    private static float noise(float x, float z, int seed) {
        int x0 = Mth.floor(x), z0 = Mth.floor(z);
        float fx = x - x0, fz = z - z0;
        fx = fx * fx * (3 - 2 * fx); fz = fz * fz * (3 - 2 * fz);
        return Mth.lerp(fz, Mth.lerp(fx, hash(x0, z0, seed), hash(x0 + 1, z0, seed)), Mth.lerp(fx, hash(x0, z0 + 1, seed), hash(x0 + 1, z0 + 1, seed)));
    }

    private static float hash(int x, int y, int seed) {
        int h = x * 374761393 + y * 668265263 + seed * 982451653;
        h = (h ^ (h >>> 13)) * 1274126177;
        return ((h ^ (h >>> 16)) & 0xFFFF) / 65535f;
    }
}
