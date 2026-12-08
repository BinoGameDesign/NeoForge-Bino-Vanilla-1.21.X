package com.bino.binoschristmas.client.snowstorm;

import com.bino.binoschristmas.BinosChristmas;
import com.bino.binoschristmas.client.snowstorm.Molang.Expr;
import com.bino.binoschristmas.client.snowstorm.Molang.Scope;
import com.google.gson.JsonParser;
import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.blaze3d.vertex.VertexConsumer;
import com.mojang.logging.LogUtils;
import net.minecraft.client.Minecraft;
import net.minecraft.client.renderer.LevelRenderer;
import net.minecraft.client.renderer.MultiBufferSource;
import net.minecraft.client.renderer.RenderType;
import net.minecraft.client.renderer.texture.OverlayTexture;
import net.minecraft.core.BlockPos;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.phys.Vec3;
import net.neoforged.api.distmarker.Dist;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.fml.common.EventBusSubscriber;
import net.neoforged.neoforge.client.event.ClientPlayerNetworkEvent;
import net.neoforged.neoforge.client.event.ClientTickEvent;
import net.neoforged.neoforge.client.event.RenderLevelStageEvent;
import org.joml.Quaternionf;
import org.joml.Vector3f;

import java.io.Reader;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.HashSet;
import java.util.Iterator;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.Random;
import java.util.Set;
import java.util.function.Supplier;

// Particulas feitas no Snowstorm (plugin do Blockbench) tocando no Java: o Bino salva o .particle.json em
// assets/binoschristmas/snowstorm/<nome>.particle.json e o jogo le e simula (so no cliente, so visual).
//   Snowstorm.spawn("candy_burst", pos)                      -> toca uma vez no lugar
//   Snowstorm.spawn("candy_trail", pos).follow(() -> ...)    -> segue algo (devolva null para parar de soltar)
// Textura: o "texture" do arquivo (ex.: textures/particle/candy) vira assets/binoschristmas/textures/particle/candy.png.
// F3+T recarrega os arquivos. O que o leitor entende esta em SnowstormEffect.
@EventBusSubscriber(modid = BinosChristmas.MOD_ID, value = Dist.CLIENT)
public final class Snowstorm {
    private Snowstorm() {}

    static final double DT = 1 / 20.0;
    static final int MAX_PARTICLES = 4000;
    private static final Map<String, Optional<SnowstormEffect>> CACHE = new HashMap<>();
    private static final Set<String> WARNED = new HashSet<>();
    private static final List<Emitter> EMITTERS = new ArrayList<>();
    private static final Random RANDOM = new Random();
    private static int total;

    public static void clearCache() { CACHE.clear(); WARNED.clear(); }

    public static SnowstormEffect get(String name) {
        return CACHE.computeIfAbsent(name, n -> {
            ResourceLocation id = BinosChristmas.id("snowstorm/" + n + ".particle.json");
            var res = Minecraft.getInstance().getResourceManager().getResource(id);
            if (res.isEmpty()) { LogUtils.getLogger().warn("[Christmas+] particula do Snowstorm nao encontrada: {}", id); return Optional.empty(); }
            try (Reader r = res.get().openAsReader()) {
                List<String> unknown = new ArrayList<>();
                SnowstormEffect fx = SnowstormEffect.parse(JsonParser.parseReader(r).getAsJsonObject(), BinosChristmas.MOD_ID, unknown);
                if (!unknown.isEmpty()) LogUtils.getLogger().info("[Christmas+] {}: partes do Snowstorm que o jogo ainda ignora: {}", n, unknown);
                return Optional.of(fx);
            } catch (Exception ex) {
                LogUtils.getLogger().error("[Christmas+] particula do Snowstorm quebrada: {}", id, ex);
                return Optional.empty();
            }
        }).orElse(null);
    }

    // toca um efeito (null se o arquivo faltar)
    public static Emitter spawn(String name, Vec3 at) {
        SnowstormEffect fx = get(name);
        if (fx == null) return null;
        Emitter e = new Emitter(fx, at);
        EMITTERS.add(e);
        return e;
    }

    // toca daqui a alguns ticks
    private record Later(String name, Vec3 at, int[] ticks) {}
    private static final List<Later> LATER = new ArrayList<>();
    public static void spawnLater(String name, Vec3 at, int ticks) { LATER.add(new Later(name, at, new int[]{ticks})); }

