package com.bino.binosnatural.water;

import com.bino.binosnatural.NaturalConfig;
import net.minecraft.core.Holder;
import net.minecraft.resources.ResourceKey;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.tags.BiomeTags;
import net.minecraft.util.Mth;
import net.minecraft.world.level.ChunkPos;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.biome.Biome;
import net.minecraft.world.level.levelgen.Heightmap;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.concurrent.ConcurrentHashMap;

// Por onde a agua corre (26/12). O mundo e' dividido em celulas de 16x16 (uma por chunk) e cada uma tem um ponto com a
// altura do terreno. De uma nascente a agua desce sempre para a celula vizinha mais baixa, ate o mar, um rio ou um
// buraco sem saida (que vira lago). Tudo sai da semente e do gerador do mundo, sem olhar chunks prontos: por isso cada
// chunk monta a sua parte sozinho e as beiradas encaixam. A altura vem do proprio gerador, entao serve para o terreno
// de qualquer mod.
// Regra que faz as beiradas encaixarem: o que acontece numa celula so depende dela e do que esta a ate REACH celulas.
public final class Hydrology {
    static final int REACH = 32, HOP = 3, NEAR = 5;
    private static final int CACHE = 400_000;
    private static final Map<ResourceKey<Level>, Hydrology> LEVELS = new ConcurrentHashMap<>();

    public static Hydrology of(ServerLevel level) {
        return LEVELS.computeIfAbsent(level.dimension(), k -> new Hydrology(level));
    }

    static void clear() { LEVELS.clear(); }

    record Node(int x, int z, int ground) {}
    record Lake(double radius, double dug, int level) {}

    /** um riacho inteiro, da nascente ao fim: celulas, altura da agua em cada uma e quais sao lago */
    private record Stream(long[] cells, int[] water, boolean[] lake) {
        static final Stream NONE = new Stream(new long[0], new int[0], new boolean[0]);
    }

    final ServerLevel level;
    final long seed;
    final int sea;   // o bloco de cima do mar
    final RiverFlow rivers;
    private final Map<Long, Integer> grounds = new ConcurrentHashMap<>();
    private final Map<Long, Node> nodes = new ConcurrentHashMap<>();
    private final Map<Long, Stream> streams = new ConcurrentHashMap<>();
    private final Map<Long, Lake> lakes = new ConcurrentHashMap<>();

    private Hydrology(ServerLevel level) {
        this.level = level;
        this.seed = level.getSeed();
        this.sea = level.getChunkSource().getGenerator().getSeaLevel() - 1;
        this.rivers = new RiverFlow(this);
    }

    // ---------------------------------------------------------------- terreno

    /** o bloco solido mais alto do terreno puro, embaixo da agua se houver */
    int ground(int x, int z) {
        long key = ChunkPos.asLong(x, z);
        Integer g = grounds.get(key);
        if (g != null) return g;
        var source = level.getChunkSource();
        int h = source.getGenerator().getBaseHeight(x, z, Heightmap.Types.OCEAN_FLOOR_WG, level, source.randomState()) - 1;
        // shortcut: ao encher, joga tudo fora e recalcula; trocar por descarte dos mais antigos se viajar longe travar
        if (grounds.size() > CACHE) { grounds.clear(); nodes.clear(); streams.clear(); lakes.clear(); }
        grounds.put(key, h);
        return h;
    }

    Holder<Biome> biome(int x, int y, int z) {
        var source = level.getChunkSource();
        return source.getGenerator().getBiomeSource().getNoiseBiome(x >> 2, y >> 2, z >> 2, source.randomState().sampler());
    }

    private double wetness(int x, int y, int z) {
        Holder<Biome> b = biome(x, y, z);
        if (b.is(BiomeTags.IS_OCEAN) || b.is(BiomeTags.IS_RIVER)) return 0;
        return 0.06 + 0.94 * Mth.clamp(b.value().getModifiedClimateSettings().downfall() / 0.6, 0, 1);
    }

    long hash(long a, long b, long salt) {
        long h = seed ^ a * 0x9E3779B97F4A7C15L ^ b * 0xC2B2AE3D27D4EB4FL ^ salt * 0x165667B19E3779F9L;
        h = (h ^ h >>> 30) * 0xBF58476D1CE4E5B9L;
        h = (h ^ h >>> 27) * 0x94D049BB133111EBL;
        return h ^ h >>> 31;
    }

    double chance(long a, long b, long salt) { return (hash(a, b, salt) >>> 11) * 0x1.0p-53; }

    /** ruido suave de 0 a 1 */
    double noise(double x, double z, long salt) {
        int ix = Mth.floor(x), iz = Mth.floor(z);
        double fx = Mth.smoothstep(x - ix), fz = Mth.smoothstep(z - iz);
        return Mth.lerp2(fx, fz, chance(ix, iz, salt), chance(ix + 1, iz, salt), chance(ix, iz + 1, salt), chance(ix + 1, iz + 1, salt));
    }

