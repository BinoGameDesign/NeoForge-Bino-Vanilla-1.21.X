package com.bino.binosdistant.client;

import com.bino.binosdistant.BinosDistant;
import com.bino.binosdistant.DistantConfig;
import com.bino.binosdistant.lod.ColumnScan;
import com.bino.binosdistant.lod.Guess;
import com.bino.binosdistant.lod.LodStore;
import com.bino.binosdistant.lod.Section;
import it.unimi.dsi.fastutil.longs.Long2LongOpenHashMap;
import it.unimi.dsi.fastutil.objects.Object2IntMap;
import net.minecraft.client.Minecraft;
import net.minecraft.client.multiplayer.ClientLevel;
import net.minecraft.client.renderer.texture.TextureAtlasSprite;
import net.minecraft.core.BlockPos;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.inventory.InventoryMenu;
import net.minecraft.world.level.ChunkPos;
import net.minecraft.world.level.chunk.ChunkAccess;
import net.minecraft.world.level.chunk.LevelChunkSection;
import net.minecraft.world.level.levelgen.Heightmap;
import net.minecraft.world.level.storage.LevelResource;
import net.minecraft.world.phys.Vec3;

import java.nio.file.Path;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.HashMap;
import java.util.Iterator;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.concurrent.ConcurrentHashMap;
import java.util.concurrent.ConcurrentLinkedQueue;
import java.util.concurrent.PriorityBlockingQueue;
import java.util.concurrent.ThreadPoolExecutor;
import java.util.concurrent.TimeUnit;

// O terreno distante do mundo em que o jogador esta: a arvore de pedacos, quem trabalha em segundo plano e o que aparece.
//  - pedacos longe ficam inteiros (poucos detalhes); perto, dividem em 4 com o dobro do detalhe (choose)
//  - um pedaco so e' dividido quando os 4 filhos estao prontos: nunca abre buraco
//  - as threads de fundo tem prioridade minima e descansam quando o FPS cai
final class LodWorld implements AutoCloseable {
    static final class Node {
        final int level, x, z;
        Mesh mesh;                     // null com ready = vazio (nada para desenhar)
        boolean ready, building;
        long used, builtAt;
        double dist;
        int[] ranges;                  // o que desenhar: pares (primeira face, quantas), solido e depois agua
        int solidRanges, seen = -1;

        Node(int level, int x, int z) { this.level = level; this.x = x; this.z = z; }
        int size() { return Section.SIZE << level; }
    }

    private record Built(Node node, Mesh mesh, int epoch) {}
    private record Job(double priority, Runnable work) implements Runnable, Comparable<Job> {
        @Override public void run() { work.run(); }
        @Override public int compareTo(Job o) { return Double.compare(priority, o.priority); }
    }

    private static final double SCAN = -1, IMPORT = 1e9, SAVE = -2;

    final ClientLevel level;
    private final LodStore store;
    private final Guess guess;
    private final WorldReader reader;
    private final ColumnScan scan;
    private final BlockPaint paint;
    private final TextureAtlasSprite white;
    private final ThreadPoolExecutor pool;
    private final int threads;

    private final Map<Long, Node> nodes = new HashMap<>();
    private final Set<Long> stale = ConcurrentHashMap.newKeySet();
    private final ConcurrentLinkedQueue<Built> built = new ConcurrentLinkedQueue<>();
    final Shadows shadows = new Shadows();
    final List<Node> visible = new ArrayList<>();
    private final List<Node> wanted = new ArrayList<>();
    private int inFlight, epoch;
    private boolean pack;
    private Object2IntMap<?> ids;

    private Long2LongOpenHashMap covered = new Long2LongOpenHashMap();   // chunk que o jogo desenha -> desde que tick
    private int coveredVersion, coverX, coverZ, coverR;
    private long tick;
    private static final long MEMORY = 1L << 30;   // memoria de video: acima disto o detalhe extra desce; o escolhido so desce com 50% a mais
    private static final float BEST = 1.7f;
    private float relief = 1, roof = BEST;   // qualidade automatica: 1 = a escolhida, menos = mais simples, mais = sobrou FPS
    private volatile boolean tired;    // FPS baixo: as threads de fundo descansam

