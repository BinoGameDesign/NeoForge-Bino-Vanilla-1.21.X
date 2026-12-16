package com.bino.binoschristmas.client.frost;

import com.bino.binoschristmas.BinosChristmas;
import com.mojang.blaze3d.platform.NativeImage;
import com.mojang.serialization.MapCodec;
import java.io.InputStream;
import java.util.Locale;
import net.minecraft.client.renderer.texture.SpriteContents;
import net.minecraft.client.renderer.texture.atlas.SpriteSource;
import net.minecraft.client.renderer.texture.atlas.SpriteSourceType;
import net.minecraft.client.resources.metadata.animation.FrameSize;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.packs.resources.ResourceManager;
import net.minecraft.server.packs.resources.ResourceMetadata;
import net.neoforged.api.distmarker.Dist;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.fml.common.EventBusSubscriber;
import net.neoforged.neoforge.client.event.RegisterSpriteSourceTypesEvent;

// (14/12, pedido do Bino) Gelo nas plantas: para cada textura de planta (folhas, flores, mudas, grama, plantacoes...),
// gera 5 "camadas de gelo" com o MESMO recorte da textura original: pixels brancos/azulados que vao cobrindo a planta
// de CIMA PARA BAIXO (14/12: primeiro as linhas de cima da textura, descendo a cada nivel; um pouco de ruido na
// beira). Vao para o atlas dos blocos como binoschristmas:frost/<mod>/<nome>_<1..5>.
// Ligado em assets/minecraft/atlases/blocks.json. Nada e copiado: a imagem sai da textura que o jogo ja tem carregada.
@EventBusSubscriber(modid = BinosChristmas.MOD_ID, value = Dist.CLIENT, bus = EventBusSubscriber.Bus.MOD)
public final class FrostSprites implements SpriteSource {
    public static final MapCodec<FrostSprites> CODEC = MapCodec.unit(new FrostSprites());
    private static SpriteSourceType TYPE;
    public static final int LEVELS = 5;
    private static final float[] COVER = {0f, 0.2f, 0.4f, 0.6f, 0.8f, 0.96f};

    // nomes de textura que recebem gelo
    private static final String[] PLANTS = {"leaves", "sapling", "grass", "fern", "flower", "tulip", "poppy", "dandelion", "orchid",
            "allium", "bluet", "daisy", "cornflower", "lily_of_the_valley", "rose", "peony", "lilac", "sunflower", "_stage",
            "berry_bush", "torchflower", "pitcher", "petals", "azalea", "dead_bush", "propagule", "bush"};

    @SubscribeEvent
    public static void register(RegisterSpriteSourceTypesEvent e) {
        TYPE = e.register(BinosChristmas.id("frost"), CODEC);
    }

    public static boolean plant(String path) {
        String p = path.toLowerCase(Locale.ROOT);
        for (String s : PLANTS) if (p.contains(s)) return true;
        return false;
    }

    // id do sprite de gelo para a textura "mod:block/nome" no nivel 1..3
    public static ResourceLocation frostId(ResourceLocation tex, int level) {
        return BinosChristmas.id("frost/" + tex.getNamespace() + "/" + tex.getPath() + "_" + level);
    }

    // (14/12) bordas de neve (SnowEdgeModel): recortes da textura de neve do jogo, com a beira irregular
    public static final ResourceLocation SNOW_EDGE = BinosChristmas.id("snow/edge"), SNOW_CORNER = BinosChristmas.id("snow/corner");
    public static final int VARIANTS = 4;
    public static ResourceLocation edgeId(int k) { return k == 0 ? SNOW_EDGE : BinosChristmas.id("snow/edge_" + k); }
    public static ResourceLocation cornerId(int k) { return k == 0 ? SNOW_CORNER : BinosChristmas.id("snow/corner_" + k); }
    // (16/12) neve na lateral dos blocos com neve em cima (SnowSideModel): mascara textures/snow/side_mask.png
    public static final ResourceLocation SNOW_SIDE = BinosChristmas.id("snow/side");

