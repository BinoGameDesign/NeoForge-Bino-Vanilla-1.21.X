package com.bino.binosnatural.client;

import net.minecraft.client.multiplayer.ClientLevel;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Holder;
import net.minecraft.resources.ResourceKey;
import net.minecraft.tags.BiomeTags;
import net.minecraft.util.Mth;
import net.minecraft.world.level.biome.Biome;
import net.minecraft.world.level.biome.Biomes;
import net.minecraft.world.phys.Vec3;
import net.neoforged.neoforge.common.Tags;

import java.util.HashMap;
import java.util.Map;

// A cara de cada bioma no ceu de anime (26/12): cor da nevoa, do ceu e das nuvens de dia; o tom do
// por do sol, do nascer do sol e da noite; e onde a nevoa comeca e termina. Biomas de outros mods entram pelas tags.
record BiomeMood(Vec3 haze, Vec3 sky, Vec3 cloud, Vec3 dusk, Vec3 dawn, Vec3 night, float own, float start, float end, float rise) {
    /** dusk, dawn e night = tom que puxa as cores do horario (own = quanto; 0 na planicie, que usa a tabela LOOKS pura).
     *  start e end em blocos; rise = ate que altura a nevoa sobe no ceu (0,045 = so uma beirada; 0,17 = pantano) */
    private static BiomeMood of(int haze, int sky, int cloud, int dusk, int dawn, int night, float start, float end, float rise) {
        return new BiomeMood(Vec3.fromRGB24(haze), Vec3.fromRGB24(sky), Vec3.fromRGB24(cloud),
                Vec3.fromRGB24(dusk), Vec3.fromRGB24(dawn), Vec3.fromRGB24(night), 1, start, end, rise);
    }

    static final BiomeMood PLAINS = of(           0xA8DBFA, 0x2178E0, 0xA8CFF2, 0xFF9980, 0xF79E99, 0x0F3D7A, 110, 420, 0.045f).plain();   // as cores do dia na tabela LOOKS

