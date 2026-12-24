package com.bino.binoscinema.client.cam;

import net.minecraft.client.Minecraft;
import net.minecraft.util.Mth;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.phys.Vec3;

// Subida (30/11): antes de um teleporte do proprio mod (mapa), a camera sobe da cabeca ate o ceu olhando para baixo;
// la em cima o teleporte acontece e o Detect troca para a descida (ArrivalShot) no destino.
final class RiseShot extends Shot {
    private static final float RISE = 1.6f;
    private final Runnable after;
    boolean fired;
    Vec3 firePos;
    private float height = -1f;

    RiseShot(Runnable after) { this.after = after; }

    @Override public int priority() { return 90; }
    @Override public float introTime() { return 0f; }
    @Override public float outroTime() { return 0.8f; }

    @Override
    public boolean frame(Minecraft mc, float pt, CamPose o) {
        Player p = mc.player;
        Vec3 eye = p.getEyePosition(pt);
        if (height < 0f) height = (float) (clip(mc, p, eye, eye.add(0, 95, 0)).y - eye.y);
        float k = CamPose.inOut(t / RISE);
        o.pos(eye.add(0, height * k, 0));
        o.yaw = p.getViewYRot(pt) + 60f * k;
        o.pitch = Mth.lerp(CamPose.smooth(CamPose.ramp(t, 0f, RISE * 0.6f)), p.getViewXRot(pt), 88f);
        o.letterbox = CamPose.ramp(t, 0f, 0.5f);
        if (t >= RISE) fire();
        return t < RISE + 5f;   // o teleporte nao aconteceu: volta
    }

    void fire() {
        if (fired) return;
        fired = true;
        firePos = Minecraft.getInstance().player.position();
        after.run();
    }
}
