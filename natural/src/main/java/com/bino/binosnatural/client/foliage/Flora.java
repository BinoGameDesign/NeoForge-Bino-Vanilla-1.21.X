package com.bino.binosnatural.client.foliage;

import com.bino.binosnatural.BinosNatural;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Holder;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.level.biome.Biome;
import net.minecraft.world.level.biome.Biomes;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.GrassBlock;
import net.minecraft.world.level.block.state.BlockState;
import net.neoforged.neoforge.common.Tags;
import org.jetbrains.annotations.Nullable;

// O que cresce em cada chao e em cada bioma (24/12). Para mudar a cara de um bioma, mexer so aqui:
//  Kind = um tipo de planta (desenhos, largura, altura, cor). Flora = a mistura de um lugar.
enum Flora {
    // mistura principal (repetir = aparecer mais)              densid. altura  de vez em quando (em manchas)               chance  no chao              chance
    PLAINS(k(Kind.GRASS, Kind.GRASS, Kind.GRASS, Kind.SHORT, Kind.TALL), 1f, 1f, k(Kind.WHITE, Kind.YELLOW, Kind.CLOVER, Kind.BLUE), 0.10f, Kind.CLOVERS, 0.22f),
    MEADOW(k(Kind.GRASS, Kind.GRASS, Kind.TALL), 1.15f, 1.1f, k(Kind.WHITE, Kind.YELLOW, Kind.BLUE, Kind.VIOLET, Kind.PINK), 0.22f, Kind.CLOVERS, 0.28f),
    FOREST(k(Kind.GRASS, Kind.GRASS, Kind.SHORT, Kind.SHORT, Kind.CLOVER), 0.85f, 0.9f, k(Kind.FERN, Kind.WHITE, Kind.VIOLET, Kind.MUSH_BROWN), 0.12f, Kind.LITTER, 0.30f),
    DARK_FOREST(k(Kind.SHORT, Kind.SHORT, Kind.FERN, Kind.GRASS), 0.7f, 0.85f, k(Kind.MUSH_BROWN, Kind.MUSH_RED, Kind.FERN), 0.15f, Kind.LITTER, 0.40f),
    TAIGA(k(Kind.GRASS, Kind.GRASS, Kind.SHORT, Kind.SHORT, Kind.FERN), 0.75f, 0.85f, k(Kind.FERN, Kind.BLUE, Kind.MUSH_BROWN), 0.10f, Kind.NEEDLES, 0.40f),
    JUNGLE(k(Kind.GRASS, Kind.GRASS, Kind.BROAD, Kind.BROAD, Kind.FERN), 1.1f, 1.15f, k(Kind.BROAD, Kind.FERN, Kind.PINK), 0.15f, Kind.MOSS, 0.40f),
    SWAMP(k(Kind.SEDGE, Kind.SEDGE, Kind.GRASS), 0.9f, 1.05f, k(Kind.FERN, Kind.MUSH_BROWN), 0.10f, Kind.MOSS, 0.40f),
    SAVANNA(k(Kind.DRY, Kind.DRY, Kind.DRY, Kind.TALL), 0.9f, 1.2f, k(Kind.YELLOW, Kind.SHRUB), 0.05f, null, 0f),
    COLD(k(Kind.SHORT, Kind.SHORT, Kind.SHORT, Kind.GRASS), 0.7f, 0.8f, k(Kind.WHITE, Kind.VIOLET), 0.08f, Kind.MOSS, 0.15f),
    SNOWY(k(Kind.DRY, Kind.DRY, Kind.SHORT), 0.35f, 0.8f, k(), 0f, null, 0f),
    PODZOL(k(Kind.FERN, Kind.FERN, Kind.SPROUT), 0.45f, 1f, k(Kind.MUSH_BROWN, Kind.FERN), 0.15f, Kind.NEEDLES, 0.50f),
    MYCELIUM(k(), 0f, 1f, k(Kind.MUSH_BROWN, Kind.MUSH_RED), 0.35f, null, 0f),
    MOSSY(k(Kind.SPROUT, Kind.SPROUT, Kind.SPROUT, Kind.CLOVER), 0.9f, 1f, k(Kind.FERN, Kind.PINK), 0.10f, Kind.MOSS, 0.40f),
    MUD(k(), 0f, 1f, k(Kind.SEDGE, Kind.SPROUT), 0.15f, null, 0f),
    DESERT(k(), 0f, 1f, k(Kind.SHRUB, Kind.DRY, Kind.SUCCULENT), 0.035f, null, 0f),
    DUNE(k(), 0f, 1f, k(Kind.DRY, Kind.DRY, Kind.SEDGE), 0.07f, null, 0f);

    final Kind[] main, extras;
    final float density, height, extraChance, coverChance;
    @Nullable final Kind cover;

    Flora(Kind[] main, float density, float height, Kind[] extras, float extraChance, @Nullable Kind cover, float coverChance) {
        this.main = main; this.density = density; this.height = height;
        this.extras = extras; this.extraChance = extraChance; this.cover = cover; this.coverChance = coverChance;
    }