    private static final Map<ResourceKey<Biome>, BiomeMood> MOODS = new HashMap<>();
    static {   // um por bioma da superficie; rio nao tem: fica com as cores da margem
        MOODS.put(Biomes.PLAINS, PLAINS);
        //                                  nevoa     ceu       nuvem     por do sol nascer    noite   comeca termina sobe
        put(Biomes.SUNFLOWER_PLAINS,         0xB8E2F0, 0x3A9CF0, 0xC4DAEE, 0xFFA040, 0xFFD98C, 0x24508A, 110, 420, 0.045f);
        put(Biomes.MEADOW,                   0xB6E4F4, 0x1C8CF4, 0xB4D4F6, 0xFF8C96, 0xFFD6C4, 0x2450A0, 120, 440, 0.045f);

        put(Biomes.DESERT,                   0xF2D9A6, 0x7DB4CC, 0xE6D6C0, 0xFF7A3C, 0xFFC08A, 0x4A4E9E,  70, 300, 0.090f);
        put(Biomes.BADLANDS,                 0xF0B98A, 0x7F9AD0, 0xE8C4A8, 0xFF4F2E, 0xFF9A78, 0x5A3A7A,  80, 320, 0.080f);
        put(Biomes.ERODED_BADLANDS,          0xF2A878, 0xA08CC0, 0xEBB898, 0xFF3C34, 0xFF8A74, 0x6A3470,  90, 340, 0.075f);
        put(Biomes.WOODED_BADLANDS,          0xE4C094, 0x7A9CC4, 0xDCC6AC, 0xFF6A34, 0xFFAE80, 0x4C4478,  65, 290, 0.080f);
        put(Biomes.SAVANNA,                  0xE6DDB4, 0x5CA8C8, 0xDCD0B8, 0xFF9A2E, 0xFFD08A, 0x2E4A7E, 100, 380, 0.060f);
        put(Biomes.SAVANNA_PLATEAU,          0xEAD8AE, 0x4A9CD0, 0xE0CCB4, 0xFF8630, 0xFFC890, 0x34509A, 120, 420, 0.050f);
        put(Biomes.WINDSWEPT_SAVANNA,        0xE0D2B0, 0x7098B8, 0xD4C8BA, 0xF27838, 0xFFBE94, 0x3C4888,  90, 360, 0.065f);

        put(Biomes.JUNGLE,                   0xB6E0B8, 0x1FA8A0, 0xBCD8CC, 0xFFA24A, 0xD4DC8E, 0x1E6E6A,  40, 210, 0.100f);
        put(Biomes.SPARSE_JUNGLE,            0xBEE4C6, 0x2AA4BC, 0xC0DCD4, 0xFFAE54, 0xE2DE96, 0x206A7C,  70, 300, 0.075f);
        put(Biomes.BAMBOO_JUNGLE,            0xC4E4A6, 0x4CB08C, 0xC6DCC0, 0xF2B03E, 0xD6E488, 0x2A7A56,  35, 190, 0.110f);

        put(Biomes.SWAMP,                    0x9DB08A, 0x6E9478, 0xA9BBA8, 0xC7A03C, 0xB9C48A, 0x2F6B4A,  18, 130, 0.170f);
        put(Biomes.MANGROVE_SWAMP,           0xB5BE94, 0x5FA08C, 0xB8C4AC, 0xD98A3C, 0xC9C890, 0x2F6A5C,  22, 150, 0.150f);

        put(Biomes.FOREST,                   0xB4DFD8, 0x1E94C8, 0xA8CFEA, 0xFF8A5C, 0xFFD2A0, 0x1F5C7A,  80, 340, 0.055f);
        put(Biomes.FLOWER_FOREST,            0xD0E4F0, 0x6C8CF0, 0xCCD4F4, 0xFF7C8E, 0xFFC8C8, 0x4458B0,  90, 360, 0.055f);
        put(Biomes.BIRCH_FOREST,             0xC4E6EC, 0x4CA4F0, 0xB8D8F2, 0xFFA07A, 0xFFE0B8, 0x2F62A8,  90, 360, 0.050f);
        put(Biomes.OLD_GROWTH_BIRCH_FOREST,  0xBCE4E0, 0x44A8D0, 0xB4D8E8, 0xF8A868, 0xF8E4B0, 0x2C6C9C,  75, 320, 0.060f);
        put(Biomes.DARK_FOREST,              0x8FAE9C, 0x4A7890, 0x9DB6BE, 0xB8506A, 0xA9A0C0, 0x2A4A5A,  28, 170, 0.110f);
        put(Biomes.WINDSWEPT_FOREST,         0xA8CCD0, 0x3C80B4, 0xA2C2DC, 0xF0806A, 0xE8C6B8, 0x225A86,  85, 340, 0.060f);
        put(Biomes.CHERRY_GROVE,             0xFAD3E6, 0xB08CE8, 0xF0CDE4, 0xFF6FA8, 0xFFB4D2, 0x7A4AA8,  60, 290, 0.090f);

        put(Biomes.TAIGA,                    0xA9C9D6, 0x3A84B0, 0xA4C0DC, 0xE0709A, 0xC8B8E0, 0x1F7A8C,  60, 290, 0.070f);
        put(Biomes.OLD_GROWTH_PINE_TAIGA,    0xB0BEA8, 0x5C8C94, 0xAEBCC0, 0xD0744C, 0xD8B898, 0x2C5E5E,  35, 200, 0.100f);
        put(Biomes.OLD_GROWTH_SPRUCE_TAIGA,  0x9CB6B4, 0x40788C, 0xA0B6C4, 0xC4687C, 0xBCAEC4, 0x235C70,  32, 190, 0.105f);
        put(Biomes.SNOWY_TAIGA,              0xCCDEE8, 0x6CA4D4, 0xB6CCE4, 0xDC86B4, 0xCCC0EC, 0x2C8CA0,  45, 240, 0.090f);

        put(Biomes.SNOWY_PLAINS,             0xDCEAF6, 0x88B8E8, 0xC2D6EE, 0xE79AD0, 0xD8C8F4, 0x3AA0A8,  45, 250, 0.100f);
        put(Biomes.ICE_SPIKES,               0xCCF0FA, 0x4CC4EC, 0xBCE2F6, 0xC88CEC, 0xC4D0FC, 0x34B0C8,  55, 280, 0.090f);
        put(Biomes.FROZEN_RIVER,             0xD4E8F4, 0x84BCE4, 0xBED6EE, 0xE09CC4, 0xD4CCF0, 0x38A0B8,  45, 250, 0.100f);
        put(Biomes.SNOWY_BEACH,              0xD8ECF2, 0x80C0E4, 0xC6DCEE, 0xF0A0B4, 0xE4D0EC, 0x3A90B4,  70, 320, 0.075f);

        put(Biomes.WINDSWEPT_HILLS,          0xB4CCDC, 0x4474B0, 0xA8C0DC, 0xE8787C, 0xE4C0C4, 0x2A5098,  90, 370, 0.060f);
        put(Biomes.WINDSWEPT_GRAVELLY_HILLS, 0xBCC6D0, 0x6484AC, 0xB2BED2, 0xE08478, 0xDCC2BC, 0x38508A,  80, 340, 0.065f);
        put(Biomes.GROVE,                    0xD0E2F2, 0x6498E0, 0xBCD0EE, 0xF08CB4, 0xE0C8EC, 0x2E86A8,  60, 290, 0.080f);
        put(Biomes.SNOWY_SLOPES,             0xDAE8F8, 0x4C8CF0, 0xC4D8F4, 0xFF90A8, 0xF0CCE0, 0x3478C0,  80, 340, 0.065f);
        put(Biomes.JAGGED_PEAKS,             0xC8DEF8, 0x1A44D0, 0xB0CCF4, 0xFF7A84, 0xFFC4D0, 0x2C48C8, 140, 480, 0.040f);
        put(Biomes.FROZEN_PEAKS,             0xCCECFC, 0x3C78F0, 0xB8DCF8, 0xE88CD8, 0xDCCCFC, 0x2C84D8, 120, 440, 0.045f);
        put(Biomes.STONY_PEAKS,              0xD2D8DC, 0x3C60B0, 0xC2CCDC, 0xFF8C5C, 0xFFCCA8, 0x38509C, 140, 480, 0.040f);
        put(Biomes.STONY_SHORE,              0xB4C8D0, 0x5088A8, 0xACC2D4, 0xD88078, 0xD4C4C0, 0x2A5880,  75, 330, 0.070f);

        put(Biomes.BEACH,                    0xD8ECE4, 0x1CA8F0, 0xCCE0EE, 0xFF8E4E, 0xFFD494, 0x1E64B0, 110, 440, 0.045f);
        put(Biomes.WARM_OCEAN,               0xA6F0EC, 0x10B8D8, 0xB4E0F0, 0xFF7FA0, 0xFFC4B0, 0x1A86A8, 120, 460, 0.045f);
        put(Biomes.LUKEWARM_OCEAN,           0xACEAF0, 0x18A4E0, 0xAEDAF2, 0xFF8480, 0xFFCAAC, 0x1A72AE, 120, 460, 0.042f);
        put(Biomes.DEEP_LUKEWARM_OCEAN,      0xA2DEEC, 0x1890D0, 0xA4D0EE, 0xF8747C, 0xFFC0AC, 0x185FA4, 115, 450, 0.045f);
        put(Biomes.OCEAN,                    0xB2E6F2, 0x1A80E8, 0xA8D4F2, 0xFF8A5A, 0xFFD0A8, 0x1A5CB4, 120, 460, 0.040f);
        put(Biomes.DEEP_OCEAN,               0xA2D4EC, 0x1660D0, 0x9CC6EC, 0xF47858, 0xFCC4A4, 0x164CA0, 110, 440, 0.045f);
        put(Biomes.COLD_OCEAN,               0xA6C6DE, 0x4878B8, 0xA0BCDC, 0xB87AB8, 0xB8C0E0, 0x1F4A8A,  80, 360, 0.060f);
        put(Biomes.DEEP_COLD_OCEAN,          0x98B8D4, 0x3C68A8, 0x94B0D4, 0xA46CB0, 0xA8B4DC, 0x1A3E7C,  70, 330, 0.065f);
        put(Biomes.FROZEN_OCEAN,             0xC8E0EE, 0x6CA4D4, 0xB8D0EA, 0xCC94D4, 0xC8D0F4, 0x2E90B0,  55, 280, 0.085f);
        put(Biomes.DEEP_FROZEN_OCEAN,        0xBCD8EA, 0x5890C8, 0xACC8E6, 0xBC88D0, 0xBCC8F0, 0x267CA4,  50, 260, 0.090f);

        put(Biomes.MUSHROOM_FIELDS,          0xD9C2E8, 0x9C7CE0, 0xD4C0E6, 0xD05CC8, 0xD8A8E8, 0x6A3CB0,  50, 250, 0.100f);
    }