    LodWorld(Minecraft mc, ClientLevel level) {
        this.level = level;
        eye = mc.player == null ? Vec3.ZERO : mc.player.position();
        var host = mc.getSingleplayerServer();
        ServerLevel server = host == null ? null : host.getLevel(level.dimension());
        ResourceLocation dim = level.dimension().location();
        Path dir;
        if (server != null) dir = host.getWorldPath(LevelResource.ROOT).resolve(BinosDistant.MOD_ID);
        else {
            // shortcut: um endereco = um mundo. Servidor que troca de mundo sem trocar o nome da dimensao mistura os dois
            var data = mc.getCurrentServer();
            dir = mc.gameDirectory.toPath().resolve(BinosDistant.MOD_ID).resolve((data == null ? "servidor" : data.ip).replaceAll("[^A-Za-z0-9._-]", "_"));
        }
        dir = dir.resolve(dim.getNamespace() + "_" + dim.getPath().replace('/', '_')).normalize();
        // shortcut: as cores ja gravadas nao mudam com outro resource pack; so quando o chunk for visto de novo
        paint = new BlockPaint();
        var gen = server == null ? null : server.getChunkSource().getGenerator();
        guess = server == null || !DistantConfig.generate() ? null : new Guess(gen, server.getChunkSource().randomState(), server, paint);
        store = new LodStore(dir, level.dimension(), guess == null ? 0 : guess.stamp(), k -> {
            stale.add(k);
            shadows.changed(k);
        });
        reader = server == null ? null : new WorldReader(server);
        scan = new ColumnScan(paint, level.getMinBuildHeight(), server != null ? gen.getSeaLevel() <= level.getMinBuildHeight()
                : level.dimension() == net.minecraft.world.level.Level.END);
        white = mc.getTextureAtlas(InventoryMenu.BLOCK_ATLAS).apply(ResourceLocation.fromNamespaceAndPath("neoforge", "white"));
        threads = DistantConfig.threads();
        pool = new ThreadPoolExecutor(threads, threads, 1, TimeUnit.MINUTES, new PriorityBlockingQueue<>(), r -> {
            Thread t = new Thread(r, "Distant+");
            t.setDaemon(true);
            t.setPriority(Thread.MIN_PRIORITY);
            return t;
        });
        if (reader != null) submit(IMPORT, this::startImport);
    }

    static boolean supports(ClientLevel level) { return !level.dimensionType().hasCeiling(); }   // Nether: teto de pedra, nada para ver longe

    private void submit(double priority, Runnable work) {
        if (pool.isShutdown()) return;
        pool.execute(new Job(priority, () -> {
            long t = System.nanoTime();
            try { work.run(); }
            catch (Throwable e) {
                if (!pool.isShutdown()) BinosDistant.LOGGER.error("Distant+: erro em segundo plano", e);
            }
            if (tired && priority >= 0) try { Thread.sleep(Math.min(500, (System.nanoTime() - t) / 500_000)); } catch (InterruptedException stop) { Thread.currentThread().interrupt(); }
        }));
    }

    // ------------------------------------------------------------------ dados que chegam

    /** um chunk do jogo chegou ou esta indo embora (com o que foi construido nele) */
    void chunk(ChunkAccess chunk) {
        LevelChunkSection[] sections = chunk.getSections();
        ChunkPos p = chunk.getPos();
        submit(SCAN, () -> store.putChunk(p.x, p.z, scan.chunk(sections, p.x, p.z)));
    }

    private void startImport() {
        List<ChunkPos> regions = reader.regions();
        Vec3 cam = eye;
        double cx = cam.x / 512, cz = cam.z / 512;
        regions.sort(Comparator.comparingDouble(r -> Math.hypot(r.x + 0.5 - cx, r.z + 0.5 - cz)));
        importNext(regions.iterator(), null, 0);
    }

    /** chunks ja salvos no mundo, do mais perto para o mais longe, 16 por vez */
    private void importNext(Iterator<ChunkPos> regions, ChunkPos region, int from) {
        if (region == null || from == 1024) {
            if (!regions.hasNext()) return;
            region = regions.next();
            from = 0;
        }
        int next = from;
        for (int read = 0; next < 1024 && read < 16; next++) {
            int cx = region.x * 32 + (next & 31), cz = region.z * 32 + (next >> 5);
            if (store.hasChunk(cx, cz)) continue;
            read++;
            try {
                LevelChunkSection[] s = reader.read(cx, cz);
                if (s != null) store.putChunk(cx, cz, scan.chunk(s, cx, cz));
            } catch (RuntimeException broken) {
                BinosDistant.LOGGER.debug("Distant+: chunk {} {} ilegivel", cx, cz, broken);
            }
        }
        ChunkPos at = region;
        int n = next;
        submit(IMPORT, () -> importNext(regions, at, n));
    }

