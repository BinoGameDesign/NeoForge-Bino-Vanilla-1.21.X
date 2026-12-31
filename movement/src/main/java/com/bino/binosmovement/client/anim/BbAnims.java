package com.bino.binosmovement.client.anim;

import com.bino.binosmovement.BinosMovement;
import com.google.gson.JsonArray;
import com.google.gson.JsonElement;
import com.google.gson.JsonObject;
import com.google.gson.JsonParser;
import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.math.Axis;
import net.minecraft.client.Minecraft;
import net.minecraft.client.model.HumanoidModel;
import net.minecraft.client.model.geom.ModelPart;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.packs.resources.ResourceManagerReloadListener;
import net.minecraft.util.Mth;
import net.minecraft.world.phys.Vec3;
import net.neoforged.api.distmarker.Dist;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.fml.common.EventBusSubscriber;
import net.neoforged.neoforge.client.event.RegisterClientReloadListenersEvent;
import org.joml.Matrix4f;
import org.joml.Quaternionf;
import org.joml.Vector3f;
import org.joml.Vector4f;

import java.io.Reader;
import java.util.HashMap;
import java.util.Map;

// Motor das animacoes feitas no BLOCKBENCH (mod Movement). O Bino anima no Blockbench, o script
// tools/blockbench/importar_animacoes.py passa o .bbmodel para um JSON dentro do mod (o Combat usa
// assets/binoscombat/combat_anims/<arma>.json; o Movement, assets/binosmovement/movement_anims/...) e aqui o jogo toca: mesmas curvas do Blockbench (linear, catmullrom, bezier, step) e mesmos ossos do modelo:
//   root (corpo inteiro: pulo/agacha/vai a frente, inclina, rodopio), tumble (cambalhota/tombo, gira no meio do corpo),
//   head, body, waist (cintura), right_arm, right_forearm (antebraco), left_arm, left_forearm, right_leg, right_shin
//   (canela), left_leg, left_shin: as juntas (Joint) so dobram no eixo X; item (a arma: gira e estica a partir da mao).
//
// Eixos: o Blockbench usa Y para cima e o boneco olhando para -Z; o modelo do jogo usa Y para baixo (girado 180 graus
// em Z). Por isso: rotacao do jogo = (-x, -y, z) do Blockbench e deslocamento do jogo = (-x, -y, z).
@EventBusSubscriber(modid = BinosMovement.MOD_ID, value = Dist.CLIENT)
public final class BbAnims {
    private BbAnims() {}

    // ------------------------------------------------------------------ dados

    static final int LIN = 0, CATMULL = 1, BEZIER = 2, STEP = 3;

    record Key(float t, float[] v, int interp, float[] lt, float[] lv, float[] rt, float[] rv) {}

    static final class Channel {
        final Key[] k;
        Channel(Key[] k) { this.k = k; }

        float[] at(float t) {
            float[] o = new float[3];
            for (int a = 0; a < 3; a++) o[a] = axis(t, a);
            return o;
        }

        private float axis(float t, int a) {
            Key[] k = this.k;
            if (t <= k[0].t + 1e-5f) return k[0].v[a];
            if (t >= k[k.length - 1].t - 1e-5f) return k[k.length - 1].v[a];
            for (int i = 0; i < k.length - 1; i++) {
                Key b = k[i], f = k[i + 1];
                if (t > f.t) continue;
                if (Math.abs(f.t - t) < 1e-5f) return f.v[a];
                if (b.interp == STEP) return b.v[a];
                float al = (t - b.t) / Math.max(1e-5f, f.t - b.t);
                if (b.interp == LIN && (f.interp == LIN || f.interp == STEP)) return b.v[a] + (f.v[a] - b.v[a]) * al;
                if (b.interp == CATMULL || f.interp == CATMULL) return catmull(i, a, al);
                if (b.interp == BEZIER || f.interp == BEZIER) return bezier(b, f, a, t);
                return b.v[a] + (f.v[a] - b.v[a]) * al;
            }
            return k[k.length - 1].v[a];
        }

