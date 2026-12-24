package com.bino.binosnatural.client.foliage;

import com.bino.binosnatural.NaturalConfig.FoliageOptions;
import com.bino.binosnatural.BinosNatural;
import com.bino.binosnatural.NaturalConfig;
import com.bino.binosnatural.client.OceanClient;
import com.mojang.blaze3d.shaders.Uniform;
import com.mojang.blaze3d.systems.RenderSystem;
import com.mojang.blaze3d.vertex.DefaultVertexFormat;
import com.mojang.blaze3d.vertex.VertexBuffer;
import com.mojang.blaze3d.vertex.VertexFormat;
import java.io.IOException;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.concurrent.ConcurrentHashMap;
import java.util.function.Predicate;
import net.minecraft.Util;
import net.minecraft.client.Minecraft;
import net.minecraft.client.multiplayer.ClientLevel;
import net.minecraft.client.renderer.RenderType;
import net.minecraft.client.renderer.ShaderInstance;
import net.minecraft.client.renderer.block.BlockModelShaper;
import net.minecraft.core.BlockPos;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.util.Mth;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.chunk.LevelChunk;
import net.minecraft.world.level.chunk.LevelChunkSection;
import net.minecraft.world.phys.Vec3;
import net.neoforged.api.distmarker.Dist;
import net.neoforged.bus.api.EventPriority;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.fml.common.EventBusSubscriber;
import net.neoforged.neoforge.client.event.ClientTickEvent;
import net.neoforged.neoforge.client.event.ModelEvent;
import net.neoforged.neoforge.client.event.RegisterShadersEvent;
import net.neoforged.neoforge.client.event.RenderFrameEvent;
import net.neoforged.neoforge.client.event.RenderLevelStageEvent;
import net.neoforged.neoforge.event.level.ChunkEvent;

// Folhagem 3D do Natural+ (24/12, pedido do Bino; ideia vista no mod KJ Foliage, codigo e desenhos nossos).
//  - Grama, trevos, flores, samambaias, juncos... nascem em cima do chao (Flora diz o que nasce em cada bioma).
//  - As plantas do jogo perto da camera (28 blocos) tambem balancam e deitam (SwayModel).
//  - Tudo e' so visual, no cliente: nada muda no mundo, nada para colher.
// Como funciona: o mundo em volta da camera e' dividido em pedacos de 8x16x8 (FoliageTile). Cada um e' montado uma vez,
// poucos por quadro (2 ms), e so' refeito quando um bloco muda ou alguem amassa a grama. Longe, menos tufos.
//  Sem shaderpack: shader proprio (natural_foliage) com rajadas de vento. Com shaderpack: o shader de plantas dele.
@EventBusSubscriber(modid = BinosNatural.MOD_ID, value = Dist.CLIENT)
public final class Foliage {
    private Foliage() {}

    private static final int PLANTS_IN = 28, PLANTS_OUT = 36, HEIGHT_RANGE = 40;
    private static final long BUDGET = 2_000_000, HARD_BUDGET = 6_000_000;   // ns por quadro: normal / coladas na camera
    private static final Predicate<BlockState> RELEVANT = s -> Flora.ground(s) || SwayModel.sways(s.getBlock());

    private static final Map<Long, FoliageTile> TILES = new HashMap<>();
    // pedacos cujas plantas a folhagem desenha: lido pelas threads que montam o terreno
    private static final Set<Long> TAKEN = ConcurrentHashMap.newKeySet();
    private static ShaderInstance shader;
    private static FoliageOptions opts = NaturalConfig.foliage();
    private static ClientLevel world;
    private static boolean pack, broken, rescan, mine;
    private static final List<FoliageTile> ORDER = new ArrayList<>();   // com algo para desenhar, da frente para tras
    private static float quality = 1;   // qualidade automatica: encolhe as distancias quando o FPS cai
    private static int settle, slow;
    private static int stamp, lastX, lastZ, lastY, scanWait;

    static FoliageOptions opts() { return opts; }

    // ------------------------------------------------------------------ registro

    @SubscribeEvent
    public static void shaders(RegisterShadersEvent e) throws IOException {
        e.registerShader(new ShaderInstance(e.getResourceProvider(), ResourceLocation.fromNamespaceAndPath(BinosNatural.MOD_ID, "natural_foliage"),
                DefaultVertexFormat.BLOCK), s -> shader = s);
    }

    @SubscribeEvent(priority = EventPriority.LOWEST)
    public static void bake(ModelEvent.ModifyBakingResult e) {
        for (Block b : BuiltInRegistries.BLOCK)
            if (SwayModel.sways(b))
                for (BlockState s : b.getStateDefinition().getPossibleStates())
                    e.getModels().computeIfPresent(BlockModelShaper.stateToModelLocation(s), (k, m) -> new SwayModel(m));
    }

