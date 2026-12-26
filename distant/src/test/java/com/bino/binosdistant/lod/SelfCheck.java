package com.bino.binosdistant.lod;

import net.minecraft.SharedConstants;
import net.minecraft.core.HolderLookup;
import net.minecraft.core.registries.Registries;
import net.minecraft.data.registries.VanillaRegistries;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.RegistryDataLoader;
import net.minecraft.server.Bootstrap;
import net.minecraft.server.RegistryLayer;
import net.minecraft.server.packs.PackLocationInfo;
import net.minecraft.server.packs.PackType;
import net.minecraft.server.packs.PathPackResources;
import net.minecraft.server.packs.repository.PackSource;
import net.minecraft.server.packs.repository.ServerPacksSource;
import net.minecraft.server.packs.resources.MultiPackResourceManager;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.LevelHeightAccessor;
import net.minecraft.world.level.biome.MultiNoiseBiomeSource;
import net.minecraft.world.level.biome.MultiNoiseBiomeSourceParameterLists;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.chunk.ChunkGenerator;
import net.minecraft.world.level.levelgen.NoiseBasedChunkGenerator;
import net.minecraft.world.level.levelgen.NoiseGeneratorSettings;
import net.minecraft.world.level.levelgen.RandomState;

import java.nio.file.Files;
import java.nio.file.Path;
import java.util.HashSet;
import java.util.Optional;
import java.util.Set;

