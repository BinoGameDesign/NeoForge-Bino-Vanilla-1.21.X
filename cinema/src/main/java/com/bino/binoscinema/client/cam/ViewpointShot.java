package com.bino.binoscinema.client.cam;

import net.minecraft.client.Minecraft;
import net.minecraft.util.Mth;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.phys.Vec3;

// Mirante (30/11, estilo torre do Zelda): parado admirando num cume alto pela primeira vez, a camera se afasta e sobe
// e da uma volta inteira em volta do jogador mostrando a paisagem, com o nome da regiao embaixo.
final class ViewpointShot extends Shot {
    private static final float DUR = 13f;
    private final float baseYaw;
    private final String title;

    ViewpointShot(Player p, String title) { baseYaw = p.getYRot(); this.title = title; }

    @Override public int priority() { return 40; }
    @Override public float introTime() { return 1.5f; }
    @Override public float outroTime() { return 1.2f; }
    @Override public boolean skippable() { return true; }

    @Override
    public boolean frame(Minecraft mc, float pt, CamPose o) {
        Player p = mc.player;
        Vec3 c = p.getPosition(pt).add(0, 1.0, 0);
        float k = CamPose.smooth(CamPose.ramp(t, 0f, 4f));
        float r = 4f + 12f * k, up = 1.5f + 5f * k;
        float ang = (baseYaw + 360f * CamPose.inOut(t / DUR)) * Mth.DEG_TO_RAD;
        Vec3 pos = clip(mc, p, c, c.add(Mth.sin(ang) * r, up, -Mth.cos(ang) * r));
        o.pos(pos).lookAt(c.add(0, 0.5 + r * 0.12, 0));
        o.letterbox = 1f;
        o.title = title;
        o.titleAlpha = CamPose.ramp(t, 1.5f, 2.5f) * (1f - CamPose.ramp(t, DUR - 2.2f, DUR - 1.2f));
        return t < DUR;
    }
}