    // ------------------------------------------------------------------ emissor

    public static final class Emitter {
        final SnowstormEffect fx;
        final Scope scope = new Scope(RANDOM, null);
        final List<P> particles = new ArrayList<>();
        Vec3 origin, prevOrigin;
        Supplier<Vec3> follow;
        boolean stopped;
        double age, acc;
        int instantLoop = -1;

        Emitter(SnowstormEffect fx, Vec3 at) {
            this.fx = fx;
            origin = prevOrigin = at;
            for (int k = 1; k <= 4; k++) scope.set("v.emitter_random_" + k, RANDOM.nextDouble());
            scope.set("v.emitter_age", 0);
            fx.creation.eval(scope);
        }

        public Emitter follow(Supplier<Vec3> f) { follow = f; return this; }
        public void stop() { stopped = true; }
        public boolean alive() { return !dead(); }

        boolean active() {
            if (stopped) return false;
            if (fx.expressionLife) return fx.activation.eval(scope) != 0 && fx.expiration.eval(scope) == 0;
            double act = fx.activeTime.eval(scope);
            if (!fx.looping) return age < act;
            double cycle = act + fx.sleepTime.eval(scope);
            return cycle <= 0 || age % cycle < act;
        }

        boolean dead() {
            if (!particles.isEmpty()) return false;
            if (stopped) return true;
            return !fx.looping && !fx.expressionLife && age >= fx.activeTime.eval(scope);
        }

        void tick(Level level) {
            prevOrigin = origin;
            if (follow != null) {
                Vec3 at = follow.get();
                if (at == null) stopped = true; else origin = at;
            }
            scope.set("v.emitter_age", age);
            scope.set("v.emitter_lifetime", fx.activeTime.eval(scope));
            fx.perUpdate.eval(scope);
            boolean on = active();
            if (on && fx.instant != null) {
                double act = fx.activeTime.eval(scope), cycle = act + fx.sleepTime.eval(scope);
                int loop = fx.looping && cycle > 0 ? (int) (age / cycle) : 0;
                if (loop != instantLoop) { instantLoop = loop; int n = (int) fx.instant.eval(scope); for (int k = 0; k < n; k++) spawnOne(); }
            }
            if (on && fx.steadyRate != null) {
                acc += fx.steadyRate.eval(scope) * DT;
                int max = (int) fx.steadyMax.eval(scope);
                while (acc >= 1) { acc -= 1; if (particles.size() < max) spawnOne(); }
            }
            for (Iterator<P> it = particles.iterator(); it.hasNext(); ) {
                P p = it.next();
                if (!p.tick(this, level)) { it.remove(); total--; }
            }
            age += DT;
        }

        void spawnOne() {
            if (total >= MAX_PARTICLES) return;
            P p = new P(this);
            particles.add(p);
            total++;
        }
    }

    // ------------------------------------------------------------------ particula

    static final class P {
        final Scope scope;
        Vec3 pos, prev, vel;   // pos relativa ao emissor se "local space", senao no mundo
        double age, life, rot, prevRot, rotRate;
        float w, h, u0, v0, u1, v1, r = 1, g = 1, b = 1, a = 1;

        P(Emitter e) {
            SnowstormEffect fx = e.fx;
            scope = new Scope(RANDOM, e.scope);
            for (int k = 1; k <= 4; k++) scope.set("v.particle_random_" + k, RANDOM.nextDouble());
            scope.set("v.particle_age", 0);
            life = Math.max(0.05, fx.maxLifetime.eval(scope));
            scope.set("v.particle_lifetime", life);
            Vec3 off = new Vec3(fx.offset[0].eval(scope), fx.offset[1].eval(scope), fx.offset[2].eval(scope));
            Vec3 local = off.add(shapePoint(fx));
            Vec3 dir;
            switch (fx.direction) {
                case "inwards" -> dir = off.subtract(local);
                case "vector" -> dir = new Vec3(fx.dirExpr[0].eval(scope), fx.dirExpr[1].eval(scope), fx.dirExpr[2].eval(scope));
                default -> dir = local.subtract(off);
            }
            if (dir.lengthSqr() > 1e-9) dir = dir.normalize();
            vel = fx.speedVec != null ? new Vec3(fx.speedVec[0].eval(scope), fx.speedVec[1].eval(scope), fx.speedVec[2].eval(scope)) : dir.scale(fx.speed.eval(scope));
            if (fx.inheritVelocity) vel = vel.add(e.origin.subtract(e.prevOrigin).scale(1 / DT));   // anda junto com quem soltou
            pos = fx.localSpace ? local : e.origin.add(local);
            prev = pos;
            rot = prevRot = fx.spin.eval(scope);
            rotRate = fx.spinRate.eval(scope);
            look(fx);
        }

