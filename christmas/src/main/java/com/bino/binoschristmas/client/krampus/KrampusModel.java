package com.bino.binoschristmas.client.krampus;

import com.bino.binoschristmas.BinosChristmas;
import com.bino.binoschristmas.krampus.KrampusEntity;
import com.bino.binoschristmas.krampus.KrampusEntity.Act;
import com.google.gson.JsonArray;
import com.google.gson.JsonElement;
import com.google.gson.JsonObject;
import com.google.gson.JsonParser;
import net.minecraft.client.animation.AnimationChannel;
import net.minecraft.client.animation.AnimationDefinition;
import net.minecraft.client.animation.Keyframe;
import net.minecraft.client.animation.KeyframeAnimations;
import net.minecraft.client.model.HierarchicalModel;
import net.minecraft.client.model.geom.ModelPart;
import net.minecraft.client.model.geom.PartPose;
import net.minecraft.client.model.geom.builders.CubeDeformation;
import net.minecraft.client.model.geom.builders.CubeListBuilder;
import net.minecraft.client.model.geom.builders.LayerDefinition;
import net.minecraft.client.model.geom.builders.MeshDefinition;
import net.minecraft.client.model.geom.builders.PartDefinition;
import net.minecraft.server.packs.resources.ResourceManager;
import net.minecraft.util.Mth;
import org.joml.Vector3f;

import java.util.HashMap;
import java.util.Map;
import java.util.Optional;

// Modelo e animacoes do Krampus lidos direto do bbmodel/krampus.bbmodel: o que o Bino salvar no Blockbench aparece com F3+T,
// sem gerar Java. Eixos: o jogo e o Blockbench girado 180 graus em Z (x e y trocam de sinal; na raiz o y soma 24).
public class KrampusModel extends HierarchicalModel<KrampusEntity> {
    static final float STRIDE = 44f / 16f * KrampusEntity.SCALE;   // blocos de chao por ciclo do andar (STRIDE do krampus_anims.py)
    static final float BLEND = 5;                                   // ticks para passar de uma acao para a outra
    private final ModelPart root;
    private final Map<String, ModelPart> bones = new HashMap<>();
    private final Map<String, AnimationDefinition> anims = new HashMap<>();
    private final Vector3f cache = new Vector3f();

    public KrampusModel(ResourceManager rm) {
        JsonObject j;
        try (var in = rm.openAsReader(BinosChristmas.id("bbmodel/krampus.bbmodel"))) { j = JsonParser.parseReader(in).getAsJsonObject(); }
        catch (Exception e) { throw new IllegalStateException("bbmodel/krampus.bbmodel nao abriu", e); }
        Map<String, JsonObject> cubes = new HashMap<>(), groups = new HashMap<>();
        for (JsonElement e : j.getAsJsonArray("elements")) cubes.put(e.getAsJsonObject().get("uuid").getAsString(), e.getAsJsonObject());
        for (JsonElement e : j.getAsJsonArray("groups")) groups.put(e.getAsJsonObject().get("uuid").getAsString(), e.getAsJsonObject());
        MeshDefinition mesh = new MeshDefinition();
        for (JsonElement n : j.getAsJsonArray("outliner")) bone(n.getAsJsonObject(), mesh.getRoot(), null, cubes, groups);
        JsonObject res = j.getAsJsonObject("resolution");
        root = LayerDefinition.create(mesh, res.get("width").getAsInt(), res.get("height").getAsInt()).bakeRoot();
        for (JsonObject g : groups.values()) {
            String name = g.get("name").getAsString();
            super.getAnyDescendantWithName(name).ifPresent(p -> bones.put(name, p));
        }
        for (JsonElement e : j.getAsJsonArray("animations")) {
            JsonObject a = e.getAsJsonObject();
            String name = a.get("name").getAsString();
            anims.put(name.substring(name.lastIndexOf('.') + 1), animation(a));
        }
        // no Blockbench cada animacao mostra o corpo inteiro; aqui as que tocam por cima das outras viram so a parte delas
        AnimationDefinition idle = anims.get("idle");
        part("aura", anims.get("aura"), b -> b.startsWith("p_") && !b.startsWith("p_bafo"));
        part("bafo_sopro", anims.get("bafo"), b -> b.startsWith("p_bafo"));
        for (String o : new String[]{"bafo", "hit"}) part(o, anims.get(o), OVER::contains);
        part("idle_over", idle, OVER::contains);
        for (String n : java.util.List.copyOf(anims.keySet())) if (!n.equals("aura") && !n.equals("bafo_sopro")) part(n, anims.get(n), b -> !b.startsWith("p_"));
    }