    private static Kind[] k(Kind... kinds) { return kinds; }

    // cor: BIOME = a cor da grama do lugar; STRAW = ela puxada para palha; OWN = a textura ja tem a cor
    enum Tint { BIOME, STRAW, OWN }

    enum Kind {
        GRASS(0.85f, 0.62f, Tint.BIOME, "grass_0", "grass_1", "grass_2", "grass_3", "grass_4", "grass_5"),
        SHORT(0.80f, 0.42f, Tint.BIOME, "grass_3", "grass_4", "grass_1"),
        TALL(0.90f, 0.92f, Tint.BIOME, "seed_0", "seed_1", "grass_5"),
        DRY(0.90f, 0.80f, Tint.STRAW, "dry_0", "dry_1", "dry_2"),
        FERN(0.85f, 0.65f, Tint.BIOME, "fern_0", "fern_1"),
        BROAD(0.90f, 0.70f, Tint.BIOME, "broad_0", "broad_1"),
        SEDGE(0.95f, 0.95f, Tint.BIOME, "sedge"),
        REED(0.90f, 1.70f, Tint.OWN, "reed_0", "reed_1"),
        CLOVER(0.60f, 0.42f, Tint.BIOME, "clover"),
        SPROUT(0.70f, 0.38f, Tint.BIOME, "sprout"),
        WHITE(0.60f, 0.60f, Tint.OWN, "flower_white"),
        YELLOW(0.60f, 0.60f, Tint.OWN, "flower_yellow"),
        BLUE(0.60f, 0.60f, Tint.OWN, "flower_blue"),
        VIOLET(0.60f, 0.68f, Tint.OWN, "flower_violet"),
        PINK(0.60f, 0.60f, Tint.OWN, "flower_pink"),
        MUSH_BROWN(0.50f, 0.42f, Tint.OWN, "mushroom_brown"),
        MUSH_RED(0.50f, 0.42f, Tint.OWN, "mushroom_red"),
        SHRUB(0.90f, 0.70f, Tint.OWN, "shrub"),
        SUCCULENT(0.55f, 0.45f, Tint.OWN, "succulent"),
        // deitadas no chao (altura 0)
        CLOVERS(1f, 0f, Tint.BIOME, "cover_clover"),
        MOSS(1f, 0f, Tint.BIOME, "cover_moss"),
        NEEDLES(1f, 0f, Tint.OWN, "cover_needles"),
        LITTER(1f, 0f, Tint.OWN, "cover_litter");

        final float width, height;
        final Tint tint;
        final ResourceLocation[] textures;

        Kind(float width, float height, Tint tint, String... names) {
            this.width = width; this.height = height; this.tint = tint;
            textures = new ResourceLocation[names.length];
            for (int i = 0; i < names.length; i++)
                textures[i] = ResourceLocation.fromNamespaceAndPath(BinosNatural.MOD_ID, "block/foliage/" + names[i]);
        }
    }

    /** chao onde alguma coisa pode nascer (grama de outros mods tambem conta) */
    static boolean ground(BlockState s) {
        Block b = s.getBlock();
        return b instanceof GrassBlock || b == Blocks.PODZOL || b == Blocks.MYCELIUM || b == Blocks.MOSS_BLOCK
                || b == Blocks.SAND || b == Blocks.RED_SAND || b == Blocks.MUD;
    }

    @Nullable
    static Flora of(BlockState ground, Holder<Biome> biome, BlockPos pos) {
        Block b = ground.getBlock();
        if (b == Blocks.MYCELIUM) return MYCELIUM;
        if (b == Blocks.MOSS_BLOCK) return MOSSY;
        if (b == Blocks.PODZOL) return PODZOL;
        if (b == Blocks.MUD) return MUD;
        if (b == Blocks.SAND || b == Blocks.RED_SAND)
            return biome.is(Tags.Biomes.IS_DESERT) || biome.is(Tags.Biomes.IS_BADLANDS) ? DESERT : biome.is(Tags.Biomes.IS_BEACH) ? DUNE : null;
        if (biome.value().coldEnoughToSnow(pos)) return SNOWY;
        if (biome.is(Tags.Biomes.IS_SWAMP)) return SWAMP;
        if (biome.is(Tags.Biomes.IS_JUNGLE)) return JUNGLE;
        if (biome.is(Tags.Biomes.IS_SAVANNA) || biome.is(Tags.Biomes.IS_BADLANDS)) return SAVANNA;
        if (biome.is(Tags.Biomes.IS_TAIGA)) return TAIGA;
        if (biome.is(Biomes.DARK_FOREST)) return DARK_FOREST;
        if (biome.is(Biomes.MEADOW) || biome.is(Biomes.CHERRY_GROVE) || biome.is(Biomes.SUNFLOWER_PLAINS) || biome.is(Tags.Biomes.IS_FLOWER_FOREST)) return MEADOW;
        if (biome.is(Tags.Biomes.IS_FOREST)) return FOREST;
        if (biome.value().getBaseTemperature() < 0.35f) return COLD;
        return PLAINS;
    }
}
