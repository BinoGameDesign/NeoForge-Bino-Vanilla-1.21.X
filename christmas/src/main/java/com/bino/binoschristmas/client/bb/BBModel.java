package com.bino.binoschristmas.client.bb;

import com.bino.binoschristmas.BinosChristmas;
import com.google.gson.JsonArray;
import com.google.gson.JsonElement;
import com.google.gson.JsonObject;
import com.google.gson.JsonParser;
import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.blaze3d.vertex.VertexConsumer;
import com.mojang.logging.LogUtils;
import com.mojang.math.Axis;
import net.minecraft.client.Minecraft;
import net.minecraft.client.renderer.MultiBufferSource;
import net.minecraft.client.renderer.RenderType;
import net.minecraft.client.renderer.texture.TextureAtlas;
import net.minecraft.client.renderer.texture.TextureAtlasSprite;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.packs.resources.Resource;
import org.joml.Matrix3f;
import org.joml.Matrix4f;
import org.joml.Vector3f;

import java.io.Reader;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.function.IntUnaryOperator;

// Le um .bbmodel do Blockbench DIRETO (sem converter) e desenha. Serve para os dois formatos:
//   - "Java Block/Item" (0..16, qualquer angulo de rotacao: o json do jogo 1.21.1 so aceita 22,5 em 22,5)
//   - "Modded Entity" (centro em 0, pes no chao): desenhado ja deslocado para o meio do bloco (8, 0, 8)
// O Bino edita no Blockbench e salva o arquivo em assets/binoschristmas/bbmodel/<nome>.bbmodel. A textura de cada face vem
// do proprio .bbmodel: namespace (vazio = binoschristmas), pasta e nome -> assets/<ns>/textures/<pasta>/<nome>.png
// Faces com "tint" pegam a cor que quem desenha passar (ex.: a cor da lampada). Recarrega com F3+T.
public final class BBModel {
    record Face(int dir, float u0, float v0, float u1, float v1, int tex, int tint, int rot) {}
    record Cube(Vector3f from, Vector3f to, Vector3f origin, Vector3f rot, Face[] faces, boolean block) {}
    static final class Group {
        String name; boolean block; Vector3f origin = new Vector3f(), rot = new Vector3f();
        final List<Object> children = new ArrayList<>();
    }

    final List<ResourceLocation> textures = new ArrayList<>();
    final List<float[]> texSize = new ArrayList<>();
    final List<Object> roots = new ArrayList<>();
    final boolean entity;

    private BBModel(boolean entity) { this.entity = entity; }

    // ------------------------------------------------------------------ cache (limpo no F3+T)
    private static final Map<String, Optional<BBModel>> CACHE = new HashMap<>();
    public static void clearCache() { CACHE.clear(); }

    // modelo assets/binoschristmas/bbmodel/<nome>.bbmodel, ou null se faltar/estiver quebrado
    public static BBModel get(String name) {
        return CACHE.computeIfAbsent(name, n -> Optional.ofNullable(load(BinosChristmas.id("bbmodel/" + n + ".bbmodel")))).orElse(null);
    }

    private static BBModel load(ResourceLocation id) {
        Optional<Resource> res = Minecraft.getInstance().getResourceManager().getResource(id);
        if (res.isEmpty()) return null;
        try (Reader r = res.get().openAsReader()) {
            return parse(JsonParser.parseReader(r).getAsJsonObject());
        } catch (Exception ex) {
            LogUtils.getLogger().error("[Christmas+] bbmodel quebrado: {}", id, ex);
            return null;
        }
    }

    static Vector3f vec(JsonObject o, String k, float d) {
        if (!o.has(k)) return new Vector3f(d, d, d);
        JsonArray a = o.getAsJsonArray(k);
        return new Vector3f(a.get(0).getAsFloat(), a.get(1).getAsFloat(), a.get(2).getAsFloat());
    }

    static final String[] DIRS = {"north", "south", "east", "west", "up", "down"};