    // ------------------------------------------------------------------ a cada tick

    private volatile Vec3 eye;

    void tick(Minecraft mc) {
        tick++;
        eye = mc.gameRenderer.getMainCamera().getPosition();
        cover(mc);
        if (tick % 40 == 0) {
            int limit = mc.options.framerateLimit().get(), fps = mc.getFps();
            float goal = Math.min(50, limit * 0.8f);
            tired = fps < goal * 0.7f;
            long memory = 0;
            for (Node n : nodes.values()) if (n.mesh != null) memory += n.mesh.bytes() * (pack ? 7L : 4) / 4;   // o Iris guarda mais dados por vertice
            if (!DistantConfig.auto()) relief = 1;
            else if (fps < goal || memory > (relief > 1 ? MEMORY : MEMORY * 3 / 2)) {
                if (relief > 1) roof = Math.max(1, relief * 0.9f);   // subiu demais: nao tentar de novo tao cedo
                relief = Math.max(0.65f, relief * 0.88f);
            } else if (fps > Math.min(100, limit * 0.93f) && inFlight == 0 && relief < roof) relief = Math.min(roof, relief * 1.06f);
            if (tick % 6000 == 0) roof = BEST;
        }
        shadows.request(eye, DistantConfig.blocks(), (x, z) -> submit(5000, () -> shadows.read(store.complete(Shadows.LEVEL, x, z, guess))));
        if (tick % 1200 == 0) submit(SAVE, store::save);
        if (tick % 20 == 0) nodes.values().removeIf(n -> {
            if (n.building || tick - n.used < 200) return false;
            if (n.mesh != null) n.mesh.close();
            return true;
        });
    }

    /** quais chunks o jogo esta desenhando: ali o terreno distante some */
    private void cover(Minecraft mc) {
        int r = mc.options.getEffectiveRenderDistance() + 1, w = r * 2 + 3;
        int cx = (int) Math.floor(eye.x / 16), cz = (int) Math.floor(eye.z / 16);
        boolean[] loaded = new boolean[w * w];
        for (int i = 0; i < loaded.length; i++) loaded[i] = level.getChunkSource().getChunkNow(cx - r - 1 + i % w, cz - r - 1 + i / w) != null;
        Long2LongOpenHashMap now = new Long2LongOpenHashMap();
        boolean same = true;
        double reach = (r - 1) * 16;
        for (int z = 1; z < w - 1; z++)
            for (int x = 1; x < w - 1; x++) {
                boolean all = true;   // o jogo so monta um chunk quando os vizinhos chegaram
                for (int i = -1; i <= 1 && all; i++) for (int j = -1; j <= 1 && all; j++) all = loaded[(z + i) * w + x + j];
                if (!all) continue;
                int px = cx - r - 1 + x, pz = cz - r - 1 + z;
                if (Math.hypot(gap(eye.x, px * 16, 16), gap(eye.z, pz * 16, 16)) >= reach || !built(mc, px, pz)) continue;
                long key = ChunkPos.asLong(px, pz), since = covered.getOrDefault(key, tick);
                now.put(key, since);
                if (tick - since == SETTLE || !covered.containsKey(key)) same = false;
            }
        same &= now.size() == covered.size();
        covered = now;
        coverX = cx; coverZ = cz; coverR = r;
        if (!same) coveredVersion++;
    }

    private static final int SETTLE = 4;   // ticks entre a primeira secao pronta e o resto do chunk

    /** o jogo (ou o Sodium) ja montou alguma secao da superficie deste chunk? Antes disso, esconder o distante abre um buraco.
     *  Basta uma: as que ficam atras de um morro nunca sao montadas */
    private boolean built(Minecraft mc, int cx, int cz) {
        BlockPos.MutableBlockPos at = new BlockPos.MutableBlockPos();
        for (int i = 0; i < 5; i++) {
            int x = cx * 16 + (i == 4 ? 8 : 3 + (i & 1) * 9), z = cz * 16 + (i == 4 ? 8 : 3 + (i >> 1) * 9);
            at.set(x, level.getHeight(Heightmap.Types.WORLD_SURFACE, x, z) - 1, z);
            if (at.getY() < level.getMinBuildHeight() || mc.levelRenderer.isSectionCompiled(at)) return true;   // coluna vazia: nada para montar
        }
        return false;
    }