    @Override
    public void run(ResourceManager rm, Output out) {
        rm.getResource(ResourceLocation.withDefaultNamespace("textures/block/snow.png")).ifPresent(res -> {
            for (int k = 0; k < VARIANTS; k++) for (int c = 0; c < 2; c++) {
                boolean corner = c == 1;
                ResourceLocation id = corner ? cornerId(k) : edgeId(k);
                // (15/12) o formato vem de um PNG do mod que o Bino edita: textures/snow/edge_mask.png e corner_mask.png
                // (16/12) + variantes edge_mask_1..3 / corner_mask_1..3 (sem a variante, usa a principal)
                String base = "textures/snow/" + (corner ? "corner" : "edge") + "_mask";
                var maskRes = rm.getResource(BinosChristmas.id(base + (k == 0 ? "" : "_" + k) + ".png"));
                if (maskRes.isEmpty()) maskRes = rm.getResource(BinosChristmas.id(base + ".png"));
                final var mr = maskRes;
                out.add(id, loader -> {
                    try (InputStream in = res.open(); NativeImage src = NativeImage.read(in)) {
                        if (mr.isPresent()) try (InputStream mi = mr.get().open(); NativeImage mask = NativeImage.read(mi)) {
                            return new SpriteContents(id, new FrameSize(src.getWidth(), src.getWidth()), masked(src, mask), ResourceMetadata.EMPTY);
                        }
                        return new SpriteContents(id, new FrameSize(src.getWidth(), src.getWidth()), snowEdge(src, corner), ResourceMetadata.EMPTY);
                    } catch (Exception ex) {
                        return null;
                    }
                });
            }
        });
        rm.getResource(ResourceLocation.withDefaultNamespace("textures/block/snow.png")).ifPresent(res -> {
            var maskRes = rm.getResource(BinosChristmas.id("textures/snow/side_mask.png"));
            if (maskRes.isEmpty()) return;
            out.add(SNOW_SIDE, loader -> {
                try (InputStream in = res.open(); NativeImage src = NativeImage.read(in);
                     InputStream mi = maskRes.get().open(); NativeImage mask = NativeImage.read(mi)) {
                    return new SpriteContents(SNOW_SIDE, new FrameSize(src.getWidth(), src.getWidth()), masked(src, mask), ResourceMetadata.EMPTY);
                } catch (Exception ex) {
                    return null;
                }
            });
        });
        // (16/12) rastro na neve (ideia do Soft Imprints): a textura da neve do jogo em 3 fundos, cada vez mais azul
        rm.getResource(ResourceLocation.withDefaultNamespace("textures/block/snow.png")).ifPresent(res -> {
            for (int lvl = 1; lvl <= 3; lvl++) {
                final int L = lvl;
                ResourceLocation id = imprintId(L);
                out.add(id, loader -> {
                    try (InputStream in = res.open(); NativeImage src = NativeImage.read(in)) {
                        return new SpriteContents(id, new FrameSize(src.getWidth(), src.getWidth()), imprint(src, L), ResourceMetadata.EMPTY);
                    } catch (Exception ex) {
                        return null;
                    }
                });
            }
        });
        // (16/12) gelo em estados (fino, novo, firme): o gelo do jogo com outra cor e transparencia
        rm.getResource(ResourceLocation.withDefaultNamespace("textures/block/ice.png")).ifPresent(res -> {
            for (int st = 0; st < 3; st++) {
                final int S = st;
                ResourceLocation id = iceId(S);
                out.add(id, loader -> {
                    try (InputStream in = res.open(); NativeImage src = NativeImage.read(in)) {
                        return new SpriteContents(id, new FrameSize(src.getWidth(), src.getWidth()), iceStage(src, S), ResourceMetadata.EMPTY);
                    } catch (Exception ex) {
                        return null;
                    }
                });
            }
        });
        // (16/12) pingente de gelo: a estalactite do jogo virando gelo azulado e translucido (feito no carregamento)
        for (String part : new String[]{"tip", "frustum", "middle"}) {
            ResourceLocation id = BinosChristmas.id("icicle/" + part);
            rm.getResource(ResourceLocation.withDefaultNamespace("textures/block/pointed_dripstone_down_" + part + ".png")).ifPresent(res ->
                    out.add(id, loader -> {
                        try (InputStream in = res.open(); NativeImage src = NativeImage.read(in)) {
                            return new SpriteContents(id, new FrameSize(src.getWidth(), src.getWidth()), icy(src), ResourceMetadata.EMPTY);
                        } catch (Exception ex) {
                            return null;
                        }
                    }));
        }
        var found = rm.listResources("textures/block", rl -> rl.getPath().endsWith(".png") && plant(rl.getPath().substring(rl.getPath().lastIndexOf('/') + 1)));
        found.forEach((file, res) -> {
            String path = file.getPath();
            ResourceLocation tex = ResourceLocation.fromNamespaceAndPath(file.getNamespace(), path.substring("textures/".length(), path.length() - 4));
            for (int l = 1; l <= LEVELS; l++) {
                final int lv = l;
                ResourceLocation id = frostId(tex, lv);
                out.add(id, loader -> {
                    try (InputStream in = res.open(); NativeImage src = NativeImage.read(in)) {
                        return new SpriteContents(id, new FrameSize(src.getWidth(), src.getWidth()), frost(src, lv, tex.hashCode()), ResourceMetadata.EMPTY);
                    } catch (Exception ex) {
                        return null;
                    }
                });
            }
        });
    }