    static BBModel parse(JsonObject j) {
        String fmt = j.getAsJsonObject("meta").get("model_format").getAsString();
        BBModel m = new BBModel(!fmt.startsWith("java_block"));
        JsonObject res = j.getAsJsonObject("resolution");
        float rw = res.get("width").getAsFloat(), rh = res.get("height").getAsFloat();
        Map<String, Integer> texIndex = new HashMap<>();
        JsonArray texs = j.has("textures") ? j.getAsJsonArray("textures") : new JsonArray();
        for (int i = 0; i < texs.size(); i++) {
            JsonObject t = texs.get(i).getAsJsonObject();
            String ns = t.has("namespace") && !t.get("namespace").getAsString().isEmpty() ? t.get("namespace").getAsString() : BinosChristmas.MOD_ID;
            String folder = t.has("folder") && !t.get("folder").getAsString().isEmpty() ? t.get("folder").getAsString() : "entity";
            String name = t.get("name").getAsString();
            if (name.endsWith(".png")) name = name.substring(0, name.length() - 4);
            m.textures.add(ResourceLocation.fromNamespaceAndPath(ns, "textures/" + folder + "/" + name.toLowerCase() + ".png"));
            m.texSize.add(new float[]{t.has("uv_width") ? t.get("uv_width").getAsFloat() : rw, t.has("uv_height") ? t.get("uv_height").getAsFloat() : rh});
            if (t.has("uuid")) texIndex.put(t.get("uuid").getAsString(), i);
            if (t.has("id")) texIndex.put(t.get("id").getAsString(), i);
        }
        Map<String, Cube> cubes = new HashMap<>();
        for (JsonElement el : j.getAsJsonArray("elements")) {
            JsonObject e = el.getAsJsonObject();
            if (e.has("export") && !e.get("export").getAsBoolean()) continue;
            if (e.has("type") && !"cube".equals(e.get("type").getAsString())) continue;
            float inf = e.has("inflate") ? e.get("inflate").getAsFloat() : 0f;
            Vector3f from = vec(e, "from", 0).sub(inf, inf, inf), to = vec(e, "to", 0).add(inf, inf, inf);
            Face[] faces = new Face[6];
            JsonObject fs = e.getAsJsonObject("faces");
            for (int d = 0; d < 6; d++) {
                if (fs == null || !fs.has(DIRS[d])) continue;
                JsonObject f = fs.getAsJsonObject(DIRS[d]);
                if (!f.has("texture") || f.get("texture").isJsonNull()) continue;
                JsonElement te = f.get("texture");
                int tex = te.getAsJsonPrimitive().isNumber() ? te.getAsInt() : texIndex.getOrDefault(te.getAsString(), 0);
                if (tex < 0 || tex >= m.textures.size()) continue;
                JsonArray uv = f.getAsJsonArray("uv");
                float[] ts = m.texSize.get(tex);
                faces[d] = new Face(d, uv.get(0).getAsFloat() / ts[0], uv.get(1).getAsFloat() / ts[1], uv.get(2).getAsFloat() / ts[0], uv.get(3).getAsFloat() / ts[1],
                        tex, f.has("tint") ? f.get("tint").getAsInt() : -1, f.has("rotation") ? f.get("rotation").getAsInt() : 0);
            }
            boolean block = e.has("name") && isBlockName(e.get("name").getAsString());
            cubes.put(e.get("uuid").getAsString(), new Cube(from, to, vec(e, "origin", 0), vec(e, "rotation", 0), faces, block));
        }
        Map<String, JsonObject> groups = new HashMap<>();
        if (j.has("groups")) for (JsonElement g : j.getAsJsonArray("groups")) groups.put(g.getAsJsonObject().get("uuid").getAsString(), g.getAsJsonObject());
        for (JsonElement o : j.getAsJsonArray("outliner")) node(o, m.roots, cubes, groups, false);
        return m;
    }

    // parte chamada "bloco" (ou "bloco_..."): pega a textura do bloco onde a coisa esta presa (ex.: a cerca)
    static boolean isBlockName(String n) { n = n.toLowerCase(); return n.equals("bloco") || n.startsWith("bloco_") || n.startsWith("bloco ");
    }

