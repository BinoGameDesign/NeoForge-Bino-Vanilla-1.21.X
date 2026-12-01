package com.bino.binoscinema.client.cam;

import net.minecraft.client.Minecraft;
import net.minecraft.util.Mth;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.phys.Vec3;

// Dormir (30/11): deitado, a camera sai da cabeca e fica por cima da cama girando devagar. Quando a noite passa (o
// jogo pula a hora de uma vez), o Cinema+ faz o "tempo passando" so na imagem: a camera sobe olhando o horizonte e o
// ceu acelera ate o amanhecer (~8 s); depois volta para a cabeca e o personagem acorda piscando.
final class SleepShot extends Shot {
    private static final float LAPSE = 8f, DIVE = 1.4f;
    private final float baseYaw;
    private boolean lapsing;
    private float lapseAt;
    private long from, to;
    private final CamPose a = new CamPose(), b = new CamPose(), e = new CamPose();

    SleepShot(Player p) { baseYaw = p.getYRot(); }

    @Override public int priority() { return 60; }
    @Override public float introTime() { return 1.6f; }
    @Override public float outroTime() { return lapsing ? 0.3f : 0.9f; }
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
        if (!lapsing && !p.isSleeping()) return false;   // levantou sem a noite passar
        Vec3 c = p.getPosition(pt).add(0, 0.3, 0);
        // A: por cima da cama, girando devagar
        float ang = (baseYaw + 140f + t * 3f) * Mth.DEG_TO_RAD;
        Vec3 pa = clip(mc, p, c, c.add(Mth.sin(ang) * 2.8f, 2.4f, -Mth.cos(ang) * 2.8f));
        a.reset().pos(pa).lookAt(c);
        a.letterbox = 1f;
        a.focus = (float) pa.distanceTo(c);
        if (!lapsing) { o.set(a); return true; }
        float tl = t - lapseAt;
        // B: sobe olhando o nascer do sol (leste) enquanto o ceu acelera
        float lk = CamPose.inOut(tl / LAPSE);
        TimeLapse.set(from + (long) ((to - from) * lk));
        Vec3 pb = clip(mc, p, c, c.add(Mth.sin(ang) * 6f, 7f + tl * 0.15f, -Mth.cos(ang) * 6f));
        b.reset().pos(pb);
        b.yaw = -90f + Mth.sin(tl * 0.2f) * 6f;
        b.pitch = -6f;
        b.letterbox = 1f;
        b.focus = 80f;
        if (tl < LAPSE) {
            o.lerp(a, b, CamPose.inOut(CamPose.ramp(tl, 0f, 2.5f)));
            return true;
        }
        TimeLapse.clear();
        // C: volta para a cabeca
        float td = tl - LAPSE;
        if (td < DIVE) {
            e.reset().pos(p.getEyePosition(pt));
            e.yaw = p.getViewYRot(pt); e.pitch = p.getViewXRot(pt);
            e.lids = 0f;
            o.lerp(b, e, CamPose.inOut(td / DIVE));
            o.lids = 1f - CamPose.ramp(td, DIVE - 0.4f, DIVE);
            return true;
        }
        // D: acorda
        float tw = td - DIVE + 0.25f;
        o.override = false;
        o.lids = ArrivalShot.wakeLids(tw);
        o.blur = 0.6f * (1f - CamPose.ramp(tw, 0.2f, 1.6f));
        if (o.blur > 0.35f) o.focus = 0.25f;   // olho ainda sem foco (depois acomoda sozinho)
        o.hideHud = tw < 1.4f;
        return tw < 1.8f;
    }
}
