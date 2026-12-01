package com.bino.binoscinema;

import net.neoforged.neoforge.common.ModConfigSpec;

// Opcoes do Cinema+ (config/binoscinema-client.toml e a tela de opcoes do mod)
public final class CinemaConfig {
    private CinemaConfig() {}

    public enum Preset { SUBTLE, CINEMA, DRAMATIC }
    public enum ColorStyle { NATURAL, WARM, COLD, FADED, NOIR, SEPIA }

    private static final ModConfigSpec.Builder B = new ModConfigSpec.Builder();

    // profundidade de campo ligada
    public static final ModConfigSpec.BooleanValue DOF = B.define("depthOfField", true);
    // forca: Sutil / Cinema / Dramatico
    public static final ModConfigSpec.EnumValue<Preset> PRESET = B.defineEnum("preset", Preset.CINEMA);
    // pontos de luz desfocados viram bolinhas brilhantes (como lente de camera)
    public static final ModConfigSpec.BooleanValue BOKEH = B.define("bokeh", true);
    // o que esta mais perto que o foco tambem desfoca
    public static final ModConfigSpec.BooleanValue NEAR_BLUR = B.define("nearBlur", true);
    // em terceira pessoa (F5) o foco fica no proprio personagem
    public static final ModConfigSpec.BooleanValue THIRD_PERSON_ON_PLAYER = B.define("thirdPersonFocusOnPlayer", true);

    // ---- efeitos de filme (30/11)
    public static final ModConfigSpec.IntValue GRAIN = B.defineInRange("filmGrain", 20, 0, 100);
    public static final ModConfigSpec.IntValue VIGNETTE = B.defineInRange("vignette", 35, 0, 100);
    public static final ModConfigSpec.EnumValue<ColorStyle> COLOR = B.defineEnum("colorStyle", ColorStyle.NATURAL);
    public static final ModConfigSpec.BooleanValue BIOME_COLOR = B.define("biomeColor", true);
    public static final ModConfigSpec.IntValue MOTION_BLUR = B.defineInRange("motionBlur", 30, 0, 100);
    public static final ModConfigSpec.IntValue CHROMATIC = B.defineInRange("chromaticAberration", 20, 0, 100);
    public static final ModConfigSpec.BooleanValue LENS_FLARE = B.define("lensFlare", true);
    public static final ModConfigSpec.BooleanValue AUTO_EXPOSURE = B.define("autoExposure", true);
    public static final ModConfigSpec.BooleanValue CAMERA_SHAKE = B.define("cameraShake", true);
    public static final ModConfigSpec.BooleanValue SPYGLASS = B.define("betterSpyglass", true);
    // lente molhada (saindo da agua, chuva olhando para cima) e congelando nas bordas (frio extremo)
    public static final ModConfigSpec.BooleanValue LENS_WEATHER = B.define("lensWeather", true);
    // pouca vida: cores somem e a borda pulsa vermelha com o coracao
    public static final ModConfigSpec.BooleanValue LOW_HEALTH = B.define("lowHealthEffect", true);

    public static final ModConfigSpec SPEC = B.build();

    private static int i(ModConfigSpec.IntValue v, int d) { return SPEC.isLoaded() ? v.get() : d; }
    private static boolean b(ModConfigSpec.BooleanValue v) { return !SPEC.isLoaded() || v.get(); }
    public static float grain() { return i(GRAIN, 20) / 100f; }
    public static float vignette() { return i(VIGNETTE, 35) / 100f; }
    public static ColorStyle colorStyle() { return SPEC.isLoaded() ? COLOR.get() : ColorStyle.NATURAL; }
    public static boolean biomeColor() { return b(BIOME_COLOR); }
    public static float motionBlur() { return i(MOTION_BLUR, 30) / 100f; }
    public static float chromatic() { return i(CHROMATIC, 20) / 100f; }
    public static boolean lensFlare() { return b(LENS_FLARE); }
    public static boolean autoExposure() { return b(AUTO_EXPOSURE); }
    public static boolean cameraShake() { return b(CAMERA_SHAKE); }
    public static boolean spyglass() { return b(SPYGLASS); }
    public static boolean lensWeather() { return b(LENS_WEATHER); }
    public static boolean lowHealth() { return b(LOW_HEALTH); }

    public static boolean dof() { return SPEC.isLoaded() ? DOF.get() : true; }
    public static Preset preset() { return SPEC.isLoaded() ? PRESET.get() : Preset.CINEMA; }
    public static boolean bokeh() { return SPEC.isLoaded() ? BOKEH.get() : true; }
    public static boolean nearBlur() { return SPEC.isLoaded() ? NEAR_BLUR.get() : true; }
    public static boolean thirdPersonOnPlayer() { return SPEC.isLoaded() ? THIRD_PERSON_ON_PLAYER.get() : true; }
}