    // camada de gelo: so onde a planta tem pixel; desce pela textura a cada nivel (COVER = quanto da altura ja cobriu)
    static NativeImage frost(NativeImage src, int level, int seed) {
        int w = src.getWidth(), h = w;   // texturas animadas: so o primeiro quadro
        NativeImage img = new NativeImage(w, h, true);
        for (int y = 0; y < h; y++) for (int x = 0; x < w; x++) {
            int c = src.getPixelRGBA(x, y);   // ABGR
            int a = c >>> 24;
            if (a < 128) { img.setPixelRGBA(x, y, 0); continue; }
            boolean topEdge = y == 0 || (src.getPixelRGBA(x, y - 1) >>> 24) < 128;
            boolean sideEdge = x == 0 || x == w - 1 || (src.getPixelRGBA(x - 1, y) >>> 24) < 128 || (src.getPixelRGBA(x + 1, y) >>> 24) < 128;
            float noise = hash(x, y, seed);
            // de cima para baixo: a altura manda; o ruido so deixa a beira do gelo irregular; bordas de cima pegam antes
            float score = (1f - (y + 0.5f) / h) * 0.78f + noise * 0.22f + (topEdge ? 0.08f : sideEdge ? 0.03f : 0f);
            if (score < 1f - COVER[level]) { img.setPixelRGBA(x, y, 0); continue; }
            // branco azulado, com um pouco do claro/escuro da planta para nao ficar chapado
            int r = c & 255, g = c >> 8 & 255, b = c >> 16 & 255;
            float lum = (0.3f * r + 0.59f * g + 0.11f * b) / 255f;
            float v = 0.78f + 0.22f * Math.min(1f, lum * 1.6f) - (hash(y, x, seed + 7) < 0.2f ? 0.07f : 0f);
            int rr = (int) (230 * v), gg = (int) (240 * v), bb = (int) (255 * v);
            img.setPixelRGBA(x, y, 0xFF000000 | bb << 16 | gg << 8 | rr);
        }
        return img;
    }

    // borda: opaco perto da linha y=0 (encostado no bloco de neve), indo ate 2..6 px com beira ondulada e uns pontinhos
    // soltos; canto: o mesmo em volta do canto (0,0)
    static NativeImage snowEdge(NativeImage src, boolean corner) {
        int w = src.getWidth();
        NativeImage img = new NativeImage(w, w, true);
        float k = w / 16f;
        for (int y = 0; y < w; y++) for (int x = 0; x < w; x++) {
            float px = (x + 0.5f) / k, py = (y + 0.5f) / k;
            float d, along;
            if (corner) { d = (float) Math.sqrt(px * px + py * py); along = (float) Math.atan2(py, px) * 6f; }
            else { d = py; along = px; }
            float edge = corner ? 4.2f + 0.7f * (float) Math.sin(along * 0.7f)   // canto: quarto de circulo de ~4 px
                    : 3.6f + 1.4f * (float) Math.sin(along * 0.9f + 1.3f) + 0.9f * (float) Math.sin(along * 2.3f) + (hash((int) along, 3, 11) - 0.5f) * 1.2f;
            boolean on = d < edge || (d < edge + 1.6f && hash(x, y, 29) < 0.25f);
            img.setPixelRGBA(x, y, on ? src.getPixelRGBA(x % src.getWidth(), y % src.getWidth()) | 0xFF000000 : 0);
        }
        return img;
    }

    public static ResourceLocation iceId(int stage) { return BinosChristmas.id("ice/" + new String[]{"thin", "fresh", "firm"}[stage]); }

