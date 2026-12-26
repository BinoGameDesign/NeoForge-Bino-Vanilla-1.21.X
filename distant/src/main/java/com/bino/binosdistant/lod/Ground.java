package com.bino.binosdistant.lod;

import net.minecraft.core.Holder;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.resources.ResourceKey;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.tags.BiomeTags;
import net.minecraft.tags.BlockTags;
import net.minecraft.world.level.biome.Biome;
import net.minecraft.world.level.biome.Biomes;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.BushBlock;
import net.minecraft.world.level.block.LeavesBlock;
import net.minecraft.world.level.block.state.BlockState;
import net.neoforged.neoforge.common.Tags;

import java.util.HashMap;
import java.util.Map;
import java.util.concurrent.ConcurrentHashMap;

// Como e' o chao e a mata de cada bioma, para estimar o terreno que ninguem visitou ainda.
// trees = parte das casas de 7 x 7 blocos que tem uma arvore; height e radius = tamanho da copa; pointed = pinheiro
record Ground(int top, int under, int leaf, float trees, int height, float radius, boolean pointed, int trunk) {
    private static final Map<ResourceKey<Biome>, Ground> TABLE = new HashMap<>();
    private static final Map<Holder<Biome>, Ground> SEEN = new ConcurrentHashMap<>();
    private static final int STONE = Materials.STONE;
    static final int SNOW = Materials.id(Blocks.SNOW_BLOCK.defaultBlockState()), ICE = Materials.id(Blocks.ICE.defaultBlockState()),
            SAND = id(Blocks.SAND), GRAVEL = id(Blocks.GRAVEL);

    static {
        Ground plains = bare(Blocks.GRASS_BLOCK, Blocks.STONE).forest(Blocks.OAK_LEAVES, 0.02f, 7, 2.6f, false);
        put(plains, Biomes.PLAINS, Biomes.SUNFLOWER_PLAINS, Biomes.MEADOW, Biomes.RIVER);
        put(bare(Blocks.SAND, Blocks.SANDSTONE), Biomes.DESERT, Biomes.BEACH, Biomes.SNOWY_BEACH);
        put(bare(Blocks.RED_SAND, Blocks.TERRACOTTA), Biomes.BADLANDS, Biomes.ERODED_BADLANDS);
        put(bare(Blocks.COARSE_DIRT, Blocks.TERRACOTTA).forest(Blocks.OAK_LEAVES, 0.30f, 7, 2.6f, false), Biomes.WOODED_BADLANDS);
        put(bare(Blocks.GRASS_BLOCK, Blocks.STONE).forest(Blocks.ACACIA_LEAVES, 0.10f, 8, 3.2f, false), Biomes.SAVANNA, Biomes.SAVANNA_PLATEAU, Biomes.WINDSWEPT_SAVANNA);
        put(bare(Blocks.GRASS_BLOCK, Blocks.STONE).forest(Blocks.OAK_LEAVES, 0.65f, 8, 2.8f, false), Biomes.FOREST, Biomes.FLOWER_FOREST);
        put(bare(Blocks.GRASS_BLOCK, Blocks.STONE).forest(Blocks.BIRCH_LEAVES, 0.65f, 9, 2.6f, false), Biomes.BIRCH_FOREST);
        put(bare(Blocks.GRASS_BLOCK, Blocks.STONE).forest(Blocks.BIRCH_LEAVES, 0.65f, 12, 2.6f, false), Biomes.OLD_GROWTH_BIRCH_FOREST);
        put(bare(Blocks.GRASS_BLOCK, Blocks.STONE).forest(Blocks.DARK_OAK_LEAVES, 0.95f, 9, 4.2f, false), Biomes.DARK_FOREST);
        put(bare(Blocks.GRASS_BLOCK, Blocks.STONE).forest(Blocks.OAK_LEAVES, 0.12f, 8, 2.6f, false), Biomes.WINDSWEPT_FOREST, Biomes.WINDSWEPT_HILLS);
        put(bare(Blocks.GRASS_BLOCK, Blocks.STONE).forest(Blocks.CHERRY_LEAVES, 0.45f, 9, 4.0f, false), Biomes.CHERRY_GROVE);
        put(bare(Blocks.GRASS_BLOCK, Blocks.STONE).forest(Blocks.JUNGLE_LEAVES, 0.90f, 14, 3.8f, false), Biomes.JUNGLE, Biomes.BAMBOO_JUNGLE);
        put(bare(Blocks.GRASS_BLOCK, Blocks.STONE).forest(Blocks.JUNGLE_LEAVES, 0.20f, 11, 3.2f, false), Biomes.SPARSE_JUNGLE);
        put(bare(Blocks.GRASS_BLOCK, Blocks.STONE).forest(Blocks.OAK_LEAVES, 0.25f, 8, 3.2f, false), Biomes.SWAMP);
        put(bare(Blocks.MUD, Blocks.STONE).forest(Blocks.MANGROVE_LEAVES, 0.80f, 11, 3.8f, false), Biomes.MANGROVE_SWAMP);
        put(bare(Blocks.GRASS_BLOCK, Blocks.STONE).forest(Blocks.SPRUCE_LEAVES, 0.60f, 10, 2.8f, true), Biomes.TAIGA, Biomes.SNOWY_TAIGA);
        put(bare(Blocks.PODZOL, Blocks.STONE).forest(Blocks.SPRUCE_LEAVES, 0.65f, 20, 3.4f, true), Biomes.OLD_GROWTH_PINE_TAIGA, Biomes.OLD_GROWTH_SPRUCE_TAIGA);
        put(bare(Blocks.SNOW_BLOCK, Blocks.STONE).forest(Blocks.SPRUCE_LEAVES, 0.45f, 10, 2.8f, true), Biomes.GROVE);
        put(bare(Blocks.GRASS_BLOCK, Blocks.STONE), Biomes.SNOWY_PLAINS);
        put(bare(Blocks.SNOW_BLOCK, Blocks.STONE), Biomes.ICE_SPIKES, Biomes.SNOWY_SLOPES, Biomes.JAGGED_PEAKS);
        put(bare(Blocks.SNOW_BLOCK, Blocks.PACKED_ICE), Biomes.FROZEN_PEAKS);
        put(bare(Blocks.STONE, Blocks.STONE), Biomes.STONY_PEAKS, Biomes.STONY_SHORE);
        put(bare(Blocks.GRAVEL, Blocks.STONE), Biomes.WINDSWEPT_GRAVELLY_HILLS);
        put(bare(Blocks.MYCELIUM, Blocks.STONE).forest(Blocks.RED_MUSHROOM_BLOCK, 0.06f, 8, 3.0f, false), Biomes.MUSHROOM_FIELDS);
        put(bare(Blocks.END_STONE, Blocks.END_STONE), Biomes.THE_END, Biomes.END_HIGHLANDS, Biomes.END_MIDLANDS, Biomes.END_BARRENS, Biomes.SMALL_END_ISLANDS);
    }