    private static final java.util.Set<String> OVER = java.util.Set.of("Upper", "head");
    private void part(String name, AnimationDefinition from, java.util.function.Predicate<String> bones) {
        if (from == null) return;
        Map<String, java.util.List<AnimationChannel>> some = new HashMap<>(from.boneAnimations());
        some.keySet().removeIf(bones.negate());
        anims.put(name, new AnimationDefinition(from.lengthInSeconds(), from.looping(), some));
    }

    // ------------------------------------------------------------------ leitura
    private static float[] vec(JsonObject o, String k) {
        if (!o.has(k)) return new float[3];
        JsonArray a = o.getAsJsonArray(k);
        return new float[]{a.get(0).getAsFloat(), a.get(1).getAsFloat(), a.get(2).getAsFloat()};
    }

    private static PartPose pose(float[] at, float[] parent, float[] rot) {
        float x = parent == null ? -at[0] : parent[0] - at[0], y = parent == null ? 24 - at[1] : parent[1] - at[1], z = parent == null ? at[2] : at[2] - parent[2];
        return PartPose.offsetAndRotation(x, y, z, -rot[0] * Mth.DEG_TO_RAD, -rot[1] * Mth.DEG_TO_RAD, rot[2] * Mth.DEG_TO_RAD);
    }

    private static void bone(JsonObject n, PartDefinition parent, float[] parentAt, Map<String, JsonObject> cubes, Map<String, JsonObject> groups) {
        JsonObject g = groups.getOrDefault(n.get("uuid").getAsString(), n);
        float[] at = vec(g, "origin");
        PartDefinition me = parent.addOrReplaceChild(g.get("name").getAsString(), CubeListBuilder.create(), pose(at, parentAt, vec(g, "rotation")));
        int i = 0;
        for (JsonElement c : n.getAsJsonArray("children")) {
            if (c.isJsonObject()) { bone(c.getAsJsonObject(), me, at, cubes, groups); continue; }
            JsonObject e = cubes.get(c.getAsString());
            if (e == null) continue;
            float[] o = vec(e, "origin"), a = vec(e, "from"), b = vec(e, "to");
            JsonArray uv = e.getAsJsonArray("uv_offset");
            CubeListBuilder box = CubeListBuilder.create().texOffs(uv.get(0).getAsInt(), uv.get(1).getAsInt());
            if (e.has("mirror_uv") && e.get("mirror_uv").getAsBoolean()) box.mirror();
            box.addBox(o[0] - b[0], o[1] - b[1], a[2] - o[2], Math.round(b[0] - a[0]), Math.round(b[1] - a[1]), Math.round(b[2] - a[2]),
                    new CubeDeformation(e.has("inflate") ? e.get("inflate").getAsFloat() : 0));
            me.addOrReplaceChild("cubo" + i++, box, pose(o, at, vec(e, "rotation")));
        }
    }

    private static AnimationDefinition animation(JsonObject a) {
        AnimationDefinition.Builder b = AnimationDefinition.Builder.withLength(a.get("length").getAsFloat());
        if (a.get("loop").getAsString().equals("loop")) b.looping();
        for (JsonElement v : a.getAsJsonObject("animators").asMap().values()) {
            JsonObject bone = v.getAsJsonObject();
            Map<String, java.util.List<Keyframe>> ch = new HashMap<>();
            for (JsonElement ke : bone.getAsJsonArray("keyframes")) {
                JsonObject k = ke.getAsJsonObject(), p = k.getAsJsonArray("data_points").get(0).getAsJsonObject();
                float x = p.get("x").getAsFloat(), y = p.get("y").getAsFloat(), z = p.get("z").getAsFloat();
                String c = k.get("channel").getAsString();
                Vector3f to = switch (c) { case "rotation" -> KeyframeAnimations.degreeVec(-x, -y, z); case "position" -> KeyframeAnimations.posVec(-x, y, z); default -> KeyframeAnimations.scaleVec(x, y, z); };
                ch.computeIfAbsent(c, s -> new java.util.ArrayList<>()).add(new Keyframe(k.get("time").getAsFloat(), to,
                        k.get("interpolation").getAsString().equals("catmullrom") ? AnimationChannel.Interpolations.CATMULLROM : AnimationChannel.Interpolations.LINEAR));
            }
            ch.forEach((c, l) -> {
                l.sort(java.util.Comparator.comparingDouble(Keyframe::timestamp));
                b.addAnimation(bone.get("name").getAsString(), new AnimationChannel(
                        c.equals("rotation") ? AnimationChannel.Targets.ROTATION : c.equals("position") ? AnimationChannel.Targets.POSITION : AnimationChannel.Targets.SCALE, l.toArray(Keyframe[]::new)));
            });
        }
        return b.build();
    }

    // ------------------------------------------------------------------ animar
    @Override public ModelPart root() { return root; }
    @Override public Optional<ModelPart> getAnyDescendantWithName(String name) { return Optional.ofNullable(bones.get(name)); }

