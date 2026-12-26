package com.bino.binosambient;

import net.neoforged.neoforge.common.ModConfigSpec;
import net.neoforged.neoforge.common.ModConfigSpec.BooleanValue;
import net.neoforged.neoforge.common.ModConfigSpec.DoubleValue;

public final class AmbientConfig {
    private AmbientConfig() {}

    static final ModConfigSpec SPEC;
    private static final BooleanValue BIRDS, INSECTS, FIREFLIES, FISH, DESERT, LEAVES, PRINTS;
    private static final DoubleValue FLOCKS, SWARM, VOLUME;

    static {
        ModConfigSpec.Builder b = new ModConfigSpec.Builder();
        BIRDS = b.comment("Passaros em bandos").translation("binosambient.config.birds").define("passaros", true);
        FLOCKS = b.comment("Quantidade de passaros (1 = normal)").translation("binosambient.config.flocks").defineInRange("quantidadeDePassaros", 1.0, 0.3, 3.0);
        INSECTS = b.comment("Borboletas, libelulas, gafanhotos, besouros e os bichos de caverna").translation("binosambient.config.insects").define("insetos", true);
        FIREFLIES = b.comment("Vaga-lumes").translation("binosambient.config.fireflies").define("vagalumes", true);
        SWARM = b.comment("Quantidade de insetos e vaga-lumes (1 = normal)").translation("binosambient.config.swarm").defineInRange("quantidadeDeInsetos", 1.0, 0.3, 3.0);
        FISH = b.comment("Peixes que pulam da agua").translation("binosambient.config.fish").define("peixes", true);
        DESERT = b.comment("Arbustos rolando, areia no vento e redemoinhos").translation("binosambient.config.desert").define("deserto", true);
        LEAVES = b.comment("Folhas caindo das arvores. Com o Christmas+ instalado, valem as dele").translation("binosambient.config.leaves").define("folhas", true);
        PRINTS = b.comment("Pegadas na areia e na lama").translation("binosambient.config.prints").define("pegadas", true);
        VOLUME = b.comment("Volume dos cantos, grilos e chamados (0 = mudo)").translation("binosambient.config.volume").defineInRange("volume", 0.7, 0.0, 1.0);
        SPEC = b.build();
    }

    public static boolean loaded() { return SPEC.isLoaded(); }
    public static boolean birds() { return BIRDS.get(); }
    public static boolean insects() { return INSECTS.get(); }
    public static boolean fireflies() { return FIREFLIES.get(); }
    public static boolean fish() { return FISH.get(); }
    public static boolean desert() { return DESERT.get(); }
    public static boolean leaves() { return LEAVES.get(); }
    public static boolean prints() { return PRINTS.get(); }
    public static float flocks() { return FLOCKS.get().floatValue(); }
    public static float swarm() { return SWARM.get().floatValue(); }
    /** 0.35: as gravacoes sao fortes; aqui, e nao no padrao da opcao, para valer em quem ja tem o arquivo salvo */
    public static float volume() { return VOLUME.get().floatValue() * 0.35f; }
}
