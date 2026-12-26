package com.bino.binosnatural.water;

import com.bino.binosnatural.BinosNatural;
import com.bino.binosnatural.NaturalConfig;
import com.mojang.serialization.Codec;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.core.Holder;
import net.minecraft.core.registries.Registries;
import net.minecraft.server.level.WorldGenRegion;
import net.minecraft.util.Mth;
import net.minecraft.util.RandomSource;
import net.minecraft.world.level.ChunkPos;
import net.minecraft.world.level.StructureManager;
import net.minecraft.world.level.WorldGenLevel;
import net.minecraft.world.level.biome.Biome;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.DoublePlantBlock;
import net.minecraft.world.level.block.LiquidBlock;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.chunk.ChunkAccess;
import net.minecraft.world.level.levelgen.GenerationStep;
import net.minecraft.world.level.levelgen.Heightmap;
import net.minecraft.world.level.levelgen.feature.Feature;
import net.minecraft.world.level.levelgen.feature.FeaturePlaceContext;
import net.minecraft.world.level.levelgen.feature.configurations.NoneFeatureConfiguration;
import net.minecraft.world.level.levelgen.structure.StructurePiece;
import net.minecraft.world.level.levelgen.structure.StructureStart;
import net.minecraft.world.level.material.Fluids;
import net.neoforged.neoforge.registries.DeferredRegister;

import java.util.IdentityHashMap;
import java.util.List;
import java.util.Map;

// Escava os riachos e lagos no chunk novo e guarda a correnteza (26/12). Roda uma vez por chunk, antes das arvores, das
// plantas e das vilas (etapa "lakes", data/binosnatural/neoforge/biome_modifier), e so mexe no proprio chunk.
public final class Waterways extends Feature<NoneFeatureConfiguration> {
    public static final DeferredRegister<Feature<?>> FEATURES = DeferredRegister.create(Registries.FEATURE, BinosNatural.MOD_ID);
    static { FEATURES.register("waterways", () -> new Waterways(NoneFeatureConfiguration.CODEC)); }

    private static final BlockState WATER = Blocks.WATER.defaultBlockState(), FALLING = WATER.setValue(LiquidBlock.LEVEL, 8), AIR = Blocks.AIR.defaultBlockState();
    private static final int GAP = 8;   // buraco mais fundo que isto embaixo do riacho (caverna, ravina): a agua cai nele
    private static final int TUNNEL = 24;   // morro mais alto que isto em cima do riacho fica de pe
    private static volatile boolean broken;

    private Waterways(Codec<NoneFeatureConfiguration> codec) { super(codec); }

    @Override
    public boolean place(FeaturePlaceContext<NoneFeatureConfiguration> c) {
        if (broken) return false;
        try { return new Dig(c.level(), new ChunkPos(c.origin()), c.random()).run(); }
        catch (Exception e) {
            broken = true;
            BinosNatural.LOGGER.error("Riachos do Natural+ falharam; desligados ate reiniciar o jogo", e);
            return false;
        }
    }

    private static final class Dig {
        private final WorldGenLevel level;
        private final ChunkPos chunk;
        private final RandomSource random;
        private final ChunkAccess here;
        private final Hydrology h;
        private final int x0, z0;
        private final int[] ground = new int[StreamPlan.SIDE * StreamPlan.SIDE];   // antes de mexer
        private final int[] top = new int[StreamPlan.SIDE * StreamPlan.SIDE];      // depois
        private final BlockPos.MutableBlockPos pos = new BlockPos.MutableBlockPos();
        private final Map<Holder<Biome>, BankStyle> styles = new IdentityHashMap<>();

        Dig(WorldGenLevel level, ChunkPos chunk, RandomSource random) {
            this.level = level;
            this.chunk = chunk;
            this.random = random;
            here = level.getChunk(chunk.x, chunk.z);
            h = Hydrology.of(level.getLevel());
            x0 = chunk.getMinBlockX();
            z0 = chunk.getMinBlockZ();
        }

        boolean run() {
            FlowField field = FlowField.empty();
            boolean any = false;
            StreamPlan plan = NaturalConfig.streams() ? h.plan(chunk) : null;
            if (plan != null) {
                for (int z = -1; z <= 16; z++)
                    for (int x = -1; x <= 16; x++) ground[StreamPlan.at(x, z)] = level.getHeight(Heightmap.Types.OCEAN_FLOOR_WG, x0 + x, z0 + z) - 1;
                plan.fillLakes(ground);
                boolean[] built = structures(plan);
                for (int i = 0; i < ground.length; i++)
                    if (plan.water[i] != StreamPlan.NONE && plan.water[i] - ground[i] > (plan.still[i] ? GAP * 3 : GAP)) plan.water[i] = StreamPlan.NONE;
                for (int z = 0; z < 16; z++)
                    for (int x = 0; x < 16; x++) {
                        int i = StreamPlan.at(x, z);
                        top[i] = ground[i];
                        if (plan.water[i] == StreamPlan.NONE) { if (!built[i]) bank(plan, x, z, i); continue; }
                        water(plan, x, z, i);
                        field.set(FlowField.column(x, z), plan.flow[i], plan.water[i]);
                        any = true;
                    }
                for (int z = 0; z < 16; z++)
                    for (int x = 0; x < 16; x++) if (!built[StreamPlan.at(x, z)]) plants(plan, x, z, StreamPlan.at(x, z));
            }
            if (NaturalConfig.riversFlow()) any |= rivers(field);
            if (any) here.setData(Currents.FLOW, field);
            return any;
        }

