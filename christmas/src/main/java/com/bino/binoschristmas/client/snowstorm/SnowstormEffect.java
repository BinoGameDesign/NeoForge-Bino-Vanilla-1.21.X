package com.bino.binoschristmas.client.snowstorm;

import com.bino.binoschristmas.client.snowstorm.Molang.Expr;
import com.google.gson.JsonArray;
import com.google.gson.JsonElement;
import com.google.gson.JsonObject;
import net.minecraft.resources.ResourceLocation;

import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.TreeMap;

// Um efeito do Snowstorm (arquivo .particle.json do Blockbench, formato Bedrock 1.10.0), ja lido.
// Componentes entendidos (o resto e ignorado, com aviso no log):
//   emissor: emitter_rate_instant / emitter_rate_steady, emitter_lifetime_once / _looping / _expression,
//            emitter_shape_point / _sphere / _box / _disc, emitter_initialization, emitter_local_space
//   particula: particle_lifetime_expression, particle_initial_speed, particle_initial_spin, particle_initialization,
//              particle_motion_dynamic, particle_motion_collision, particle_appearance_billboard (size, uv, flipbook,
//              facing_camera_mode), particle_appearance_tinting (cor fixa, #hex ou gradiente), particle_appearance_lighting
public final class SnowstormEffect {
    public ResourceLocation texture;
    public boolean blend = true;          // particles_blend (com transparencia) ou particles_alpha/opaque (recorte)
    public boolean lit;                   // particle_appearance_lighting: escurece com a luz do lugar
    public boolean localSpace;            // particulas andam junto com o emissor
    public boolean inheritVelocity;       // emitter_local_space.velocity: a particula nasce com a velocidade do emissor

    // emissor
    public Expr creation = Molang.ZERO, perUpdate = Molang.ZERO;
    public Expr instant;                  // emitter_rate_instant.num_particles (null = nao)
    public Expr steadyRate, steadyMax;    // emitter_rate_steady
    public Expr activeTime = Molang.constant(1), sleepTime = Molang.ZERO;
    public boolean looping, expressionLife;
    public Expr activation = Molang.constant(1), expiration = Molang.ZERO;
    public String shape = "point";
    public Expr[] offset = {Molang.ZERO, Molang.ZERO, Molang.ZERO};
    public Expr radius = Molang.ZERO;
    public Expr[] half = {Molang.ZERO, Molang.ZERO, Molang.ZERO};
    public String planeNormal = "y";
    public boolean surfaceOnly;
    public String direction = "outwards";  // outwards, inwards ou um vetor (dirExpr)
    public Expr[] dirExpr;

    // particula
    public Expr maxLifetime = Molang.constant(1), expireIf;
    public Expr speed = Molang.ZERO;
    public Expr[] speedVec;
    public Expr spin = Molang.ZERO, spinRate = Molang.ZERO;
    public Expr particleInit = Molang.ZERO, particleUpdate = Molang.ZERO;
    public Expr[] accel = {Molang.ZERO, Molang.ZERO, Molang.ZERO};
    public Expr drag = Molang.ZERO, rotAccel = Molang.ZERO, rotDrag = Molang.ZERO;
    public boolean collision, expireOnContact;
    public Expr restitution = Molang.ZERO, collisionDrag = Molang.ZERO;
    public Expr[] size = {Molang.constant(0.1), Molang.constant(0.1)};
    public String facing = "rotate_xyz";
    public float texW = 16, texH = 16;
    public Expr[] uv = {Molang.ZERO, Molang.ZERO}, uvSize = {Molang.constant(16), Molang.constant(16)};
    public boolean flipbook, stretch, loopFrames;
    public Expr[] stepUV = {Molang.ZERO, Molang.ZERO};
    public Expr fps = Molang.constant(8), maxFrame = Molang.constant(1);
    // cor: fixa (4 contas) ou gradiente
    public Expr[] color;
    public Expr interpolant;
    public final TreeMap<Double, float[]> gradient = new TreeMap<>();

    static Expr[] vec(JsonElement e, int n, double def) {
        Expr[] out = new Expr[n];
        for (int k = 0; k < n; k++) out[k] = Molang.constant(def);
        if (e == null || e.isJsonNull()) return out;
        if (e.isJsonArray()) { JsonArray a = e.getAsJsonArray(); for (int k = 0; k < n && k < a.size(); k++) out[k] = Molang.of(a.get(k), def); }
        else { Expr one = Molang.of(e, def); for (int k = 0; k < n; k++) out[k] = one; }
        return out;
    }

    static float[] hex(String h) {
        h = h.replace("#", "");
        long v = Long.parseLong(h, 16);
        if (h.length() <= 6) return new float[]{(v >> 16 & 255) / 255f, (v >> 8 & 255) / 255f, (v & 255) / 255f, 1f};
        return new float[]{(v >> 16 & 255) / 255f, (v >> 8 & 255) / 255f, (v & 255) / 255f, (v >> 24 & 255) / 255f};
    }

