package com.bino.binoscinema;

import net.neoforged.neoforge.common.ModConfigSpec;

// Opcoes do Cinema+ (config/binoscinema-client.toml e a tela de opcoes do mod)
public final class CinemaConfig {
    private CinemaConfig() {}

    public enum Preset { SUBTLE, CINEMA, DRAMATIC }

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

    public static final ModConfigSpec SPEC = B.build();

    public static boolean dof() { return SPEC.isLoaded() ? DOF.get() : true; }
    public static Preset preset() { return SPEC.isLoaded() ? PRESET.get() : Preset.CINEMA; }
    public static boolean bokeh() { return SPEC.isLoaded() ? BOKEH.get() : true; }
    public static boolean nearBlur() { return SPEC.isLoaded() ? NEAR_BLUR.get() : true; }
    public static boolean thirdPersonOnPlayer() { return SPEC.isLoaded() ? THIRD_PERSON_ON_PLAYER.get() : true; }
}
