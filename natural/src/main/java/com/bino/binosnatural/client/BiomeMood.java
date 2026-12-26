package com.bino.binosnatural.client;

import net.minecraft.client.multiplayer.ClientLevel;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Holder;
import net.minecraft.tags.BiomeTags;
import net.minecraft.util.Mth;
import net.minecraft.world.level.biome.Biome;
import net.minecraft.world.level.biome.Biomes;
import net.minecraft.world.phys.Vec3;
import net.neoforged.neoforge.common.Tags;

// A cara de cada bioma no ceu de anime (26/12): cor da nevoa, do ceu e das nuvens ao meio-dia, e onde a nevoa comeca e
// termina. Os outros horarios usam a mesma tinta, mais fraca (AnimeSky.look). Biomas de outros mods entram pelas tags.
record BiomeMood(Vec3 haze, Vec3 sky, Vec3 cloud, float start, float end, float rise) {
    /** start e end em blocos; rise = ate que altura a nevoa sobe no ceu (0,045 = so uma beirada; 0,17 = pantano) */
    private static BiomeMood of(int haze, int sky, int cloud, float start, float end, float rise) {
        return new BiomeMood(Vec3.fromRGB24(haze), Vec3.fromRGB24(sky), Vec3.fromRGB24(cloud), start, end, rise);
    }

    //                                              nevoa     ceu       nuvem   comeca termina sobe
    static final BiomeMood PLAINS = of(           0xA8DBFA, 0x2178E0, 0xA8CFF2, 110, 420, 0.045f);   // as cores do dia na tabela LOOKS
    private static final BiomeMood DESERT = of(   0xF2D9A6, 0x3E8FD8, 0xE6D6C0, 70, 300, 0.090f);
    private static final BiomeMood BADLANDS = of( 0xF0B98A, 0x4A86CC, 0xE8C4A8, 80, 320, 0.080f);
    private static final BiomeMood SAVANNA = of(  0xE6DDB4, 0x3A8AD6, 0xDCD0B8, 100, 380, 0.060f);
    private static final BiomeMood JUNGLE = of(   0xB6E0B8, 0x2A86C4, 0xBCD8CC, 40, 210, 0.100f);
    private static final BiomeMood SWAMP = of(    0x9DB08A, 0x4F8C9C, 0xA9BBA8, 18, 130, 0.170f);
    private static final BiomeMood MANGROVE = of( 0xB5BE94, 0x4B93A6, 0xB8C4AC, 22, 150, 0.150f);
    private static final BiomeMood DARK = of(     0x8FAE9C, 0x2F6FB0, 0x9DB6BE, 28, 170, 0.110f);
    private static final BiomeMood FOREST = of(   0xB4DFD8, 0x2379D6, 0xA8CFEA, 80, 340, 0.055f);
    private static final BiomeMood BIRCH = of(    0xC4E6EC, 0x2C84E6, 0xB8D8F2, 90, 360, 0.050f);
    private static final BiomeMood CHERRY = of(   0xFAD3E6, 0x5C8FE6, 0xF0CDE4, 60, 290, 0.090f);
    private static final BiomeMood TAIGA = of(    0xA9C9D6, 0x2A6CC4, 0xA4C0DC, 60, 290, 0.070f);
    private static final BiomeMood SNOW = of(     0xDCEAF6, 0x4F93DC, 0xC2D6EE, 45, 250, 0.100f);
    private static final BiomeMood PEAKS = of(    0xC0DDF4, 0x1650C8, 0xA8C8F0, 140, 480, 0.040f);
    private static final BiomeMood SEA = of(      0xB2E6F2, 0x1F84E4, 0xA8D4F2, 120, 460, 0.040f);
    private static final BiomeMood WARM_SEA = of( 0xA6F0EC, 0x1C92E2, 0xB4E0F0, 120, 460, 0.045f);
    private static final BiomeMood COLD_SEA = of( 0xA6C6DE, 0x2B6CBC, 0xA0BCDC, 80, 360, 0.060f);
    private static final BiomeMood MUSHROOM = of( 0xD9C2E8, 0x6A7FD8, 0xD4C0E6, 50, 250, 0.100f);

    private static BiomeMood of(Holder<Biome> b) {   // o mais especifico primeiro
        if (b.is(Biomes.CHERRY_GROVE)) return CHERRY;
        if (b.is(Tags.Biomes.IS_MUSHROOM)) return MUSHROOM;
        if (b.is(Biomes.MANGROVE_SWAMP)) return MANGROVE;
        if (b.is(Tags.Biomes.IS_SWAMP)) return SWAMP;
        if (b.is(Biomes.WARM_OCEAN) || b.is(Biomes.LUKEWARM_OCEAN) || b.is(Biomes.DEEP_LUKEWARM_OCEAN)) return WARM_SEA;
        if (b.is(Biomes.COLD_OCEAN) || b.is(Biomes.DEEP_COLD_OCEAN)) return COLD_SEA;
        if (b.is(Tags.Biomes.IS_SNOWY) || b.is(Tags.Biomes.IS_ICY)) return SNOW;
        if (b.is(BiomeTags.IS_OCEAN) || b.is(BiomeTags.IS_BEACH)) return SEA;
        if (b.is(BiomeTags.IS_BADLANDS)) return BADLANDS;
        if (b.is(Tags.Biomes.IS_DESERT)) return DESERT;
        if (b.is(BiomeTags.IS_SAVANNA)) return SAVANNA;
        if (b.is(BiomeTags.IS_JUNGLE)) return JUNGLE;
        if (b.is(Biomes.DARK_FOREST)) return DARK;
        if (b.is(BiomeTags.IS_TAIGA)) return TAIGA;
        if (b.is(BiomeTags.IS_MOUNTAIN)) return PEAKS;
        if (b.is(Biomes.BIRCH_FOREST) || b.is(Biomes.OLD_GROWTH_BIRCH_FOREST) || b.is(Biomes.FLOWER_FOREST)) return BIRCH;
        if (b.is(BiomeTags.IS_FOREST)) return FOREST;
        return PLAINS;
    }

    BiomeMood mix(BiomeMood o, float k) {
        return new BiomeMood(haze.lerp(o.haze, k), sky.lerp(o.sky, k), cloud.lerp(o.cloud, k), Mth.lerp(k, start, o.start), Mth.lerp(k, end, o.end), Mth.lerp(k, rise, o.rise));
    }

    /** media dos biomas em volta (25 pontos, ate 32 blocos): a fronteira ja comeca misturada. Rio nao conta: vale o que esta em volta. */
    static BiomeMood around(ClientLevel level, Vec3 at) {
        BiomeMood sum = null;
        int n = 0, y = Math.max((int) at.y, level.getSeaLevel());   // na superficie: numa caverna vale o bioma de cima
        for (int i = 0; i < 25; i++) {
            Holder<Biome> b = level.getBiome(BlockPos.containing(at.x + (i % 5 - 2) * 16, y, at.z + (i / 5 - 2) * 16));
            if (b.is(BiomeTags.IS_RIVER)) continue;
            BiomeMood m = of(b);
            sum = sum == null ? m : sum.mix(m, 1f / (n + 1));
            n++;
        }
        return sum == null ? PLAINS : sum;
    }
}