    // ------------------------------------------------------------------ avisos do mundo

    private static long key(int x, int y, int z) { return BlockPos.asLong(x >> 3, y >> 4, z >> 3); }

    static boolean taken(BlockPos p) { return !TAKEN.isEmpty() && TAKEN.contains(key(p.getX(), p.getY(), p.getZ())); }

    /** ha folhagem no pedaco do chao embaixo deste bloco? */
    static boolean has(int x, int y, int z) { return TILES.containsKey(key(x, y - 1, z)); }

    /** blocos ou luz mudaram (LevelRendererFoliageMixin) */
    public static void changed(int x0, int y0, int z0, int x1, int y1, int z1) {
        if (mine || TILES.isEmpty() && world == null) return;
        for (int x = x0 >> 3; x <= x1 >> 3; x++)
            for (int z = z0 >> 3; z <= z1 >> 3; z++)
                for (int y = y0 >> 4; y <= y1 >> 4; y++) {
                    FoliageTile t = TILES.get(BlockPos.asLong(x, y, z));
                    if (t != null) t.dirty = true;
                    else rescan = true;   // talvez agora tenha grama ali
                }
    }

    // o chao embaixo e a metade de cima das plantas altas podem estar em outro pedaco
    static void bend(int x, int y, int z) {
        for (int dy = -1; dy <= 1; dy++) {
            FoliageTile t = TILES.get(key(x, y + dy, z));
            if (t != null) t.bent = true;
        }
    }

    public static void blast(Vec3 at, float radius) { if (opts.on() && !broken) Trail.blast(at, radius); }

    /** o jogo refez o terreno todo (texturas, shaderpack, distancia): comeca de novo */
    public static void reset() {
        TAKEN.clear();
        TILES.values().forEach(FoliageTile::close);
        TILES.clear();
        ORDER.clear();
        FoliageTile.forgetSprites();
        Trail.clear();
        settle = 300;
        rescan = true;
        scanWait = 0;
    }

    @SubscribeEvent
    public static void onChunk(ChunkEvent.Load e) { if (e.getLevel().isClientSide()) rescan = true; }

    @SubscribeEvent
    public static void onChunk(ChunkEvent.Unload e) { if (e.getLevel().isClientSide()) rescan = true; }

    // qualquer erro: desliga a folhagem e devolve as plantas ao terreno (nunca deixa planta invisivel)
    private static void fail(Throwable t) {
        BinosNatural.LOGGER.error("Folhagem do Natural+ falhou; desligando ate reiniciar", t);
        broken = true;
        mine = false;
        Minecraft.getInstance().levelRenderer.allChanged();   // chama reset()
    }

    // ------------------------------------------------------------------ tick

    @SubscribeEvent
    public static void onTick(ClientTickEvent.Post e) {
        Minecraft mc = Minecraft.getInstance();
        if (broken || mc.level == null || mc.player == null || mc.isPaused()) return;
        try {
            FoliageOptions now = NaturalConfig.foliage();
            if (!now.equals(opts)) {
                opts = now;
                quality = 1;
                mc.levelRenderer.allChanged();
            }
            if (!opts.on()) return;
            if (opts.auto()) adapt(mc);
            Wind.tick(mc.level);
            if (opts.trail()) Trail.tick(mc, mc.level, opts.recover() * 20);
            if (opts.particles()) FoliageLife.tick(mc.level, mc.gameRenderer.getMainCamera().getBlockPosition());
            for (FoliageTile t : TILES.values())
                if (t.linger > 0 && --t.linger == 0) {
                    t.plants.close();
                    t.dirty |= t.near;   // a camera voltou nesse meio tempo: pega as plantas de novo
                }
            if (scanWait > 0) scanWait--;
        } catch (Throwable t) { fail(t); }
    }

    // Qualidade automatica, como nos consoles: 5 segundos seguidos abaixo de 50 FPS e a folhagem detalhada fica mais perto.
    // So desce (100%, 75%, 55%, 40%); volta ao maximo ao mudar uma opcao ou abrir outro mundo. Assim nunca fica subindo e descendo.
    private static void adapt(Minecraft mc) {
        if (settle > 0) { settle--; return; }   // mundo carregando: o FPS ainda nao diz nada
        if (!mc.isWindowActive() || mc.screen != null || quality < 0.45f) { slow = 0; return; }
        slow = mc.getFps() < 50 && mc.getFps() < mc.options.framerateLimit().get() * 0.85f ? slow + 1 : 0;
        if (slow < 100) return;
        slow = 0;
        settle = 200;
        quality = quality > 0.9f ? 0.75f : quality > 0.7f ? 0.55f : 0.40f;
        rescan = true;
        BinosNatural.LOGGER.info("Folhagem: FPS baixo ({}), qualidade em {}%", mc.getFps(), Math.round(quality * 100));
    }