    static Ground of(Holder<Biome> biome) { return SEEN.computeIfAbsent(biome, Ground::find); }

    /** bioma de outro mod: o do jogo mais parecido pelas tags */
    private static Ground find(Holder<Biome> b) {
        Ground own = b.unwrapKey().map(TABLE::get).orElse(null);
        if (own != null) return own;
        return TABLE.get(b.is(Tags.Biomes.IS_MUSHROOM) ? Biomes.MUSHROOM_FIELDS
                : b.is(Tags.Biomes.IS_SWAMP) ? Biomes.SWAMP
                : b.is(BiomeTags.IS_BADLANDS) ? Biomes.BADLANDS
                : b.is(Tags.Biomes.IS_DESERT) || b.is(BiomeTags.IS_BEACH) ? Biomes.DESERT
                : b.is(BiomeTags.IS_SAVANNA) ? Biomes.SAVANNA
                : b.is(BiomeTags.IS_JUNGLE) ? Biomes.JUNGLE
                : b.is(BiomeTags.IS_TAIGA) ? Biomes.TAIGA
                : b.is(BiomeTags.IS_FOREST) ? Biomes.FOREST
                : b.is(BiomeTags.IS_MOUNTAIN) ? Biomes.WINDSWEPT_HILLS
                : b.is(BiomeTags.IS_END) ? Biomes.THE_END : Biomes.PLAINS);
    }

    private static int id(Block b) { return Materials.id(b.defaultBlockState()); }

    private static Ground bare(Block top, Block under) { return new Ground(id(top), id(under), 0, 0, 0, 0, false, 0); }

    private Ground forest(Block leaf, float trees, int height, float radius, boolean pointed) {
        String wood = leaf == Blocks.RED_MUSHROOM_BLOCK ? "mushroom_stem" : BuiltInRegistries.BLOCK.getKey(leaf).getPath().replace("_leaves", "_log");
        return new Ground(top, under, id(leaf), trees, height, radius, pointed, id(BuiltInRegistries.BLOCK.get(ResourceLocation.withDefaultNamespace(wood))));
    }

    @SafeVarargs
    private static void put(Ground g, ResourceKey<Biome>... biomes) { for (ResourceKey<Biome> b : biomes) TABLE.put(b, g); }

    static boolean leaves(BlockState s) { return s.getBlock() instanceof LeavesBlock || s.is(BlockTags.LEAVES); }
    static final int GRASS = id(Blocks.SHORT_GRASS);
    /** capim, flor, muda */
    static boolean plant(int material) { return Materials.state(material).getBlock() instanceof BushBlock; }
    static boolean trunk(BlockState s) { return s.is(BlockTags.LOGS); }
    static boolean trunk(int material) { return trunk(Materials.state(material)); }
    static boolean leaves(int material) { return leaves(Materials.state(material)); }
}