    // fino: escuro e bem transparente (a agua aparece); novo: azul claro; firme: quase branco e mais opaco
    static NativeImage iceStage(NativeImage src, int st) {
        int w = src.getWidth();
        // (16/12 v2) cores bem diferentes do gelo do jogo (azul claro transparente):
        // fino = escuro, quase so agua; novo = verde-agua bem transparente e liso; firme = branco leitoso, quase opaco
        float[][] mul = {{0.40f, 0.58f, 0.88f}, {0.55f, 0.95f, 0.90f}, {1.0f, 1.0f, 1.0f}};
        float[] white = {0f, 0.05f, 0.55f};
        int[] alpha = {90, 115, 235};
        NativeImage img = new NativeImage(w, w, true);
        for (int y = 0; y < w; y++) for (int x = 0; x < w; x++) {
            int c = src.getPixelRGBA(x, y);
            float r = (c & 255) * mul[st][0], g = (c >> 8 & 255) * mul[st][1], b = (c >> 16 & 255) * mul[st][2];
            r += (255 - r) * white[st]; g += (255 - g) * white[st]; b += (255 - b) * white[st];
            int a = Math.min(255, (int) (((c >>> 24) / 255f) * alpha[st] + (st == 2 ? 30 : 0)));
            img.setPixelRGBA(x, y, a << 24 | (int) b << 16 | (int) g << 8 | (int) r);
        }
        return img;
    }

    public static ResourceLocation imprintId(int lvl) { return BinosChristmas.id("snow/imprint_" + lvl); }

    // neve pisada: mesma textura, puxada para azul clarinho (1 = beira, 3 = fundo)
    static NativeImage imprint(NativeImage src, int lvl) {
        int w = src.getWidth();
        int[][] tint = {{236, 245, 255}, {220, 235, 255}, {204, 225, 252}};
        int[] t = tint[lvl - 1];
        NativeImage img = new NativeImage(w, w, true);
        for (int y = 0; y < w; y++) for (int x = 0; x < w; x++) {
            int c = src.getPixelRGBA(x, y);
            int r = (c & 255) * t[0] / 255, g = (c >> 8 & 255) * t[1] / 255, b = (c >> 16 & 255) * t[2] / 255;
            img.setPixelRGBA(x, y, 0xFF000000 | b << 16 | g << 8 | r);
        }
        return img;
    }

    // gelo: o claro/escuro da estalactite vira azul-gelo (claro = quase branco), meio transparente
    static NativeImage icy(NativeImage src) {
        int w = src.getWidth();
        NativeImage img = new NativeImage(w, w, true);
        for (int y = 0; y < w; y++) for (int x = 0; x < w; x++) {
            int c = src.getPixelRGBA(x, y), a = c >>> 24;
            if (a < 16) { img.setPixelRGBA(x, y, 0); continue; }
            float l = ((c & 255) * 0.3f + (c >> 8 & 255) * 0.59f + (c >> 16 & 255) * 0.11f) / 255f;
            int r = (int) (165 + 90 * l), g = (int) (212 + 43 * l), b = 255, al = (int) (140 + 90 * l);
            img.setPixelRGBA(x, y, al << 24 | b << 16 | g << 8 | r);
        }
        return img;
    }

    // formato desenhado: pixel com alfa = neve (cor da neve do jogo vezes a cor do PNG; branco = neve normal), sem alfa = vazio.
    // A linha de cima (y=0) encosta no bloco de neve; no canto, o ponto (0,0). A mascara e esticada para o tamanho da neve.
    static NativeImage masked(NativeImage src, NativeImage mask) {
        int w = src.getWidth(), mw = mask.getWidth(), mh = mask.getHeight();
        NativeImage img = new NativeImage(w, w, true);
        for (int y = 0; y < w; y++) for (int x = 0; x < w; x++) {
            int m = mask.getPixelRGBA(x * mw / w, y * mh / w);   // ABGR
            int ma = m >>> 24;
            if (ma < 16) { img.setPixelRGBA(x, y, 0); continue; }
            int c = src.getPixelRGBA(x, y % src.getHeight());
            int r = (c & 255) * (m & 255) / 255, g = (c >> 8 & 255) * (m >> 8 & 255) / 255, b = (c >> 16 & 255) * (m >> 16 & 255) / 255;
            img.setPixelRGBA(x, y, ma << 24 | b << 16 | g << 8 | r);
        }
        return img;
    }

    private static float hash(int x, int y, int seed) {
        int h = x * 374761393 + y * 668265263 + seed * 982451653;
        h = (h ^ (h >>> 13)) * 1274126177;
        return ((h ^ (h >>> 16)) & 0xFFFF) / 65535f;
    }

    @Override public SpriteSourceType type() { return TYPE; }
}
