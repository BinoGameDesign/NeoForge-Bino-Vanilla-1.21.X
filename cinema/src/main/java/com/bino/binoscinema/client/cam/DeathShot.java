package com.bino.binoscinema.client.cam;

import net.minecraft.client.Minecraft;
import net.minecraft.util.Mth;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.phys.Vec3;

// Morte (30/11): a camera sai da cabeca para tras do corpo e vai se afastando e subindo devagar, girando em volta;
// as cores somem e o foco fica no corpo. No mundo de um jogador o mundo fica em camera lenta por um instante (SlowMo).
final class DeathShot extends Shot {
    private final float baseYaw;

    DeathShot(Player p) { baseYaw = p.getYRot(); }

    @Override public int priority() { return 100; }
    @Override public float introTime() { return 1.4f; }
    @Override public float outroTime() { return 0.5f; }

    @Override
    public boolean frame(Minecraft mc, float pt, CamPose o) {
        Player p = mc.player;
        if (!p.isDeadOrDying() && t > 0.3f) return false;   // salvo (totem) ou renasceu
        Vec3 c = p.getPosition(pt).add(0, 0.35, 0);
        float k = CamPose.out(t / 8f);
        float r = 1.6f + 3.8f * k, up = 0.9f + 2.4f * k;
        float ang = (baseYaw + t * 9f) * Mth.DEG_TO_RAD;
        Vec3 want = c.add(Mth.sin(ang) * r, up, -Mth.cos(ang) * r);   // atras das costas e girando
        Vec3 pos = clip(mc, p, c, want);
        o.pos(pos).lookAt(c);
        o.focus = (float) pos.distanceTo(c);
        o.desat = 0.85f * CamPose.ramp(t, 0.3f, 3f);
        o.letterbox = CamPose.smooth(CamPose.ramp(t, 0f, 1.2f));
        return true;
    }
}
