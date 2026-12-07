package com.bino.binoschristmas.client.sleigh;

import com.bino.binoschristmas.sleigh.SleighEntity;
import net.minecraft.client.Camera;
import net.minecraft.client.Minecraft;
import net.minecraft.util.Mth;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.phys.Vec3;
import org.joml.Vector3f;

// Onde ficam as maos de quem dirige o treno (para as redeas), em 1a e em 3a pessoa.
// Em 3a pessoa bate com a pose dos bracos do HumanoidModelZiplineMixin; em 1a com SleighHands.
public final class ReinPose {
    private ReinPose() {}

    public static boolean driving(Player p) {
        return p.getVehicle() instanceof SleighEntity s && s.getControllingPassenger() == p;
    }

    // side = +1 mao esquerda, -1 mao direita (no espaco do treno: +X e a esquerda de quem olha para a frente)
    public static Vec3 handWorld(Player p, SleighEntity s, int side, float pt) {
        Minecraft mc = Minecraft.getInstance();
        float flick = s.flick(pt);
        float bob = Mth.sin((p.tickCount + pt) * 0.35f) * 0.02f * (float) Math.min(1, s.visualSpeed() * 5);
        if (p == mc.player && mc.options.getCameraType().isFirstPerson()) {
            Camera cam = mc.gameRenderer.getMainCamera();
            Vector3f off = new Vector3f(-side * 0.3f, -0.42f + flick * 0.12f + bob, -0.62f);   // na frente da camera, embaixo (side +1 = esquerda, igual ao treno: antes as redeas cruzavam)
            cam.rotation().transform(off);
            return cam.getPosition().add(off.x, off.y, off.z);
        }
        Vec3 local = new Vec3(side * 0.3, 1.02 + flick * 0.15 + bob, 0.5 + flick * 0.08);
        return p.getPosition(pt).add(local.yRot(-Mth.rotLerp(pt, s.yRotO, s.getYRot()) * Mth.DEG_TO_RAD));
    }
}
