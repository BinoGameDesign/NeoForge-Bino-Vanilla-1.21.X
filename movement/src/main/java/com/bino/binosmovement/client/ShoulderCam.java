package com.bino.binosmovement.client;

import com.bino.binosmovement.BinosMovement;
import net.minecraft.Util;
import net.minecraft.client.Camera;
import net.minecraft.client.CameraType;
import net.minecraft.client.DeltaTracker;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.util.Mth;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.level.BlockGetter;
import net.minecraft.world.level.ClipContext;
import net.minecraft.world.phys.HitResult;
import net.minecraft.world.phys.Vec3;
import net.neoforged.api.distmarker.Dist;
import net.neoforged.bus.api.EventPriority;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.fml.common.EventBusSubscriber;
import net.neoforged.neoforge.client.event.ClientTickEvent;
import net.neoforged.neoforge.client.event.RegisterKeyMappingsEvent;
import net.neoforged.neoforge.client.settings.KeyConflictContext;
import com.mojang.blaze3d.platform.InputConstants;
import net.minecraft.client.KeyMapping;
import net.minecraft.world.entity.LivingEntity;
import org.lwjgl.glfw.GLFW;
import net.neoforged.neoforge.client.event.RegisterGuiLayersEvent;
import net.neoforged.neoforge.client.event.ViewportEvent;
import org.joml.Quaternionf;
import org.joml.Vector3f;

// Camera SOBRE O OMBRO (terceira opcao do F5, a ideia do mod Shoulder Surfing; codigo proprio):
//  F5: primeira pessoa -> ombro -> terceira de costas -> terceira de frente -> primeira pessoa.
// No ombro a camera fica perto, atras e a direita do jogador, e nao atravessa paredes (encosta antes).
// A mira (que o jogo so desenha em primeira pessoa) aparece onde o jogador esta realmente mirando: o ponto que os
// olhos dele acertam, projetado na tela (a camera fica deslocada, entao o meio da tela nao e' o alvo).
// (30/11) Terceira pessoa melhor:
//  - tecla "Trocar ombro" (O) passa a camera para o outro ombro, deslizando;
//  - F5 suave: a camera desliza da cabeca para tras ao entrar e volta deslizando para a cabeca ao sair;
//  - parede suave: encostando numa parede a camera se aproxima na hora (nunca entra no bloco), mas volta devagar;
//  - montado (cavalo, barco...): a camera segue com um pouco de atraso.
@EventBusSubscriber(modid = BinosMovement.MOD_ID, value = Dist.CLIENT)
public final class ShoulderCam {
    private ShoulderCam() {}

    // ====== VALORES QUE VOCE PODE AJUSTAR ======
    public static final double DISTANCE = 2.6;   // atras do jogador (blocos)
    public static final double SIDE = 0.75;      // para a direita (negativo = ombro esquerdo)
    public static final double UP = 0.15;        // acima dos olhos

    public static final KeyMapping SWAP = new KeyMapping("key.binosmovement.swap_shoulder", KeyConflictContext.IN_GAME,
            InputConstants.Type.KEYSYM, GLFW.GLFW_KEY_O, "key.categories.misc");

    private static boolean shoulder, exiting;
    private static float sideSign = 1f, sideNow = 1f;     // ombro direito (1) ou esquerdo (-1)
    private static float zoom;                           // F5 suave: 0 = na cabeca, 1 = distancia toda
    private static double backNow = -1;                 // distancia atual (parede suave)
    private static Vec3 lagEye;                          // montado: o ponto que a camera segue, com atraso
    private static float blend;   // 0 = camera normal, 1 = no ombro (passa suave)
    private static long lastMs;
    private static double fov = 70;

    public static boolean active() {
        return shoulder && Minecraft.getInstance().options.getCameraType() == CameraType.THIRD_PERSON_BACK;
    }