        // igual ao Blockbench (THREE.SplineCurve com os pontos (tempo, valor) vizinhos)
        private float catmull(int i, int a, float al) {
            Key bp = i > 0 ? k[i - 1] : null, ap = i + 2 < k.length ? k[i + 2] : null;
            int n = 2 + (bp != null ? 1 : 0) + (ap != null ? 1 : 0);
            float[] ys = new float[n];
            int j = 0;
            if (bp != null) ys[j++] = bp.v[a];
            ys[j++] = k[i].v[a];
            ys[j++] = k[i + 1].v[a];
            if (ap != null) ys[j] = ap.v[a];
            float tt = (al + (bp != null ? 1 : 0)) / (n - 1);
            float p = (n - 1) * tt;
            int ip = (int) Math.floor(p);
            float w = p - ip;
            if (ip >= n - 1) { ip = n - 2; w = 1f; }
            float p0 = ys[ip == 0 ? 0 : ip - 1], p1 = ys[ip], p2 = ys[Math.min(n - 1, ip + 1)], p3 = ys[Math.min(n - 1, ip + 2)];
            float v0 = (p2 - p0) * 0.5f, v1 = (p3 - p1) * 0.5f, w2 = w * w, w3 = w2 * w;
            return (2 * p1 - 2 * p2 + v0 + v1) * w3 + (-3 * p1 + 3 * p2 - 2 * v0 - v1) * w2 + v0 * w + p1;
        }

        // curva bezier com as alcas do Blockbench: acha o ponto da curva no tempo t
        private static float bezier(Key b, Key f, int a, float t) {
            float gap = f.t - b.t;
            float x0 = b.t, x1 = b.t + Mth.clamp(b.rt[a], 0, gap), x2 = f.t + Mth.clamp(f.lt[a], -gap, 0), x3 = f.t;
            float y0 = b.v[a], y1 = b.v[a] + b.rv[a], y2 = f.v[a] + f.lv[a], y3 = f.v[a];
            float lo = 0, hi = 1, s = 0.5f;
            for (int it = 0; it < 24; it++) {
                s = (lo + hi) * 0.5f;
                if (cubic(x0, x1, x2, x3, s) < t) lo = s; else hi = s;
            }
            return cubic(y0, y1, y2, y3, s);
        }

        private static float cubic(float p0, float p1, float p2, float p3, float s) {
            float u = 1 - s;
            return u * u * u * p0 + 3 * u * u * s * p1 + 3 * u * s * s * p2 + s * s * s * p3;
        }
    }

    public static final class Anim {
        final String name; final float length; final float[] hits; final float strikeA, strikeB;
        boolean loop;
        final Map<String, Channel> rot = new HashMap<>(), pos = new HashMap<>(), scale = new HashMap<>();
        Anim(String name, float length, float[] hits, float strikeA, float strikeB) {
            this.name = name; this.length = length; this.hits = hits; this.strikeA = strikeA; this.strikeB = strikeB;
        }
        public float length() { return length; }
        public String name() { return name; }
        public float[] hits() { return hits; }
        public boolean striking(float t) { return t >= strikeA && t <= strikeB; }
        float[] rot(String bone, float t) { Channel c = rot.get(bone); return c == null ? new float[3] : c.at(t); }
        float[] pos(String bone, float t) { Channel c = pos.get(bone); return c == null ? new float[3] : c.at(t); }
        float[] scale(String bone, float t) { Channel c = scale.get(bone); return c == null ? new float[]{1, 1, 1} : c.at(t); }
    }

    // ------------------------------------------------------------------ leitura (uma vez; de novo no F3+T)

    private static final Map<String, Map<String, Anim>> CACHE = new HashMap<>();

    @SubscribeEvent
    public static void onReload(RegisterClientReloadListenersEvent e) {
        e.registerReloadListener((ResourceManagerReloadListener) rm -> CACHE.clear());
    }