    private static float distance() { return Math.max(16, opts.distance() * quality); }

    // ------------------------------------------------------------------ montar (antes do quadro)

    @SubscribeEvent
    public static void onFrame(RenderFrameEvent.Pre e) {
        Minecraft mc = Minecraft.getInstance();
        if (broken) return;
        try {
            if (mc.level != world) { reset(); quality = 1; world = mc.level; }
            if (world == null || mc.player == null) return;
            if (!opts.on()) return;
            boolean p = OceanClient.irisShaders();
            if (p != pack) {
                pack = p;
                if (TAKEN.isEmpty()) reset();
                else mc.levelRenderer.allChanged();   // chama reset() e devolve as plantas ao terreno
            }
            if (!pack && shader == null) return;
            Vec3 cam = mc.gameRenderer.getMainCamera().getPosition();
            int cx = Mth.floor(cam.x) >> 3, cy = Mth.floor(cam.y) >> 3, cz = Mth.floor(cam.z) >> 3;
            if (cx != lastX || cy != lastY || cz != lastZ) rescan = true;
            if (rescan && scanWait == 0) {
                lastX = cx; lastY = cy; lastZ = cz;
                rescan = false;
                scanWait = 5;
                scan(cam);
            }
            work(cam);
        } catch (Throwable t) { fail(t); }
    }

    // quais pedacos existem em volta da camera
    private static void scan(Vec3 cam) {
        stamp++;
        int r = ((int) distance() >> 4) + 1, ccx = Mth.floor(cam.x) >> 4, ccz = Mth.floor(cam.z) >> 4;
        double max = distance() + 8;
        for (int cx = ccx - r; cx <= ccx + r; cx++)
            for (int cz = ccz - r; cz <= ccz + r; cz++) {
                LevelChunk chunk = world.getChunkSource().getChunkNow(cx, cz);
                if (chunk == null) continue;
                LevelChunkSection[] sections = chunk.getSections();
                for (int i = 0; i < sections.length; i++) {
                    int y0 = chunk.getSectionYFromSectionIndex(i) << 4;
                    if (Math.abs(y0 + 8 - cam.y) > HEIGHT_RANGE || sections[i].hasOnlyAir() || !sections[i].maybeHas(RELEVANT)) continue;
                    for (int q = 0; q < 4; q++) {
                        int x0 = (cx << 4) + (q & 1) * 8, z0 = (cz << 4) + (q >> 1) * 8;
                        double dx = x0 + 4 - cam.x, dz = z0 + 4 - cam.z;
                        if (dx * dx + dz * dz > max * max) continue;
                        TILES.computeIfAbsent(key(x0, y0, z0), k -> new FoliageTile(x0, y0, z0)).seen = stamp;
                    }
                }
            }
        TILES.entrySet().removeIf(en -> {
            FoliageTile t = en.getValue();
            if (t.seen == stamp) return false;
            if (t.taken) { TAKEN.remove(en.getKey()); terrain(t); }
            t.close();
            return true;
        });
    }

    private static final List<FoliageTile> QUEUE = new ArrayList<>();

    private static void work(Vec3 cam) {
        QUEUE.clear();
        for (FoliageTile t : TILES.values()) {
            t.measure(cam);
            // nivel de detalhe com uma folga, para nao ficar trocando na divisa
            int lod = t.dist < (t.lod == 0 ? 19 : 16) * quality ? 0 : t.dist < (t.lod <= 1 ? 37 : 33) * quality ? 1 : 2;
            if (lod != t.lod) { t.lod = lod; t.dirty = true; }
            boolean near = opts.plants() && t.dist < Math.min(t.near ? PLANTS_OUT : PLANTS_IN, distance() * 0.8 - (t.near ? 8 : 12));   // antes de a grama sumir ao longe
            if (near != t.near) {
                t.near = near;
                if (near) t.dirty = true;
                else if (t.taken) release(t);
            }
            if (t.dirty || t.bent) QUEUE.add(t);
        }
        if (!QUEUE.isEmpty()) build();
        ORDER.clear();
        for (FoliageTile t : TILES.values()) if (t.grass.filled() || t.plants.filled()) ORDER.add(t);
        ORDER.sort(Comparator.comparingDouble(t -> t.dist));
    }