    private boolean covered(int cx, int cz) {
        long since = covered.getOrDefault(ChunkPos.asLong(cx, cz), Long.MAX_VALUE);
        return since != Long.MAX_VALUE && tick - since >= SETTLE;
    }

    private static double gap(double p, double from, double size) { return Math.max(0, Math.max(from - p, p - from - size)); }

    // ------------------------------------------------------------------ a cada quadro

    private double range, sharp;
    private Vec3 cam = Vec3.ZERO;

    /** escolhe os pedacos do quadro (visible, do mais perto para o mais longe) e pede os que faltam */
    void update(Vec3 cam) {
        boolean p = Link.pack();
        Object2IntMap<?> i = p ? Link.ids() : null;
        if (p != pack || i != ids) {   // shaderpack ligado, desligado ou trocado: as faces mudam de formato
            pack = p;
            ids = i;
            dropMeshes();
        }
        receive();
        this.cam = cam;
        range = DistantConfig.blocks();
        sharp = DistantConfig.quality().sharp * relief;
        visible.clear();
        wanted.clear();
        int size = Section.SIZE << Section.MAX_LEVEL;
        int x0 = (int) Math.floor((cam.x - range) / size), x1 = (int) Math.floor((cam.x + range) / size);
        int z0 = (int) Math.floor((cam.z - range) / size), z1 = (int) Math.floor((cam.z + range) / size);
        for (int x = x0; x <= x1; x++) for (int z = z0; z <= z1; z++) choose(node(Section.MAX_LEVEL, x, z));
        visible.sort(Comparator.comparingDouble(n -> n.dist));
        // primeiro o horizonte inteiro com pouco detalhe, depois o detalhe do mais perto para o mais longe
        wanted.sort(Comparator.comparingDouble(LodWorld::urgency));
        for (Node n : wanted) {
            if (inFlight >= threads * 3) break;
            build(n);
        }
    }

    private static double urgency(Node n) { return n.dist + (Section.MAX_LEVEL - n.level) * 1000.0 + (n.ready ? 500 : 0); }

    private Node node(int level, int x, int z) {
        Node n = nodes.computeIfAbsent(Section.key(level, x, z), k -> new Node(level, x, z));
        n.used = tick;
        n.dist = Math.hypot(gap(cam.x, (double) x * n.size(), n.size()), gap(cam.z, (double) z * n.size(), n.size()));
        return n;
    }

    private void choose(Node n) {
        if (skip(n)) return;
        // perto dos chunks do jogo, sempre fino: um quadro escondido tem que ser do tamanho de um chunk
        if (n.level > 0 && n.dist < Math.max(n.size() * sharp, n.level > 2 ? (coverR + 1) * 16 : 0)) {
            Node[] kids = new Node[4];
            boolean all = true;
            for (int i = 0; i < 4; i++) {
                Node k = kids[i] = node(n.level - 1, n.x * 2 + (i & 1), n.z * 2 + (i >> 1));
                if (k.ready || skip(k)) continue;
                all = false;
                want(k);
            }
            if (all || !n.ready) {
                for (Node k : kids) if (all || k.ready) choose(k);
                if (!all) want(n);
                return;
            }
        }
        want(n);
        if (n.mesh != null) visible.add(n);
    }

    /** fora do alcance, ou todo debaixo dos chunks que o jogo desenha: nao gasta memoria com ele */
    private boolean skip(Node n) {
        if (n.dist > range) return true;
        if (n.level > 3) return false;
        int size = n.size() / 16, x0 = n.x * size, z0 = n.z * size;
        for (int z = z0; z < z0 + size; z++) for (int x = x0; x < x0 + size; x++) if (!covered(x, z)) return false;
        return true;
    }

    private void want(Node n) {
        if (n.building) return;
        if (!n.ready) wanted.add(n);
        else if (tick - n.builtAt > 40 && stale.contains(Section.key(n.level, n.x, n.z))) wanted.add(n);
    }