    // um arquivo de animacoes (ex.: binoscombat:combat_anims/sword.json): nome -> animacao. Lido uma vez (de novo no F3+T)
    public static Map<String, Anim> load(ResourceLocation rl) {
        String key = rl.toString();
        Map<String, Anim> got = CACHE.get(key);
        if (got != null) return got;
        Map<String, Anim> out = new HashMap<>();
        try {
            var res = Minecraft.getInstance().getResourceManager().getResource(rl);
            if (res.isPresent()) {
                try (Reader r = res.get().openAsReader()) {
                    JsonObject root = JsonParser.parseReader(r).getAsJsonObject();
                    for (Map.Entry<String, JsonElement> en : root.entrySet()) out.put(en.getKey(), parse(en.getKey(), en.getValue().getAsJsonObject()));
                }
            }
        } catch (Exception ex) {
            BinosMovement.LOGGER.error("Animacoes do Blockbench ({}) com erro: {}", rl, ex.toString());
        }
        CACHE.put(key, out);
        return out;
    }

    private static Anim parse(String name, JsonObject o) {
        JsonArray h = o.getAsJsonArray("hits"), s = o.getAsJsonArray("strike");
        float[] hits = new float[h.size()];
        for (int i = 0; i < hits.length; i++) hits[i] = h.get(i).getAsFloat();
        Anim a = new Anim(name, o.get("length").getAsFloat(), hits, s.get(0).getAsFloat(), s.get(1).getAsFloat());
        a.loop = o.has("loop") && o.get("loop").getAsBoolean();
        for (Map.Entry<String, JsonElement> b : o.getAsJsonObject("bones").entrySet()) {
            JsonObject ch = b.getValue().getAsJsonObject();
            for (String c : new String[]{"rotation", "position", "scale"}) {
                if (!ch.has(c)) continue;
                JsonArray rows = ch.getAsJsonArray(c);
                Key[] keys = new Key[rows.size()];
                for (int i = 0; i < keys.length; i++) {
                    JsonArray r = rows.get(i).getAsJsonArray();
                    keys[i] = new Key(r.get(0).getAsFloat(), vec(r, 1), r.get(4).getAsInt(), vec(r, 5), vec(r, 8), vec(r, 11), vec(r, 14));
                }
                (c.equals("rotation") ? a.rot : c.equals("position") ? a.pos : a.scale).put(b.getKey(), new Channel(keys));
            }
        }
        return a;
    }

    private static float[] vec(JsonArray r, int i) {
        return new float[]{r.get(i).getAsFloat(), r.get(i + 1).getAsFloat(), r.get(i + 2).getAsFloat()};
    }

    // ------------------------------------------------------------------ pose num instante (ou mistura de duas)

    // a pose de uma animacao num tempo; mix = passa de uma pose para outra (golpe que sai de onde o anterior parou)
    public interface Sample {
        float[] rot(String bone);
        float[] pos(String bone);
        float[] scale(String bone);
    }

    // animacao em loop (andar, correr...): o tempo da volta
    public static Sample loop(Anim a, float t) {
        float l = Math.max(1e-3f, a.length);
        return at(a, ((t % l) + l) % l);
    }

    public static Sample at(Anim a, float t) {
        return new Sample() {
            public float[] rot(String b) { return a.rot(b, t); }
            public float[] pos(String b) { return a.pos(b, t); }
            public float[] scale(String b) { return a.scale(b, t); }
        };
    }

    public static Sample mix(Sample from, Sample to, float k) { return mix(from, to, k, k); }

    // legs = quanto o giro das pernas entra (aterrissar andando: o corpo afunda e a passada continua)
    public static Sample mix(Sample from, Sample to, float k, float legs) {
        return new Sample() {
            public float[] rot(String b) {   // corpo inteiro (root/tumble): pelo caminho curto, sem desfazer o giro de 360
                return b.equals("root") || b.equals("tumble") ? lerpAngle(from.rot(b), to.rot(b), k)
                        : lerp(from.rot(b), to.rot(b), b.endsWith("_leg") || b.endsWith("_shin") ? legs : k);
            }
            public float[] pos(String b) { return lerp(from.pos(b), to.pos(b), k); }
            public float[] scale(String b) { return lerp(from.scale(b), to.scale(b), k); }
        };
    }

