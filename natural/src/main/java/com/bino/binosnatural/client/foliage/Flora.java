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
    //          grama (repetir = mais)                                  qtd.  altura  folhagem rasteira, em manchas          area   de vez em quando                                    chance  no chao          chance
    PLAINS(k(Kind.GRASS, Kind.GRASS, Kind.GRASS, Kind.SHORT, Kind.TALL), 1f, 1f, k(Kind.CLOVER, Kind.LEAFY), 0.25f, k(Kind.WHITE, Kind.YELLOW, Kind.BLUE), 0.10f, null, 0f),
    MEADOW(k(Kind.GRASS, Kind.GRASS, Kind.TALL), 1.15f, 1.1f, k(Kind.CLOVER, Kind.LEAFY), 0.28f, k(Kind.WHITE, Kind.YELLOW, Kind.BLUE, Kind.VIOLET, Kind.PINK), 0.24f, null, 0f),
    FOREST(k(Kind.GRASS, Kind.GRASS, Kind.SHORT), 0.9f, 0.9f, k(Kind.LEAFY, Kind.ROUND, Kind.LEAFY, Kind.CLOVER), 0.50f, k(Kind.FERN, Kind.VIOLET, Kind.FERN, Kind.MUSH_BROWN, Kind.WHITE), 0.16f, Kind.LITTER, 0.30f),
    DARK_FOREST(k(Kind.SHORT, Kind.SHORT, Kind.GRASS), 0.75f, 0.85f, k(Kind.ROUND, Kind.LEAFY), 0.60f, k(Kind.MUSH_RED, Kind.FERN, Kind.MUSH_BROWN, Kind.FERN), 0.20f, Kind.LITTER, 0.40f),
    TAIGA(k(Kind.GRASS, Kind.SHORT, Kind.SHORT), 0.8f, 0.85f, k(Kind.LEAFY, Kind.LEAFY, Kind.ROUND), 0.38f, k(Kind.FERN, Kind.FERN, Kind.BLUE, Kind.MUSH_BROWN), 0.22f, Kind.NEEDLES, 0.40f),
    JUNGLE(k(Kind.GRASS, Kind.GRASS, Kind.SHORT), 1f, 1.1f, k(Kind.LEAFY, Kind.ROUND, Kind.LEAFY), 0.65f, k(Kind.BROAD, Kind.FERN, Kind.BROAD, Kind.FERN, Kind.PINK), 0.30f, Kind.MOSS, 0.30f),
    SWAMP(k(Kind.SEDGE, Kind.GRASS, Kind.SHORT), 0.9f, 1.05f, k(Kind.ROUND, Kind.ROUND, Kind.LEAFY), 0.50f, k(Kind.FERN, Kind.MUSH_BROWN), 0.14f, Kind.MOSS, 0.40f),
    SAVANNA(k(Kind.DRY, Kind.DRY, Kind.DRY, Kind.TALL), 0.9f, 1.2f, k(Kind.LEAFY), 0.28f, k(Kind.YELLOW, Kind.SHRUB, Kind.FERN), 0.07f, null, 0f),
    COLD(k(Kind.SHORT, Kind.SHORT, Kind.SHORT, Kind.GRASS), 0.8f, 0.8f, k(Kind.CLOVER, Kind.LEAFY), 0.18f, k(Kind.WHITE, Kind.VIOLET), 0.08f, Kind.MOSS, 0.15f),
    SNOWY(k(Kind.DRY, Kind.DRY, Kind.SHORT), 0.35f, 0.8f, k(), 0f, k(), 0f, null, 0f),
    // terra a mostra: quase sem grama, com manchas de folhagem avancando por cima
    PODZOL(k(Kind.SPROUT, Kind.SHORT), 0.12f, 0.9f, k(Kind.LEAFY, Kind.LEAFY, Kind.ROUND), 0.48f, k(Kind.FERN, Kind.FERN, Kind.MUSH_BROWN), 0.20f, Kind.NEEDLES, 0.35f),
    DIRT(k(Kind.SPROUT, Kind.SHORT), 0.12f, 0.8f, k(Kind.LEAFY, Kind.CLOVER), 0.38f, k(Kind.FERN), 0.05f, Kind.LITTER, 0.20f),
    MYCELIUM(k(), 0f, 1f, k(), 0f, k(Kind.MUSH_BROWN, Kind.MUSH_RED), 0.30f, null, 0f),
    MOSSY(k(Kind.SPROUT), 0.8f, 1f, k(Kind.CLOVER, Kind.ROUND, Kind.LEAFY), 0.45f, k(Kind.FERN, Kind.PINK), 0.12f, Kind.MOSS, 0.40f),
    MUD(k(), 0f, 1f, k(Kind.ROUND), 0.15f, k(Kind.SEDGE, Kind.SPROUT), 0.15f, null, 0f),
    DESERT(k(), 0f, 1f, k(), 0f, k(Kind.SHRUB, Kind.DRY, Kind.SUCCULENT), 0.035f, null, 0f),
    DUNE(k(), 0f, 1f, k(), 0f, k(Kind.DRY, Kind.DRY, Kind.SEDGE), 0.07f, null, 0f);

    final Kind[] main, mats, extras;
    final float density, height, matArea, extraChance, coverChance;
    @Nullable final Kind cover;

    Flora(Kind[] main, float density, float height, Kind[] mats, float matArea, Kind[] extras, float extraChance, @Nullable Kind cover, float coverChance) {
        this.main = main; this.density = density; this.height = height;
        this.mats = mats; this.matArea = matArea;
        this.extras = extras; this.extraChance = extraChance; this.cover = cover; this.coverChance = coverChance;
    }

    private static Kind[] k(Kind... kinds) { return kinds; }

    // cor: BIOME = a cor da grama do lugar; STRAW = puxada para palha; LEAF = varia por mancha (verde-prata, normal,
    // verde fundo); OWN = a textura ja tem a cor
    enum Tint { BIOME, STRAW, LEAF, OWN }

    // CARDS = dois cartoes cruzados; LEAVES = folhas soltas inclinadas, rente ao chao; ROUND = folha redonda no cabinho;
    // FRONDS = folhas compridas saindo do meio e curvando para fora; MUSHROOM = cogumelo de caixas; FLAT = deitada no chao
    enum Shape { CARDS, LEAVES, ROUND, FRONDS, MUSHROOM, FLAT }

    enum Kind {
        //    largura, altura (em FRONDS a altura e' o comprimento da folha)
        GRASS(Shape.CARDS, 0.78f, 0.50f, Tint.BIOME, "grass_0", "grass_1", "grass_2", "grass_3", "grass_4", "grass_5"),
        SHORT(Shape.CARDS, 0.74f, 0.38f, Tint.BIOME, "grass_3", "grass_4", "grass_1"),
        TALL(Shape.CARDS, 0.78f, 0.80f, Tint.BIOME, "seed_0", "seed_1", "grass_5"),
        DRY(Shape.CARDS, 0.82f, 0.70f, Tint.STRAW, "dry_0", "dry_1", "dry_2"),
        SEDGE(Shape.CARDS, 0.85f, 0.85f, Tint.BIOME, "sedge"),
        SPROUT(Shape.CARDS, 0.65f, 0.34f, Tint.BIOME, "sprout"),
        REED(Shape.CARDS, 0.85f, 1.70f, Tint.OWN, "reed_0", "reed_1"),
        LEAFY(Shape.LEAVES, 0.52f, 0.20f, Tint.LEAF, "leafy_0", "leafy_1", "leafy_2", "leafy_3"),
        CLOVER(Shape.LEAVES, 0.48f, 0.14f, Tint.LEAF, "clovers"),
        ROUND(Shape.ROUND, 0.27f, 0.34f, Tint.LEAF, "round_0", "round_1"),
        FERN(Shape.FRONDS, 0.30f, 0.85f, Tint.LEAF, "frond_0", "frond_1"),
        BROAD(Shape.FRONDS, 0.42f, 0.75f, Tint.LEAF, "broad_0", "broad_1"),
        WHITE(Shape.CARDS, 0.55f, 0.58f, Tint.OWN, "flower_white"),
        YELLOW(Shape.CARDS, 0.55f, 0.58f, Tint.OWN, "flower_yellow"),
        BLUE(Shape.CARDS, 0.55f, 0.58f, Tint.OWN, "flower_blue"),
        VIOLET(Shape.CARDS, 0.55f, 0.66f, Tint.OWN, "flower_violet"),
        PINK(Shape.CARDS, 0.55f, 0.58f, Tint.OWN, "flower_pink"),
        MUSH_BROWN(Shape.MUSHROOM, 0.22f, 0.20f, Tint.OWN, "cap_brown"),
        MUSH_RED(Shape.MUSHROOM, 0.22f, 0.26f, Tint.OWN, "cap_red"),
        SHRUB(Shape.CARDS, 0.85f, 0.70f, Tint.OWN, "shrub"),
        SUCCULENT(Shape.CARDS, 0.55f, 0.42f, Tint.OWN, "succulent"),
        MOSS(Shape.FLAT, 1f, 0f, Tint.BIOME, "cover_moss"),
        NEEDLES(Shape.FLAT, 1f, 0f, Tint.OWN, "cover_needles"),
        LITTER(Shape.FLAT, 1f, 0f, Tint.OWN, "cover_litter");

        final Shape shape;
        final float width, height;
        final Tint tint;
        final ResourceLocation[] textures;

        Kind(Shape shape, float width, float height, Tint tint, String... names) {
            this.shape = shape;
            this.width = width; this.height = height; this.tint = tint;
            textures = new ResourceLocation[names.length];
            for (int i = 0; i < names.length; i++)
                textures[i] = texture(names[i]);
        }
    }

    static ResourceLocation texture(String name) { return ResourceLocation.fromNamespaceAndPath(BinosNatural.MOD_ID, "block/foliage/" + name); }

    /** chao onde alguma coisa pode nascer (grama de outros mods tambem conta) */
    static boolean ground(BlockState s) {
        Block b = s.getBlock();
        return b instanceof GrassBlock || b == Blocks.PODZOL || b == Blocks.MYCELIUM || b == Blocks.MOSS_BLOCK
                || b == Blocks.SAND || b == Blocks.RED_SAND || b == Blocks.MUD || soil(b);
    }

    /** terra comum: so ganha folhagem perto da grama e ao ar livre (FoliageTile), nao no chao de uma casa */
    static boolean soil(Block b) {
        return b == Blocks.DIRT || b == Blocks.COARSE_DIRT || b == Blocks.ROOTED_DIRT;
    }

    @Nullable
    static Flora of(BlockState ground, Holder<Biome> biome, BlockPos pos) {
        Block b = ground.getBlock();
        if (b == Blocks.MYCELIUM) return MYCELIUM;
        if (b == Blocks.MOSS_BLOCK) return MOSSY;
        if (b == Blocks.PODZOL) return PODZOL;
        if (b == Blocks.MUD) return MUD;
        if (soil(b)) return biome.value().coldEnoughToSnow(pos) ? null : DIRT;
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
