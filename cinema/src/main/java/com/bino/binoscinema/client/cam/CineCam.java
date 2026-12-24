package com.bino.binoscinema.client.cam;

import com.bino.binoscinema.BinosCinema;
import com.bino.binoscinema.CinemaApi;
import com.mojang.blaze3d.systems.RenderSystem;
import net.minecraft.client.Camera;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.network.chat.Component;
import net.minecraft.util.Mth;
import net.neoforged.api.distmarker.Dist;
import net.neoforged.bus.api.EventPriority;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.fml.common.EventBusSubscriber;
import net.neoforged.neoforge.client.event.InputEvent;
import net.neoforged.neoforge.client.event.RenderGuiEvent;
import net.neoforged.neoforge.client.event.ViewportEvent;
import org.lwjgl.glfw.GLFW;

// Diretor das cameras de cinema do Cinema+ (30/11). Roda UMA cena por vez (Shot); a de prioridade maior pode
// interromper a outra. Entrada: sai suave de onde a camera estava; saida: volta suave para a camera do jogo.
// Enquanto a cena roda: a camera se solta do jogador (o corpo aparece), a mao some, o visor some (barras de cinema,
// palpebras, titulo e tela preta sao desenhados aqui).
// A posicao e aplicada no fim do Camera.setup (CinemaCameraMixin) e os angulos no evento dos angulos (por ultimo).
@EventBusSubscriber(modid = BinosCinema.MOD_ID, value = Dist.CLIENT)
public final class CineCam {
    private CineCam() {}

    private static Shot shot;
    private static float shotT;
    private static boolean startFromEye;
    private static final CamPose start = new CamPose(), cur = new CamPose(), tmp = new CamPose(), eye = new CamPose();
    private static final CamPose returnFrom = new CamPose();
    private static boolean returning, live;
    private static float returnT, returnDur;
    private static long lastNs;

    public static Shot current() { return shot; }
    public static boolean busy() { return shot != null; }
    /** a camera de cinema esta no comando neste quadro */
    public static boolean live() { return live; }

    /** outro mod esta com a camera (cenas do Christmas+). Morto nao conta: a cena da morte continua */
    static boolean yields() {
        var p = Minecraft.getInstance().player;
        return p != null && p.isAlive() && CinemaApi.sceneElsewhereFn.getAsBoolean();
    }

    /** comeca uma cena; false se uma mais importante (ou de outro mod) esta rodando */
    public static boolean start(Shot s) {
        if (yields()) return false;
        if (shot != null && s.priority() < shot.priority()) return false;
        if (shot != null) shot.onEnd();
        if (live) { start.set(cur); startFromEye = false; } else startFromEye = true;
        shot = s;
        shotT = 0f;
        returning = false;
        return true;
    }

    /** termina a cena agora (volta suave em 'outro' segundos; 0 = corte seco) */
    public static void stop(float outro) {
        if (shot == null) return;
        shot.onEnd();
        shot = null;
        returnFrom.set(cur);
        returnDur = outro;
        returnT = 0f;
        returning = outro > 0.01f && live;
        if (!returning) live = false;
    }

    /** chamado no fim do Camera.setup: a camera de cinema deste quadro, ou null (camera normal) */
    public static CamPose apply(Camera cam, float pt) {
        Minecraft mc = Minecraft.getInstance();
        long now = System.nanoTime();
        float dt = lastNs == 0 ? 0f : Mth.clamp((now - lastNs) / 1e9f, 0f, 0.1f);
        lastNs = now;
        if (mc.isPaused()) dt = 0f;
        if (mc.level == null || mc.player == null) { shot = null; returning = false; live = false; return null; }
        if (yields()) {
            if (shot instanceof RiseShot r) r.fire();   // o teleporte pedido no mapa acontece mesmo sem a subida
            stop(0f);
            returning = false; live = false;
            return null;
        }
        eye.reset();
        eye.pos(cam.getPosition());
        eye.yaw = cam.getYRot(); eye.pitch = cam.getXRot();
        eye.hideHud = false; eye.override = true;
        if (shot != null) {
            shotT += dt;
            shot.t = shotT;
            tmp.reset();
            boolean alive;
            try { alive = shot.frame(mc, pt, tmp); }
            catch (Throwable t) { BinosCinema.LOGGER.error("Cena de camera falhou", t); alive = false; }
            if (!tmp.override) { tmp.x = eye.x; tmp.y = eye.y; tmp.z = eye.z; tmp.yaw = eye.yaw; tmp.pitch = eye.pitch; tmp.roll = 0f; }
            if (startFromEye) { start.set(eye); startFromEye = false; }
            float in = shot.introTime();
            float k = in > 0.01f ? CamPose.inOut(shotT / in) : 1f;
            if (k >= 1f) cur.set(tmp); else cur.lerp(start, tmp, k);
            if (!tmp.override && k >= 1f) cur.override = false;
            live = true;
            if (!alive || shot.ending) stop(shot.outroTime());
            return cur;
        }
        if (returning) {
            returnT += dt;
            float k = CamPose.inOut(returnT / Math.max(0.01f, returnDur));
            cur.lerp(returnFrom, eye, k);
            if (k >= 1f) { returning = false; live = false; return null; }
            live = true;
            return cur;
        }
        live = false;
        return null;
    }