    // a mesma pose do outro lado (direita <-> esquerda)
    public static Sample mirror(Sample a) {
        return new Sample() {
            private String side(String b) { return b.startsWith("right_") ? "left_" + b.substring(6) : b.startsWith("left_") ? "right_" + b.substring(5) : b; }
            public float[] rot(String b) { float[] v = a.rot(side(b)); return new float[]{v[0], -v[1], -v[2]}; }
            public float[] pos(String b) { float[] v = a.pos(side(b)); return new float[]{-v[0], v[1], v[2]}; }
            public float[] scale(String b) { return a.scale(side(b)); }
        };
    }

    // cada lado do corpo com a sua fase (remar: um remo de cada vez)
    public static Sample sides(Sample right, Sample left) {
        Sample mid = mix(right, left, 0.5f);
        return new Sample() {
            private Sample of(String b) { return b.startsWith("right_") ? right : b.startsWith("left_") ? left : mid; }
            public float[] rot(String b) { return of(b).rot(b); }
            public float[] pos(String b) { return of(b).pos(b); }
            public float[] scale(String b) { return of(b).scale(b); }
        };
    }

    // inclina o corpo todo pelos pes (graus no eixo do Blockbench: x+ = para tras, z+ = para a esquerda)
    public static Sample tilt(Sample a, float x, float z) {
        return new Sample() {
            public float[] rot(String b) { float[] v = a.rot(b); if (b.equals("root")) { v[0] += x; v[2] += z; } return v; }
            public float[] pos(String b) { return a.pos(b); }
            public float[] scale(String b) { return a.scale(b); }
        };
    }

    private static float[] lerpAngle(float[] a, float[] b, float k) {
        return new float[]{a[0] + Mth.wrapDegrees(b[0] - a[0]) * k, a[1] + Mth.wrapDegrees(b[1] - a[1]) * k, a[2] + Mth.wrapDegrees(b[2] - a[2]) * k};
    }

    private static float[] lerp(float[] a, float[] b, float k) {
        return new float[]{a[0] + (b[0] - a[0]) * k, a[1] + (b[1] - a[1]) * k, a[2] + (b[2] - a[2]) * k};
    }

    // ------------------------------------------------------------------ aplicar no modelo (terceira pessoa)

    // braco, pernas, tronco e cabeca. w = quanto da animacao entra (0 = pose do jogo, 1 = so a animacao).
    // right = mao principal direita (canhoto: tudo espelhado).
    public static void poseModel(HumanoidModel<?> m, Sample a, float w, boolean right) {
        boolean mir = !right;
        part(m.body, a, "body", w, mir, 0, 0, 0, false);
        part(m.head, a, "head", w, mir, 0, 0, 0, true);   // a cabeca soma (continua olhando para onde voce olha)
        part(right ? m.rightArm : m.leftArm, a, "right_arm", w, mir, right ? -5 : 5, 2, 0, false);
        part(right ? m.leftArm : m.rightArm, a, "left_arm", w, mir, right ? 5 : -5, 2, 0, false);
        part(right ? m.rightLeg : m.leftLeg, a, "right_leg", w, mir, right ? -1.9f : 1.9f, 12, 0, false);
        part(right ? m.leftLeg : m.rightLeg, a, "left_leg", w, mir, right ? 1.9f : -1.9f, 12, 0, false);
    }

    private static final Map<String, String> LOWER = Map.of("body", "waist", "right_arm", "right_forearm", "left_arm", "left_forearm",
            "right_leg", "right_shin", "left_leg", "left_shin");