// Confere as contas sem abrir o jogo: gradlew :distant:selfCheck
public final class SelfCheck {
    public static void main(String[] args) throws Exception {
        net.neoforged.fml.loading.LoadingModList.of(java.util.List.of(), java.util.List.of(), java.util.List.of(), java.util.List.of(), java.util.Map.of());   // sem mods
        SharedConstants.tryDetectVersion();
        Bootstrap.bootStrap();
        int grass = Materials.id(Blocks.GRASS_BLOCK.defaultBlockState());

        for (int top : new int[]{-2032, -64, 0, 63, 319, 2031}) {
            long s = Span.of(top, -2032, 0xABCDEF, 4095, 15);
            check(Span.top(s) == top && Span.bottom(s) == -2032 && Span.rgb(s) == 0xABCDEF && Span.material(s) == 4095 && Span.light(s) == 15, "Span " + top);
        }
        Set<Long> keys = new HashSet<>();
        for (int l = 0; l <= 6; l++) for (int x = -3; x < 3; x++) for (int z = -3; z < 3; z++) keys.add(Section.key(l, x, z));
        check(keys.size() == 7 * 36, "Section.key repete");

        // um chunk em coordenada negativa: guarda, reduz ate o nivel 6, grava e le de volta
        Path dir = Files.createTempDirectory("distant");
        Set<Long> changed = new HashSet<>();
        LodStore store = new LodStore(dir, Level.OVERWORLD, 7, changed::add);
        long[][] chunk = new long[256][];
        for (int i = 0; i < 256; i++) chunk[i] = new long[]{Span.of(70, 68, 0x55AA33, grass, 0), Span.of(68, -64, 0x808080, Materials.STONE, 0)};
        store.putChunk(-1, -5, chunk);
        check(changed.size() == 7, "niveis avisados: " + changed.size());
        check(store.hasChunk(-1, -5) && !store.hasChunk(0, -5), "hasChunk");
        store.close();
        store = new LodStore(dir, Level.OVERWORLD, 7, k -> { throw new AssertionError("mudou sem mudar"); });
        for (int l = 0; l <= 6; l++) {
            Section s = store.get(l, -16 >> 6 + l, -80 >> 6 + l);
            int i = (-80 >> l & 63) * 64 + (-16 >> l & 63);
            check(s.kind[i] == Section.REAL && Span.top(s.cols[i][0]) == 70 && Span.material(s.cols[i][0]) == grass, "disco, nivel " + l);
        }
        store.putChunk(-1, -5, chunk);   // igual: nao pode avisar nada
        store.close();
        store = new LodStore(dir, Level.OVERWORLD, 8, k -> {});
        check(!store.hasChunk(-1, -5), "outro gerador: o terreno gravado tinha que ser refeito");
        store.close();

        // tronco: separado do chao, e de longe some dentro da copa
        var tags = net.minecraft.core.Holder.Reference.class.getDeclaredMethod("bindTags", java.util.Collection.class);   // sem mundo aberto nao ha tags
        tags.setAccessible(true);
        tags.invoke(Blocks.BIRCH_LOG.builtInRegistryHolder(), java.util.List.of(net.minecraft.tags.BlockTags.LOGS));
        long[] tree = new ColumnScan((m, b, x, y, z) -> m, -64, false).column(y -> (y >= 76 ? Blocks.BIRCH_LEAVES : y >= 70 ? Blocks.BIRCH_LOG : Blocks.DIRT).defaultBlockState(), y -> null, 80, 0, 0);
        int log = Materials.id(Blocks.BIRCH_LOG.defaultBlockState());
        check(tree.length > 2 && Span.material(tree[1]) == log && Span.bottom(tree[1]) == 70, "tronco separado do chao");
        long[] far = Section.fit(tree.clone(), 4);
        check(Span.bottom(far[0]) == Span.top(far[1]) && Span.top(far[1]) <= 70, "copa ate o chao");
        for (long s : far) check(Span.material(s) != log, "tronco distante");

        // faces: planicie lisa vira 256 faces por quadro (uma textura por bloco); um degrau ganha uma parede para cada lado que cai
        Section flat = new Section(0, 0, 0);
        for (int i = 0; i < 4096; i++) flat.set(i, chunk[0], Section.REAL);
        check(faces(flat, 1, 1, Mesher.UP) == 256 && walls(flat, 1, 1) == 0, "plano: " + faces(flat, 1, 1, Mesher.UP) + " " + walls(flat, 1, 1));
        check(walls(flat, 0, 0) > 0, "saia na borda");
        flat.set(24 * 64 + 24, new long[]{Span.of(75, -64, 0x808080, Materials.STONE, 0)}, Section.REAL);
        check(walls(flat, 1, 1) == 4, "degrau: " + walls(flat, 1, 1));

        // capim: uma planta, sem virar cubo, e fora dos outros niveis
        Section wild = new Section(0, 0, 0);
        long tuft = Span.of(71, 70, 0x55AA33, Ground.GRASS, 0);
        for (int i = 0; i < 4096; i++) wild.set(i, i == 24 * 64 + 24 ? new long[]{tuft, chunk[0][0], chunk[0][1]} : chunk[0], Section.REAL);
        Section shown = Mesher.light(wild);
        check(shown.plants[24 * 64 + 24] == tuft && faces(shown, 1, 1, Mesher.UP) == 256 && walls(shown, 1, 1) == 0, "capim");
        Section up = new Section(1, 0, 0);
        up.reduce(12 * 64 + 12, wild, 24, 24);
        check(Span.top(up.cols[12 * 64 + 12][0]) == 70, "capim no nivel 1");
        long[] meadow = new ColumnScan((m, b, x, y, z) -> m, -64, false).column(y -> (y == 70 ? Blocks.SHORT_GRASS : Blocks.GRASS_BLOCK).defaultBlockState(), y -> null, 71, 0, 0);
        check(Span.material(meadow[0]) == Ground.GRASS && Span.top(meadow[0]) == 71 && Span.top(meadow[1]) == 70, "capim lido do chunk");

        // copa distante: solta no campo, abaixa; no meio da mata lisa, fica igual
        long[] crown = {Span.of(82, 70, 0x336622, Materials.id(Blocks.BIRCH_LEAVES.defaultBlockState()), 0), Span.of(70, -64, 0x808080, Materials.STONE, 0)};
        Section lone = new Section(3, 0, 0), wood = new Section(3, 0, 0);
        for (int i = 0; i < 4096; i++) {
            lone.set(i, i == 2000 ? crown : chunk[0], Section.REAL);
            wood.set(i, crown, Section.REAL);
        }
        check(Span.top(Mesher.light(lone).cols[2000][0]) == 74 && Span.top(Mesher.light(wood).cols[2000][0]) == 82 && Span.top(lone.cols[2000][0]) == 82, "copa distante");

        // luz: longe do degrau nada muda, colado nele escurece
        Section lit = Mesher.light(flat);
        check(Span.rgb(lit.cols[2000][0]) == 0x55AA33 && Span.rgb(lit.cols[24 * 64 + 25][0]) < 0x55AA33, "luz");

        // estimativa: mundo normal, tempo por pedaco
        HolderLookup.Provider r = VanillaRegistries.createLookup();
        ChunkGenerator gen = new NoiseBasedChunkGenerator(MultiNoiseBiomeSource.createFromPreset(
                r.lookupOrThrow(Registries.MULTI_NOISE_BIOME_SOURCE_PARAMETER_LIST).getOrThrow(MultiNoiseBiomeSourceParameterLists.OVERWORLD)),
                r.lookupOrThrow(Registries.NOISE_SETTINGS).getOrThrow(NoiseGeneratorSettings.OVERWORLD));
        RandomState random = RandomState.create(r.asGetterLookup(), NoiseGeneratorSettings.OVERWORLD, 26);
        Guess guess = new Guess(gen, random, LevelHeightAccessor.create(-64, 384), (m, b, x, y, z) -> m * 7919 & 0xFFFFFF);
        heights(gen, random, "do jogo");
        // e com o relevo do Natural+
        var pack = new PathPackResources(new PackLocationInfo("relevo", Component.empty(), PackSource.BUILT_IN, Optional.empty()), Path.of(System.getProperty("relevo")));
        try (var manager = new MultiPackResourceManager(PackType.SERVER_DATA, java.util.List.of(ServerPacksSource.createVanillaPackSource(), pack))) {
            var n = RegistryDataLoader.load(manager, RegistryLayer.createRegistryAccess().getAccessForLoading(RegistryLayer.WORLDGEN), RegistryDataLoader.WORLDGEN_REGISTRIES);
            ChunkGenerator other = new NoiseBasedChunkGenerator(MultiNoiseBiomeSource.createFromPreset(
                    n.registryOrThrow(Registries.MULTI_NOISE_BIOME_SOURCE_PARAMETER_LIST).getHolderOrThrow(MultiNoiseBiomeSourceParameterLists.OVERWORLD)),
                    n.registryOrThrow(Registries.NOISE_SETTINGS).getHolderOrThrow(NoiseGeneratorSettings.OVERWORLD));
            RandomState dice = RandomState.create(n.asGetterLookup(), NoiseGeneratorSettings.OVERWORLD, 26);
            heights(other, dice, "do Natural+");
            check(guess.stamp() != new Guess(other, dice, LevelHeightAccessor.create(-64, 384), (m, b, x, y, z) -> 0).stamp(), "relevo novo com o mesmo carimbo");
        }
        guess.columns(4, 9, 9, new byte[4096]);   // aquece
        for (int l = 0; l <= 6; l++) {
            long t = System.nanoTime();
            long[][] cols = guess.columns(l, 1, -2, new byte[4096]);
            long ms = (System.nanoTime() - t) / 1_000_000;
            Section s = new Section(l, 1, -2);
            int low = 999, high = -999;
            for (int i = 0; i < 4096; i++) {
                check(cols[i] != null && cols[i].length > 0, "coluna vazia");
                for (int k = 1; k < cols[i].length; k++) check(Span.top(cols[i][k]) <= Span.bottom(cols[i][k - 1]), "trechos fora de ordem");
                for (long c : cols[i]) check(Span.top(c) > Span.bottom(c), "trecho vazio " + Span.top(c) + " " + Span.bottom(c));
                low = Math.min(low, Span.top(cols[i][0]));
                high = Math.max(high, Span.top(cols[i][0]));
                s.set(i, cols[i], Section.GUESS);
            }
            s = Mesher.light(s);
            int[] n = {0};
            int side = 64 / Mesher.tileCells(l);
            long t2 = System.nanoTime();
            for (int q = 0; q < side * side; q++) Mesher.tile(s, q % side, q / side, -64, (a, b, c, d, e, f, g, h) -> n[0]++, (a, b, c, d, e, f, g, h) -> n[0]++);
            System.out.printf("nivel %d: estimativa %d ms, faces %d em %d ms, alturas %d a %d%n", l, ms, n[0], (System.nanoTime() - t2) / 1_000_000, low, high);
        }
        System.out.println("SelfCheck OK");
    }