    private void build(Node n) {
        n.building = true;
        inFlight++;
        stale.remove(Section.key(n.level, n.x, n.z));   // o que mudar daqui em diante conta de novo
        int e = epoch;
        boolean p = pack;
        Object2IntMap<?> i = ids;
        submit(urgency(n), () -> {
            Mesh m = null;
            try {
                m = Mesh.build(store.complete(n.level, n.x, n.z, guess), level.getMinBuildHeight(), p, i, white, paint);
            } finally {
                built.add(new Built(n, m, e));
                if (pool.isShutdown()) discard();
            }
        });
    }

    private void receive() {
        int budget = 6 << 20;   // bytes por quadro para a placa de video
        Built b;
        while (budget > 0 && (b = built.poll()) != null) {
            Node n = b.node;
            n.building = false;
            inFlight--;
            if (b.epoch != epoch) {
                if (b.mesh != null) b.mesh.close();
                continue;
            }
            if (n.mesh != null) n.mesh.close();
            n.mesh = b.mesh;
            n.ready = true;   // tambem se deu erro (ja foi para o log): nao tentar de novo sem parar
            n.builtAt = tick;
            n.seen = -1;
            if (n.mesh == null) continue;
            if (n.mesh.empty()) {
                n.mesh.close();
                n.mesh = null;
                continue;
            }
            budget -= n.mesh.bytes();
            n.mesh.upload();
        }
    }

    /** prepara n.ranges: tudo, ou so os quadros onde o jogo nao esta desenhando */
    void ranges(Node n) {
        if (n.seen == coveredVersion) return;
        n.seen = coveredVersion;
        Mesh m = n.mesh;
        int size = n.size(), tiles = m.side * m.side, tile = size / m.side;
        long x0 = (long) n.x * size, z0 = (long) n.z * size;
        long west = (long) (coverX - coverR) * 16, north = (long) (coverZ - coverR) * 16, span = (coverR * 2L + 1) * 16;
        boolean near = x0 < west + span && x0 + size > west && z0 < north + span && z0 + size > north;
        boolean[] hide = new boolean[tiles];
        if (near) for (int t = 0; t < tiles; t++) hide[t] = touchesGame(x0 + t % m.side * tile, z0 + t / m.side * tile, tile);
        int[] out = new int[tiles * 4 + 4];
        int k = runs(m.solid.start, hide, out, 0);
        n.solidRanges = k;
        n.ranges = java.util.Arrays.copyOf(out, runs(m.water.start, hide, out, k));
    }

    private static int runs(int[] start, boolean[] hide, int[] out, int k) {
        int from = -1;
        for (int t = 0; t <= hide.length; t++) {
            boolean show = t < hide.length && !hide[t];
            if (show && from < 0) from = t;
            if (!show && from >= 0) {
                if (start[t] > start[from]) {
                    out[k++] = start[from];
                    out[k++] = start[t] - start[from];
                }
                from = -1;
            }
        }
        return k;
    }

    private boolean touchesGame(long x, long z, int size) {
        int x1 = (int) Math.min(coverX + coverR, x + size - 1 >> 4), z1 = (int) Math.min(coverZ + coverR, z + size - 1 >> 4);
        for (int cz = (int) Math.max(coverZ - coverR, z >> 4); cz <= z1; cz++)
            for (int cx = (int) Math.max(coverX - coverR, x >> 4); cx <= x1; cx++)
                if (covered(cx, cz)) return true;
        return false;
    }

    private void dropMeshes() {
        epoch++;
        for (Node n : nodes.values()) {
            if (n.mesh != null) n.mesh.close();
            n.mesh = null;
            n.ready = false;
        }
    }

    private void discard() {
        for (Built b; (b = built.poll()) != null; ) if (b.mesh != null) b.mesh.close();
    }

    /** ao sair do mundo: para tudo e grava */
    @Override
    public void close() {
        pool.getQueue().clear();
        pool.shutdown();   // sem interromper: uma thread interrompida no meio da leitura fecharia o arquivo de regiao
        try {
            if (!pool.awaitTermination(3, TimeUnit.SECONDS)) BinosDistant.LOGGER.warn("Distant+: uma conta de fundo demorou para parar");
        } catch (InterruptedException e) { Thread.currentThread().interrupt(); }
        discard();
        dropMeshes();
        nodes.clear();
        shadows.close();
        store.close();
    }
}