    private static void put(ResourceKey<Biome> biome, int haze, int sky, int cloud, int dusk, int dawn, int night, float start, float end, float rise) {
        MOODS.put(biome, of(haze, sky, cloud, dusk, dawn, night, start, end, rise));
    }

    private BiomeMood plain() { return new BiomeMood(haze, sky, cloud, dusk, dawn, night, 0, start, end, rise); }

    private static BiomeMood of(Holder<Biome> b) { return MOODS.get(like(b)); }

    /** o proprio bioma; se for de outro mod, o do jogo mais parecido pelas tags (o mais especifico primeiro) */
    static ResourceKey<Biome> like(Holder<Biome> b) {
        ResourceKey<Biome> own = b.unwrapKey().orElse(null);
        if (MOODS.containsKey(own)) return own;
        return b.is(Tags.Biomes.IS_MUSHROOM) ? Biomes.MUSHROOM_FIELDS
                : b.is(Tags.Biomes.IS_SWAMP) ? Biomes.SWAMP
                : b.is(BiomeTags.IS_BEACH) ? b.is(Tags.Biomes.IS_SNOWY) ? Biomes.SNOWY_BEACH : Biomes.BEACH
                : b.is(BiomeTags.IS_OCEAN) ? b.is(Tags.Biomes.IS_ICY) ? Biomes.FROZEN_OCEAN : Biomes.OCEAN
                : b.is(BiomeTags.IS_MOUNTAIN) ? b.is(Tags.Biomes.IS_SNOWY) ? Biomes.JAGGED_PEAKS : Biomes.STONY_PEAKS
                : b.is(Tags.Biomes.IS_SNOWY) || b.is(Tags.Biomes.IS_ICY) ? b.is(BiomeTags.IS_TAIGA) ? Biomes.SNOWY_TAIGA : Biomes.SNOWY_PLAINS
                : b.is(BiomeTags.IS_BADLANDS) ? Biomes.BADLANDS
                : b.is(Tags.Biomes.IS_DESERT) ? Biomes.DESERT
                : b.is(BiomeTags.IS_SAVANNA) ? Biomes.SAVANNA
                : b.is(BiomeTags.IS_JUNGLE) ? Biomes.JUNGLE
                : b.is(BiomeTags.IS_TAIGA) ? Biomes.TAIGA
                : b.is(BiomeTags.IS_FOREST) ? Biomes.FOREST : Biomes.PLAINS;
    }