    private int rawX(int cx, int cz) { return (cx << 4) + 4 + (int) (hash(cx, cz, 1) & 7); }
    private int rawZ(int cx, int cz) { return (cz << 4) + 4 + (int) (hash(cx, cz, 1) >>> 3 & 7); }
    private int raw(int cx, int cz) { return ground(rawX(cx, cz), rawZ(cx, cz)); }

    /** o ponto da celula por onde a agua passa: o mais baixo entre o sorteado e 4 em volta */
    private Node node(long cell) {
        Node n = nodes.get(cell);
        if (n != null) return n;
        int cx = ChunkPos.getX(cell), cz = ChunkPos.getZ(cell), x = rawX(cx, cz), z = rawZ(cx, cz);
        n = new Node(x, z, ground(x, z));
        for (int i = 0; i < 4; i++) {
            int px = x + (i == 0 ? 4 : i == 1 ? -4 : 0), pz = z + (i == 2 ? 4 : i == 3 ? -4 : 0), g = ground(px, pz);
            if (g < n.ground) n = new Node(px, pz, g);
        }
        nodes.put(cell, n);
        return n;
    }

    // ---------------------------------------------------------------- riachos

    /** a celula para onde a agua desta desce, ou null num buraco */
    private Long slope(int cx, int cz) {
        int here = raw(cx, cz);
        double best = 0;
        Long to = null;
        for (int dx = -1; dx <= 1; dx++)
            for (int dz = -1; dz <= 1; dz++) {
                if (dx == 0 && dz == 0) continue;
                double fall = (here - raw(cx + dx, cz + dz)) / Math.sqrt(dx * dx + dz * dz);
                if (fall > best) { best = fall; to = ChunkPos.asLong(cx + dx, cz + dz); }
            }
        return to;
    }

    /** buraco pequeno: procura um lugar mais baixo perto e corta o morrinho do meio (ate 6 blocos) */
    private Long breach(int cx, int cz) {
        int here = raw(cx, cz), low = here;
        Long to = null;
        for (int dx = -HOP; dx <= HOP; dx++)
            for (int dz = -HOP; dz <= HOP; dz++) {
                if (Math.max(Math.abs(dx), Math.abs(dz)) < 2) continue;
                int g = raw(cx + dx, cz + dz);
                if (g < low && open(cx, cz, cx + dx, cz + dz, here + 6)) { low = g; to = ChunkPos.asLong(cx + dx, cz + dz); }
            }
        return to;
    }

    private boolean open(int ax, int az, int bx, int bz, int top) {
        int x0 = rawX(ax, az), z0 = rawZ(ax, az), x1 = rawX(bx, bz), z1 = rawZ(bx, bz);
        int n = Math.max(Math.abs(x1 - x0), Math.abs(z1 - z0)) / 8;
        for (int i = 1; i < n; i++) if (ground(x0 + (x1 - x0) * i / n, z0 + (z1 - z0) * i / n) > top) return false;
        return true;
    }

    private Stream stream(int cx, int cz) {
        double d = NaturalConfig.streamDensity() / 70;
        if (chance(cx, cz, 2) >= d) return Stream.NONE;
        long key = ChunkPos.asLong(cx, cz);
        Stream s = streams.get(key);
        if (s == null) streams.put(key, s = trace(cx, cz, d));
        return s;
    }

    private Stream trace(int cx, int cz, double density) {
        int g = raw(cx, cz);
        if (g < sea + 3 || chance(cx, cz, 2) >= density * wetness(rawX(cx, cz), g, rawZ(cx, cz))) return Stream.NONE;
        List<Long> cells = new ArrayList<>();
        List<Integer> water = new ArrayList<>();
        List<Boolean> lake = new ArrayList<>();
        int x = cx, z = cz, run = Integer.MAX_VALUE;
        boolean pit = false;
        while (true) {
            long cell = ChunkPos.asLong(x, z);
            cells.add(cell);
            if (raw(x, z) < sea) {   // chegou no mar ou num rio
                water.add(sea);
                lake.add(false);
                break;
            }
            // longe demais da nascente: este riacho nao existe (os que nascem mais perto do fim cobrem o trecho de baixo)
            if (Math.max(Math.abs(x - cx), Math.abs(z - cz)) > REACH - HOP) return Stream.NONE;
            run = Math.max(sea, Math.min(run, node(cell).ground - 1));
            Long next = slope(x, z);
            boolean pool = false;
            if (next == null) {
                next = breach(x, z);
                pit = next == null;
                pool = NaturalConfig.lakes() && (pit || chance(x, z, 3) < 0.5);
                if (pool) run = lake(cell).level;
            }
            water.add(run);
            lake.add(pool);
            if (pit) break;
            x = ChunkPos.getX(next);
            z = ChunkPos.getZ(next);
        }
        int n = cells.size();
        if (n < 4) {   // curto demais para um riacho: as vezes fica so a lagoa
            if (!pit || !lake.get(n - 1) || chance(cx, cz, 4) > 0.35) return Stream.NONE;
            return new Stream(new long[]{cells.get(n - 1)}, new int[]{water.get(n - 1)}, new boolean[]{true});
        }
        long[] c = new long[n];
        int[] w = new int[n];
        boolean[] l = new boolean[n];
        for (int i = n - 1; i >= 0; i--) {
            c[i] = cells.get(i);
            l[i] = lake.get(i);
            w[i] = i == n - 1 ? water.get(i) : Math.max(water.get(i), w[i + 1]);   // um lago cheio levanta a agua que chega nele
        }
        return new Stream(c, w, l);
    }

