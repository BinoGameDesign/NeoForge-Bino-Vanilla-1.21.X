package com.bino.binoscinema.client.cam;

import com.bino.binoscinema.BinosCinema;
import com.bino.binoscinema.CinemaConfig;
import com.mojang.math.Axis;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.util.Mth;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.phys.Vec3;
import net.neoforged.api.distmarker.Dist;
import net.neoforged.bus.api.EventPriority;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.fml.common.EventBusSubscriber;
import net.neoforged.neoforge.client.event.RenderGuiEvent;
import net.neoforged.neoforge.client.event.ViewportEvent;

// Camera viva (30/11, ideia do Camera Overhaul, codigo proprio), SUTIL - o Movement ja leva a camera com o corpo:
//  - inclina um pouco ao andar de lado e ao virar rapido;
//  - mexe de leve para cima/baixo ao pular e cair, e da um "tranco" ao aterrissar de uma queda;
//  - parado por uns segundos, balanca bem devagar (respirando).
// Elytra (como aviao): a camera inclina nas curvas, a visao abre com a velocidade e linhas de vento passam nas bordas.
@EventBusSubscriber(modid = BinosCinema.MOD_ID, value = Dist.CLIENT)
public final class TiltCam {
    private TiltCam() {}

    private static float roll, pitch, land, idle, flyRoll, fovMul = 1f, wind;
    private static float lastYaw = Float.NaN;
    private static long lastNs;
    private static boolean wasOnGround = true;
    private static double lastVy;

    static void apply(ViewportEvent.ComputeCameraAngles e) {
        Minecraft mc = Minecraft.getInstance();
        Player p = mc.player;
        long now = System.nanoTime();
        float dt = lastNs == 0 ? 0f : Mth.clamp((now - lastNs) / 1e9f, 0f, 0.1f);
        lastNs = now;
        if (p == null || mc.getCameraEntity() != p || mc.isPaused()) return;
        float yaw = p.getViewYRot((float) e.getPartialTick());
        float yawRate = Float.isNaN(lastYaw) || dt <= 0f ? 0f : Mth.wrapDegrees(yaw - lastYaw) / dt;   // graus/s
        lastYaw = yaw;
        boolean first = mc.options.getCameraType().isFirstPerson();
        float kk = 1f - (float) Math.exp(-6f * dt);

        // ---- elytra: inclina nas curvas (primeira e terceira pessoa)
        float flyTarget = 0f;
        if (CinemaConfig.elytraCam() && p.isFallFlying()) flyTarget = Mth.clamp(yawRate * 0.12f, -25f, 25f);
        flyRoll += (flyTarget - flyRoll) * (1f - (float) Math.exp(-4f * dt));

        // ---- camera viva (so primeira pessoa, sem elytra)
        float rollT = 0f, pitchT = 0f;
        if (CinemaConfig.cameraTilt() && first && !p.isFallFlying()) {
            Vec3 v = p.getDeltaMovement();
            double yr = Math.toRadians(yaw);
            double fx = -Math.sin(yr), fz = Math.cos(yr);   // frente
            double rx = -Math.cos(yr), rz = -Math.sin(yr);  // direita
            float strafe = (float) (v.x * rx + v.z * rz), fwd = (float) (v.x * fx + v.z * fz);
            rollT = Mth.clamp(strafe * 7f, -1.6f, 1.6f) + Mth.clamp(yawRate * 0.004f, -1.2f, 1.2f);
            pitchT = Mth.clamp((float) -v.y * 2.2f, -1.4f, 1.6f) + Mth.clamp(fwd * 1.2f, -0.4f, 0.4f);
            // aterrissou de uma queda: tranco para baixo que volta
            if (p.onGround() && !wasOnGround && lastVy < -0.5) land = Math.min(3f, (float) -lastVy * 2f);
            wasOnGround = p.onGround();
            lastVy = v.y;
            // parado: respiracao bem leve
            boolean still = v.horizontalDistanceSqr() < 1e-4 && Math.abs(yawRate) < 2f;
            idle = still ? Math.min(1f, idle + dt / 3f) : Math.max(0f, idle - dt * 2f);
            float tt = (System.nanoTime() / 1e9f) % 1000f;
            rollT += Mth.sin(tt * 0.7f) * 0.35f * CamPose.smooth(idle);
            pitchT += Mth.sin(tt * 0.5f + 1f) * 0.25f * CamPose.smooth(idle);
        }
        land *= (float) Math.exp(-7f * dt);
        roll += (rollT - roll) * kk;
        pitch += (pitchT - pitch) * kk;
        e.setRoll(e.getRoll() + roll + flyRoll);
        e.setPitch(e.getPitch() + pitch + land);
    }

    static void fov(ViewportEvent.ComputeFov e) {
        Minecraft mc = Minecraft.getInstance();
        Player p = mc.player;
        float target = 1f, w = 0f;
        if (p != null && CinemaConfig.elytraCam() && p.isFallFlying()) {
            float speed = (float) p.getDeltaMovement().length();   // blocos por tick
            target = 1f + Mth.clamp((speed - 0.6f) * 0.18f, 0f, 0.22f);
            w = Mth.clamp((speed - 1.0f) / 1.2f, 0f, 1f);
        }
        fovMul += (target - fovMul) * 0.08f;
        wind += (w - wind) * 0.08f;
        if (Math.abs(fovMul - 1f) > 0.001f) e.setFOV(e.getFOV() * fovMul);
    }

    // linhas de vento (embaixo do visor)
    @SubscribeEvent(priority = EventPriority.LOW)
    public static void onGui(RenderGuiEvent.Pre e) {
        if (wind < 0.02f || e.isCanceled()) return;
        GuiGraphics g = e.getGuiGraphics();
        int w = g.guiWidth(), h = g.guiHeight();
        float half = (float) Math.sqrt(w * w + h * h) / 2f;
        float tt = (System.nanoTime() / 1e9f) % 1000f;
        for (int i = 0; i < 28; i++) {
            float seed = i * 12.9898f;
            float ang = (float) (fract(Math.sin(seed) * 43758.5453) * Math.PI * 2);
            float ph = (float) fract(Math.sin(seed * 1.7f) * 23421.631);
            float sp = 0.9f + ph * 0.8f;
            float pr = (float) fract(tt * sp * (0.8f + wind) + ph);
            float r = (0.38f + pr * 0.7f) * half;
            float len = (8f + 40f * pr) * wind;
            int a = (int) (Mth.sin(pr * Mth.PI) * 0.33f * wind * 255);
            if (a < 3) continue;
            g.pose().pushPose();
            g.pose().translate(w / 2f + Mth.cos(ang) * r, h / 2f + Mth.sin(ang) * r, 0f);
            g.pose().mulPose(Axis.ZP.rotation(ang));
            g.fill(0, 0, Math.max(1, Math.round(len)), 1, (a << 24) | 0xFFFFFF);
            g.pose().popPose();
        }
    }

    private static double fract(double v) { return v - Math.floor(v); }
}