        Vec3 shapePoint(SnowstormEffect fx) {
            switch (fx.shape) {
                case "sphere" -> {
                    Vec3 d = new Vec3(RANDOM.nextGaussian(), RANDOM.nextGaussian(), RANDOM.nextGaussian());
                    if (d.lengthSqr() < 1e-9) d = new Vec3(0, 1, 0);
                    double rad = fx.radius.eval(scope) * (fx.surfaceOnly ? 1 : Math.cbrt(RANDOM.nextDouble()));
                    return d.normalize().scale(rad);
                }
                case "box" -> {
                    double hx = fx.half[0].eval(scope), hy = fx.half[1].eval(scope), hz = fx.half[2].eval(scope);
                    double x = (RANDOM.nextDouble() * 2 - 1) * hx, y = (RANDOM.nextDouble() * 2 - 1) * hy, z = (RANDOM.nextDouble() * 2 - 1) * hz;
                    if (fx.surfaceOnly) {
                        int axis = RANDOM.nextInt(3); double sgn = RANDOM.nextBoolean() ? 1 : -1;
                        if (axis == 0) x = hx * sgn; else if (axis == 1) y = hy * sgn; else z = hz * sgn;
                    }
                    return new Vec3(x, y, z);
                }
                case "disc" -> {
                    double ang = RANDOM.nextDouble() * Math.PI * 2;
                    double rad = fx.radius.eval(scope) * (fx.surfaceOnly ? 1 : Math.sqrt(RANDOM.nextDouble()));
                    double a1 = Math.cos(ang) * rad, a2 = Math.sin(ang) * rad;
                    return switch (fx.planeNormal) { case "x" -> new Vec3(0, a1, a2); case "z" -> new Vec3(a1, a2, 0); default -> new Vec3(a1, 0, a2); };
                }
                default -> { return Vec3.ZERO; }
            }
        }

        // tamanho, cor e pedaco da textura (calculados uma vez por tick)
        void look(SnowstormEffect fx) {
            fx.particleInit.eval(scope);
            w = (float) fx.size[0].eval(scope);
            h = (float) fx.size[1].eval(scope);
            double bu = fx.uv[0].eval(scope), bv = fx.uv[1].eval(scope), su = fx.uvSize[0].eval(scope), sv = fx.uvSize[1].eval(scope);
            if (fx.flipbook) {
                int max = Math.max(1, (int) fx.maxFrame.eval(scope));
                int frame = fx.stretch ? (int) (age / life * max) : (int) (age * fx.fps.eval(scope));
                frame = fx.loopFrames ? frame % max : Math.min(frame, max - 1);
                bu += fx.stepUV[0].eval(scope) * frame;
                bv += fx.stepUV[1].eval(scope) * frame;
            }
            u0 = (float) (bu / fx.texW); v0 = (float) (bv / fx.texH);
            u1 = (float) ((bu + su) / fx.texW); v1 = (float) ((bv + sv) / fx.texH);
            float[] c;
            if (fx.color != null) c = new float[]{(float) fx.color[0].eval(scope), (float) fx.color[1].eval(scope), (float) fx.color[2].eval(scope), (float) fx.color[3].eval(scope)};
            else if (!fx.gradient.isEmpty()) c = fx.gradientAt(fx.interpolant.eval(scope));
            else c = new float[]{1, 1, 1, 1};
            r = c[0]; g = c[1]; b = c[2]; a = c[3];
        }