    public static SnowstormEffect parse(JsonObject root, String defaultNs, List<String> warnings) {
        JsonObject pe = root.getAsJsonObject("particle_effect");
        SnowstormEffect fx = new SnowstormEffect();
        JsonObject desc = pe.getAsJsonObject("description");
        String ns = defaultNs;
        if (desc.has("identifier") && desc.get("identifier").getAsString().contains(":")) ns = desc.get("identifier").getAsString().split(":")[0];
        JsonObject brp = desc.getAsJsonObject("basic_render_parameters");
        String tex = brp != null && brp.has("texture") ? brp.get("texture").getAsString() : "textures/particle/particles";
        if (!tex.endsWith(".png")) tex += ".png";
        fx.texture = tex.contains(":") ? ResourceLocation.parse(tex) : ResourceLocation.fromNamespaceAndPath(ns, tex);
        String mat = brp != null && brp.has("material") ? brp.get("material").getAsString() : "particles_alpha";
        fx.blend = mat.equals("particles_blend") || mat.equals("particles_add");

        JsonObject c = pe.has("components") ? pe.getAsJsonObject("components") : new JsonObject();
        for (Map.Entry<String, JsonElement> en : c.entrySet()) {
            String k = en.getKey().replace("minecraft:", "");
            JsonObject o = en.getValue().isJsonObject() ? en.getValue().getAsJsonObject() : new JsonObject();
            switch (k) {
                case "emitter_initialization" -> { fx.creation = Molang.of(o.get("creation_expression"), 0); fx.perUpdate = Molang.of(o.get("per_update_expression"), 0); }
                case "emitter_local_space" -> {
                    fx.localSpace = o.has("position") && o.get("position").getAsBoolean();
                    fx.inheritVelocity = o.has("velocity") && o.get("velocity").getAsBoolean();
                }
                case "emitter_rate_instant" -> fx.instant = Molang.of(o.get("num_particles"), 10);
                case "emitter_rate_steady" -> { fx.steadyRate = Molang.of(o.get("spawn_rate"), 1); fx.steadyMax = Molang.of(o.get("max_particles"), 50); }
                case "emitter_lifetime_once" -> { fx.activeTime = Molang.of(o.get("active_time"), 10); fx.looping = false; }
                case "emitter_lifetime_looping" -> { fx.activeTime = Molang.of(o.get("active_time"), 10); fx.sleepTime = Molang.of(o.get("sleep_time"), 0); fx.looping = true; }
                case "emitter_lifetime_expression" -> { fx.expressionLife = true; fx.activation = Molang.of(o.get("activation_expression"), 1); fx.expiration = Molang.of(o.get("expiration_expression"), 0); }
                case "emitter_shape_point", "emitter_shape_sphere", "emitter_shape_box", "emitter_shape_disc", "emitter_shape_custom" -> {
                    fx.shape = k.substring("emitter_shape_".length());
                    fx.offset = vec(o.get("offset"), 3, 0);
                    fx.radius = Molang.of(o.get("radius"), 1);
                    fx.half = vec(o.get("half_dimensions"), 3, 0);
                    fx.surfaceOnly = o.has("surface_only") && o.get("surface_only").getAsBoolean();
                    if (o.has("plane_normal")) fx.planeNormal = o.get("plane_normal").isJsonPrimitive() ? o.get("plane_normal").getAsString() : "y";
                    if (o.has("direction")) {
                        JsonElement d = o.get("direction");
                        if (d.isJsonArray()) { fx.direction = "vector"; fx.dirExpr = vec(d, 3, 0); }
                        else fx.direction = d.getAsString();
                    } else if (k.equals("emitter_shape_point")) { fx.direction = "vector"; fx.dirExpr = vec(null, 3, 0); }
                }
                case "particle_lifetime_expression" -> { fx.maxLifetime = Molang.of(o.get("max_lifetime"), 1); if (o.has("expiration_expression")) fx.expireIf = Molang.of(o.get("expiration_expression"), 0); }
                case "particle_initial_speed" -> {
                    JsonElement v = en.getValue();
                    if (v.isJsonArray()) fx.speedVec = vec(v, 3, 0); else fx.speed = Molang.of(v, 0);
                }
                case "particle_initial_spin" -> { fx.spin = Molang.of(o.get("rotation"), 0); fx.spinRate = Molang.of(o.get("rotation_rate"), 0); }
                case "particle_initialization" -> { fx.particleInit = Molang.of(o.get("per_render_expression"), 0); fx.particleUpdate = Molang.of(o.get("per_update_expression"), 0); }
                case "particle_motion_dynamic" -> {
                    fx.accel = vec(o.get("linear_acceleration"), 3, 0);
                    fx.drag = Molang.of(o.get("linear_drag_coefficient"), 0);
                    fx.rotAccel = Molang.of(o.get("rotation_acceleration"), 0);
                    fx.rotDrag = Molang.of(o.get("rotation_drag_coefficient"), 0);
                }
                case "particle_motion_collision" -> {
                    fx.collision = true;
                    fx.expireOnContact = o.has("expire_on_contact") && o.get("expire_on_contact").getAsBoolean();
                    fx.restitution = Molang.of(o.get("coefficient_of_restitution"), 0);
                    fx.collisionDrag = Molang.of(o.get("collision_drag"), 0);
                }
                case "particle_appearance_billboard" -> {
                    fx.size = vec(o.get("size"), 2, 0.1);
                    if (o.has("facing_camera_mode")) fx.facing = o.get("facing_camera_mode").getAsString();
                    if (o.has("uv")) {
                        JsonObject uv = o.getAsJsonObject("uv");
                        fx.texW = uv.has("texture_width") ? uv.get("texture_width").getAsFloat() : 16;
                        fx.texH = uv.has("texture_height") ? uv.get("texture_height").getAsFloat() : 16;
                        if (uv.has("flipbook")) {
                            JsonObject fb = uv.getAsJsonObject("flipbook");
                            fx.flipbook = true;
                            fx.uv = vec(fb.get("base_UV"), 2, 0);
                            fx.uvSize = vec(fb.get("size_UV"), 2, 16);
                            fx.stepUV = vec(fb.get("step_UV"), 2, 0);
                            fx.fps = Molang.of(fb.get("frames_per_second"), 8);
                            fx.maxFrame = Molang.of(fb.get("max_frame"), 1);
                            fx.stretch = fb.has("stretch_to_lifetime") && fb.get("stretch_to_lifetime").getAsBoolean();
                            fx.loopFrames = fb.has("loop") && fb.get("loop").getAsBoolean();
                        } else {
                            fx.uv = vec(uv.get("uv"), 2, 0);
                            fx.uvSize = vec(uv.get("uv_size"), 2, fx.texW);
                        }
                    }
                }
                case "particle_appearance_tinting" -> {
                    JsonElement col = o.get("color");
                    if (col == null) break;
                    if (col.isJsonArray()) fx.color = vec(col, 4, 1);
                    else if (col.isJsonPrimitive()) { float[] h = hex(col.getAsString()); fx.color = new Expr[]{Molang.constant(h[0]), Molang.constant(h[1]), Molang.constant(h[2]), Molang.constant(h[3])}; }
                    else if (col.isJsonObject()) {
                        JsonObject g = col.getAsJsonObject();
                        fx.interpolant = Molang.of(g.get("interpolant"), 0);
                        JsonElement gr = g.get("gradient");
                        if (gr != null && gr.isJsonObject()) {
                            for (Map.Entry<String, JsonElement> ge : gr.getAsJsonObject().entrySet()) fx.gradient.put(Double.parseDouble(ge.getKey()), colorOf(ge.getValue()));
                        } else if (gr != null && gr.isJsonArray()) {
                            JsonArray a = gr.getAsJsonArray();
                            for (int n = 0; n < a.size(); n++) fx.gradient.put(a.size() == 1 ? 0 : (double) n / (a.size() - 1), colorOf(a.get(n)));
                        }
                    }
                }
                case "particle_appearance_lighting" -> fx.lit = true;
                default -> warnings.add(en.getKey());
            }
        }
        return fx;
    }

    static float[] colorOf(JsonElement e) {
        if (e.isJsonPrimitive()) return hex(e.getAsString());
        JsonArray a = e.getAsJsonArray();
        float[] f = {1, 1, 1, 1};
        for (int k = 0; k < 4 && k < a.size(); k++) f[k] = a.get(k).getAsFloat();
        return f;
    }

    // cor no ponto t do gradiente
    float[] gradientAt(double t) {
        if (gradient.isEmpty()) return new float[]{1, 1, 1, 1};
        Map.Entry<Double, float[]> lo = gradient.floorEntry(t), hi = gradient.ceilingEntry(t);
        if (lo == null) return hi.getValue();
        if (hi == null || hi.getKey().equals(lo.getKey())) return lo.getValue();
        float k = (float) ((t - lo.getKey()) / (hi.getKey() - lo.getKey()));
        float[] a = lo.getValue(), b = hi.getValue(), r = new float[4];
        for (int n = 0; n < 4; n++) r[n] = a[n] + (b[n] - a[n]) * k;
        return r;
    }

    public List<String> unused() { return new ArrayList<>(); }
}
