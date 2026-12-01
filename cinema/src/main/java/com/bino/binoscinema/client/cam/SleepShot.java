package com.bino.binoscinema.client.cam;

import net.minecraft.client.Minecraft;
import net.minecraft.core.BlockPos;
import net.minecraft.util.Mth;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.level.levelgen.Heightmap;
import net.minecraft.world.phys.Vec3;

// Dormir (30/11, refeito 01/12 a pedido do Bino): deitou, a tela escurece e a camera aparece LA FORA, acima do
// telhado da casa, olhando o ceu a leste. Quando a noite passa (o jogo pula a hora de uma vez), o Cinema+ faz o
// "tempo passando" so na imagem: a noite passa rapido (~3,5 s) e o ceu clareando e o sol nascendo
// ocupam a maior parte (~7,5 s), depois um pouco contemplando o sol. Depois escurece, mostra o personagem,
// a camera entra na cabeca e ele acorda piscando.
final class SleepShot extends Shot {
    private static final float FADE = 0.6f, LAPSE = 11f, HOLD = 2.5f;
    private final float baseYaw;
    private boolean lapsing;
    private float lapseAt, leaveAt = -1f;
    private long from, to;
    private Vec3 sky;
    private final CamPose a = new CamPose(), b = new CamPose();

    SleepShot(Player p) { baseYaw = p.getYRot(); }

    @Override public int priority() { return 60; }
    @Override public float introTime() { return 0f; }
    @Override public float outroTime() { return 0f; }
    @Override public boolean skippable() { return lapsing; }
    @Override public void onEnd() { TimeLapse.clear(); }

    void startLapse(long from, long to) {
        if (lapsing) return;
        lapsing = true;
        lapseAt = t;
        this.from = from;
        this.to = to;
    }

    @Override
    public boolean frame(Minecraft mc, float pt, CamPose o) {
        Player p = mc.player;
        Vec3 eye = p.getEyePosition(pt);
        if (sky == null) {   // acima do telhado (ou de onde estiver), um pouco para o lado
            BlockPos at = p.blockPosition();
            int top = mc.level.getHeight(Heightmap.Types.MOTION_BLOCKING, at.getX(), at.getZ());
            sky = new Vec3(eye.x, Math.max(top, eye.y) + 4.0, eye.z);
        }
        // 1) a tela escurece (ainda na cabeca)
        if (t < FADE) {
            o.override = false;
            o.black = CamPose.ramp(t, 0f, FADE);
            return true;
        }
        // levantou sem a noite passar: escurece e volta
        if (!lapsing && !p.isSleeping()) {
            if (leaveAt < 0) leaveAt = t;
            skyPose(o, t);
            o.black = CamPose.ramp(t, leaveAt, leaveAt + 0.4f);
            return t < leaveAt + 0.4f;
        }
        // 2) la fora, olhando o ceu
        if (!lapsing) {
            skyPose(o, t);
            o.black = 1f - CamPose.ramp(t, FADE, FADE + 0.6f);
            return true;
        }
        float tl = t - lapseAt;
        // 3) o tempo passando (01/12: antes a noite inteira ia no mesmo ritmo e o amanhecer era meio segundo no fim -
        //    parecia um corte). Agora: a noite passa rapido (~3,5 s, estrelas e lua girando, olhando para cima) e a maior
        //    parte do tempo e' o ceu clareando e o sol nascendo devagar, olhando o horizonte. Termina na hora de verdade.
        if (tl < LAPSE) {
            long realNow = to + Math.max(0, (long) ((tl) * 20f));   // onde a hora de verdade estara (20 ticks/s)
            long dawn = Math.max(from, to - 1800);                   // comeco do clarear
            long fake;
            float night = 0.32f;
            if (tl < LAPSE * night) fake = from + (long) ((dawn - from) * CamPose.smooth(tl / (LAPSE * night)) );
            else {
                float k = (tl - LAPSE * night) / (LAPSE * (1f - night));
                fake = dawn + (long) ((realNow - dawn) * (1f - (1f - k) * (1f - k)));   // desacelera chegando no sol
            }
            TimeLapse.set(fake, to);
            skyPose(o, t);
            o.pitch = Mth.lerp(CamPose.smooth(CamPose.ramp(tl, 0f, LAPSE * 0.45f)), -35f, -5f);
            o.black = 0f;
            return true;
        }
        // 3b) contemplando o nascer do sol (o tempo volta ao normal), a camera chega devagar mais perto do horizonte
        TimeLapse.clear();
        if (tl < LAPSE + HOLD) {
            skyPose(o, t);
            o.pitch = Mth.lerp(CamPose.smooth((tl - LAPSE) / HOLD), -5f, -3f);
            o.fov = Mth.lerp(CamPose.smooth((tl - LAPSE) / HOLD), 1f, 0.9f);
            return true;
        }
        tl -= HOLD;
        // 4) escurece e mostra o personagem (de frente, um pouco de cima)
        float tc = tl - LAPSE;
        if (tc < 0.5f) {
            skyPose(o, t);
            o.pitch = -3f;
            o.fov = 0.9f;
            o.black = CamPose.ramp(tc, 0f, 0.5f);
            return true;
        }
        float hy = p.getViewYRot(pt) * Mth.DEG_TO_RAD;
        Vec3 fwd = new Vec3(-Mth.sin(hy), 0, Mth.cos(hy));
        Vec3 shot = clip(mc, p, eye, eye.add(fwd.scale(2.4)).add(0, 0.6, 0));
        a.reset().pos(shot).lookAt(eye.add(0, -0.3, 0));
        a.letterbox = 1f;
        a.focus = (float) shot.distanceTo(eye);
        if (tc < 1.4f) {
            o.set(a);
            o.black = 1f - CamPose.ramp(tc, 0.5f, 0.9f);
            return true;
        }
        // 5) a camera entra na cabeca
        if (tc < 2.6f) {
            b.reset().pos(eye);
            b.yaw = p.getViewYRot(pt); b.pitch = p.getViewXRot(pt);
            b.lids = 0f;
            o.lerp(a, b, CamPose.inOut(CamPose.ramp(tc, 1.4f, 2.6f)));
            o.lids = 1f - CamPose.ramp(tc, 2.2f, 2.6f);
            return true;
        }
        // 6) acorda
        float tw = tc - 2.6f + 0.25f;
        o.override = false;
        o.lids = ArrivalShot.wakeLids(tw);
        o.blur = 0.6f * (1f - CamPose.ramp(tw, 0.2f, 1.6f));
        if (o.blur > 0.35f) o.focus = 0.25f;
        o.hideHud = tw < 1.4f;
        return tw < 1.8f;
    }

    private void skyPose(CamPose o, float tt) {
        o.pos(sky);
        o.yaw = -90f + Mth.sin(tt * 0.08f) * 8f;   // leste (onde o sol nasce), mexendo bem devagar
        o.pitch = -22f;
        o.letterbox = 1f;
        o.focus = 120f;
    }
}
