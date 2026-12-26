package com.bino.binosnatural.client;

import com.bino.binosnatural.BinosNatural;
import com.bino.binosnatural.NaturalConfig;
import net.minecraft.client.Minecraft;
import net.minecraft.client.multiplayer.ClientLevel;
import net.minecraft.core.RegistryAccess;
import net.minecraft.core.registries.Registries;
import net.minecraft.resources.ResourceKey;
import net.minecraft.tags.BiomeTags;
import net.minecraft.world.level.biome.Biome;
import net.minecraft.world.level.biome.Biomes;
import net.minecraft.world.level.chunk.LevelChunk;
import net.minecraft.world.level.chunk.status.ChunkStatus;
import net.neoforged.api.distmarker.Dist;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.fml.common.EventBusSubscriber;
import net.neoforged.neoforge.event.level.LevelEvent;

import java.util.HashMap;
import java.util.IdentityHashMap;
import java.util.Map;
import java.util.concurrent.ConcurrentHashMap;

// A cor da agua de cada bioma (26/12). Entra pelo tom de agua do jogo, entao vale tambem no shaderpack e no Distant+.
@EventBusSubscriber(modid = BinosNatural.MOD_ID, value = Dist.CLIENT)
public final class WaterColors {
    private WaterColors() {}

    private static final int GAME_BLUE = 0x3F76E4;
    private static final Map<ResourceKey<Biome>, Integer> WATER = new HashMap<>();
    static {   // os mares usam as cores do Ocean+
        WATER.put(Biomes.PLAINS, 0x3F8FE0);
        WATER.put(Biomes.SUNFLOWER_PLAINS, 0x3FA6E0);
        WATER.put(Biomes.MEADOW, 0x2FA0F0);
        WATER.put(Biomes.DESERT, 0x3FC0B4);
        WATER.put(Biomes.BADLANDS, 0xB07A56);
        WATER.put(Biomes.ERODED_BADLANDS, 0xB8684C);
        WATER.put(Biomes.WOODED_BADLANDS, 0x96805E);
        WATER.put(Biomes.SAVANNA, 0x6FA48C);
        WATER.put(Biomes.SAVANNA_PLATEAU, 0x5FA8A0);
        WATER.put(Biomes.WINDSWEPT_SAVANNA, 0x6E9C96);
        WATER.put(Biomes.JUNGLE, 0x1FA886);
        WATER.put(Biomes.SPARSE_JUNGLE, 0x2AAE9C);
        WATER.put(Biomes.BAMBOO_JUNGLE, 0x46B070);
        WATER.put(Biomes.SWAMP, 0x5F7F45);
        WATER.put(Biomes.MANGROVE_SWAMP, 0x3F8C6C);
        WATER.put(Biomes.FOREST, 0x2C8CB4);
        WATER.put(Biomes.FLOWER_FOREST, 0x5A8CF0);
        WATER.put(Biomes.BIRCH_FOREST, 0x46A4DC);
        WATER.put(Biomes.OLD_GROWTH_BIRCH_FOREST, 0x3C9CC0);
        WATER.put(Biomes.DARK_FOREST, 0x35606A);
        WATER.put(Biomes.WINDSWEPT_FOREST, 0x3480A8);
        WATER.put(Biomes.CHERRY_GROVE, 0xD08CCB);
        WATER.put(Biomes.TAIGA, 0x2C7CA0);
        WATER.put(Biomes.OLD_GROWTH_PINE_TAIGA, 0x4A7C74);
        WATER.put(Biomes.OLD_GROWTH_SPRUCE_TAIGA, 0x346E7C);
        WATER.put(Biomes.SNOWY_TAIGA, 0x4C94C0);
        WATER.put(Biomes.SNOWY_PLAINS, 0x6CB0DC);
        WATER.put(Biomes.ICE_SPIKES, 0x52CCEC);
        WATER.put(Biomes.FROZEN_RIVER, 0x68B4DC);
        WATER.put(Biomes.SNOWY_BEACH, 0x62B4DC);
        WATER.put(Biomes.WINDSWEPT_HILLS, 0x3A6CB0);
        WATER.put(Biomes.WINDSWEPT_GRAVELLY_HILLS, 0x5A7CA0);
        WATER.put(Biomes.GROVE, 0x5296DC);
        WATER.put(Biomes.SNOWY_SLOPES, 0x4490E8);
        WATER.put(Biomes.JAGGED_PEAKS, 0x2A5CD8);
        WATER.put(Biomes.FROZEN_PEAKS, 0x3C88EC);
        WATER.put(Biomes.STONY_PEAKS, 0x3A68B4);
        WATER.put(Biomes.STONY_SHORE, 0x3A84A0);
        WATER.put(Biomes.BEACH, 0x26B4D6);
        WATER.put(Biomes.WARM_OCEAN, 0x1ED2D2);
        WATER.put(Biomes.LUKEWARM_OCEAN, 0x22B9D6);
        WATER.put(Biomes.DEEP_LUKEWARM_OCEAN, 0x1EA4CC);
        WATER.put(Biomes.OCEAN, 0x2B9CD8);
        WATER.put(Biomes.DEEP_OCEAN, 0x2480C8);
        WATER.put(Biomes.COLD_OCEAN, 0x3A68B0);
        WATER.put(Biomes.DEEP_COLD_OCEAN, 0x30589C);
        WATER.put(Biomes.FROZEN_OCEAN, 0x4C8CC4);
        WATER.put(Biomes.DEEP_FROZEN_OCEAN, 0x3E7AB4);
        WATER.put(Biomes.MUSHROOM_FIELDS, 0x8A6CD0);
        WATER.put(Biomes.RIVER, 0x3A98D0);
    }