        boolean tick(Emitter e, Level level) {
            SnowstormEffect fx = e.fx;
            age += DT;
            scope.set("v.particle_age", age);
            if (age >= life || (fx.expireIf != null && fx.expireIf.eval(scope) != 0)) return false;
            fx.particleUpdate.eval(scope);
            prev = pos;
            prevRot = rot;
            double drag = fx.drag.eval(scope);
            Vec3 acc = new Vec3(fx.accel[0].eval(scope), fx.accel[1].eval(scope), fx.accel[2].eval(scope));
            vel = vel.add(acc.subtract(vel.scale(drag)).scale(DT));
            Vec3 next = pos.add(vel.scale(DT));
            if (fx.collision) {
                Vec3 world = fx.localSpace ? e.origin.add(next) : next;
                BlockPos bp = BlockPos.containing(world);
                BlockState st = level.getBlockState(bp);
                // (07/12) testa a forma de verdade (camada de neve so tem um pedacinho; antes o bloco inteiro contava e
                // as particulas ficavam presas/escondidas). Neve em camada usa o desenho (a de 1 camada nao tem colisao)
                var shape = st.is(net.minecraft.world.level.block.Blocks.SNOW) ? st.getShape(level, bp) : st.getCollisionShape(level, bp);
                double lx = world.x - bp.getX(), ly = world.y - bp.getY(), lz = world.z - bp.getZ();
                boolean inside = false;
                for (var box : shape.toAabbs()) if (box.minX <= lx && lx <= box.maxX && box.minY <= ly && ly <= box.maxY && box.minZ <= lz && lz <= box.maxZ) { inside = true; break; }
                if (inside) {
                    if (fx.expireOnContact) return false;
                    double rest = fx.restitution.eval(scope);
                    vel = new Vec3(vel.x * (1 - fx.collisionDrag.eval(scope) * DT), -vel.y * rest, vel.z * (1 - fx.collisionDrag.eval(scope) * DT));
                    next = pos;
                    rotRate *= 0.6;   // (07/12) no chao para de girar (confete parado)
                }
            }
            pos = next;
            rotRate += (fx.rotAccel.eval(scope) - rotRate * fx.rotDrag.eval(scope)) * DT;
            rot += rotRate * DT;
            look(fx);
            return true;
        }
    }

    // ------------------------------------------------------------------ eventos

    @SubscribeEvent
    public static void onTick(ClientTickEvent.Post e) {
        Minecraft mc = Minecraft.getInstance();
        if (mc.level == null || mc.isPaused()) return;
        for (Iterator<Later> it = LATER.iterator(); it.hasNext(); ) {
            Later l = it.next();
            if (--l.ticks()[0] <= 0) { it.remove(); spawn(l.name(), l.at()); }
        }
        if (EMITTERS.isEmpty()) return;
        for (Iterator<Emitter> it = EMITTERS.iterator(); it.hasNext(); ) {
            Emitter em = it.next();
            em.tick(mc.level);
            if (em.dead()) { total -= em.particles.size(); it.remove(); }
        }
    }

    @SubscribeEvent
    public static void onLogout(ClientPlayerNetworkEvent.LoggingOut e) { EMITTERS.clear(); LATER.clear(); total = 0; }

    @SubscribeEvent
    public static void onRender(RenderLevelStageEvent e) {
        if (e.getStage() != RenderLevelStageEvent.Stage.AFTER_PARTICLES || EMITTERS.isEmpty()) return;
        Minecraft mc = Minecraft.getInstance();
        if (mc.level == null) return;
        float pt = e.getPartialTick().getGameTimeDeltaPartialTick(false);
        Vec3 cam = e.getCamera().getPosition();
        Quaternionf camRot = e.getCamera().rotation();
        Vector3f look = e.getCamera().getLookVector();
        PoseStack ps = e.getPoseStack();
        ps.pushPose();
        ps.translate(-cam.x, -cam.y, -cam.z);
        PoseStack.Pose pose = ps.last();
        MultiBufferSource.BufferSource buf = mc.renderBuffers().bufferSource();
        // um tipo de desenho por textura (trocar no meio fecha o anterior)
        Map<RenderType, List<Emitter>> byType = new HashMap<>();
        for (Emitter em : EMITTERS) {
            if (em.particles.isEmpty()) continue;
            RenderType rt = em.fx.blend ? RenderType.entityTranslucent(em.fx.texture) : RenderType.entityCutoutNoCull(em.fx.texture);
            byType.computeIfAbsent(rt, k -> new ArrayList<>()).add(em);
        }
        for (Map.Entry<RenderType, List<Emitter>> en : byType.entrySet()) {
            VertexConsumer vc = buf.getBuffer(en.getKey());
            for (Emitter em : en.getValue()) {
                Vec3 o = em.prevOrigin.lerp(em.origin, pt);
                for (P p : em.particles) {
                    Vec3 at = p.prev.lerp(p.pos, pt);
                    if (em.fx.localSpace) at = at.add(o);
                    quad(vc, pose, em.fx, p, at, camRot, look, pt, mc.level);
                }
            }
            buf.endBatch(en.getKey());
        }
        ps.popPose();
    }