    public static void part(ModelPart p, Sample a, String bone, float w, boolean mir, float dx, float dy, float dz, boolean add) {
        float[] r = a.rot(bone), o = a.pos(bone);
        float jx = -r[0] * Mth.DEG_TO_RAD, jy = -r[1] * Mth.DEG_TO_RAD, jz = r[2] * Mth.DEG_TO_RAD;
        float ox = -o[0], oy = -o[1], oz = o[2];
        if (mir) { jy = -jy; jz = -jz; ox = -ox; }
        if (add) {   // cabeca: o jogo refaz so o olhar (x/y) e a altura a cada quadro; giro de lado e x/z nao voltam sozinhos
            p.xRot += jx * w; p.yRot += jy * w; p.zRot = jz * w;
            p.x = ox * w; p.y += oy * w; p.z = oz * w;
        } else {
            p.xRot = Mth.lerp(w, p.xRot, jx); p.yRot = Mth.lerp(w, p.yRot, jy); p.zRot = Mth.lerp(w, p.zRot, jz);
            // posicao: x/z a partir do lugar padrao (o jogo nao refaz x/z do tronco e das pernas); y soma a do jogo (agachar)
            p.x = dx + ox * w; p.y += oy * w; p.z = dz + oz * w;
        }
        String low = LOWER.get(bone);
        if (low != null) Joint.of(p).binosmovement$bend(Mth.lerp(w, Joint.of(p).binosmovement$bend(), -a.rot(low)[0] * Mth.DEG_TO_RAD), bone.endsWith("_arm") ? Joint.ELBOW : Joint.KNEE);
        float[] sc = a.scale(bone);   // escala (ex.: o peito enchendo); sem chave = 1
        p.xScale = Mth.lerp(w, 1f, sc[0]); p.yScale = Mth.lerp(w, 1f, sc[1]); p.zScale = Mth.lerp(w, 1f, sc[2]);
    }

    // escala do jogador (o jogo desenha o jogador em 0,9375) por pixel do Blockbench
    private static final float PX = 0.9375f / 16f, TUMBLE_Y = 14.4f;

    // corpo inteiro (root + tumble), no espaco do jogador depois de virar para onde o corpo olha (bodyYaw)
    public static void poseRoot(PoseStack ps, Sample a, float w, boolean right, float bodyYaw) {
        float[] rp = a.pos("root"), rr = a.rot("root"), tp = a.pos("tumble"), tr = a.rot("tumble");
        // entrando/saindo (w < 1): o giro vai pelo caminho curto. Sem isso, um golpe que termina girado -360
        // (tormenta, juizo) desgirava o corpo inteiro enquanto a animacao some.
        if (w < 1f) for (int i = 0; i < 3; i++) { rr[i] = Mth.wrapDegrees(rr[i]); tr[i] = Mth.wrapDegrees(tr[i]); }
        if (!right) { rp[0] = -rp[0]; rr[1] = -rr[1]; rr[2] = -rr[2]; tp[0] = -tp[0]; tr[1] = -tr[1]; tr[2] = -tr[2]; }
        ps.mulPose(Axis.YP.rotationDegrees(180f - bodyYaw));
        ps.translate(rp[0] * PX * w, rp[1] * PX * w, rp[2] * PX * w);
        ps.mulPose(Axis.ZP.rotationDegrees(rr[2] * w));
        ps.mulPose(Axis.YP.rotationDegrees(rr[1] * w));
        ps.mulPose(Axis.XP.rotationDegrees(rr[0] * w));
        ps.translate(tp[0] * PX * w, tp[1] * PX * w + TUMBLE_Y * PX, tp[2] * PX * w);
        ps.mulPose(Axis.ZP.rotationDegrees(tr[2] * w));
        ps.mulPose(Axis.YP.rotationDegrees(tr[1] * w));
        ps.mulPose(Axis.XP.rotationDegrees(tr[0] * w));
        ps.translate(0, -TUMBLE_Y * PX, 0);
        ps.mulPose(Axis.YP.rotationDegrees(-(180f - bodyYaw)));
    }

    // primeira pessoa: so o deslocamento do corpo inteiro (root/tumble), sem giros (esses vao para a camera)
    public static void rootShift(PoseStack ps, Sample a, float w, boolean right) {
        float[] rp = a.pos("root"), tp = a.pos("tumble");
        float x = rp[0] + tp[0], y = rp[1] + tp[1], z = rp[2] + tp[2];
        if (!right) x = -x;
        ps.translate(x * PX * w, y * PX * w, z * PX * w);
    }