    // o F5 passa pelo ombro (pega o clique antes do jogo)
    @SubscribeEvent
    public static void onTick(ClientTickEvent.Pre e) {
        Minecraft mc = Minecraft.getInstance();
        if (mc.player == null || mc.screen != null) return;
        while (SWAP.consumeClick()) sideSign = -sideSign;
        // saindo da terceira pessoa: so troca para a primeira quando a camera chegou na cabeca
        if (exiting) {
            while (mc.options.keyTogglePerspective.consumeClick()) { }
            if (zoom < 0.12f || mc.options.getCameraType().isFirstPerson()) {
                exiting = false;
                if (!mc.options.getCameraType().isFirstPerson()) {
                    mc.options.setCameraType(CameraType.FIRST_PERSON);
                    mc.gameRenderer.checkEntityPostEffect(mc.getCameraEntity());
                    mc.levelRenderer.needsUpdate();
                }
            }
            return;
        }
        while (mc.options.keyTogglePerspective.consumeClick()) {
            CameraType before = mc.options.getCameraType();
            CameraType next;
            if (before == CameraType.FIRST_PERSON) { next = CameraType.THIRD_PERSON_BACK; shoulder = true; }
            else if (before == CameraType.THIRD_PERSON_BACK && shoulder) { next = CameraType.THIRD_PERSON_BACK; shoulder = false; }
            else if (before == CameraType.THIRD_PERSON_BACK) next = CameraType.THIRD_PERSON_FRONT;
            else { exiting = true; return; }   // de frente -> primeira pessoa: volta deslizando (acima)
            if (before == CameraType.THIRD_PERSON_BACK && next == CameraType.THIRD_PERSON_FRONT) zoom = Math.min(zoom, 0.35f);
            mc.options.setCameraType(next);
            if (before.isFirstPerson() != next.isFirstPerson())
                mc.gameRenderer.checkEntityPostEffect(next.isFirstPerson() ? mc.getCameraEntity() : null);
            mc.levelRenderer.needsUpdate();
        }
    }

    @SubscribeEvent
    public static void registerKeys(RegisterKeyMappingsEvent e) { e.register(SWAP); }

    // chamado no fim do Camera.setup (CameraBodyMixin) em terceira pessoa: nova posicao da camera
    public static Vec3 position(Camera cam, BlockGetter level, Entity e, float pt) {
        long now = Util.getMillis();
        float dt = lastMs == 0 ? 0f : Mth.clamp((now - lastMs) / 1000f, 0f, 0.1f);
        lastMs = now;
        Minecraft mc = Minecraft.getInstance();
        CameraType type = mc.options.getCameraType();
        if (type.isFirstPerson()) { blend = 0f; zoom = 0f; backNow = -1; lagEye = null; return null; }
        // ombro (desliza), lado do ombro (desliza), F5 (desliza)
        float target = active() ? 1f : 0f;
        blend += (target - blend) * Math.min(1f, dt * 9f);
        sideNow += (sideSign - sideNow) * Math.min(1f, dt * 7f);
        float zt = exiting ? 0f : 1f;
        zoom += (zt - zoom) * Math.min(1f, dt * (exiting ? 11f : 7f));
        if (!exiting && zoom > 0.995f) zoom = 1f;

        // o ponto que a camera segue: os olhos (montado: com um pouco de atraso)
        Vec3 eye = e.getEyePosition(pt);
        if (e.isPassenger() && lagEye != null && lagEye.distanceToSqr(eye) < 64) {
            lagEye = lagEye.lerp(eye, 1f - (float) Math.exp(-9f * dt));
            eye = lagEye;
        } else lagEye = eye;

        Vector3f f = cam.getLookVector(), l = cam.getLeftVector();
        Vec3 fwd = new Vec3(f.x, f.y, f.z), right = new Vec3(-l.x, -l.y, -l.z);
        float sb = type == CameraType.THIRD_PERSON_BACK ? smooth(blend) : 0f;
        // primeiro de lado (ate o ombro), depois para tras: cada trecho para antes de uma parede
        Vec3 from = eye;
        Vec3 side = right.scale(SIDE * sideNow * sb).add(0, UP * sb, 0);
        double sideLen = side.length();
        if (sideLen > 1e-3) {
            Vec3 sideDir = side.scale(1 / sideLen);
            from = eye.add(sideDir.scale(free(level, e, eye, sideDir, sideLen)));
        }
        float scale = e instanceof LivingEntity le ? le.getScale() : 1f;
        // (01/12) nunca mais perto que meio bloco: dentro da cabeca aparecia um quadro bugado no comeco/fim do F5
        double want = Math.max(0.55, Mth.lerp(sb, 4.0 * scale, DISTANCE) * smooth(zoom));
        Vec3 back = fwd.scale(-1);
        double room = free(level, e, from, back, want);
        // parede suave: aproxima na hora, afasta devagar
        if (backNow < 0 || room < backNow) backNow = room;
        else backNow += (room - backNow) * (1f - (float) Math.exp(-4f * dt));
        return from.add(back.scale(backNow));
    }