        private void set(int x, int y, int z, BlockState s) {
            level.setBlock(pos.set(x0 + x, y, z0 + z), s, 2);
            // as plantas do bioma procuram o chao nestes mapas, que o jogo nao atualiza mais nesta etapa
            here.getOrCreateHeightmapUnprimed(Heightmap.Types.OCEAN_FLOOR_WG).update(x, y, z, s);
            here.getOrCreateHeightmapUnprimed(Heightmap.Types.WORLD_SURFACE_WG).update(x, y, z, s);
        }

        private BlockState get(int x, int y, int z) { return level.getBlockState(pos.set(x0 + x, y, z0 + z)); }

        private BankStyle style(int x, int y, int z) {
            return styles.computeIfAbsent(level.getBiome(pos.set(x0 + x, y, z0 + z)), b -> BankStyle.of(level.registryAccess(), b));
        }

        /** um bloco da lista, em manchas */
        private BlockState patch(List<Block> blocks, int x, int z, int salt) {
            double n = h.noise((x0 + x) / 3.5, (z0 + z) / 3.5, salt) * 0.8 + h.chance(x0 + x, z0 + z, salt) * 0.2;
            return blocks.get(Mth.clamp((int) (n * blocks.size()), 0, blocks.size() - 1)).defaultBlockState();
        }

        /** vilas e outras construcoes da superficie: a agua para antes e o chao delas nao muda */
        private boolean[] structures(StreamPlan plan) {
            boolean[] built = new boolean[ground.length];
            if (!(level instanceof WorldGenRegion region)) return built;
            StructureManager manager = level.getLevel().structureManager().forWorldGenRegion(region);
            // so as deste chunk: as dos vizinhos podem comecar longe demais para esta etapa ler
            for (StructureStart start : manager.startsForStructure(chunk, s -> s.step() == GenerationStep.Decoration.SURFACE_STRUCTURES))
                for (StructurePiece piece : start.getPieces()) {
                    var b = piece.getBoundingBox();
                    for (int z = Math.max(-1, b.minZ() - 1 - z0); z <= Math.min(16, b.maxZ() + 1 - z0); z++)
                        for (int x = Math.max(-1, b.minX() - 1 - x0); x <= Math.min(16, b.maxX() + 1 - x0); x++) {
                            int i = StreamPlan.at(x, z);
                            plan.water[i] = StreamPlan.NONE;
                            built[i] |= x0 + x >= b.minX() && x0 + x <= b.maxX() && z0 + z >= b.minZ() && z0 + z <= b.maxZ();
                        }
                }
            return built;
        }

        private void water(StreamPlan plan, int x, int z, int i) {
            int w = plan.water[i], g = ground[i];
            if (g < h.sea && w == h.sea && get(x, w, z).is(Blocks.WATER)) return;   // foz: ja e' agua do mar ou do rio
            boolean steep = (plan.flow[i] & 192) == 192;   // forca 3
            BankStyle style = style(x, w, z);
            BlockState under = get(x, g, z);
            if (g >= w) bare(x, g + 1, z);
            int bed = w - plan.depth[i];
            // morro alto demais em cima: tunel, sem abrir o morro inteiro
            for (int y = g - w > TUNNEL ? w + 4 : g; y > w; y--) set(x, y, z, AIR);
            for (int y = Math.min(g + 1, bed - 1); y < bed; y++) if (!get(x, y, z).isSolid()) set(x, y, z, under.isSolid() ? under : Blocks.STONE.defaultBlockState());
            set(x, bed, z, patch(steep ? style.steep() : style.bed(), x, z, 20));
            for (int y = bed + 1; y <= w; y++) set(x, y, z, WATER);
            top[i] = bed;
            // agua que chega de um degrau mais alto
            int above = w;
            boolean edge = false;
            for (Direction d : Direction.Plane.HORIZONTAL) {
                int n = plan.water[StreamPlan.at(x + d.getStepX(), z + d.getStepZ())];
                if (n == StreamPlan.NONE) edge |= ground[StreamPlan.at(x + d.getStepX(), z + d.getStepZ())] < w - GAP;
                else { above = Math.max(above, n); edge |= n < w; }
            }
            for (int y = w + 1; y <= above; y++) {
                if (!get(x, y, z).isAir()) continue;
                set(x, y, z, FALLING);
                level.scheduleTick(pos.immutable(), Fluids.FLOWING_WATER, 5);
            }
            if (edge) level.scheduleTick(new BlockPos(x0 + x, w, z0 + z), Fluids.WATER, 5);
        }

