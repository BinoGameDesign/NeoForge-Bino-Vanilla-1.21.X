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
import net.minecraft.world.level.LevelHeightAccessor;
import net.minecraft.world.level.chunk.ChunkGenerator;
import net.minecraft.world.level.levelgen.Heightmap;
import net.minecraft.world.level.levelgen.NoiseBasedChunkGenerator;
import net.minecraft.world.level.levelgen.RandomState;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.PriorityQueue;
import java.util.Set;
import java.util.concurrent.ConcurrentHashMap;

// Por onde a agua corre (26/12). O mundo e' dividido em celulas de 8x8 e cada uma tem um ponto: o mais baixo dela.
// De cada nascente a agua desce para a celula vizinha mais baixa. Num buraco ela enche um lago e sai pela
// passagem mais baixa da beirada, ate um lugar mais baixo que o buraco: por isso sempre chega no mar ou num rio. Como todas
// as nascentes descem o mesmo relevo, os caminhos se juntam sozinhos: capilar, afluente, rio principal, uma bacia por foz.
// Tudo sai da semente e do gerador do mundo, sem olhar chunks prontos: por isso cada chunk monta a sua parte sozinho e as
// beiradas encaixam. A altura vem do proprio gerador, entao serve para o terreno de qualquer mod.
// Regra que faz as beiradas encaixarem: o que acontece numa celula so depende dela e do que esta a ate REACH celulas.
public final class Hydrology {
    static final int REACH = 80, NEAR = 12;   // em celulas
    private static final int ESCAPE = 4000;   // celulas olhadas para achar a saida de um buraco
    private static final int CUT = 7;         // morro mais alto que isto na saida do lago: o rio termina no lago
    private static final int DEEP = 20, WIDE = 72;   // o lago mais fundo e o mais largo (raio)
    private static final int CACHE = 600_000;
    private static final Map<ResourceKey<Level>, Hydrology> LEVELS = new ConcurrentHashMap<>();

    public static Hydrology of(ServerLevel level) {
        var source = level.getChunkSource();
        return LEVELS.computeIfAbsent(level.dimension(), k -> new Hydrology(level.getSeed(), source.getGenerator(), source.randomState(), level));
    }

    static void clear() { LEVELS.clear(); }

    record Node(int x, int z, double ground) {
        int block() { return Mth.floor(ground); }
    }

    /** a saida de um buraco: as celulas ate um lugar mais baixo que ele, e qual delas e' a passagem */
    private record Exit(long[] path, int pass, double height) {
        static final Exit NONE = new Exit(new long[0], 0, 0);
    }

    /** um buraco cheio ate a beirada. wet = os pontos da malha de 4 blocos que ficam embaixo da agua */
    record Lake(int level, Set<Long> wet) {
        static final Lake NONE = new Lake(NO_LAKE, Set.of());

        boolean covers(int x, int z) {
            int px = x >> 2, pz = z >> 2;
            for (int i = 0; i < 4; i++) if (wet.contains(ChunkPos.asLong(px + (i & 1), pz + (i >> 1)))) return true;
            return false;
        }
    }
    static final int NO_LAKE = Integer.MIN_VALUE;

    /** um riacho inteiro, da nascente ao fim: celulas, altura da agua em cada uma e os buracos por onde passou */
    record Stream(long[] cells, int[] water, long[] pits, boolean sea) {
        static final Stream NONE = new Stream(new long[0], new int[0], new long[0], false);
    }

    final long seed;
    final int sea;   // o bloco de cima do mar
    final RiverFlow rivers;
    private final ChunkGenerator generator;
    private final RandomState random;
    private final LevelHeightAccessor shape;
    private final ThreadLocal<Heights> fast;   // null: gerador que nao e' de ruido
    private final Map<Long, Float> grounds = new ConcurrentHashMap<>();
    private final Map<Long, Node> nodes = new ConcurrentHashMap<>();
    private final Map<Long, Stream> streams = new ConcurrentHashMap<>();
    private final Map<Long, Exit> exits = new ConcurrentHashMap<>();
    private final Map<Long, Lake> lakes = new ConcurrentHashMap<>();