    private static void node(JsonElement o, List<Object> out, Map<String, Cube> cubes, Map<String, JsonObject> groups, boolean inBlock) {
        if (o.isJsonPrimitive()) {
            Cube c = cubes.get(o.getAsString());
            if (c != null) out.add(inBlock && !c.block() ? new Cube(c.from(), c.to(), c.origin(), c.rot(), c.faces(), true) : c);
            return;
        }
        JsonObject n = o.getAsJsonObject();
        Group g = new Group();
        JsonObject def = groups.getOrDefault(n.get("uuid").getAsString(), n);   // formato novo: dados do grupo em "groups"
        if (def.has("export") && !def.get("export").getAsBoolean()) return;
        g.name = def.has("name") ? def.get("name").getAsString() : "";
        g.origin = vec(def, "origin", 0);
        g.rot = vec(def, "rotation", 0);
        g.block = inBlock || isBlockName(g.name);
        if (n.has("children")) for (JsonElement c : n.getAsJsonArray("children")) node(c, g.children, cubes, groups, g.block);
        out.add(g);
    }

    // ------------------------------------------------------------------ desenho

    // ossos com movimento extra (por nome do grupo): quem desenha pode girar/mover um grupo
    public interface Bones { void pose(String group, PoseStack ps); }

    // desenha em "pixels" do Blockbench: quem chama ja escalou (1/16 = um bloco). Entidade: centro no meio do bloco
    public void render(PoseStack ps, MultiBufferSource buf, int light, int overlay, IntUnaryOperator tint, Bones bones) {
        render(ps, buf, light, overlay, tint, bones, null);
    }

    // blockSprite: textura usada nas partes "bloco" (null = usa a textura do proprio .bbmodel)
    public void render(PoseStack ps, MultiBufferSource buf, int light, int overlay, IntUnaryOperator tint, Bones bones, TextureAtlasSprite blockSprite) {
        sprite = blockSprite;
        for (int t = 0; t < textures.size(); t++) {
            VertexConsumer vc = buf.getBuffer(RenderType.entityCutoutNoCull(textures.get(t)));
            ps.pushPose();
            if (entity) ps.translate(8, 0, 8);
            for (Object o : roots) draw(o, t, ps, vc, light, overlay, tint, bones);
            ps.popPose();
        }
        if (blockSprite != null) {   // as partes "bloco", no atlas de blocos, com a textura do bloco
            VertexConsumer vc = buf.getBuffer(RenderType.entityCutoutNoCull(TextureAtlas.LOCATION_BLOCKS));
            ps.pushPose();
            if (entity) ps.translate(8, 0, 8);
            for (Object o : roots) draw(o, BLOCK_PASS, ps, vc, light, overlay, tint, bones);
            ps.popPose();
        }
        sprite = null;
    }

    // desenha o modelo inteiro com OUTRA textura e uma cor so (ex.: o presente: camada do papel e camada da fita,
    // cada uma cinza e pintada com o corante). Usa as UVs da textura 0 do .bbmodel.
    public void renderAs(PoseStack ps, MultiBufferSource buf, int light, int overlay, ResourceLocation tex, int color, Bones bones) {
        renderAs(ps, buf, light, overlay, tex, color, bones, 0f);
    }

    // grow: cada cubo cresce esse tanto (em pixels) para todos os lados. Camada por cima de outra igual (ex.: a fita
    // do presente sobre o papel) precisa disso: com shaders a ordem do desenho muda e o empate de profundidade nao vale.
    public void renderAs(PoseStack ps, MultiBufferSource buf, int light, int overlay, ResourceLocation tex, int color, Bones bones, float grow) {
        VertexConsumer vc = buf.getBuffer(RenderType.entityCutoutNoCull(tex));
        forceColor = color;
        this.grow = grow;
        ps.pushPose();
        if (entity) ps.translate(8, 0, 8);
        for (Object o : roots) draw(o, 0, ps, vc, light, overlay, i -> -1, bones);
        ps.popPose();
        forceColor = 0;
        this.grow = 0f;
    }

    private float grow = 0f;
    private int forceColor = 0;   // 0 = nao forca (cor de verdade sempre tem alfa)
    private static final int BLOCK_PASS = -100;
    private TextureAtlasSprite sprite;

    public void render(PoseStack ps, MultiBufferSource buf, int light, int overlay) { render(ps, buf, light, overlay, i -> -1, null); }