    /** o lago de um buraco: enche o buraco ate perto da beirada mais baixa; sem beirada, cava uma lagoa */
    Lake lake(long cell) {
        Lake l = lakes.get(cell);
        if (l == null) lakes.put(cell, l = fill(node(cell)));
        return l;
    }

    private Lake fill(Node c) {
        double wet = wetness(c.x, c.ground, c.z);
        for (int r = 26; r >= 12; r -= 7) {
            int rim = rim(c, r);
            if (rim >= c.ground + 2) return new Lake(r, r * 0.4, Math.max(sea, Math.min(rim - 1, c.ground + 1 + (int) Math.round(5 * wet))));
        }
        int r = 9, rim = rim(c, r);
        if (rim < c.ground - 3) rim = rim(c, r = 6);
        return new Lake(r, r, Math.max(sea, Math.min(rim, c.ground) - 1));
    }

    private int rim(Node c, int r) {
        int low = Integer.MAX_VALUE;
        for (int i = 0; i < 12; i++) {
            double a = i * Math.PI / 6;
            low = Math.min(low, ground(c.x + (int) Math.round(Math.cos(a) * r), c.z + (int) Math.round(Math.sin(a) * r)));
        }
        return low;
    }

    // ---------------------------------------------------------------- a parte de um chunk

    /** tudo que passa por uma celula, somando os riachos que se juntaram */
    static final class Cell {
        Node node;
        int water = Integer.MAX_VALUE;
        double flow;      // cresce rio abaixo: da a largura
        Lake lake;
        Long down;
        final List<Long> ups = new ArrayList<>();

        double half() { return Mth.clamp((0.9 + 0.28 * Math.sqrt(flow)) * NaturalConfig.streamWidth(), 0.9, 6); }
    }

    /** o desenho da agua neste chunk, ou null se nao passa nada */
    StreamPlan plan(ChunkPos chunk) {
        Map<Long, Cell> cells = new HashMap<>();
        int far = NEAR + HOP, r = REACH + far;
        for (int sx = chunk.x - r; sx <= chunk.x + r; sx++)
            for (int sz = chunk.z - r; sz <= chunk.z + r; sz++) {
                Stream s = stream(sx, sz);
                for (int i = 0; i < s.cells.length; i++) {
                    if (away(s.cells[i], chunk) > far) continue;
                    Cell c = cells.computeIfAbsent(s.cells[i], k -> new Cell());
                    c.node = node(s.cells[i]);
                    c.water = Math.min(c.water, s.water[i]);
                    c.flow += i + 2;
                    if (s.lake[i]) c.lake = lake(s.cells[i]);
                    if (i + 1 < s.cells.length) c.down = s.cells[i + 1];
                    if (i > 0 && !c.ups.contains(s.cells[i - 1])) c.ups.add(s.cells[i - 1]);
                }
            }
        StreamPlan plan = null;
        for (var e : cells.entrySet()) {
            if (away(e.getKey(), chunk) > NEAR) continue;
            if (plan == null) plan = new StreamPlan(this, chunk);
            Cell c = e.getValue(), down = c.down == null ? null : cells.get(c.down);
            if (c.ups.isEmpty()) plan.piece(null, c, down);
            for (Long u : c.ups) plan.piece(cells.get(u), c, down);
        }
        if (plan == null) return null;
        for (var e : cells.entrySet()) if (e.getValue().lake != null && away(e.getKey(), chunk) <= NEAR) plan.lakes.add(e.getValue());
        return plan.used ? plan : null;
    }

    private static int away(long cell, ChunkPos chunk) {
        return Math.max(Math.abs(ChunkPos.getX(cell) - chunk.x), Math.abs(ChunkPos.getZ(cell) - chunk.z));
    }

    /** altura da agua em 1/4, 1/2 e 3/4 do caminho entre duas celulas: acompanha o terreno, sem nunca subir */
    int[] between(Cell a, Cell b) {
        int[] out = new int[3];
        int last = a.water;
        for (int i = 0; i < 3; i++) {
            double t = (i + 1) / 4.0;
            int g = ground((int) Math.round(Mth.lerp(t, a.node.x, b.node.x)), (int) Math.round(Mth.lerp(t, a.node.z, b.node.z)));
            out[i] = last = Mth.clamp(g - 1, b.water, last);
        }
        return out;
    }

}