    Hydrology(long seed, ChunkGenerator generator, RandomState random, LevelHeightAccessor shape) {
        this.seed = seed;
        this.generator = generator;
        this.random = random;
        this.shape = shape;
        this.sea = generator.getSeaLevel() - 1;
        this.fast = generator instanceof NoiseBasedChunkGenerator n && n.generatorSettings().value().noiseSettings().getCellWidth() == 4
                ? ThreadLocal.withInitial(() -> new Heights(random, n.generatorSettings().value().noiseSettings())) : null;
        this.rivers = new RiverFlow(this);
    }

    // ---------------------------------------------------------------- terreno

    /** altura num ponto da malha de 4 blocos (px = x / 4), sem as bocas de caverna: um furo com chao alto em toda a volta */
    private double mesh(int px, int pz) {
        double g = raw(px, pz), rim = Double.MAX_VALUE;
        for (int i = 0; i < 4; i++) {   // num vale, pelo menos uma das 4 direcoes continua baixa
            int dx = i == 0 ? 0 : 2, dz = i == 0 ? 2 : (i - 2) * 2;
            double low = Math.min(raw(px + dx, pz + dz), raw(px - dx, pz - dz));
            if (low < g + 6) return g;
            rim = Math.min(rim, low);
        }
        return rim;
    }

    private double raw(int px, int pz) {
        long key = ChunkPos.asLong(px, pz);
        Float g = grounds.get(key);
        if (g != null) return g;
        float h = fast != null ? (float) fast.get().at(px << 2, pz << 2)
                : (float) (generator.getBaseHeight(px << 2, pz << 2, Heightmap.Types.OCEAN_FLOOR_WG, shape, random) - 1 + chance(px, pz, 5) * 0.9);
        // shortcut: ao encher, joga tudo fora e recalcula; trocar por descarte dos mais antigos se viajar longe travar
        if (grounds.size() > CACHE) { grounds.clear(); nodes.clear(); streams.clear(); exits.clear(); lakes.clear(); }
        grounds.put(key, h);
        return h;
    }

    /** altura em qualquer lugar, entre os pontos da malha */
    double ground(double x, double z) {
        int px = Mth.floor(x / 4), pz = Mth.floor(z / 4);
        return Mth.lerp2(x / 4 - px, z / 4 - pz, mesh(px, pz), mesh(px + 1, pz), mesh(px, pz + 1), mesh(px + 1, pz + 1));
    }