    // quanto da para andar de "from" na direcao "dir" ate encostar num bloco (8 raios em volta, como o jogo faz)
    private static double free(BlockGetter level, Entity e, Vec3 from, Vec3 dir, double len) {
        double best = len;
        for (int i = 0; i < 8; i++) {
            double ox = ((i & 1) * 2 - 1) * 0.1, oy = ((i >> 1 & 1) * 2 - 1) * 0.1, oz = ((i >> 2 & 1) * 2 - 1) * 0.1;
            Vec3 a = from.add(ox, oy, oz), b = a.add(dir.scale(len));
            HitResult hit = level.clip(new ClipContext(a, b, ClipContext.Block.VISUAL, ClipContext.Fluid.NONE, e));
            if (hit.getType() != HitResult.Type.MISS) best = Math.min(best, hit.getLocation().distanceTo(a));
        }
        return Math.max(0, best - 0.12);
    }

    private static float smooth(float a) { a = Mth.clamp(a, 0f, 1f); return a * a * (3 - 2 * a); }

    // ---------------------------------------------------------------- mira
    @SubscribeEvent(priority = EventPriority.LOWEST)
    public static void onFov(ViewportEvent.ComputeFov e) {
        if (e.usedConfiguredFov()) fov = e.getFOV();
    }

    @SubscribeEvent
    public static void registerLayer(RegisterGuiLayersEvent e) {
        e.registerAboveAll(ResourceLocation.fromNamespaceAndPath(BinosMovement.MOD_ID, "shoulder_crosshair"), ShoulderCam::renderCrosshair);
    }

    private static double crossX = Double.NaN, crossY = Double.NaN;
    private static long crossMs;

    private static void renderCrosshair(GuiGraphics g, DeltaTracker dt) {
        Minecraft mc = Minecraft.getInstance();
        if (!active() || blend < 0.5f || mc.options.hideGui || mc.player == null || mc.screen != null) return;
        Entity ent = mc.getCameraEntity();
        if (ent == null) return;
        float pt = dt.getGameTimeDeltaPartialTick(true);
        Vec3 eye = ent.getEyePosition(pt), look = ent.getViewVector(pt);
        // o ponto mirado: o que o jogo acertaria, ou a primeira parede ate 64 blocos
        Vec3 aim;
        HitResult hr = mc.hitResult;
        if (hr != null && hr.getType() != HitResult.Type.MISS) aim = hr.getLocation();
        else {
            HitResult far = ent.level().clip(new ClipContext(eye, eye.add(look.scale(64)), ClipContext.Block.OUTLINE, ClipContext.Fluid.NONE, ent));
            aim = far.getType() != HitResult.Type.MISS ? far.getLocation() : eye.add(look.scale(64));
        }
        Camera cam = mc.gameRenderer.getMainCamera();
        Vec3 c = cam.getPosition();
        Vector3f v = new Vector3f((float) (aim.x - c.x), (float) (aim.y - c.y), (float) (aim.z - c.z));
        new Quaternionf(cam.rotation()).conjugate().transform(v);   // para o espaco da camera (frente = -Z)
        if (v.z > -0.05f) return;
        int w = g.guiWidth(), h = g.guiHeight();
        double focal = (h / 2.0) / Math.tan(Math.toRadians(fov) / 2);
        double tx = w / 2.0 + v.x / -v.z * focal, ty = h / 2.0 - v.y / -v.z * focal;
        // a mira desliza ate o ponto (sem pular quando passa de um bloco longe para um mob perto)
        long now = Util.getMillis();
        double k = crossMs == 0 || Double.isNaN(crossX) ? 1 : 1 - Math.exp(-Math.min(0.1, (now - crossMs) / 1000.0) * 16);
        crossMs = now;
        crossX += (tx - crossX) * k; crossY += (ty - crossY) * k;
        if (Double.isNaN(crossX) || Math.abs(crossX - tx) > w) { crossX = tx; crossY = ty; }
        int x = (int) Math.round(crossX), y = (int) Math.round(crossY);
        MovementHooks.crosshair.draw(g, x, y);   // a mira (o Combat troca pela mira nova, com os avisos de golpe)
    }
}