    // a arma (osso "item"): depois do jogo levar a pose ate a mao. Gira e estica a partir da mao.
    public static void poseItem(PoseStack ps, Sample a, float w, boolean right) {
        float[] r = a.rot("item"), o = a.pos("item"), s = a.scale("item");
        float jx = -r[0] * w, jy = -r[1] * w, jz = r[2] * w, ox = -o[0] * w, oy = -o[1] * w, oz = o[2] * w;
        if (!right) { jy = -jy; jz = -jz; ox = -ox; }
        float px = right ? -1f : 1f, py = 9f;   // ponto da mao no braco (pixels do modelo do jogo)
        ps.translate((px + ox) / 16f, (py + oy) / 16f, oz / 16f);
        ps.mulPose(Axis.ZP.rotationDegrees(jz));
        ps.mulPose(Axis.YP.rotationDegrees(jy));
        ps.mulPose(Axis.XP.rotationDegrees(jx));
        ps.scale(Mth.lerp(w, 1f, s[0]), Mth.lerp(w, 1f, s[1]), Mth.lerp(w, 1f, s[2]));
        ps.translate(-px / 16f, -py / 16f, 0);
    }

    // base e ponta da lamina no mundo (para o rastro), pelas mesmas contas do Blockbench
    public static Vec3[] blade(Sample a, boolean right, float bodyYaw, Vec3 feet) {
        Matrix4f m = new Matrix4f().rotateY((180f - bodyYaw) * Mth.DEG_TO_RAD);
        if (!right) m.scale(-1, 1, 1);
        m.scale(PX);
        bone(m, a, "root", 0, 0, 0);
        bone(m, a, "tumble", 0, TUMBLE_Y, 0);
        bone(m, a, "right_arm", 5, 22, 0);
        bone(m, a, "item", 6, 13, 0);
        Vector4f b = m.transform(new Vector4f(6, 13, -5, 1)), tip = m.transform(new Vector4f(6, 13, -17, 1));
        return new Vec3[]{feet.add(b.x, b.y, b.z), feet.add(tip.x, tip.y, tip.z)};
    }

    // um osso na matriz (pivo px, py, pz em pixels do Blockbench): desloca, gira (Z, Y, X) e estica
    public static void bone(Matrix4f m, Sample a, String bone, float px, float py, float pz) {
        float[] r = a.rot(bone), o = a.pos(bone), s = a.scale(bone);
        m.translate(px + o[0], py + o[1], pz + o[2])
                .rotateZ(r[2] * Mth.DEG_TO_RAD).rotateY(r[1] * Mth.DEG_TO_RAD).rotateX(r[0] * Mth.DEG_TO_RAD)
                .scale(s[0], s[1], s[2])
                .translate(-px, -py, -pz);
    }

    // ------------------------------------------------------------------ camera (HeadCam) e utilidades

    // a animacao com peso w (0 = pose do jogo, 1 = animacao inteira); entrando/saindo, giros pelo caminho curto
    public static Sample weighted(Sample a, float w) {
        if (w >= 0.999f) return a;
        return new Sample() {
            public float[] rot(String b) { float[] v = a.rot(b); for (int i = 0; i < 3; i++) v[i] = Mth.wrapDegrees(v[i]) * w; return v; }
            public float[] pos(String b) { float[] v = a.pos(b); for (int i = 0; i < 3; i++) v[i] *= w; return v; }
            public float[] scale(String b) { float[] v = a.scale(b); for (int i = 0; i < 3; i++) v[i] = 1 + (v[i] - 1) * w; return v; }
        };
    }

    // corpo inteiro (root + tumble) e, com peso head, a cabeca: matriz no espaco do Blockbench (pixels, pes na origem,
    // boneco olhando para -Z). E' o que leva a camera junto com o corpo (cambalhota, rodopio, estocada).
    public static Matrix4f bodyMatrix(Sample a, float head) {
        Matrix4f m = new Matrix4f();
        bone(m, a, "root", 0, 0, 0);
        bone(m, a, "tumble", 0, TUMBLE_Y, 0);
        if (head > 0f) {
            float[] r = a.rot("head");
            m.translate(0, 24, 0)
                    .rotateZ(r[2] * head * Mth.DEG_TO_RAD).rotateY(r[1] * head * Mth.DEG_TO_RAD).rotateX(r[0] * head * Mth.DEG_TO_RAD)
                    .translate(0, -24, 0);
        }
        return m;
    }

    // tamanho de um pixel do Blockbench em blocos (o jogador e' desenhado em 0,9375)
    public static float px() { return PX; }
}
