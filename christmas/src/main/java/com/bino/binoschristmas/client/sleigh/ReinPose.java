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

    // (18/12) quanto o braco sobe alem da pose base (radianos): estalo, trote alternando as maos e puxar para frear (desce)
    public static float lift(Player p, SleighEntity s, int side, float pt) {
        float move = (float) Math.min(1, s.visualSpeed() * 5);
        float pump = Mth.sin((p.tickCount + pt) * 0.35f + (side > 0 ? 0 : Mth.PI)) * 0.07f * move;
        return s.flick(pt) * 0.55f - s.pull(pt) * 0.4f + pump;
    }

    // side = +1 mao esquerda, -1 mao direita (no espaco do treno: +X e a esquerda de quem olha para a frente)
    public static Vec3 handWorld(Player p, SleighEntity s, int side, float pt) {
        Minecraft mc = Minecraft.getInstance();
        float lift = lift(p, s, side, pt);
        if (p == mc.player && mc.options.getCameraType().isFirstPerson()) {
            Camera cam = mc.gameRenderer.getMainCamera();
            Vector3f off = new Vector3f(-side * 0.3f, -0.42f + lift * 0.22f, -0.62f);   // na frente da camera, embaixo (side +1 = esquerda, igual ao treno: antes as redeas cruzavam)
            cam.rotation().transform(off);
            return cam.getPosition().add(off.x, off.y, off.z);
        }
        // mao do modelo: ombro a 22 px do pe e 5 px do centro; braco de 10 px girado para a frente (-0,95 rad, como no
        // HumanoidModelZiplineMixin) e 0,2 rad para dentro
        float a = 0.95f + lift;
        Vec3 local = new Vec3(side * (5 - 10 * Mth.sin(a) * 0.2f) / 16.0, (22 - 10 * Mth.cos(a)) / 16.0, 10 * Mth.sin(a) / 16.0);
        // (18/12) o corpo inclina com o treno (SleighRiderPose), entao a mao tambem
        return p.getPosition(pt).add(s.rot(local, Mth.rotLerp(pt, s.yRotO, s.getYRot()), s.pitch(pt) + s.shakePitch(pt), s.bank(pt) + s.shakeRoll(pt)));
    }
}