    private static void quad(VertexConsumer vc, PoseStack.Pose pose, SnowstormEffect fx, P p, Vec3 at, Quaternionf camRot, Vector3f look, float pt, Level level) {
        Vector3f right, up;
        switch (fx.facing) {
            case "rotate_y", "lookat_y" -> {
                up = new Vector3f(0, 1, 0);
                right = new Vector3f(look.z(), 0, -look.x());
                if (right.lengthSquared() < 1e-6) right.set(1, 0, 0);
                right.normalize();
            }
            case "direction_x" -> {   // o desenho deitado: a direita da textura aponta para onde a particula vai
                Vec3 v = p.vel;
                right = v.lengthSqr() > 1e-8 ? new Vector3f((float) v.x, (float) v.y, (float) v.z).normalize() : camRot.transform(new Vector3f(1, 0, 0));
                up = new Vector3f(look).cross(right);
                if (up.lengthSquared() < 1e-6) up.set(0, 1, 0);
                up.normalize();
            }
            case "direction_y", "direction_z", "lookat_direction" -> {
                Vec3 v = p.vel;
                up = v.lengthSqr() > 1e-8 ? new Vector3f((float) v.x, (float) v.y, (float) v.z).normalize() : new Vector3f(0, 1, 0);
                right = new Vector3f(up).cross(look);
                if (right.lengthSquared() < 1e-6) right.set(1, 0, 0);
                right.normalize();
            }
            default -> {
                right = camRot.transform(new Vector3f(1, 0, 0));
                up = camRot.transform(new Vector3f(0, 1, 0));
            }
        }
        float ang = (float) Math.toRadians(p.prevRot + (p.rot - p.prevRot) * pt);
        if (ang != 0) {
            float c = (float) Math.cos(ang), s = (float) Math.sin(ang);
            Vector3f r2 = new Vector3f(right).mul(c).add(new Vector3f(up).mul(s));
            Vector3f u2 = new Vector3f(up).mul(c).sub(new Vector3f(right).mul(s));
            right = r2; up = u2;
        }
        right.mul(p.w);
        up.mul(p.h);
        int light = fx.lit ? LevelRenderer.getLightColor(level, BlockPos.containing(at)) : 0xF000F0;
        int col = ((int) (Math.min(1, Math.max(0, p.a)) * 255) << 24) | ((int) (Math.min(1, Math.max(0, p.r)) * 255) << 16)
                | ((int) (Math.min(1, Math.max(0, p.g)) * 255) << 8) | (int) (Math.min(1, Math.max(0, p.b)) * 255);
        float x = (float) at.x, y = (float) at.y, z = (float) at.z;
        v(vc, pose, x - right.x - up.x, y - right.y - up.y, z - right.z - up.z, p.u0, p.v1, col, light, look);
        v(vc, pose, x + right.x - up.x, y + right.y - up.y, z + right.z - up.z, p.u1, p.v1, col, light, look);
        v(vc, pose, x + right.x + up.x, y + right.y + up.y, z + right.z + up.z, p.u1, p.v0, col, light, look);
        v(vc, pose, x - right.x + up.x, y - right.y + up.y, z - right.z + up.z, p.u0, p.v0, col, light, look);
    }

    private static void v(VertexConsumer vc, PoseStack.Pose pose, float x, float y, float z, float u, float v, int col, int light, Vector3f look) {
        vc.addVertex(pose, x, y, z).setColor(col).setUv(u, v).setOverlay(OverlayTexture.NO_OVERLAY).setLight(light).setNormal(pose, -look.x(), -look.y(), -look.z());
    }
}
