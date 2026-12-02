package com.bino.binosnatural;

import net.neoforged.neoforge.common.ModConfigSpec;

// Opcoes do Natural+. COMMON (servidor e cliente precisam concordar): ondas e fisica. CLIENT: o desenho.
public final class NaturalConfig {
    private NaturalConfig() {}

    public static final ModConfigSpec COMMON_SPEC, CLIENT_SPEC;
    private static final ModConfigSpec.BooleanValue WAVES, PHYSICS, STORM_EJECT;
    private static final ModConfigSpec.BooleanValue OCEAN_RENDER, OCEAN_SHADERS;
    private static final ModConfigSpec.DoubleValue WAVE_SCALE;

    static {
        ModConfigSpec.Builder b = new ModConfigSpec.Builder();
        b.push("mar");
        WAVES = b.comment("Ondas no mar (mudam com o clima: calmo, chuva, tempestade)").translation("binosnatural.config.waves").define("ondas", true);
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
        CLIENT_SPEC = c.build();
    }

    private static boolean get(ModConfigSpec spec, ModConfigSpec.BooleanValue v, boolean def) {
        try { return spec.isLoaded() ? v.get() : def; } catch (Throwable t) { return def; }
    }

    public static boolean waves() { return get(COMMON_SPEC, WAVES, true); }
    public static boolean physics() { return get(COMMON_SPEC, PHYSICS, true); }
    public static boolean stormEject() { return get(COMMON_SPEC, STORM_EJECT, true); }
    public static boolean oceanRender() { return get(CLIENT_SPEC, OCEAN_RENDER, true); }
    public static boolean oceanWithShaders() { return get(CLIENT_SPEC, OCEAN_SHADERS, true); }
    public static double waveScale() {
        try { return COMMON_SPEC.isLoaded() ? WAVE_SCALE.get() : 1.0; } catch (Throwable t) { return 1.0; }
    }
}