    Holder<Biome> biome(int x, int y, int z) {
        return generator.getBiomeSource().getNoiseBiome(x >> 2, y >> 2, z >> 2, random.sampler());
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

    /** o ponto da celula por onde a agua passa: o mais baixo dos 4 da malha */
    Node node(long cell) {
        Node n = nodes.get(cell);
        if (n != null) return n;
        for (int i = 0; i < 4; i++) {
            int px = (ChunkPos.getX(cell) << 1) + (i & 1), pz = (ChunkPos.getZ(cell) << 1) + (i >> 1);
            double g = mesh(px, pz);
            if (n == null || g < n.ground) n = new Node(px << 2, pz << 2, g);
        }
        nodes.put(cell, n);
        return n;
    }

    private double low(int cx, int cz) { return node(ChunkPos.asLong(cx, cz)).ground; }

    // ---------------------------------------------------------------- riachos

    /** a celula para onde a agua desta desce, ou null num buraco */
    private Long slope(int cx, int cz) {
        double here = low(cx, cz), best = 0;
        Long to = null;
        for (int dx = -1; dx <= 1; dx++)
            for (int dz = -1; dz <= 1; dz++) {
                if (dx == 0 && dz == 0) continue;
                double fall = (here - low(cx + dx, cz + dz)) / Math.sqrt(dx * dx + dz * dz);
                if (fall > best) { best = fall; to = ChunkPos.asLong(cx + dx, cz + dz); }
            }
        return to;
    }

    private record Step(long at, double top, int far) implements Comparable<Step> {
        @Override public int compareTo(Step o) {
            int c = Double.compare(top, o.top);
            if (c == 0) c = Integer.compare(far, o.far);
            return c != 0 ? c : Long.compare(at, o.at);
        }
    }

    /** a agua sobe no buraco ate transbordar: o caminho que passa pela beirada mais baixa ate um lugar mais baixo que o fundo */
    private Exit exit(long pit) {
        Exit e = exits.get(pit);
        if (e == null) exits.put(pit, e = overflow(pit));
        return e;
    }

    private Exit overflow(long pit) {
        double bottom = node(pit).ground;
        PriorityQueue<Step> todo = new PriorityQueue<>();
        Map<Long, Long> from = new HashMap<>();
        todo.add(new Step(pit, bottom, 0));
        from.put(pit, pit);
        for (int n = 0; n < ESCAPE && !todo.isEmpty(); n++) {
            Step s = todo.poll();
            if (node(s.at).ground < bottom) {
                long[] path = new long[s.far];
                long at = s.at;
                for (int i = s.far - 1; i >= 0; i--, at = from.get(at)) path[i] = at;
                int pass = 0;
                for (int i = 1; i < path.length; i++) if (node(path[i]).ground > node(path[pass]).ground) pass = i;
                return new Exit(path, pass, node(path[pass]).ground);
            }
            int x = ChunkPos.getX(s.at), z = ChunkPos.getZ(s.at);
            for (int dx = -1; dx <= 1; dx++)
                for (int dz = -1; dz <= 1; dz++) {
                    long to = ChunkPos.asLong(x + dx, z + dz);
                    if (from.putIfAbsent(to, s.at) == null) todo.add(new Step(to, Math.max(s.top, node(to).ground), s.far + 1));
                }
        }
        return Exit.NONE;
    }

    Stream stream(int cx, int cz) {
        double d = NaturalConfig.streamDensity() / 36;
        if (chance(cx, cz, 2) >= d) return Stream.NONE;
        long key = ChunkPos.asLong(cx, cz);
        Stream s = streams.get(key);
        if (s == null) streams.put(key, s = trace(cx, cz, d));
        return s;
    }

    private Stream trace(int cx, int cz, double density) {
        Node spring = node(ChunkPos.asLong(cx, cz));
        if (spring.ground < sea + 3 || chance(cx, cz, 2) >= density * wetness(spring.x, spring.block(), spring.z)) return Stream.NONE;
        List<Long> cells = new ArrayList<>(), pits = new ArrayList<>();
        List<Integer> held = new ArrayList<>();   // nivel do lago que cobre a celula, ou NO_LAKE
        Map<Long, Integer> seen = new HashMap<>();
        long cell = ChunkPos.asLong(cx, cz);
        boolean done = false, reached = false;
        while (!done) {
            Long next = null;
            Exit exit = null;
            int hold = NO_LAKE;
            if (node(cell).ground < sea) done = reached = true;   // chegou no mar ou num rio
            else {
                next = slope(ChunkPos.getX(cell), ChunkPos.getZ(cell));
                if (next == null) {
                    exit = exit(cell);
                    hold = NaturalConfig.lakes() ? lake(cell).level : NO_LAKE;
                    pits.add(cell);
                    done = exit == Exit.NONE || exit.height - Math.max(hold, node(cell).ground) > CUT;
                }
            }
            if (!add(cells, held, seen, cell, hold, cx, cz)) return Stream.NONE;
            if (done && !reached && hold == NO_LAKE) return Stream.NONE;   // nao ha onde a agua parar
            if (done) break;
            if (exit == null) { cell = next; continue; }
            for (int i = 0; i < exit.path.length - 1; i++) {
                Node n = node(exit.path[i]);   // passou da beirada do lago: dali em diante a agua ja desce
                if (i >= exit.pass || hold != NO_LAKE && n.block() < hold && !lake(cell).covers(n.x, n.z)) hold = NO_LAKE;
                if (!add(cells, held, seen, exit.path[i], hold, cx, cz)) return Stream.NONE;
            }
            cell = exit.path[exit.path.length - 1];
        }
        int n = cells.size();
        long[] lakes = pits.stream().mapToLong(Long::longValue).toArray();
        if (n < 5) return Stream.NONE;
        int[] w = new int[n];
        int run = Integer.MAX_VALUE;
        for (int i = 0; i < n; i++) {
            int lake = held.get(i);
            w[i] = run = lake != NO_LAKE ? lake : Math.max(sea, Math.min(run, node(cells.get(i)).block() - 1));
        }
        if (reached) w[n - 1] = sea;
        for (int i = n - 2; i >= 0; i--) w[i] = Math.max(w[i], w[i + 1]);   // um lago cheio levanta a agua que chega nele
        return new Stream(cells.stream().mapToLong(Long::longValue).toArray(), w, lakes, reached);
    }

    /** poe a celula no caminho; se a agua ja passou por ela, corta a volta. false = longe demais da nascente */
    private static boolean add(List<Long> cells, List<Integer> held, Map<Long, Integer> seen, long cell, int hold, int cx, int cz) {
        // longe demais: este riacho nao existe (os que nascem mais perto do fim cobrem o trecho de baixo)
        if (Math.max(Math.abs(ChunkPos.getX(cell) - cx), Math.abs(ChunkPos.getZ(cell) - cz)) > REACH) return false;
        Integer before = seen.get(cell);
        if (before != null)
            while (cells.size() > before) { seen.remove(cells.removeLast()); held.removeLast(); }
        seen.put(cell, cells.size());
        cells.add(cell);
        held.add(hold);
        return true;
    }

    Lake lake(long pit) {
        Lake l = lakes.get(pit);
        if (l == null) lakes.put(pit, l = fill(node(pit)));
        return l;
    }

    /** enche o buraco na malha de 4 blocos ate a beirada mais baixa */
    private Lake fill(Node c) {
        int px = c.x >> 2, pz = c.z >> 2, far = WIDE / 4;
        for (boolean moved = true; moved; ) {   // o fundo de verdade pode estar ao lado do ponto da celula
            moved = false;
            int ox = px, oz = pz;
            for (int i = 0; i < 9; i++)
                if (mesh(ox + i % 3 - 1, oz + i / 3 - 1) < mesh(px, pz)) { px = ox + i % 3 - 1; pz = oz + i / 3 - 1; moved = true; }
            if (Math.max(Math.abs(px - (c.x >> 2)), Math.abs(pz - (c.z >> 2))) > 4) return Lake.NONE;   // nao e' buraco: da para descer
        }
        double bottom = mesh(px, pz);
        PriorityQueue<Step> todo = new PriorityQueue<>();
        Set<Long> seen = new HashSet<>();
        List<Step> in = new ArrayList<>();
        todo.add(new Step(ChunkPos.asLong(px, pz), bottom, 0));
        seen.add(ChunkPos.asLong(px, pz));
        double top = bottom;
        int closed = 0;   // os pontos ate aqui estao cercados por chao da altura de top; os seguintes ja desceram pela passagem
        while (true) {
            Step s = todo.poll();   // aqui top = altura do ponto
            int x = ChunkPos.getX(s.at), z = ChunkPos.getZ(s.at);
            if (s.top < bottom) break;   // transbordou
            if (s.top > top) { top = s.top; closed = in.size(); }
            if (top >= bottom + DEEP || Math.max(Math.abs(x - px), Math.abs(z - pz)) >= far) break;
            in.add(s);
            for (int dx = -1; dx <= 1; dx++)
                for (int dz = -1; dz <= 1; dz++) {
                    long to = ChunkPos.asLong(x + dx, z + dz);
                    if (seen.add(to)) todo.add(new Step(to, mesh(x + dx, z + dz), 0));
                }
        }
        int level = Mth.floor(Math.min(top, bottom + DEEP));
        Set<Long> wet = new HashSet<>();
        for (Step s : in.subList(0, closed)) if (Mth.floor(s.top) < level) wet.add(s.at);
        return level <= sea || level < c.block() || wet.size() < 6 ? Lake.NONE : new Lake(level, wet);
    }

    // ---------------------------------------------------------------- a parte de um chunk

    /** tudo que passa por uma celula, somando os riachos que se juntaram */
    static final class Cell {
        final Node node;
        int water = Integer.MAX_VALUE, springs;   // quantas nascentes ja se juntaram ate aqui: da a largura
        Long down;
        final Map<Long, Integer> downs = new HashMap<>();
        final List<Cell> ups = new ArrayList<>();

        double steep;   // blocos que desce por bloco andado: na ladeira a agua corre mais estreita

        Cell(Node node) { this.node = node; }

        double half() { return Mth.clamp((0.5 + 0.45 * Math.sqrt(springs)) * NaturalConfig.streamWidth() / (1 + 1.5 * steep), 0.9, 7); }
    }

    /** a rede de agua em volta de um chunk */
    Map<Long, Cell> network(ChunkPos chunk, Set<Lake> pools) {
        Map<Long, Cell> cells = new HashMap<>();
        int far = NEAR + 2, r = REACH + far;
        for (int sx = chunk.x * 2 - r; sx <= chunk.x * 2 + 1 + r; sx++)
            for (int sz = chunk.z * 2 - r; sz <= chunk.z * 2 + 1 + r; sz++) {
                Stream s = stream(sx, sz);
                for (int i = 0; i < s.cells.length; i++) {
                    if (away(s.cells[i], chunk) > far) continue;
                    Cell c = cells.computeIfAbsent(s.cells[i], k -> new Cell(node(k)));
                    c.water = Math.min(c.water, s.water[i]);
                    c.springs++;
                    if (i + 1 < s.cells.length) c.downs.merge(s.cells[i + 1], 1, Integer::sum);
                }
                if (NaturalConfig.lakes()) for (long pit : s.pits) if (away(pit, chunk) <= NEAR && lake(pit).level != NO_LAKE) pools.add(lake(pit));
            }
        for (Cell c : cells.values()) {   // a agua nunca se divide: vale a saida por onde passa mais
            int most = 0;
            for (var e : c.downs.entrySet())
                if (e.getValue() > most || e.getValue() == most && e.getKey() < c.down) { most = e.getValue(); c.down = e.getKey(); }
            Cell down = c.down == null ? null : cells.get(c.down);
            if (down != null) { down.ups.add(c); c.steep = Math.max(0, c.water - down.water) / 8.0; }
        }
        return cells;
    }

    /** o desenho da agua neste chunk, ou null se nao passa nada */
    StreamPlan plan(ChunkPos chunk) {
        StreamPlan plan = new StreamPlan(this, chunk);
        Map<Long, Cell> cells = network(chunk, plan.lakes);
        for (var e : cells.entrySet()) {
            if (away(e.getKey(), chunk) > NEAR) continue;
            Cell c = e.getValue(), down = c.down == null ? null : cells.get(c.down);
            if (c.ups.isEmpty()) plan.piece(null, c, down);
            for (Cell up : c.ups) plan.piece(up, c, down);
        }
        return plan.used || !plan.lakes.isEmpty() ? plan : null;
    }

    /** distancia, em celulas, ate as 4 do chunk */
    private static int away(long cell, ChunkPos chunk) {
        int x = ChunkPos.getX(cell) - chunk.x * 2, z = ChunkPos.getZ(cell) - chunk.z * 2;
        return Math.max(Math.max(-x, x - 1), Math.max(-z, z - 1));
    }

    /** altura da agua em 1/4, 1/2 e 3/4 do caminho entre duas celulas: acompanha o terreno, sem nunca subir */
    int[] between(Cell a, Cell b) {
        int[] out = new int[3];
        int last = a.water;
        double dx = b.node.x - a.node.x, dz = b.node.z - a.node.z, side = (a.half() + 1.5) / Math.max(1, Math.sqrt(dx * dx + dz * dz));
        for (int i = 0; i < 3; i++) {
            double t = (i + 1) / 4.0;
            double x = Mth.lerp(t, a.node.x, b.node.x), z = Mth.lerp(t, a.node.z, b.node.z);
            // na encosta vale o lado mais baixo do leito: a agua entra no morro em vez de ficar pendurada nele
            double low = ground(x, z);
            for (double k = -side; k <= side; k += side / 2) low = Math.min(low, ground(x - dz * k, z + dx * k));
            int g = Mth.floor(low);
            out[i] = last = Math.min(last, Math.max(g - 1, b.water));
        }
        return out;
    }
}
