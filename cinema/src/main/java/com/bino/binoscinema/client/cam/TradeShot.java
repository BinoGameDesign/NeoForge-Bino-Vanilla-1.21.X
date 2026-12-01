package com.bino.binoscinema.client.cam;

import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.screens.inventory.MerchantScreen;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.phys.Vec3;

// Conversa (30/11): ao abrir a troca, a camera vai para tras do ombro e enquadra o jogador e o aldeao na metade
// esquerda da tela (a tela de troca vai para a direita - MerchantScreenMixin), com o fundo desfocado.
final class TradeShot extends Shot {
    private final Entity other;

    TradeShot(Entity other) { this.other = other; }

    @Override public int priority() { return 50; }
    @Override public float introTime() { return 0.6f; }
    @Override public float outroTime() { return 0.5f; }

    @Override
    public boolean frame(Minecraft mc, float pt, CamPose o) {
        if (t > 0.3f && !(mc.screen instanceof MerchantScreen)) return false;
        if (other.isRemoved()) return false;
        Player p = mc.player;
        Vec3 pe = p.getEyePosition(pt), ve = other.getEyePosition(pt);
        Vec3 d = new Vec3(ve.x - pe.x, 0, ve.z - pe.z);
        if (d.lengthSqr() < 1e-4) d = p.getViewVector(pt).multiply(1, 0, 1);
        d = d.normalize();
        Vec3 right = new Vec3(-d.z, 0, d.x);
        double dist = pe.distanceTo(ve);
        Vec3 cam = clip(mc, p, pe, pe.subtract(d.scale(1.3)).add(right.scale(0.75)).add(0, 0.25, 0));
        // olha um pouco a direita dos dois: eles ficam na metade esquerda (a direita e' da tela de troca)
        Vec3 aim = pe.add(ve).scale(0.5).add(right.scale(dist * 0.55 + 0.6));
        o.pos(cam).lookAt(aim);
        o.focus = (float) cam.distanceTo(ve);
        return true;
    }
}
