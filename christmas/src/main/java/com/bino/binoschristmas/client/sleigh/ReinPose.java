package com.bino.binoschristmas.client.sleigh;

import com.bino.binoschristmas.sleigh.SleighEntity;
import net.minecraft.client.Camera;
import net.minecraft.client.Minecraft;
import net.minecraft.client.model.geom.ModelPart;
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

    // (18/12) bracos de quem dirige, pelas animacoes do Blockbench (player_sleigh.bbmodel): reins_hold (pose), reins_trot
    // (alternando, mais forte quanto mais rapido), reins_snap (estalo) e reins_pull (freando). Soma nas pecas dadas.
    public static void poseArms(Player p, SleighEntity s, float pt, ModelPart right, ModelPart left, boolean holdOnly) {
        java.util.function.Function<String, ModelPart> parts = n -> n.equals("right_arm") ? right : n.equals("left_arm") ? left : null;
        BoneAnim.apply(PlayerSleighAnimations.REINS_HOLD, 0, parts, 1f);
        if (holdOnly) return;
        BoneAnim.apply(PlayerSleighAnimations.REINS_TROT, (p.tickCount + pt) / 20f, parts, (float) Math.min(1, s.visualSpeed() * 5));
        float snap = s.flickSec(pt);
        if (snap >= 0 && snap < PlayerSleighAnimations.REINS_SNAP.lengthInSeconds()) BoneAnim.apply(PlayerSleighAnimations.REINS_SNAP, snap, parts, 1f);
        BoneAnim.apply(PlayerSleighAnimations.REINS_PULL, 0, parts, s.pull(pt));
    }

    private static final ModelPart R = BoneAnim.dummy(), L = BoneAnim.dummy();
    // quanto o braco subiu alem da pose de segurar (radianos), para a mao de 1a pessoa e a ponta das redeas
    public static float lift(Player p, SleighEntity s, int side, float pt) { return armX(p, s, side, pt, true) - armX(p, s, side, pt, false); }
    // angulo x do braco (radianos, negativo = para a frente)
    static float armX(Player p, SleighEntity s, int side, float pt, boolean holdOnly) {
        BoneAnim.zero(R); BoneAnim.zero(L);
        poseArms(p, s, pt, R, L, holdOnly);
        return (side > 0 ? L : R).xRot;
    }

    // side = +1 mao esquerda, -1 mao direita (no espaco do treno: +X e a esquerda de quem olha para a frente)
    public static Vec3 handWorld(Player p, SleighEntity s, int side, float pt) {
        Minecraft mc = Minecraft.getInstance();
        if (p == mc.player && mc.options.getCameraType().isFirstPerson()) {
            Camera cam = mc.gameRenderer.getMainCamera();
            Vector3f off = new Vector3f(-side * 0.4f, -0.54f + lift(p, s, side, pt) * 0.22f, -0.95f);   // na frente da camera, embaixo (side +1 = esquerda, igual ao treno: antes as redeas cruzavam)
            cam.rotation().transform(off);
            return cam.getPosition().add(off.x, off.y, off.z);
        }
        // mao do modelo: ombro a 22 px do pe e 5 px do centro; braco de 10 px girado para a frente (o mesmo angulo do
        // HumanoidModelZiplineMixin) e 0,2 rad para dentro
        float a = -armX(p, s, side, pt, false);
        Vec3 local = new Vec3(side * (5 - 10 * Mth.sin(a) * 0.2f) / 16.0, (22 - 10 * Mth.cos(a)) / 16.0, 10 * Mth.sin(a) / 16.0);
        // (18/12) o corpo inclina com o treno (SleighRiderPose), entao a mao tambem
        return p.getPosition(pt).add(s.rot(local, Mth.rotLerp(pt, s.yRotO, s.getYRot()), s.pitch(pt) + s.shakePitch(pt), s.bank(pt) + s.shakeRoll(pt)));
    }
}