    private static void build() {
        QUEUE.sort(Comparator.comparingDouble(t -> t.dist));
        long start = Util.getNanos();
        for (FoliageTile t : QUEUE) {
            long spent = Util.getNanos() - start;
            if (spent > (t.dist < 14 ? HARD_BUDGET : BUDGET)) break;
            if (t.dirty) {
                LevelChunk chunk = world.getChunkSource().getChunkNow(t.x0 >> 4, t.z0 >> 4);
                if (chunk == null) continue;
                t.build(world, chunk.getSection(chunk.getSectionIndex(t.y0)), opts);
            }
            t.dirty = t.bent = false;
            t.grass.upload(t.x0, t.y0, t.z0, pack);
            t.plants.upload(t.x0, t.y0, t.z0, pack);
            if (t.near && !t.taken && t.linger == 0 && t.plants.filled()) take(t);
            else if (t.taken && !t.plants.filled()) { t.taken = false; TAKEN.remove(key(t.x0, t.y0, t.z0)); }
        }
    }

    // a folhagem ja desenha as plantas deste pedaco: tira do terreno
    private static void take(FoliageTile t) {
        t.taken = true;
        TAKEN.add(key(t.x0, t.y0, t.z0));
        terrain(t);
    }

    // devolve ao terreno; continua desenhando por meio segundo, ate o terreno ficar pronto (sem piscar)
    private static void release(FoliageTile t) {
        t.taken = false;
        t.linger = 12;
        TAKEN.remove(key(t.x0, t.y0, t.z0));
        terrain(t);
    }

    private static void terrain(FoliageTile t) {
        mine = true;   // este aviso e' nosso: nao refazer a folhagem por causa dele
        Minecraft.getInstance().levelRenderer.setSectionDirty(t.x0 >> 4, t.y0 >> 4, t.z0 >> 4);
        mine = false;
    }

    // ------------------------------------------------------------------ desenhar

    @SubscribeEvent
    public static void onStage(RenderLevelStageEvent e) {
        if (e.getStage() != RenderLevelStageEvent.Stage.AFTER_CUTOUT_BLOCKS || broken || !opts.on() || TILES.isEmpty()) return;
        try { draw(e); } catch (Throwable t) { fail(t); }
    }

    private static void draw(RenderLevelStageEvent e) {
        boolean shadow = pack && IrisTerrain.shadowPass();   // o Iris chama este mesmo evento ao desenhar as sombras
        Vec3 cam = e.getCamera().getPosition();
        RenderType layer = RenderType.cutoutMipped();
        layer.setupRenderState();
        if (!pack) RenderSystem.setShader(() -> shader);     // com shaderpack, o Iris ja trocou pelo dele
        ShaderInstance s = RenderSystem.getShader();
        if (s == null) { layer.clearRenderState(); return; }
        s.setDefaultUniforms(VertexFormat.Mode.QUADS, e.getModelViewMatrix(), e.getProjectionMatrix(), Minecraft.getInstance().getWindow());
        if (!pack) {
            float pt = e.getPartialTick().getGameTimeDeltaPartialTick(false);
            s.safeGetUniform("CamXZ").set(Wind.wrap(cam.x), Wind.wrap(cam.z));
            s.safeGetUniform("Scroll").set(Wind.wrap(Mth.lerp(pt, Wind.oldX, Wind.scrollX)), Wind.wrap(Mth.lerp(pt, Wind.oldZ, Wind.scrollZ)));
            s.safeGetUniform("Wind").set(Wind.dirX, Wind.dirZ, Wind.strength, opts.wind());
            s.safeGetUniform("Time").set((float) (Util.getMillis() % 3_600_000L) / 1000f);
            s.safeGetUniform("FadeEnd").set(distance());
        }
        s.apply();
        if (!shadow || opts.shadows()) {
            if (!shadow) RenderSystem.disableCull();   // tufo e' um cartao so: aparece dos dois lados
            for (FoliageTile t : ORDER)   // da frente para tras: a placa pula os pixels que ja estao cobertos
                if (t.grass.filled() && (shadow ? t.dist < 20 : e.getFrustum().isVisible(t.box))) place(s, t, cam, t.grass);
            if (!shadow) RenderSystem.enableCull();
        }
        for (FoliageTile t : ORDER)
            if ((t.taken || t.linger > 0) && t.plants.filled() && (shadow || e.getFrustum().isVisible(t.box))) place(s, t, cam, t.plants);
        if (s.CHUNK_OFFSET != null) s.CHUNK_OFFSET.set(0f, 0f, 0f);
        s.clear();
        VertexBuffer.unbind();
        layer.clearRenderState();
    }

    private static void place(ShaderInstance s, FoliageTile t, Vec3 cam, FoliageMesh mesh) {
        Uniform at = s.CHUNK_OFFSET;
        if (at != null) {
            at.set((float) (t.x0 - cam.x), (float) (t.y0 - cam.y), (float) (t.z0 - cam.z));
            at.upload();
        }
        mesh.draw();
    }
}
