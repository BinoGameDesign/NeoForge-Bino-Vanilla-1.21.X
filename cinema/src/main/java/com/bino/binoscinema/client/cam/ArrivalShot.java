package com.bino.binoscinema.client.cam;

import net.minecraft.client.Minecraft;
import net.minecraft.util.Mth;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.phys.Vec3;

// Chegada (30/11): a camera desce do ceu ate a cabeca do jogador, como a troca de personagem do GTA.
// Usada depois de um teleporte longo e ao renascer (wake = depois de descer, o personagem acorda: palpebras abrem,
// pisca e o foco volta). Debaixo de um teto, desce so do teto (nao atravessa blocos).
final class ArrivalShot extends Shot {
    private final boolean wake;
    private float height = -1f, dur;

    ArrivalShot(boolean wake) { this.wake = wake; }

    @Override public int priority() { return 90; }
    @Override public float introTime() { return 0f; }
    @Override public float outroTime() { return 0.35f; }
    @Override public boolean skippable() { return true; }

    @Override
    public boolean frame(Minecraft mc, float pt, CamPose o) {
        Player p = mc.player;
        Vec3 eye = p.getEyePosition(pt);
        float pyaw = p.getViewYRot(pt), ppitch = p.getViewXRot(pt);
        if (height < 0f) {   // quanto da para subir (ate 95 blocos, parando no teto)
            Vec3 top = clip(mc, p, eye, eye.add(0, 95, 0));
            height = (float) (top.y - eye.y);
            dur = height < 10f ? 1.4f : wake ? 3.4f : 2.8f;
        }
        if (t < dur) {
            float k = CamPose.inOut(t / dur);
            o.pos(eye.add(0, height * (1f - k), 0));
            o.yaw = pyaw + 70f * (1f - k);
            o.pitch = Mth.lerp(CamPose.smooth(CamPose.ramp(t, dur * 0.55f, dur)), 88f, ppitch);
            o.letterbox = 1f - CamPose.ramp(t, dur - 0.6f, dur);
            o.black = 1f - CamPose.ramp(t, 0f, 0.5f);
            o.focus = (float) (height * (1f - k) + 0.5f);
            return true;
        }
        if (!wake) return false;
        // acordando (primeira pessoa normal, so palpebras e desfoque por cima)
        float tw = t - dur;
        o.override = false;
        o.lids = wakeLids(tw);
        o.blur = 1f - CamPose.ramp(tw, 0.2f, 2.0f);
        if (o.blur > 0.35f) o.focus = 0.25f;   // olho ainda sem foco (depois acomoda sozinho)
        o.hideHud = tw < 1.8f;
        return tw < 2.2f;
    }

    /** palpebras ao acordar: fechadas, abrem um pouco, piscam, abrem de vez */
    static float wakeLids(float tw) {
        if (tw < 0.25f) return 0f;
        if (tw < 0.7f) return 0.55f * CamPose.smooth(CamPose.ramp(tw, 0.25f, 0.7f));
        if (tw < 0.95f) return 0.55f;
        if (tw < 1.05f) return Mth.lerp(CamPose.ramp(tw, 0.95f, 1.05f), 0.55f, 0.08f);
        return Mth.lerp(CamPose.smooth(CamPose.ramp(tw, 1.05f, 1.6f)), 0.08f, 1f);
    }
}
