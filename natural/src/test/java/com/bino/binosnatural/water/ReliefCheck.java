package com.bino.binosnatural.water;

import com.bino.binosnatural.Relief;
import net.minecraft.SharedConstants;
import net.minecraft.core.Holder;
import net.minecraft.core.RegistryAccess;
import net.minecraft.core.registries.Registries;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.RegistryDataLoader;
import net.minecraft.server.Bootstrap;
import net.minecraft.server.RegistryLayer;
import net.minecraft.server.packs.PackLocationInfo;
import net.minecraft.server.packs.PackResources;
import net.minecraft.server.packs.PackType;
import net.minecraft.server.packs.PathPackResources;
import net.minecraft.server.packs.repository.PackSource;
import net.minecraft.server.packs.repository.ServerPacksSource;
import net.minecraft.server.packs.resources.MultiPackResourceManager;
import net.minecraft.world.level.DataPackConfig;
import net.minecraft.world.level.biome.Biome;
import net.minecraft.world.level.biome.MultiNoiseBiomeSource;
import net.minecraft.world.level.biome.MultiNoiseBiomeSourceParameterLists;
import net.minecraft.world.level.levelgen.NoiseGeneratorSettings;
import net.minecraft.world.level.levelgen.RandomState;

import java.nio.file.Path;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.TreeMap;

// Compara o relevo do jogo com o do Natural+, sem abrir o jogo: gradlew :natural:reliefCheck
// Le o datapack pelo mesmo caminho do jogo, entao um erro no JSON tambem aparece aqui.
public final class ReliefCheck {
    private static final int SIDE = 48, STEP = 300;   // quadros por lado e blocos entre eles

    /** os registros do jogo; relief = com o datapack do relevo por cima */
    static RegistryAccess.Frozen registries(boolean relief) {
        List<PackResources> packs = new ArrayList<>(List.of(ServerPacksSource.createVanillaPackSource()));
        if (relief) packs.add(new PathPackResources(new PackLocationInfo("relevo", Component.empty(), PackSource.BUILT_IN, Optional.empty()), Path.of(System.getProperty("relevo"))));
        try (var manager = new MultiPackResourceManager(PackType.SERVER_DATA, packs)) {
            return RegistryDataLoader.load(manager, RegistryLayer.createRegistryAccess().getAccessForLoading(RegistryLayer.WORLDGEN), RegistryDataLoader.WORLDGEN_REGISTRIES);
        }
    }

    private record World(Heights heights, RandomState random, MultiNoiseBiomeSource biomes) {
        static World of(RegistryAccess r, long seed) {
            RandomState random = RandomState.create(r.asGetterLookup(), NoiseGeneratorSettings.OVERWORLD, seed);
            return new World(new Heights(random, r.registryOrThrow(Registries.NOISE_SETTINGS).getOrThrow(NoiseGeneratorSettings.OVERWORLD).noiseSettings()), random,
                    MultiNoiseBiomeSource.createFromPreset(r.registryOrThrow(Registries.MULTI_NOISE_BIOME_SOURCE_PARAMETER_LIST).getHolderOrThrow(MultiNoiseBiomeSourceParameterLists.OVERWORLD)));
        }

        String biome(int x, int y, int z) {
            Holder<Biome> b = biomes.getNoiseBiome(x >> 2, y >> 2, z >> 2, random.sampler());
            return b.unwrapKey().orElseThrow().location().getPath();
        }
    }

    public static void main(String[] args) {
        net.neoforged.fml.loading.LoadingModList.of(List.of(), List.of(), List.of(), List.of(), Map.of());
        SharedConstants.tryDetectVersion();
        Bootstrap.bootStrap();
        String pack = "mod/binosnatural:relevo";   // mundo antigo fica sem o relevo novo; quem ja escolheu, fica como escolheu
        var on = new DataPackConfig(List.of("vanilla", pack), List.of());
        if (!Relief.keepOld(DataPackConfig.DEFAULT).getDisabled().contains(pack) || Relief.keepOld(on) != on) throw new AssertionError("mundo antigo mudaria de relevo");
        RegistryAccess before = registries(false), after = registries(true);
        Map<String, List<double[]>> biomes = new TreeMap<>();
        List<List<double[]>> done = java.util.stream.LongStream.of(1234, 7, 26).parallel().mapToObj(seed -> sample(before, after, seed, biomes)).toList();
        List<double[]> all = done.stream().flatMap(List::stream).toList();
        System.out.println("bioma: % do mapa | altura 5% / meio / 95% no jogo -> no Natural+ | sobe e desce em 96 blocos (meio)");
        for (var e : biomes.entrySet()) {
            List<double[]> v = e.getValue();
            System.out.printf("%-26s %5.1f%% | %4.0f %4.0f %4.0f -> %4.0f %4.0f %4.0f | %3.0f -> %3.0f%n", e.getKey(), 100.0 * v.size() / all.size(),
                    at(v, 0, 0.05), at(v, 0, 0.5), at(v, 0, 0.95), at(v, 1, 0.05), at(v, 1, 0.5), at(v, 1, 0.95), at(v, 2, 0.5), at(v, 3, 0.5));
        }
        for (long seed : new long[]{1234, 7}) System.out.printf("praia, semente %d: %s -> %s%n", seed, beach(World.of(before, seed)), beach(World.of(after, seed)));
        double moved = part(all, d -> d[4] > 0), drowned = part(all, d -> d[7] == 0 && d[0] >= 63 && d[1] < 62), dry = part(all, d -> d[1] >= 62), dryBefore = part(all, d -> d[0] >= 62), cut = part(all, d -> d[1] > 240), cutBefore = part(all, d -> d[0] > 240);
        System.out.printf("longe da costa: bioma diferente %.2f%%, terra que virou agua %.2f%%; mapa seco %.1f%% -> %.1f%%; acima de y 240: %.2f%% -> %.2f%%%n", moved, drowned, dryBefore, dry, cutBefore, cut);
        System.out.printf("tempo por ponto %.0f -> %.0f microssegundos%n", all.stream().mapToDouble(d -> d[5]).average().orElse(0) / 1e3, all.stream().mapToDouble(d -> d[6]).average().orElse(0) / 1e3);
        if (cut > cutBefore + 0.2) throw new AssertionError("pico demais no corte do jogo (y 256)");
        if (moved > 1) throw new AssertionError("bioma trocou de lugar");
        if (drowned > 0.5) throw new AssertionError("terra demais embaixo da agua");
        System.out.println("ReliefCheck OK");
    }