    // lidos pelas threads que montam os chunks
    private static volatile Map<Biome, Integer> byBiome = Map.of();
    private static final Map<Long, Integer> CELLS = new ConcurrentHashMap<>();   // cor ja misturada, a cada 4x4 blocos

    @SubscribeEvent
    public static void onLoad(LevelEvent.Load e) {
        if (!(e.getLevel() instanceof ClientLevel level)) return;
        Map<Biome, Integer> found = new IdentityHashMap<>();
        collect(level.registryAccess(), found);
        var server = Minecraft.getInstance().getSingleplayerServer();   // o Distant+ le os biomas do servidor, que sao outros objetos
        if (server != null) collect(server.registryAccess(), found);
        byBiome = found;
        CELLS.clear();
    }

    private static void collect(RegistryAccess from, Map<Biome, Integer> found) {
        from.registryOrThrow(Registries.BIOME).holders().forEach(b -> {
            Integer own = WATER.get(b.key());
            // bioma de outro mod: se ele ja escolheu uma cor de agua, fica a dele
            if (own == null && b.is(BiomeTags.IS_OVERWORLD) && b.value().getSpecialEffects().getWaterColor() == GAME_BLUE) own = WATER.get(BiomeMood.like(b));
            if (own != null) found.put(b.value(), own);
        });
    }

    /** cor da agua deste bioma, ou a do jogo */
    public static int of(Biome biome, int game) {
        Integer c = NaturalConfig.waterColors() ? byBiome.get(biome) : null;
        return c == null ? game : c;
    }

    /** embaixo da agua: a mesma cor, bem mais escura */
    public static int fogOf(Biome biome, int game) {
        Integer c = NaturalConfig.waterColors() ? byBiome.get(biome) : null;
        return c == null ? game : (c >> 16 & 255) * 3 / 10 << 16 | (c >> 8 & 255) * 3 / 10 << 8 | (c & 255) * 3 / 10;
    }

    /** media dos biomas ate 12 blocos em volta: a troca de cor fica longa, e o rio pega a cor da margem */
    public static int blended(Biome biome, double x, double z) {
        ClientLevel level = Minecraft.getInstance().level;
        if (level == null || !NaturalConfig.waterColors() || !byBiome.containsKey(biome)) return biome.getWaterColor();
        int cx = (int) Math.floor(x) >> 2, cz = (int) Math.floor(z) >> 2;
        long cell = (long) cx << 32 | cz & 0xFFFFFFFFL;
        Integer known = CELLS.get(cell);
        if (known != null) return known;
        int r = 0, g = 0, b = 0, n = 0;
        boolean whole = true;
        for (int i = 0; i < 25; i++) {
            int px = cx * 4 + 2 + (i % 5 - 2) * 6, pz = cz * 4 + 2 + (i / 5 - 2) * 6;
            if (!(level.getChunkSource().getChunk(px >> 4, pz >> 4, ChunkStatus.FULL, false) instanceof LevelChunk chunk)) { whole = false; continue; }
            var near = chunk.getNoiseBiome(px >> 2, level.getSeaLevel() >> 2, pz >> 2);
            if (near.is(Biomes.RIVER)) continue;
            int c = near.value().getWaterColor();
            r += c >> 16 & 255; g += c >> 8 & 255; b += c & 255; n++;
        }
        int color = n == 0 ? biome.getWaterColor() : r / n << 16 | g / n << 8 | b / n;
        if (whole) {
            if (CELLS.size() > 100_000) CELLS.clear();
            CELLS.put(cell, color);
        }
        return color;
    }
}
