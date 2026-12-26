package com.bino.binosnatural;

import net.neoforged.neoforge.common.ModConfigSpec;

// Opcoes do Natural+. COMMON (servidor e cliente precisam concordar): ondas e fisica. CLIENT: o desenho.
public final class NaturalConfig {
    private NaturalConfig() {}

    public static final ModConfigSpec COMMON_SPEC, CLIENT_SPEC;
    private static final ModConfigSpec.BooleanValue WAVES, PHYSICS, STORM_EJECT;
    private static final ModConfigSpec.BooleanValue OCEAN_RENDER, OCEAN_SHADERS;
    private static final ModConfigSpec.DoubleValue WAVE_SCALE;
    private static final ModConfigSpec.BooleanValue FOLIAGE, PLANTS, TRAIL, LIFE, EXTRAS, SHADOWS, AUTO;
    private static final ModConfigSpec.BooleanValue SKY, SKY_SHADERS, SKY_HORIZON;
    private static final ModConfigSpec.DoubleValue DENSITY, HEIGHT, WIND;
    private static final ModConfigSpec.IntValue DISTANCE, RECOVER;

    static {
        ModConfigSpec.Builder b = new ModConfigSpec.Builder();
        b.push("mar");
        WAVES = b.comment("Ondas no mar (mudam com o clima: calmo, chuva, tempestade)").translation("binosnatural.config.waves").define("ondasLigadas", false);   // (24/12) o mar esta guardado: desligado ate ficar pronto
        WAVE_SCALE = b.comment("Tamanho das ondas (1 = normal)").translation("binosnatural.config.wave_scale").defineInRange("tamanhoDasOndas", 1.0, 0.2, 2.0);
        PHYSICS = b.comment("Barcos, jogadores, itens e mobs boiam nas ondas").translation("binosnatural.config.physics").define("boiar", true);
        STORM_EJECT = b.comment("Na tempestade, ondas grandes podem jogar quem esta no barco na agua").translation("binosnatural.config.storm_eject").define("tempestadeDerruba", true);
        b.pop();
        COMMON_SPEC = b.build();

        ModConfigSpec.Builder c = new ModConfigSpec.Builder();
        c.push("mar");
        OCEAN_RENDER = c.comment("Desenhar o mar novo")
                .translation("binosnatural.config.ocean_render").define("desenharMar", true);
        OCEAN_SHADERS = c.comment("Desenhar o mar novo tambem com shaderpack (Iris). Desligue se o mar ficar estranho com o seu shaderpack.")
                .translation("binosnatural.config.ocean_shaders").define("marComShader", true);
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
        c.push("ceu");
        SKY = c.comment("Ceu de anime: azul forte e nuvens pintadas (some na chuva)").translation("binosnatural.config.sky").define("ceuDeAnime", true);
        SKY_SHADERS = c.comment("Ceu de anime tambem com shaderpack (Iris), so de dia. Desligue para ver o ceu do shaderpack.")
                .translation("binosnatural.config.sky_shaders").define("ceuComShader", true);
        SKY_HORIZON = c.comment("Mar e campos pintados depois do fim do terreno").translation("binosnatural.config.sky_horizon").define("horizontePintado", true);
        c.pop();
        CLIENT_SPEC = c.build();
    }

    private static boolean get(ModConfigSpec spec, ModConfigSpec.BooleanValue v, boolean def) {
        try { return spec.isLoaded() ? v.get() : def; } catch (Throwable t) { return def; }
    }

    public static boolean waves() { return get(COMMON_SPEC, WAVES, false); }
    public static boolean physics() { return get(COMMON_SPEC, PHYSICS, true); }
    public static boolean stormEject() { return get(COMMON_SPEC, STORM_EJECT, true); }
    public static boolean oceanRender() { return get(CLIENT_SPEC, OCEAN_RENDER, true); }
    public static boolean oceanWithShaders() { return get(CLIENT_SPEC, OCEAN_SHADERS, true); }
    public static boolean sky() { return get(CLIENT_SPEC, SKY, false); }
    public static boolean skyWithShaders() { return get(CLIENT_SPEC, SKY_SHADERS, true); }
    public static boolean skyHorizon() { return get(CLIENT_SPEC, SKY_HORIZON, true); }
    public static double waveScale() {
        try { return COMMON_SPEC.isLoaded() ? WAVE_SCALE.get() : 1.0; } catch (Throwable t) { return 1.0; }
    }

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