    /** quadros de 5 x 5 pontos; cada ponto: altura antes e depois, sobe e desce do quadro antes e depois, trocou de bioma, tempos, perto da costa */
    private static List<double[]> sample(RegistryAccess before, RegistryAccess after, long seed, Map<String, List<double[]>> biomes) {
        World a = World.of(before, seed), b = World.of(after, seed);
        List<double[]> out = new ArrayList<>();
        for (int i = 0; i < SIDE * SIDE; i++) {
            double[] low = {999, 999}, high = {-999, -999};
            List<double[]> frame = new ArrayList<>();
            for (int k = 0; k < 25; k++) {
                int x = (i % SIDE - SIDE / 2) * STEP + k % 5 * 24, z = (i / SIDE - SIDE / 2) * STEP + k / 5 * 24;
                long t = System.nanoTime();
                double ha = a.heights.at(x, z);
                long m = System.nanoTime();
                double hb = b.heights.at(x, z);
                double[] p = {ha, hb, 0, 0, 0, m - t, System.nanoTime() - m, 0};
                String biome = a.biome(x, (int) Math.max(ha, 62), z);
                double land = a.random.router().continents().compute(new net.minecraft.world.level.levelgen.DensityFunction.SinglePointContext(x, 0, z));
                p[7] = land < -0.5 || land > 0.3 ? 0 : 1;   // perto da costa o bioma muda de proposito: praia larga
                if (p[7] == 0 && !biome.equals(b.biome(x, (int) Math.max(hb, 62), z))) p[4] = 1;
                for (int s = 0; s < 2; s++) { low[s] = Math.min(low[s], p[s]); high[s] = Math.max(high[s], p[s]); }
                frame.add(p);
                synchronized (biomes) { biomes.computeIfAbsent(biome, n -> new ArrayList<>()).add(p); }
            }
            for (double[] p : frame) for (int s = 0; s < 2; s++) p[2 + s] = high[s] - low[s];
            out.addAll(frame);
        }
        return out;
    }

    /** areia seca de um lado ao outro, em linhas retas pelo mapa */
    private static String beach(World w) {
        List<double[]> dry = new ArrayList<>();
        int ocean = 0, bump = 0;
        for (int line = 0; line < 60; line++) {
            int run = 0;
            for (int x = -6000; x < 6000; x += 4) {
                int z = line * 200 - 6000;
                String b = w.biome(x, 62, z);
                boolean above = w.heights.at(x, z) >= 62;   // o bloco de cima na altura da agua ja e' areia seca
                if (b.endsWith("ocean")) { ocean++; if (above) bump++; }
                if (b.endsWith("beach") && above) run += 4;
                else if (run > 0) { dry.add(new double[]{run}); run = 0; }
            }
        }
        return String.format("%d faixas, largura 25%%/meio/75%%/90%% = %.0f/%.0f/%.0f/%.0f, oceano fora da agua %.1f%%", dry.size(), at(dry, 0, 0.25), at(dry, 0, 0.5), at(dry, 0, 0.75), at(dry, 0, 0.9), 100.0 * bump / ocean);
    }

    private static double part(List<double[]> all, java.util.function.Predicate<double[]> is) { return 100.0 * all.stream().filter(is).count() / all.size(); }

    private static double at(List<double[]> v, int what, double part) {
        return v.stream().mapToDouble(d -> d[what]).sorted().skip((long) (part * (v.size() - 1))).findFirst().orElse(0);
    }
}
