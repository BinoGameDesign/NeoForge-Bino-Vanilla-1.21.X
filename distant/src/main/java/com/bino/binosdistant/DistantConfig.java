package com.bino.binosdistant;

import net.neoforged.fml.ModList;
import net.neoforged.neoforge.common.ModConfigSpec;

public final class DistantConfig {
    private DistantConfig() {}

    /** sharp = quantas vezes o proprio tamanho um pedaco precisa estar longe para ser desenhado sem dividir */
    public enum Quality {
        BAIXA(1), MEDIA(1.6f), ALTA(2.4f), ABSURDA(4);
        public final float sharp;
        Quality(float sharp) { this.sharp = sharp; }
    }

    static final ModConfigSpec SPEC;
    private static final ModConfigSpec.BooleanValue ON, GENERATE, AUTO, HAZE, PACK_FAR;
    private static final ModConfigSpec.IntValue DISTANCE, THREADS;
    private static final ModConfigSpec.EnumValue<Quality> QUALITY;
    private static final ModConfigSpec.DoubleValue CLARITY;

    static {
        ModConfigSpec.Builder b = new ModConfigSpec.Builder();
        ON = b.comment("Liga o Distant+. Ligado, a distancia extra do Vanilla+ fica desligada").translation("binosdistant.config.on").define("ligado", true);
        b.push("terreno");
        DISTANCE = b.comment("Ate onde enxergar, em chunks (256 = 4 km, 512 = 8 km)").translation("binosdistant.config.distance").defineInRange("distancia", 256, 32, 512);
        QUALITY = b.comment("Detalhe do terreno distante").translation("binosdistant.config.quality").defineEnum("qualidade", Quality.ALTA);
        AUTO = b.comment("FPS baixo: o terreno distante fica mais simples sozinho. FPS sobrando: fica mais detalhado").translation("binosdistant.config.auto").define("qualidadeAutomatica", true);
        GENERATE = b.comment("Um jogador: estima pela semente o terreno que ninguem visitou (nao cria chunks)").translation("binosdistant.config.generate").define("terrenoNaoVisitado", true);
        THREADS = b.comment("Quantos nucleos do processador usar em segundo plano (0 = automatico)").translation("binosdistant.config.threads").defineInRange("nucleos", 0, 0, 12);
        b.pop();
        b.push("nevoa");
        HAZE = b.comment("Nevoa da visao humana. Com shaderpack, so com o ceu do Natural+ ligado; senao a nevoa e' a do shaderpack").translation("binosdistant.config.haze").define("nevoa", true);
        CLARITY = b.comment("Limpeza do ar: maior = enxerga mais longe").translation("binosdistant.config.clarity").defineInRange("arLimpo", 1.0, 0.2, 5.0);
        PACK_FAR = b.comment("Diz ao shaderpack que a distancia do jogo e' a do Distant+, para a nevoa dele nao tapar o terreno distante").translation("binosdistant.config.pack_far").define("distanciaNoShader", true);
        b.pop();
        SPEC = b.build();
    }

    // outro mod que desenha o terreno distante: os dois desenhariam a mesma coisa
    private static final boolean RIVAL = ModList.get().isLoaded("distanthorizons") || ModList.get().isLoaded("voxy");

    /** o Vanilla+ (FarTerrain) le isto por reflexao: nao mudar o nome */
    public static boolean on() { return SPEC.isLoaded() && ON.get() && !RIVAL; }

    public static int blocks() { return DISTANCE.get() * 16; }
    public static Quality quality() { return QUALITY.get(); }
    public static boolean auto() { return AUTO.get(); }
    public static boolean generate() { return GENERATE.get(); }
    public static int threads() {
        int n = THREADS.get();
        return n > 0 ? n : Math.clamp(Runtime.getRuntime().availableProcessors() / 4, 1, 4);
    }
    public static boolean haze() { return HAZE.get(); }
    public static float clarity() { return CLARITY.get().floatValue(); }
    public static boolean packFar() { return PACK_FAR.get(); }
}