    // gira em volta de "origin" na ordem do Blockbench (Z, Y, X: primeiro X)
    private static void rotate(PoseStack ps, Vector3f origin, Vector3f rot) {
        if (rot.x == 0 && rot.y == 0 && rot.z == 0) return;
        ps.translate(origin.x, origin.y, origin.z);
        if (rot.z != 0) ps.mulPose(Axis.ZP.rotationDegrees(rot.z));
        if (rot.y != 0) ps.mulPose(Axis.YP.rotationDegrees(rot.y));
        if (rot.x != 0) ps.mulPose(Axis.XP.rotationDegrees(rot.x));
        ps.translate(-origin.x, -origin.y, -origin.z);
    }

    private void draw(Object o, int tex, PoseStack ps, VertexConsumer vc, int light, int overlay, IntUnaryOperator tint, Bones bones) {
        if (o instanceof Group g) {
            ps.pushPose();
            rotate(ps, g.origin, g.rot);
            if (bones != null) {
                ps.translate(g.origin.x, g.origin.y, g.origin.z);
                bones.pose(g.name, ps);
                ps.translate(-g.origin.x, -g.origin.y, -g.origin.z);
            }
            for (Object c : g.children) draw(c, tex, ps, vc, light, overlay, tint, bones);
            ps.popPose();
            return;
        }
        Cube c = (Cube) o;
        ps.pushPose();
        rotate(ps, c.origin, c.rot);
        Matrix4f mat = ps.last().pose();
        Matrix3f nrm = ps.last().normal();
        float x0 = c.from.x - grow, y0 = c.from.y - grow, z0 = c.from.z - grow, x1 = c.to.x + grow, y1 = c.to.y + grow, z1 = c.to.z + grow;
        for (Face f : c.faces) {
            if (f == null) continue;
            boolean asBlock = sprite != null && c.block();
            if (asBlock ? tex != BLOCK_PASS : f.tex != tex) continue;
            float[][] p = switch (f.dir) {   // cantos: cima-esq, cima-dir, baixo-dir, baixo-esq (olhando a face de fora)
                case 0 -> new float[][]{{x1, y1, z0}, {x0, y1, z0}, {x0, y0, z0}, {x1, y0, z0}};   // norte
                case 1 -> new float[][]{{x0, y1, z1}, {x1, y1, z1}, {x1, y0, z1}, {x0, y0, z1}};   // sul
                case 2 -> new float[][]{{x1, y1, z1}, {x1, y1, z0}, {x1, y0, z0}, {x1, y0, z1}};   // leste
                case 3 -> new float[][]{{x0, y1, z0}, {x0, y1, z1}, {x0, y0, z1}, {x0, y0, z0}};   // oeste
                case 4 -> new float[][]{{x0, y1, z0}, {x1, y1, z0}, {x1, y1, z1}, {x0, y1, z1}};   // cima
                default -> new float[][]{{x0, y0, z1}, {x1, y0, z1}, {x1, y0, z0}, {x0, y0, z0}};  // baixo
            };
            float[][] uv = {{f.u0, f.v0}, {f.u1, f.v0}, {f.u1, f.v1}, {f.u0, f.v1}};
            int shift = ((f.rot / 90) % 4 + 4) % 4;
            Vector3f n = switch (f.dir) {
                case 0 -> new Vector3f(0, 0, -1); case 1 -> new Vector3f(0, 0, 1); case 2 -> new Vector3f(1, 0, 0);
                case 3 -> new Vector3f(-1, 0, 0); case 4 -> new Vector3f(0, 1, 0); default -> new Vector3f(0, -1, 0);
            };
            nrm.transform(n).normalize();
            int col = forceColor != 0 ? forceColor : f.tint >= 0 ? tint.applyAsInt(f.tint) : -1;
            for (int i = 0; i < 4; i++) {
                float[] q = uv[(i + 4 - shift) % 4];
                float qu = asBlock ? sprite.getU(q[0]) : q[0], qv = asBlock ? sprite.getV(q[1]) : q[1];
                vc.addVertex(mat, p[i][0], p[i][1], p[i][2]).setColor(col).setUv(qu, qv).setOverlay(overlay).setLight(light).setNormal(n.x, n.y, n.z);
            }
        }
        ps.popPose();
    }
}