    private static void heights(ChunkGenerator gen, RandomState random, String which) {
        Heights fast = new Heights(random, ((NoiseBasedChunkGenerator) gen).generatorSettings().value().noiseSettings());
        int same = 0, near = 0;
        for (int i = 0; i < 400; i++) {
            int x = (i % 20 - 10) * 292, z = (i / 20 - 10) * 292;
            int d = Math.abs(fast.applyAsInt(x, z) - gen.getBaseHeight(x, z, net.minecraft.world.level.levelgen.Heightmap.Types.OCEAN_FLOOR_WG, LevelHeightAccessor.create(-64, 384), random));
            if (d == 0) same++;
            if (d <= 2) near++;
        }
        System.out.printf("altura rapida, relevo %s: %d%% igual, %d%% ate 2 blocos%n", which, same / 4, near / 4);
        check(near >= 380, "a altura rapida nao bate com a do relevo " + which);
    }

    private static int faces(Section s, int tx, int tz, int side) {
        int[] n = {0};
        Mesher.tile(s, tx, tz, -64, (d, a, b, c, e, f, g, h) -> { if (d == side) n[0]++; }, (d, a, b, c, e, f, g, h) -> {});
        return n[0];
    }

    private static int walls(Section s, int tx, int tz) {
        int n = 0;
        for (int d = Mesher.NORTH; d <= Mesher.EAST; d++) n += faces(s, tx, tz, d);
        return n;
    }

    private static void check(boolean ok, String what) { if (!ok) throw new AssertionError(what); }
}