        /** tira as plantas que um chunk vizinho ja pos aqui: sem isto a grama fica no ar */
        private void bare(int x, int y, int z) {
            for (; y < level.getMaxBuildHeight(); y++) {
                BlockState s = get(x, y, z);
                if (s.isAir() || !s.getFluidState().isEmpty() || s.blocksMotion()) return;
                set(x, y, z, AIR);
            }
        }

        private void bank(StreamPlan plan, int x, int z, int i) {
            int g = ground[i], want = g;
            // o corte diminui ate zero na ponta da margem: nem paredao no fim, nem coluna solta no meio
            if (plan.ceiling[i] < g) want = Math.max(plan.ceiling[i], g - (int) (TUNNEL * Math.max(0, 1 - plan.shore[i] / StreamPlan.BANK)));
            if (plan.floor[i] != StreamPlan.NONE && plan.floor[i] <= plan.ceiling[i] && plan.floor[i] - want <= GAP) want = Math.max(want, plan.floor[i]);
            boolean wet = false;
            for (Direction d : Direction.Plane.HORIZONTAL) {   // nenhuma agua fica sem parede do lado
                int j = StreamPlan.at(x + d.getStepX(), z + d.getStepZ()), w = plan.water[j];
                if (w == StreamPlan.NONE) continue;
                wet = true;
                if (w - want <= GAP) want = Math.max(want, w);   // no nivel da agua, sem mureta (o que passa por cima, OverflowMixin segura)
            }
            if (g < h.sea && want <= h.sea + 1) return;   // fundo do mar ou de um rio: a propria agua segura
            if (want == g && !wet) return;
            BlockState skin = get(x, g, z), under = get(x, g - 1, z);
            if (!skin.isSolid()) return;
            if (want < g) bare(x, g + 1, z);
            for (int y = g; y > want; y--) set(x, y, z, AIR);
            for (int y = g; y < want; y++) set(x, y, z, under.isSolid() ? under : skin);
            BankStyle style = style(x, want, z);
            boolean dirt = wet && h.noise((x0 + x) / 5.0, (z0 + z) / 5.0, 21) < style.edgeCover();
            if (dirt || want != g) set(x, want, z, dirt ? patch(style.edge(), x, z, 22) : skin);
            if (want < g && under.isSolid()) set(x, want - 1, z, under);
            top[i] = want;
        }

        private void plants(StreamPlan plan, int x, int z, int i) {
            double lots = NaturalConfig.bankPlants();
            if (lots <= 0) return;
            int w = plan.water[i];
            if (w != StreamPlan.NONE) {
                BankStyle style = style(x, w, z);
                BlockPos bed = new BlockPos(x0 + x, top[i] + 1, z0 + z);
                if (!level.getBlockState(bed).is(Blocks.WATER)) return;
                if (random.nextFloat() < style.seagrass() * lots && Blocks.SEAGRASS.defaultBlockState().canSurvive(level, bed)) level.setBlock(bed, Blocks.SEAGRASS.defaultBlockState(), 2);
                if (plan.still[i] && random.nextFloat() < style.lilyPads() * lots && level.isEmptyBlock(bed.atY(w + 1))) level.setBlock(bed.atY(w + 1), Blocks.LILY_PAD.defaultBlockState(), 2);
                return;
            }
            double near = 1 - plan.shore[i] / StreamPlan.BANK;
            if (near <= 0) return;
            BankStyle style = style(x, top[i], z);
            BlockPos p = new BlockPos(x0 + x, top[i] + 1, z0 + z);
            if (!level.isEmptyBlock(p)) return;
            if (random.nextFloat() < style.cane() * lots && Blocks.SUGAR_CANE.defaultBlockState().canSurvive(level, p)) {
                for (int n = 1 + random.nextInt(3); n > 0 && level.isEmptyBlock(p); n--, p = p.above()) level.setBlock(p, Blocks.SUGAR_CANE.defaultBlockState(), 2);
                return;
            }
            if (style.plants().isEmpty() || random.nextFloat() >= style.plantDensity() * lots * near) return;
            BlockState s = style.plants().get(random.nextInt(style.plants().size())).defaultBlockState();
            if (!s.canSurvive(level, p)) return;
            if (!(s.getBlock() instanceof DoublePlantBlock)) level.setBlock(p, s, 2);
            else if (level.isEmptyBlock(p.above())) DoublePlantBlock.placeAt(level, s, p, 2);
        }

        /** rios que ja existiam: so a direcao da agua */
        private boolean rivers(FlowField field) {
            boolean any = false;
            for (int z = 0; z < 16; z++)
                for (int x = 0; x < 16; x++) {
                    int c = FlowField.column(x, z);
                    if (field.has(c)) continue;
                    double[] v = h.rivers.at(x0 + x, z0 + z);
                    if (v == null || !get(x, h.sea, z).is(Blocks.WATER)) continue;
                    field.set(c, FlowField.pack(v[0], v[1], 1), h.sea);
                    any = true;
                }
            return any;
        }
    }
}
