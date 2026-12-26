package com.bino.binosnatural;

import net.neoforged.neoforge.common.ModConfigSpec;

// Opcoes do Natural+. COMMON (servidor e cliente precisam concordar): riachos e correnteza. CLIENT: o desenho.
public final class NaturalConfig {
    private NaturalConfig() {}

    public static final ModConfigSpec COMMON_SPEC, CLIENT_SPEC;
    private static final ModConfigSpec.BooleanValue STREAMS, LAKES, RIVERS, OVERFLOW, BOATS, SPRAY, DEBRIS, VANILLA_SPRAY;
    private static final ModConfigSpec.DoubleValue STREAM_DENSITY, STREAM_WIDTH, BANK_PLANTS;
    private static final ModConfigSpec.IntValue SPRAY_RANGE;
    private static final ModConfigSpec.BooleanValue FOLIAGE, PLANTS, TRAIL, LIFE, EXTRAS, SHADOWS, AUTO;
    private static final ModConfigSpec.BooleanValue BLEND, SKY, SKY_SHADERS, WATER_COLORS;
    private static final ModConfigSpec.DoubleValue DENSITY, HEIGHT, WIND;
    private static final ModConfigSpec.IntValue DISTANCE, RECOVER;

    static {
        ModConfigSpec.Builder b = new ModConfigSpec.Builder();
        b.push("agua");
        STREAMS = b.comment("Riachos que descem o relevo ate o mar, um rio ou um lago (so em chunks novos)").translation("binosnatural.config.streams").define("riachos", true);
        STREAM_DENSITY = b.comment("Quantidade de riachos (1 = normal). Mude antes de criar o mundo").translation("binosnatural.config.stream_density").defineInRange("quantidade", 1.0, 0.1, 4.0);
        STREAM_WIDTH = b.comment("Largura dos riachos (1 = normal)").translation("binosnatural.config.stream_width").defineInRange("largura", 1.0, 0.5, 2.5);
        LAKES = b.comment("Lagos e lagoas em alturas diferentes, no caminho e no fim dos riachos").translation("binosnatural.config.lakes").define("lagos", true);
        RIVERS = b.comment("Os rios do jogo correm para o oceano (so em chunks novos)").translation("binosnatural.config.rivers").define("riosCorrem", true);
        BANK_PLANTS = b.comment("Plantas nas margens e no fundo dos riachos (1 = normal, 0 = nenhuma)").translation("binosnatural.config.bank_plants").defineInRange("plantasNaMargem", 1.0, 0.0, 3.0);
        OVERFLOW = b.comment("A agua corrente continua por cima de agua parada, em vez de parar na primeira fonte").translation("binosnatural.config.overflow").define("aguaPorCimaDeAgua", true);
        BOATS = b.comment("O barco sobe quedas de ate 3 blocos em vez de afundar nelas").translation("binosnatural.config.boats").define("barcoSobeQueda", true);
        b.pop();
        COMMON_SPEC = b.build();

        ModConfigSpec.Builder c = new ModConfigSpec.Builder();
        c.push("agua");
        SPRAY = c.comment("Respingos e espuma nas quedas e curvas").translation("binosnatural.config.water_spray").define("respingos", true);
        DEBRIS = c.comment("Folhas e galhos descendo com a correnteza").translation("binosnatural.config.water_debris").define("folhasNaAgua", true);
        VANILLA_SPRAY = c.comment("Respingos tambem em quedas de agua fora dos riachos").translation("binosnatural.config.water_vanilla").define("respingosEmTodaAgua", true);
        SPRAY_RANGE = c.comment("Ate quantos blocos os respingos aparecem").translation("binosnatural.config.water_range").defineInRange("alcanceDosRespingos", 64, 16, 128);
        c.pop();
        c.push("folhagem");
        FOLIAGE = c.comment("Grama e plantas 3D em cima do chao").translation("binosnatural.config.foliage").define("folhagem", true);
        DENSITY = c.comment("Quantidade de grama (1 = normal). Menos = mais FPS").translation("binosnatural.config.foliage_density").defineInRange("quantidade", 1.0, 0.2, 2.0);
        HEIGHT = c.comment("Altura da grama (1 = normal)").translation("binosnatural.config.foliage_height").defineInRange("altura", 1.0, 0.4, 1.8);
        DISTANCE = c.comment("Ate quantos blocos a grama aparece. Menos = mais FPS").translation("binosnatural.config.foliage_distance").defineInRange("distancia", 64, 16, 160);
        WIND = c.comment("Forca do vento na grama (sem shaderpack; com shaderpack o vento e' o dele)").translation("binosnatural.config.foliage_wind").defineInRange("vento", 1.0, 0.0, 2.0);
        PLANTS = c.comment("As plantas do jogo (grama alta, flores, plantacoes) tambem balancam e deitam").translation("binosnatural.config.foliage_plants").define("plantasDoJogo", true);
        TRAIL = c.comment("A grama deita quando alguem passa").translation("binosnatural.config.foliage_trail").define("rastro", true);
        RECOVER = c.comment("Segundos ate a grama amassada levantar").translation("binosnatural.config.foliage_recover").defineInRange("levantaEm", 8, 1, 60);
        LIFE = c.comment("Polen, sementes, borboletas, vaga-lumes e pedacinhos de grama").translation("binosnatural.config.foliage_particles").define("particulas", true);
        EXTRAS = c.comment("Flores, trevos, cogumelos, juncos e coberturas do chao de cada bioma").translation("binosnatural.config.foliage_extras").define("plantasDoBioma", true);
        AUTO = c.comment("Quando o FPS cai abaixo de 50, a folhagem detalhada fica mais perto sozinha").translation("binosnatural.config.foliage_auto").define("qualidadeAutomatica", true);
        SHADOWS = c.comment("Com shaderpack: a grama nova tambem faz sombra (pesa mais)").translation("binosnatural.config.foliage_shadows").define("sombra", false);
        c.pop();
        c.push("terreno");
        BLEND = c.comment("As beiradas dos blocos naturais se misturam. Desligar = chunks mais leves").translation("binosnatural.config.blend").define("transicaoEntreBlocos", true);
        c.pop();
        c.push("ceu");
        SKY = c.comment("Ceu de anime: azul forte e nuvens pintadas (some na chuva)").translation("binosnatural.config.sky").define("ceuDeAnime", true);
        SKY_SHADERS = c.comment("Ceu de anime tambem com shaderpack (Iris). Desligue para ver o ceu do shaderpack.")
                .translation("binosnatural.config.sky_shaders").define("ceuComShader", true);
        WATER_COLORS = c.comment("A cor da agua muda conforme o bioma").translation("binosnatural.config.water_colors").define("aguaPorBioma", true);
        c.pop();
        CLIENT_SPEC = c.build();
    }

