package com.bino.binoscinema.client.cam;

import net.minecraft.client.Minecraft;
import net.minecraft.util.Mth;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.phys.Vec3;

// AFK (30/11): parado um tempo sem mexer em nada, cenas de cinema do personagem trocando a cada 18 s (com um
// escurecer entre elas): girando em volta, vista de cima, bem de longe (paisagem) e close no rosto (o rosto vivo
// piscando e olhando). O visor some. Qualquer tecla ou botao do mouse volta na hora (mexer o mouse nao).
final class AfkShot extends Shot {
    private static final float EACH = 18f;
    private final float baseYaw;

    AfkShot(Player p) { baseYaw = p.getYRot(); }

    @Override public int priority() { return 10; }
    @Override public float introTime() { return 1.5f; }
    @Override public float outroTime() { return 0f; }
    @Override public boolean endsOnInput() { return true; }

    @Override
    public boolean frame(Minecraft mc, float pt, CamPose o) {
        Player p = mc.player;
        if (p.hurtTime > 0 || mc.screen != null || p.isDeadOrDying()) return false;
        int style = (int) (t / EACH) % 4;
        float ts = t % EACH;
        Vec3 c = p.getPosition(pt), head = p.getEyePosition(pt);
        Vec3 chest = c.add(0, 1.1, 0);
        switch (style) {
            case 0 -> {   // girando em volta
                float ang = (baseYaw + 180f + t * 7f) * Mth.DEG_TO_RAD;
                Vec3 pos = clip(mc, p, chest, chest.add(Mth.sin(ang) * 3.6f, 0.6f, -Mth.cos(ang) * 3.6f));
                o.pos(pos).lookAt(chest);
                o.focus = (float) pos.distanceTo(chest);
            }
            case 1 -> {   // de cima
                Vec3 pos = clip(mc, p, head, head.add(0, 9, 0));
                o.pos(pos);
                o.yaw = baseYaw + ts * 4f;
                o.pitch = 89f;
                o.focus = (float) pos.distanceTo(c);
            }
            case 2 -> {   // bem de longe
                float ang = (baseYaw + 30f + ts * 1.2f) * Mth.DEG_TO_RAD;
                Vec3 pos = clip(mc, p, chest, chest.add(Mth.sin(ang) * 20f, 7f, -Mth.cos(ang) * 20f));
                o.pos(pos).lookAt(chest);
                o.focus = (float) pos.distanceTo(chest);
            }
            default -> {   // close no rosto
                float hy = p.getViewYRot(pt) * Mth.DEG_TO_RAD;
                Vec3 fwd = new Vec3(-Mth.sin(hy), 0, Mth.cos(hy)), right = new Vec3(-fwd.z, 0, fwd.x);
                Vec3 pos = clip(mc, p, head, head.add(fwd.scale(0.95)).add(right.scale(0.3 * Mth.sin(ts * 0.3f))).add(0, 0.05, 0));
                o.pos(pos).lookAt(head);
                o.fov = 0.8f;
                o.focus = (float) pos.distanceTo(head);
            }
        }
        // escurece entre uma cena e outra
        if (t > EACH && ts < 0.7f) o.black = 1f - ts / 0.7f;
        else if (ts > EACH - 0.7f) o.black = (ts - (EACH - 0.7f)) / 0.7f;
        o.letterbox = 1f;
        return true;
    }
}
