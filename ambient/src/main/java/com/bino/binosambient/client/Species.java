package com.bino.binosambient.client;

import net.minecraft.core.BlockPos;
import net.minecraft.core.Holder;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.sounds.SoundEvent;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.tags.BiomeTags;
import net.minecraft.util.Mth;
import net.minecraft.util.RandomSource;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.biome.Biome;
import net.minecraft.world.level.biome.Biomes;
import net.neoforged.neoforge.common.Tags;
import org.jetbrains.annotations.Nullable;

// Os passaros. Um passaro novo = uma linha aqui, um lugar em pick() (pousa) ou sky() (passa no alto), o modelo e a pintura em tools/ambient/gen_critters.py e o canto em gen_sounds.py.
enum Species {
    //        modelo       tamanho voo      pouso   bando  foge  veloc. asa   postura altura  canto (0 = so pousado)
    SPARROW("sparrow",      .46f, Fly.BURST, Rest.ANY,    4, 9,  7, .34f, 2.2f, .55f,  7, "sparrow",   160, false),   // pardal
    ROBIN("robin",          .50f, Fly.BURST, Rest.ANY,    1, 3,  7, .34f, 1.9f, .60f,  8, "robin",     140, false),   // sabia
    THRUSH("thrush",        .50f, Fly.BURST, Rest.TREE,   1, 2,  8, .34f, 1.9f, .60f,  8, "thrush",    170, false),
    CHICKADEE("chickadee",  .42f, Fly.BURST, Rest.TREE,   3, 6,  5, .32f, 2.3f, .50f,  7, "chickadee", 110, false),   // chapim
    JAY("jay",              .56f, Fly.BURST, Rest.TREE,   1, 4,  9, .36f, 1.3f, .55f,  9, "jay",       200, true),    // gaio
    SWALLOW("swallow",      .44f, Fly.DART,  Rest.NONE,   4, 9,  0, .46f, 1.7f, .30f,  5, null,          0, false),   // andorinha
    CROW("crow",            .62f, Fly.FLAP,  Rest.ANY,    3, 8, 11, .36f, .72f, .45f, 13, "crow",      150, true),    // corvo
    GULL("gull",            .66f, Fly.GLIDE, Rest.SHORE,  3, 8,  8, .34f, .55f, .12f, 11, "gull",      110, true),    // gaivota
    OWL("owl",              .60f, Fly.GLIDE, Rest.TREE,   1, 1,  6, .28f, .60f, 1.20f, 8, "owl",       260, false),   // coruja
    MACAW("macaw",          .60f, Fly.FLAP,  Rest.TREE,   2, 6,  8, .40f, .95f, .95f, 11, "macaw",     120, true),    // arara-vermelha
    MACAW_BLUE("macaw",     .60f, Fly.FLAP,  Rest.TREE,   2, 4,  8, .40f, .95f, .95f, 11, "macaw",     140, true),    // arara-caninde
    TOUCAN("toucan",        .58f, Fly.BURST, Rest.TREE,   2, 4,  8, .34f, 1.2f, .70f,  9, "toucan",    150, false),   // tucano
    VULTURE("vulture",      .95f, Fly.SOAR,  Rest.NONE,   2, 6,  0, .32f, .40f, .70f, 30, null,          0, true),    // urubu
    EAGLE("eagle",         1.00f, Fly.SOAR,  Rest.NONE,   1, 2,  0, .38f, .42f, .80f, 30, "eagle",     500, true),    // aguia
    EGRET("egret",          .74f, Fly.FLAP,  Rest.SHORE,  1, 4, 10, .30f, .50f, .10f,  7, null,          0, false),   // garca
    CRANE("crane",         1.00f, Fly.WEDGE, Rest.NONE,   7, 13, 0, .42f, .42f, .10f, 34, "crane",      90, true);    // grou, so em sky()

    /** BURST = rajadas de asa; FLAP = bate sempre; GLIDE = bate e plana; DART = caca no ar; SOAR = plana em circulos; WEDGE = passa em V */
    enum Fly { BURST, FLAP, GLIDE, DART, SOAR, WEDGE }
    /** onde pousa. ANY = arvore, cerca, telhado ou chao */
    enum Rest { NONE, TREE, ANY, SHORE }

    final String model;
    final float scale, speed, beat, upright;
    final Fly fly;
    final Rest rest;
    final int min, max, alarm, height, songGap;
    final boolean callsInFlight;
    final ResourceLocation texture = Models.texture(name().toLowerCase(java.util.Locale.ROOT));
    @Nullable final SoundEvent song;
    final float songPitch;

    Species(String model, float scale, Fly fly, Rest rest, int min, int max, int alarm, float speed, float beat, float upright, int height,
            @Nullable String song, int songGap, boolean callsInFlight) {
        this.model = model; this.scale = scale; this.fly = fly; this.rest = rest; this.min = min; this.max = max; this.alarm = alarm;
        this.speed = speed; this.beat = beat; this.upright = upright; this.height = height; this.songGap = songGap; this.callsInFlight = callsInFlight;
        // a arara usa a voz do papagaio do jogo; o tucano coaxa, parecido com um corvo mais agudo
        this.song = song == null ? null : song.equals("macaw") ? SoundEvents.PARROT_AMBIENT : Soundscape.sound(song.equals("toucan") ? "crow" : song);
        songPitch = "macaw".equals(song) ? 0.8f : "toucan".equals(song) ? 1.35f : 1;
    }