    private static boolean get(ModConfigSpec spec, ModConfigSpec.BooleanValue v, boolean def) {
        try { return spec.isLoaded() ? v.get() : def; } catch (Throwable t) { return def; }
    }

    private static double get(ModConfigSpec.DoubleValue v) {
        try { return COMMON_SPEC.isLoaded() ? v.get() : 1; } catch (Throwable t) { return 1; }
    }

    public static boolean streams() { return get(COMMON_SPEC, STREAMS, true); }
    public static boolean lakes() { return get(COMMON_SPEC, LAKES, true); }
    public static boolean riversFlow() { return get(COMMON_SPEC, RIVERS, true); }
    public static boolean overflow() { return get(COMMON_SPEC, OVERFLOW, true); }
    public static boolean boatsClimb() { return get(COMMON_SPEC, BOATS, true); }
    public static double streamDensity() { return get(STREAM_DENSITY); }
    public static double streamWidth() { return get(STREAM_WIDTH); }
    public static double bankPlants() { return get(BANK_PLANTS); }
    public static boolean spray() { return get(CLIENT_SPEC, SPRAY, false); }
    public static boolean debris() { return get(CLIENT_SPEC, DEBRIS, false); }
    public static boolean vanillaSpray() { return get(CLIENT_SPEC, VANILLA_SPRAY, false); }
    public static int sprayRange() { return SPRAY_RANGE.get(); }
    public static boolean blend() { return get(CLIENT_SPEC, BLEND, true); }
    public static boolean sky() { return get(CLIENT_SPEC, SKY, false); }
    public static boolean waterColors() { return get(CLIENT_SPEC, WATER_COLORS, true); }
    public static boolean skyWithShaders() { return get(CLIENT_SPEC, SKY_SHADERS, true); }

    /** opcoes da folhagem, todas juntas (desligada antes de o arquivo de opcoes carregar) */
    public static FoliageOptions foliage() {
        if (!CLIENT_SPEC.isLoaded()) return FoliageOptions.OFF;
        return new FoliageOptions(FOLIAGE.get(), DENSITY.get().floatValue(), HEIGHT.get().floatValue(), DISTANCE.get(), WIND.get().floatValue(), PLANTS.get(),
                TRAIL.get(), RECOVER.get(), LIFE.get(), EXTRAS.get(), SHADOWS.get(), AUTO.get());
    }

    public record FoliageOptions(boolean on, float density, float height, int distance, float wind, boolean plants, boolean trail, int recover,
                                 boolean particles, boolean biomePlants, boolean shadows, boolean auto) {
        static final FoliageOptions OFF = new FoliageOptions(false, 1, 1, 64, 1, false, false, 8, false, false, false, false);
    }
}
