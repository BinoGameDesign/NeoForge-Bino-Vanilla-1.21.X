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

// (16/12 v2: nevasca longa vira bloco de neve e montes ate 3 blocos, ver grow/Snowfall)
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
    // (16/12 v2) nevascas longas: a neve continua subindo, vira bloco de neve e forma montes (ate 3 blocos)
    public static final int MAX_TOTAL = 24;          // camadas (8 = 1 bloco)
    public static final float GROW = 1 / 15f, SHRINK = 1 / 120f, MAX_EXTRA = 20;   // (16/12) +1 camada possivel a cada 15 s nevando (antes 2 min: nunca dava bloco)
    public static final int STORM_TRIES = 128, STORM_RADIUS = 32;   // nevasca: mais tentativas, mais perto do jogador (cada coluna ~a cada 30 s)

    /** quantas camadas o montinho tem nesse ponto: 1..4 de base + o que a nevasca ja acumulou */
    public static int target(ServerLevel level, BlockPos p) {
        float n = 0.7f * noise(p.getX() / 5f, p.getZ() / 5f, 5) + 0.3f * noise(p.getX() / 2f, p.getZ() / 2f, 9);
        int t = 1 + (int) Math.floor(Math.pow(Math.max(0f, n), 1.6) * 4.2f);
        boolean wall = false;
        for (var d : net.minecraft.core.Direction.Plane.HORIZONTAL)   // encostado em parede: um pouco mais
            if (level.getBlockState(p.relative(d)).isSolidRender(level, p.relative(d))) { wall = true; break; }
        if (wall) t++;
        // monte grande: mapa de ~10 blocos; parede junta mais (o vento empilha)
        float shape = 0.25f + 0.75f * noise(p.getX() / 10f, p.getZ() / 10f, 21);
        float extra = Snowfall.get(level).depth * shape * (wall ? 1.6f : 1f);
        return Mth.clamp(t + (int) extra, 1, MAX_TOTAL);
    }

    @SubscribeEvent
    public static void tick(LevelTickEvent.Post e) {
        if (!(e.getLevel() instanceof ServerLevel level) || !WinterGate.active() || level.getGameTime() % 20 != 0) return;
        var rnd = level.random;
        Snowfall sf = Snowfall.get(level);
        sf.depth = level.isRaining() ? Math.min(MAX_EXTRA, sf.depth + GROW) : Math.max(0, sf.depth - SHRINK);
        sf.setDirty();
        int tries = sf.depth >= 1 ? STORM_TRIES : TRIES, radius = sf.depth >= 1 ? STORM_RADIUS : RADIUS;
        for (ServerPlayer pl : level.players()) {
            if (pl.isSpectator()) continue;
            freeze(level, pl, rnd);
            iceStages(level, pl, rnd);
            if (!level.isRaining()) continue;
            for (int i = 0; i < tries; i++) {
                int x = pl.getBlockX() + rnd.nextInt(radius * 2 + 1) - radius, z = pl.getBlockZ() + rnd.nextInt(radius * 2 + 1) - radius;
                if (!level.isLoaded(new BlockPos(x, 0, z))) continue;
                grow(level, level.getHeightmapPos(Heightmap.Types.MOTION_BLOCKING, new BlockPos(x, 0, z)));
            }
        }
    }

    // uma coluna sobe 1 camada se esta abaixo do alvo; camada cheia (8) vira bloco de neve e comeca outra em cima
    static void grow(ServerLevel level, BlockPos top) {
        BlockState s = level.getBlockState(top);
        BlockPos at = top;
        int layers;
        if (s.is(Blocks.SNOW)) layers = s.getValue(SnowLayerBlock.LAYERS);
        else {
            BlockState below = level.getBlockState(top.below());
            if (below.is(Blocks.SNOW)) { at = top.below(); s = below; layers = s.getValue(SnowLayerBlock.LAYERS); }
            else if ((below.is(Blocks.SNOW_BLOCK) || below.is(drift())) && s.isAir()) layers = 0;   // monte: bloco de neve com ar em cima
            else return;
        }
        if (!level.canSeeSky(at.above()) && !level.canSeeSky(at)) return;
        if (level.getBiome(at).value().getPrecipitationAt(at) != Biome.Precipitation.SNOW) return;
        int blocks = 0;
        while (blocks < 4 && (level.getBlockState(at.below(blocks + 1)).is(Blocks.SNOW_BLOCK) || level.getBlockState(at.below(blocks + 1)).is(drift()))) blocks++;
        // bloco de neve que nao veio do acumulo (ex.: construcao do jogador) conta igual; o alvo limita
        if (blocks * 8 + layers >= target(level, at)) return;
        // (16/12) sem paredes: a neve so sobe se nao ficar mais de meio bloco acima do vizinho mais baixo (desce em rampa)
        int mine = at.getY() * 16 + (layers + 1) * 2, low = Integer.MAX_VALUE;
        for (var d : net.minecraft.core.Direction.Plane.HORIZONTAL) low = Math.min(low, surface(level, at.relative(d)));
        if (low != Integer.MAX_VALUE && mine - low > 8) return;
        if (layers == 0) {
            BlockState one = Blocks.SNOW.defaultBlockState();
            if (one.canSurvive(level, at)) level.setBlockAndUpdate(at, one);
        } else if (layers < 8) {
            BlockState next = s.setValue(SnowLayerBlock.LAYERS, layers + 1);
            if (next.canSurvive(level, at)) level.setBlock(at, next, net.minecraft.world.level.block.Block.UPDATE_CLIENTS);   // so manda ao cliente (mais leve)
        } else if (level.getBlockState(at.above()).isAir()) {
            level.setBlockAndUpdate(at, drift().defaultBlockState());   // (16/12) neve acumulada: derrete com calor
            level.setBlockAndUpdate(at.above(), Blocks.SNOW.defaultBlockState());
        }
    }

    // altura (px) do chao/neve na coluna vizinha; parede mais alta que a neve nao conta (MAX)
    static int surface(ServerLevel level, BlockPos n) {
        if (!level.isLoaded(n)) return Integer.MAX_VALUE;
        BlockPos top = level.getHeightmapPos(Heightmap.Types.MOTION_BLOCKING, n);
        BlockState s = level.getBlockState(top);
        if (s.is(Blocks.SNOW)) return top.getY() * 16 + s.getValue(SnowLayerBlock.LAYERS) * 2;
        BlockState b = level.getBlockState(top.below());
        if (b.is(Blocks.SNOW)) return (top.getY() - 1) * 16 + b.getValue(SnowLayerBlock.LAYERS) * 2;
        if (b.is(Blocks.SNOW_BLOCK) || b.is(drift()) || b.isAir()) return top.getY() * 16;
        // coluna de outra coisa (parede, arvore, casa): se e mais alta que a neve daqui, e encosto e nao conta
        return top.getY() > n.getY() + 1 ? Integer.MAX_VALUE : top.getY() * 16;
    }

    static net.minecraft.world.level.block.Block drift() { return com.bino.binoschristmas.ChristmasRegistry.DRIFT_SNOW.get(); }

    // quanto a nevasca ja acumulou neste mundo (camadas extras possiveis); sobe nevando, desce devagar sem neve
    public static final class Snowfall extends net.minecraft.world.level.saveddata.SavedData {
        public float depth;
        static Snowfall get(ServerLevel l) {
            return l.getDataStorage().computeIfAbsent(new Factory<>(Snowfall::new, Snowfall::load, null), "binos_snowfall");
        }
        static Snowfall load(net.minecraft.nbt.CompoundTag t, net.minecraft.core.HolderLookup.Provider r) {
            Snowfall s = new Snowfall();
            s.depth = t.getFloat("depth");
            return s;
        }
        @Override
        public net.minecraft.nbt.CompoundTag save(net.minecraft.nbt.CompoundTag t, net.minecraft.core.HolderLookup.Provider r) {
            t.putFloat("depth", depth);
            return t;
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
            if (level.getBiome(at).value().getPrecipitationAt(at) != Biome.Precipitation.SNOW || !level.canSeeSky(at.above())) continue;
            if (level.getBrightness(net.minecraft.world.level.LightLayer.BLOCK, at.above()) > 10) continue;   // tocha/fogo perto nao deixa
            if (s.getBlock() instanceof com.bino.binoschristmas.ice.StageIceBlock) continue;   // os estados sobem em iceStages
            if (!s.is(Blocks.WATER) || !s.getFluidState().isSource()) continue;
            boolean edge = false;
            for (var d : net.minecraft.core.Direction.Plane.HORIZONTAL) {
                BlockState n = level.getBlockState(at.relative(d));
                if (n.is(Blocks.ICE) || !n.getFluidState().is(net.minecraft.tags.FluidTags.WATER)) { edge = true; break; }
            }
            // agua vira primeiro gelo FINO (da para ver a agua embaixo; quebra se alguem subir)
            if (edge && rnd.nextFloat() < chance) level.setBlockAndUpdate(at, com.bino.binoschristmas.ChristmasRegistry.THIN_ICE.get().defaultBlockState());
        }
    }

    // (16/12 v2) gelo em estados sobe mais rapido, perto do jogador: 40 tentativas/s a ate 24 blocos (cada bloco ~1 min).
    // Chance por acerto: fino 90%, novo 60%, firme 40% (+ noite/neve). Fino ~1 min, novo ~2 min, firme ~3 min.
    public static final int ICE_TRIES = 40, ICE_RADIUS = 24;

    private static void iceStages(ServerLevel level, ServerPlayer pl, net.minecraft.util.RandomSource rnd) {
        float boost = 1f + (level.isNight() ? 0.2f : 0f) + (level.isRaining() ? 0.2f : 0f);
        for (int i = 0; i < ICE_TRIES; i++) {
            int x = pl.getBlockX() + rnd.nextInt(ICE_RADIUS * 2 + 1) - ICE_RADIUS, z = pl.getBlockZ() + rnd.nextInt(ICE_RADIUS * 2 + 1) - ICE_RADIUS;
            if (!level.isLoaded(new BlockPos(x, 0, z))) continue;
            BlockPos at = level.getHeightmapPos(Heightmap.Types.MOTION_BLOCKING, new BlockPos(x, 0, z)).below();
            BlockState s = level.getBlockState(at);
            if (level.getBiome(at).value().getPrecipitationAt(at) != Biome.Precipitation.SNOW) continue;
            if (level.getBrightness(net.minecraft.world.level.LightLayer.BLOCK, at.above()) > 10) continue;
            // agua perto do jogador tambem comeca a congelar mais rapido (da beira para dentro)
            if (s.is(Blocks.WATER) && s.getFluidState().isSource() && level.canSeeSky(at.above())) {
                boolean edge = false;
                for (var d : net.minecraft.core.Direction.Plane.HORIZONTAL)
                    if (!level.getFluidState(at.relative(d)).is(net.minecraft.tags.FluidTags.WATER)) { edge = true; break; }
                if (edge && rnd.nextFloat() < 0.5f * boost) level.setBlockAndUpdate(at, com.bino.binoschristmas.ChristmasRegistry.THIN_ICE.get().defaultBlockState());
                continue;
            }
            if (!(s.getBlock() instanceof com.bino.binoschristmas.ice.StageIceBlock ice) || s.getValue(com.bino.binoschristmas.ice.StageIceBlock.STRESS) != 0) continue;
            float chance = (ice.stage == 0 ? 0.9f : ice.stage == 1 ? 0.6f : 0.4f) * boost;
            if (rnd.nextFloat() < chance) level.setBlockAndUpdate(at, ice.next());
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