    // ---- o que outros efeitos leem
    public static boolean hideHand() { return live && cur.override; }
    public static float focus() { return live ? cur.focus : -1f; }
    public static float blur() { return live ? cur.blur : 0f; }
    public static float desat() { return live ? cur.desat : 0f; }

    // ---------------------------------------------------------------- angulos (por ultimo: depois do Movement)
    @SubscribeEvent(priority = EventPriority.LOWEST)
    public static void onAngles(ViewportEvent.ComputeCameraAngles e) {
        if (live && cur.override) {
            e.setYaw(cur.yaw);
            e.setPitch(cur.pitch);
            e.setRoll(cur.roll);
            return;
        }
        TiltCam.apply(e);
    }

    @SubscribeEvent(priority = EventPriority.LOWEST)
    public static void onFov(ViewportEvent.ComputeFov e) {
        if (!e.usedConfiguredFov()) return;
        if (live && cur.override) e.setFOV(e.getFOV() * cur.fov);
        else TiltCam.fov(e);
    }

    // ---------------------------------------------------------------- teclas: pular a cena / sair do AFK
    @SubscribeEvent
    public static void onKey(InputEvent.Key e) {
        if (e.getAction() != GLFW.GLFW_PRESS) return;
        Detect.input();
        input();
    }

    @SubscribeEvent
    public static void onMouse(InputEvent.MouseButton.Pre e) {
        if (e.getAction() != GLFW.GLFW_PRESS) return;
        Detect.input();
        input();
    }

    /** o mouse mexeu */
    static void mouseMoved() {
        // (01/12) mexer o mouse nao interrompe nenhuma cena (nem o AFK): so apertar teclas/botoes
    }

    static void input() {
        if (shot == null) return;
        if (shot.endsOnInput()) stop(0f);
        else if (shot.skippable() && shotT > 0.6f) stop(0.4f);
    }

    // ---------------------------------------------------------------- por cima da tela
    @SubscribeEvent(priority = EventPriority.HIGHEST)
    public static void onGui(RenderGuiEvent.Pre e) {
        if (!live) return;
        GuiGraphics g = e.getGuiGraphics();
        int w = g.guiWidth(), h = g.guiHeight();
        RenderSystem.enableBlend();
        // palpebras (acordando/piscando): duas faixas retas fechando de cima e de baixo, com a borda macia
        if (cur.lids < 0.999f) {
            float o = Mth.clamp(cur.lids, 0f, 1f);
            int top = Math.round(h / 2f * (1f - o)), bot = h - top;
            if (top > 0) { g.fill(0, 0, w, top, 0xFF050303); g.fill(0, bot, w, h, 0xFF050303); }
            int soft = Math.max(2, h / 40);
            for (int k = 0; k < soft; k++) {
                int a = (int) (230f * (1f - (k + 1f) / (soft + 1f))) << 24;
                g.fill(0, top + k, w, top + k + 1, a | 0x050303);
                g.fill(0, bot - k - 1, w, bot - k, a | 0x050303);
            }
        }
        // barras de cinema
        int bar = Math.round(h * 0.11f * Mth.clamp(cur.letterbox, 0f, 1f));
        if (bar > 0) { g.fill(0, 0, w, bar, 0xFF000000); g.fill(0, h - bar, w, h, 0xFF000000); }
        // titulo (ex.: nome da regiao no mirante)
        if (cur.title != null && cur.titleAlpha > 0.02f) {
            int a = Mth.clamp((int) (cur.titleAlpha * 255), 4, 255) << 24;
            var font = Minecraft.getInstance().font;
            Component c = Component.literal(cur.title);
            g.pose().pushPose();
            float s = 2f;
            g.pose().translate(w / 2f - font.width(c) * s / 2f, h - Math.max(bar, 30) / 2f - 4f * s - 6f, 0f);
            g.pose().scale(s, s, 1f);
            g.drawString(font, c, 0, 0, a | 0xFFFFFF, true);
            g.pose().popPose();
        }
        if (cur.black > 0.003f) g.fill(0, 0, w, h, Mth.clamp((int) (cur.black * 255), 0, 255) << 24);
        if (cur.hideHud) e.setCanceled(true);
    }
}