    BiomeMood mix(BiomeMood o, float k) {
        return new BiomeMood(haze.lerp(o.haze, k), sky.lerp(o.sky, k), cloud.lerp(o.cloud, k), dusk.lerp(o.dusk, k), dawn.lerp(o.dawn, k),
                night.lerp(o.night, k), Mth.lerp(k, own, o.own), Mth.lerp(k, start, o.start), Mth.lerp(k, end, o.end), Mth.lerp(k, rise, o.rise));
    }

    /** media dos biomas em volta (25 pontos, ate 16 blocos), com o de baixo dos pes valendo mais: uma praia estreita ja aparece,
     *  e a fronteira comeca misturada. Rio e caverna nao contam. */
    static BiomeMood around(ClientLevel level, Vec3 at) {
        BiomeMood sum = null;
        float total = 0;
        int y = Math.max((int) at.y, level.getSeaLevel());   // na superficie: numa caverna vale o bioma de cima
        for (int i = 0; i < 25; i++) {
            Holder<Biome> b = level.getBiome(BlockPos.containing(at.x + (i % 5 - 2) * 8, y, at.z + (i / 5 - 2) * 8));
            if (b.is(Biomes.RIVER) || b.is(Tags.Biomes.IS_CAVE)) continue;
            float weight = i == 12 ? 12 : 1;
            total += weight;
            sum = sum == null ? of(b) : sum.mix(of(b), weight / total);
        }
        return sum == null ? PLAINS : sum;
    }
}
