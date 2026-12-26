package com.bino.binosnatural.water;

import net.minecraft.SharedConstants;
import net.minecraft.core.HolderLookup;
import net.minecraft.core.registries.Registries;
import net.minecraft.server.Bootstrap;
import net.minecraft.tags.BiomeTags;
import net.minecraft.world.level.ChunkPos;
import net.minecraft.world.level.LevelHeightAccessor;
import net.minecraft.world.level.biome.MultiNoiseBiomeSource;
import net.minecraft.world.level.biome.MultiNoiseBiomeSourceParameterLists;
import net.minecraft.world.level.levelgen.NoiseBasedChunkGenerator;
import net.minecraft.world.level.levelgen.NoiseGeneratorSettings;
import net.minecraft.world.level.levelgen.RandomState;

import java.util.Arrays;
import java.util.HashSet;
import java.util.List;
import java.util.Map;

// Confere os rios sem abrir o jogo: gradlew :natural:selfCheck
public final class SelfCheck {
    private static final int SIDE = 64;   // chunks

    public static void main(String[] args) throws Exception {
        com.bino.binosnatural.client.blend.BlendCheck.run();
        net.neoforged.fml.loading.LoadingModList.of(List.of(), List.of(), List.of(), List.of(), Map.of());   // sem mods
        SharedConstants.tryDetectVersion();
        Bootstrap.bootStrap();
        HolderLookup.Provider r = ReliefCheck.registries(args.length == 0);   // no relevo do Natural+; com um argumento qualquer, no do jogo
        // sem mundo aberto as tags vem vazias: poe a de rio e a de oceano
        var bind = net.minecraft.core.Holder.Reference.class.getDeclaredMethod("bindTags", java.util.Collection.class);
        bind.setAccessible(true);
        for (var b : r.lookupOrThrow(Registries.BIOME).listElements().toList()) {
            String name = b.key().location().getPath();
            bind.invoke(b, name.endsWith("ocean") ? List.of(BiomeTags.IS_OCEAN) : name.endsWith("river") ? List.of(BiomeTags.IS_RIVER) : List.of());
        }
        var gen = new NoiseBasedChunkGenerator(MultiNoiseBiomeSource.createFromPreset(
                r.lookupOrThrow(Registries.MULTI_NOISE_BIOME_SOURCE_PARAMETER_LIST).getOrThrow(MultiNoiseBiomeSourceParameterLists.OVERWORLD)),
                r.lookupOrThrow(Registries.NOISE_SETTINGS).getOrThrow(NoiseGeneratorSettings.OVERWORLD));
        java.util.stream.LongStream.of(1234, 7, 26).parallel().forEach(seed -> world(gen, r, seed));   // os relatorios saem misturados: cada linha diz a semente
        System.out.println("SelfCheck OK");
    }