    private void play(String name, float seconds, float weight) {
        AnimationDefinition d = anims.get(name);
        if (d != null && weight > 0.001f) KeyframeAnimations.animate(this, d, (long) (Math.max(0, seconds) * 1000), weight, cache);
    }
    /** hit e bafo foram feitos em cima do comeco do parado: tira ele e sobra o tranco, que soma com qualquer golpe */
    private void over(String name, float seconds) {
        AnimationDefinition idle = anims.get("idle_over");
        if (idle == null) return;
        play(name, seconds, 1);
        KeyframeAnimations.animate(this, idle, (long) (seconds * 1000), -1, cache);
    }
    private String name(Act a, boolean cane) { return cane && anims.containsKey(a.anim + "_cane") ? a.anim + "_cane" : a.anim; }
    private void full(String bone) { ModelPart p = bones.get(bone); if (p != null) p.xScale = p.yScale = p.zScale = 1; }
    private void show(String bone, boolean on) { ModelPart p = bones.get(bone); if (p != null) p.visible = on; }
    private static float smooth(float x) { x = Mth.clamp(x, 0, 1); return x * x * (3 - 2 * x); }

    @Override
    public void setupAnim(KrampusEntity e, float limb, float limbAmount, float age, float yaw, float pitch) {
        bones.values().forEach(ModelPart::resetPose);
        float pt = age - e.tickCount, t = e.actAge + pt;
        boolean cane = e.hasCane() && !(e.act == Act.DRAW && e.actAge < 37);
        // a acao entra por cima da anterior; parado e andando ficam com o peso que sobra
        float in = e.act == Act.ARRIVAL || e.act == Act.DEATH && e.actAge > 400 ? 1 : smooth(t / BLEND), out = 1 - in, free = 0;
        if (e.act == Act.NONE) free += in; else act(e, e.act, t, in, cane);
        if (e.prevAct == Act.NONE) free += out; else act(e, e.prevAct, e.prevAge + pt, out, cane);
        String c = cane ? "_cane" : "";
        float go = Mth.clamp(limbAmount * 2.2f, 0, 1);
        play("idle" + c, age / 20f, free * (1 - go));
        play("walk" + c, Mth.positiveModulo(Mth.lerp(pt, e.walkedO, e.walked) / STRIDE, 1) * 1.6f, free * go);
        play("aura", age / 20f, 1);
        float breath = age - e.breathAt;
        boolean puff = breath > 0 && breath < 32 && e.act != Act.DEATH;
        if (puff) { play("bafo_sopro", breath / 20f, 1); over("bafo", breath / 20f); }
        if (e.hurtTime > 2 && e.act != Act.DEATH) over("hit", Math.min(0.4f, (10 - e.hurtTime + pt) / 20f));
        // olha para o alvo; durante um golpe a cabeca obedece a animacao
        ModelPart head = bones.get("head");
        head.yRot += Mth.clamp(yaw, -50, 50) * Mth.DEG_TO_RAD * free;
        head.xRot += Mth.clamp(pitch, -30, 30) * Mth.DEG_TO_RAD * free;

        boolean back = !cane || e.act == Act.DEATH || e.act == Act.LEAVE;
        show("arma", back); show("arma_mao", !back);
        // a escala 0 que esconde a outra bengala no Blockbench nao pode vazar na passagem de uma animacao para a outra
        full("arma_mao");
        if (e.act != Act.DEATH || t < BLEND) full("arma");
        show("bola_mao", e.act == Act.THROW); show("bola_doce", e.act == Act.CANDY);
        for (int i = 1; i <= 18; i++) show("p_neve_" + i, false);   // no jogo a neve que cai e particula de verdade
        for (int i = 1; i <= 5; i++) show("p_bafo_" + i, puff);
        boolean dead = e.act == Act.DEATH && t > 66;                 // apagou: sem brasas nem brilho nos olhos
        for (String b : new String[]{"p_brasa_", "p_olho_e", "p_olho_d", "p_peito_"}) for (int i = 1; i <= 9; i++) show(b + i, !dead);
    }

    private void act(KrampusEntity e, Act a, float t, float w, boolean cane) {
        play(name(a, cane), t / 20f, w);
        if (a != Act.HOOK) return;
        // gancho: a haste estica ate o alvo (ticks 15 a 19) e volta (21 a 30)
        float k = smooth((t - 14.5f) / 4f) * (1 - smooth((t - 20.5f) / 9f)) * w;
        ModelPart shaft = bones.get("bengala_haste"), tip = bones.get("bengala_gancho");
        float base = shaft.getInitialPose().y - tip.getInitialPose().y, extra = Math.max(0, e.reach() - 4.2f) * 16 / KrampusEntity.SCALE * k;
        if (base < 1) return;
        shaft.yScale *= 1 + extra / base;
        tip.y -= extra;
    }
}
