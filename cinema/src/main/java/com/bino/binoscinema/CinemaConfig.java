package com.bino.binoscinema;

import net.neoforged.neoforge.common.ModConfigSpec;

// Opcoes do Cinema+ (config/binoscinema-client.toml e a tela de opcoes do mod)
public final class CinemaConfig {
    private CinemaConfig() {}

    public enum Preset { SUBTLE, CINEMA, DRAMATIC }
    public enum ColorStyle { NATURAL, WARM, COLD, FADED, NOIR, SEPIA }

    private static final ModConfigSpec.Builder B = new ModConfigSpec.Builder();

    // (04/12) primeira opcao da tela: liga/desliga o mod inteiro (desligado = jogo normal, nenhum efeito nem camera)
    public static final ModConfigSpec.BooleanValue ENABLED = B.define("enabled", true);

    // profundidade de campo ligada
    public static final ModConfigSpec.BooleanValue DOF = B.define("depthOfField", true);
    // forca: Sutil / Cinema / Dramatico
    public static final ModConfigSpec.EnumValue<Preset> PRESET = B.defineEnum("preset", Preset.SUBTLE);   // (30/11) comeca no Sutil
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
    // (30/11) brilho suave em volta das luzes no escuro (tochas, lanternas, lava, lua)
    public static final ModConfigSpec.IntValue HALOS = B.defineInRange("lightHalos", 50, 0, 100);
    // (30/11) o ar ondula sobre lava, fogo, fogueira e magma, e ao longe no deserto ao meio-dia
    public static final ModConfigSpec.BooleanValue HEAT_HAZE = B.define("heatHaze", true);

    // ---- cameras de cinema (30/11)
    public static final ModConfigSpec.BooleanValue CAMERA_TILT = B.define("cameraTilt", true);
    public static final ModConfigSpec.BooleanValue DEATH_CAM = B.define("deathCamera", true);
    public static final ModConfigSpec.BooleanValue DEATH_SLOWMO = B.define("deathSlowMotion", true);
    public static final ModConfigSpec.BooleanValue RESPAWN_CAM = B.define("respawnCamera", true);
    public static final ModConfigSpec.BooleanValue JOIN_CAM = B.define("joinCamera", true);
    public static final ModConfigSpec.BooleanValue TELEPORT_CAM = B.define("teleportCamera", true);
    public static final ModConfigSpec.BooleanValue SLEEP_CAM = B.define("sleepCamera", true);
    public static final ModConfigSpec.BooleanValue VIEWPOINT_CAM = B.define("viewpointCamera", true);
    public static final ModConfigSpec.BooleanValue TRADE_CAM = B.define("tradeCamera", true);
    public static final ModConfigSpec.BooleanValue AFK_CAM = B.define("afkCamera", true);
    public static final ModConfigSpec.IntValue AFK_SECONDS = B.defineInRange("afkSeconds", 120, 15, 1800);
    public static final ModConfigSpec.BooleanValue ELYTRA_CAM = B.define("elytraCamera", true);
    public static final ModConfigSpec.BooleanValue PHOTO_MOMENT = B.define("advancementPhoto", true);

    public static final ModConfigSpec SPEC = B.build();

    public static boolean enabled() { return !SPEC.isLoaded() || ENABLED.get(); }
    private static int i(ModConfigSpec.IntValue v, int d) { return !enabled() ? 0 : SPEC.isLoaded() ? v.get() : d; }
    private static boolean b(ModConfigSpec.BooleanValue v) { return enabled() && (!SPEC.isLoaded() || v.get()); }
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
    public static float halos() { return i(HALOS, 50) / 100f; }
    public static boolean heatHaze() { return b(HEAT_HAZE); }
    public static boolean cameraTilt() { return b(CAMERA_TILT); }
    public static boolean deathCam() { return b(DEATH_CAM); }
    public static boolean deathSlowMo() { return b(DEATH_SLOWMO); }
    public static boolean respawnCam() { return b(RESPAWN_CAM); }
    public static boolean joinCam() { return b(JOIN_CAM); }
    public static boolean teleportCam() { return b(TELEPORT_CAM); }
    public static boolean sleepCam() { return b(SLEEP_CAM); }
    public static boolean viewpointCam() { return b(VIEWPOINT_CAM); }
    public static boolean tradeCam() { return b(TRADE_CAM); }
    public static boolean afkCam() { return b(AFK_CAM); }
    public static int afkSeconds() { return SPEC.isLoaded() ? AFK_SECONDS.get() : 120; }
    public static boolean elytraCam() { return b(ELYTRA_CAM); }
    public static boolean photoMoment() { return b(PHOTO_MOMENT); }

    public static boolean dof() { return b(DOF); }
    public static Preset preset() { return SPEC.isLoaded() ? PRESET.get() : Preset.SUBTLE; }
    public static boolean bokeh() { return b(BOKEH); }
    public static boolean nearBlur() { return b(NEAR_BLUR); }
    public static boolean thirdPersonOnPlayer() { return b(THIRD_PERSON_ON_PLAYER); }
}