    private static void world(NoiseBasedChunkGenerator gen, HolderLookup.Provider r, long seed) {
        RandomState random = RandomState.create(r.asGetterLookup(), NoiseGeneratorSettings.OVERWORLD, seed);
        Hydrology h = new Hydrology(seed, gen, random, LevelHeightAccessor.create(-64, 384));
        long t = System.nanoTime();
        h.plan(new ChunkPos(0, 0));
        System.out.printf("semente %d: primeiro chunk %d ms%n", seed, (System.nanoTime() - t) / 1_000_000);

        StreamPlan[] plans = new StreamPlan[SIDE * SIDE];
        t = System.nanoTime();
        for (int i = 0; i < plans.length; i++) plans[i] = h.plan(new ChunkPos(i % SIDE, i / SIDE));
        System.out.printf(seed + "  outros: %.1f ms por chunk%n", (System.nanoTime() - t) / 1e6 / plans.length);

        // a coluna da beirada tem que ser igual vista dos dois chunks
        int seam = 0, bad = 0, wet = 0, pool = 0;
        int[] cut = new int[40], deep = new int[8], wall = new int[12], dam = new int[12];
        for (int i = 0; i < plans.length; i++) {
            StreamPlan p = plans[i];
            if (p == null) continue;
            int cx = i % SIDE, cz = i / SIDE;
            int[] ground = new int[StreamPlan.SIDE * StreamPlan.SIDE];
            for (int z = -1; z <= 16; z++)
                for (int x = -1; x <= 16; x++) ground[StreamPlan.at(x, z)] = (int) Math.floor(h.ground(cx * 16 + x, cz * 16 + z));
            for (int k = 0; k < 256; k++) {
                int c = StreamPlan.at(k & 15, k >> 4);
                if (p.water[c] == StreamPlan.NONE || ground[c] < h.sea) continue;
                cut[Math.max(0, Math.min(39, ground[c] - p.water[c]))]++;
                deep[Math.min(7, p.depth[c])]++;
                wet++;
            }
            if (cx + 1 < SIDE && plans[i + 1] != null)
                for (int z = 0; z < 16; z++) {
                    seam++;
                    if (p.water[StreamPlan.at(16, z)] != plans[i + 1].water[StreamPlan.at(0, z)]) bad++;
                }
            p.fillLakes(ground);
            for (int k = 0; k < 256; k++) {
                int c = StreamPlan.at(k & 15, k >> 4);
                if (p.still[c]) pool++;
                if (p.water[c] != StreamPlan.NONE) continue;
                int raise = 0, held = 0;   // quanto a margem teria que subir para segurar a agua do lado
                for (int d : new int[]{1, -1, StreamPlan.SIDE, -StreamPlan.SIDE}) {
                    int w = p.water[c + d];
                    if (w == StreamPlan.NONE || ground[c] < h.sea) continue;
                    if (p.still[c + d]) held = Math.max(held, w - ground[c]); else raise = Math.max(raise, w + 1 - ground[c]);
                }
                wall[Math.min(11, raise)]++;
                dam[Math.min(11, held)]++;
            }
        }

        var done = new HashSet<Hydrology.Stream>();
        int sea = 0, longest = 0, none = 0;
        for (int i = 0; i < plans.length * 4; i++) {
            Hydrology.Stream s = h.stream(i % (SIDE * 2), i / (SIDE * 2));
            if (s.cells().length == 0) { none++; continue; }
            done.add(s);
            if (s.sea()) sea++;
            longest = Math.max(longest, s.cells().length);
            for (int k = 1; k < s.water().length; k++) if (s.water()[k] > s.water()[k - 1]) throw new AssertionError("agua subindo");
        }
        int land = 0; for (int i = 0; i < SIDE * SIDE; i++) if (h.node(ChunkPos.asLong(i % SIDE * 2, i / SIDE * 2)).ground() >= h.sea) land++;
        System.out.println(seed + "  terra " + 100 * land / (SIDE * SIDE) + "%");
        int river = 0, stopped = 0;
        for (int i = 0; i < 2000; i++) {
            int x = (int) (h.hash(i, 1, 1) & 2047), z = (int) (h.hash(i, 2, 1) & 2047);
            if (!h.biome(x, h.sea, z).is(BiomeTags.IS_RIVER) || h.ground(x, z) >= h.sea) continue;
            river++;
            if (h.rivers.at(x, z) == null) stopped++;
        }
        System.out.printf(seed + "  rios do jogo: %d pontos, %d parados%n", river, stopped);
        int most = h.network(new ChunkPos(SIDE / 2, SIDE / 2), new HashSet<>()).values().stream().mapToInt(c -> c.springs).max().orElse(0);
        System.out.printf(seed + "  nascentes %d (%d no mar ou rio, %d celulas sem), maior caminho %d celulas, mais nascentes juntas no meio %d%n", done.size(), sea, none, longest, most);
        System.out.printf(seed + "  agua em %.1f%% do chao, lago %.1f%%; corte do terreno ate a agua %s; fundo %s%n",
                100.0 * wet / (plans.length * 256), 100.0 * pool / (plans.length * 256), Arrays.toString(Arrays.copyOf(cut, 24)), Arrays.toString(deep));
        wall[0] = dam[0] = 0;
        System.out.printf(seed + "  margem erguida no riacho %s, no lago %s%n", Arrays.toString(wall), Arrays.toString(dam));
        System.out.printf(seed + "  beiradas diferentes: %d de %d%n", bad, seam);
        if (bad > 0) throw new AssertionError("a agua nao encaixa entre chunks");
    }
}