    boolean longLegs() { return this == EGRET || this == CRANE; }

    boolean awake(long time) { return this == OWL ? time > 12800 && time < 22800 : time > 22600 || time < 13000; }

    /** quem costuma viver aqui a esta hora; null = ninguem */
    @Nullable
    static Species pick(Level level, BlockPos pos, RandomSource r) {
        Holder<Biome> b = level.getBiome(pos);
        long time = level.getDayTime() % 24000;
        boolean cold = b.value().coldEnoughToSnow(pos) || b.is(Tags.Biomes.IS_SNOWY);
        boolean woods = b.is(BiomeTags.IS_FOREST) || b.is(BiomeTags.IS_TAIGA);
        if (time > 13000 && time < 22600) return woods && r.nextInt(3) > 0 ? OWL : null;
        boolean dry = b.is(Tags.Biomes.IS_DESERT) || b.is(BiomeTags.IS_BADLANDS), jungle = b.is(BiomeTags.IS_JUNGLE);
        if (jungle) return of(r, MACAW, 3, MACAW_BLUE, 2, TOUCAN, 3);
        if (dry) return b.is(BiomeTags.IS_BADLANDS) ? of(r, VULTURE, 3, CROW, 2) : VULTURE;
        if (b.is(BiomeTags.IS_SAVANNA)) return of(r, VULTURE, 2, SPARROW, 2, SWALLOW, 2);
        if (b.is(Tags.Biomes.IS_SWAMP)) return of(r, EGRET, 4, CROW, 1, SWALLOW, 1);
        if (b.is(BiomeTags.IS_OCEAN) || b.is(BiomeTags.IS_BEACH) || b.is(Tags.Biomes.IS_MUSHROOM)) return GULL;
        if (b.is(BiomeTags.IS_RIVER)) return cold ? CROW : of(r, EGRET, 2, SWALLOW, 2, SPARROW, 1);
        if (b.is(BiomeTags.IS_MOUNTAIN) && !b.is(Biomes.MEADOW) && !b.is(Biomes.CHERRY_GROVE)) return of(r, EAGLE, 3, CROW, 2);
        if (cold) return of(r, CHICKADEE, 4, CROW, 2, JAY, 1);
        if (b.is(BiomeTags.IS_TAIGA)) return of(r, THRUSH, 3, CHICKADEE, 3, JAY, 2, CROW, 1);
        if (b.is(Biomes.DARK_FOREST)) return of(r, CROW, 3, THRUSH, 2, JAY, 1);
        if (woods || b.is(Biomes.CHERRY_GROVE)) return of(r, ROBIN, 3, CHICKADEE, 2, JAY, 2, SPARROW, 1);
        return of(r, SPARROW, 4, SWALLOW, 3, ROBIN, 1, CROW, 1);
    }

    /** quem passa voando por cima daqui a esta hora; null = ninguem */
    @Nullable
    static Species sky(Level level, BlockPos pos, RandomSource r) {
        Holder<Biome> b = level.getBiome(pos);
        long time = level.getDayTime() % 24000;
        if (!CROW.awake(time)) return null;
        boolean cold = b.value().coldEnoughToSnow(pos) || b.is(Tags.Biomes.IS_SNOWY);
        if (b.is(BiomeTags.IS_JUNGLE)) return of(r, MACAW, 3, MACAW_BLUE, 3, TOUCAN, 1, VULTURE, 1);
        if (b.is(Tags.Biomes.IS_DESERT) || b.is(BiomeTags.IS_BADLANDS)) return of(r, VULTURE, 3, CROW, 2);
        if (r.nextInt(time > 11000 || time < 1200 ? 3 : 12) == 0) return CRANE;
        if (b.is(BiomeTags.IS_SAVANNA)) return of(r, VULTURE, 2, SWALLOW, 2, EGRET, 2);
        if (b.is(BiomeTags.IS_OCEAN) || b.is(BiomeTags.IS_BEACH) || b.is(Tags.Biomes.IS_MUSHROOM)) return GULL;
        if (cold) return of(r, CROW, 3, EAGLE, 1);
        if (b.is(Tags.Biomes.IS_SWAMP) || b.is(BiomeTags.IS_RIVER)) return of(r, EGRET, 3, SWALLOW, 2, CROW, 1);
        if (b.is(BiomeTags.IS_MOUNTAIN)) return of(r, EAGLE, 2, CROW, 2, SWALLOW, 1);
        return of(r, SWALLOW, 3, CROW, 3, SPARROW, 2, EGRET, 1, EAGLE, 1, VULTURE, 1);
    }

    /** altura de quem passa: os grandes vao mais alto */
    int passing() { return 10 + Math.round(scale * 22); }

    /** sorteio com pesos: especie, peso, especie, peso... */
    private static Species of(RandomSource r, Object... table) {
        int sum = 0;
        for (int i = 1; i < table.length; i += 2) sum += (int) table[i];
        int k = r.nextInt(sum), i = 0;
        while ((k -= (int) table[i + 1]) >= 0) i += 2;
        return (Species) table[i];
    }

    int flock(RandomSource r, float amount) { return max == 1 ? 1 : Mth.clamp(Math.round(Mth.nextInt(r, min, max) * amount), 1, 24); }
}
