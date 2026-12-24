package com.bino.binoschristmas.client.scene;

import com.mojang.blaze3d.vertex.PoseStack;
import net.minecraft.client.Minecraft;
import net.minecraft.client.player.LocalPlayer;
import net.minecraft.client.renderer.MultiBufferSource;
import net.minecraft.util.Mth;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.phys.Vec3;

// Bracos da cena do bau do treno (igual aos do bau normal): seguram as laterais do bau; a direita aponta, pega e guarda.
final class SleighChestHands {
    private SleighChestHands() {}
    private static final SceneKit.Spring RIGHT = new SceneKit.Spring(), LEFT = new SceneKit.Spring();
    private static double tapAt = -100, lastFrame;

    static void begin() { RIGHT.init = LEFT.init = false; lastFrame = SceneKit.clock(); }
    static void tap() { tapAt = SceneKit.clock(); }

    static void render(PoseStack ps, MultiBufferSource buf, Vec3 cam, float yaw, int light) {
        LocalPlayer player = Minecraft.getInstance().player;
        if (player == null) return;
        double now = SceneKit.clock(), dt = Mth.clamp(now - lastFrame, 0, 0.1);
        lastFrame = now;
        double hw = SleighChestScene.HALF_W;
        Vec3 towardCam = cam.subtract(SleighChestScene.center).multiply(1, 0, 1).normalize();
        double floor = SleighChestScene.FLOOR;
        Vec3 tL = SleighChestScene.local(-(hw * 0.55), floor + 0.02, 0.24);
        Vec3 tR = SleighChestScene.local(hw * 0.55, floor + 0.04, 0.28);
        double omegaR = 15;
        SleighChestScene.Flying grab = SleighChestScene.flying.isEmpty() ? null : SleighChestScene.flying.get(SleighChestScene.flying.size() - 1);
        SleighChestScene.Placing put = SleighChestScene.placing.isEmpty() ? null : SleighChestScene.placing.get(SleighChestScene.placing.size() - 1);
        boolean active = SleighChestScene.phase == SleighChestScene.Phase.ACTIVE;
        if (active && put != null) {
            tR = SleighChestScene.placingAt(put, cam, yaw, now).add(0, 0.03, 0).add(towardCam.scale(0.04));
            omegaR = 28;
        } else if (active && grab != null && now - grab.start() < SleighChestScene.FLY) {
            double u = now - grab.start();
            tR = u < 0.1 ? grab.from().add(0, 0.04, 0) : SleighChestScene.flyingAt(grab, cam, yaw, now).add(0, 0.03, 0);
            omegaR = 30;
        } else if (active) {
            if (SleighChestScene.overBar) tR = tR.add(0, 0.04, 0);
            else if (SleighChestScene.hoverSlot >= 0) {
                tR = SleighChestScene.cellPoint(SleighChestScene.hoverSlot).add(0, 0.06, 0).add(towardCam.scale(0.14))
                        .add(SleighChestScene.right.scale(0.035));
                omegaR = 17;
            } else {
                double[] f = SleighChestScene.onFloor();
                if (f != null) tR = tR.add(SleighChestScene.local(Mth.clamp(f[0], -hw, hw), floor + 0.12, Mth.clamp(f[1], -0.3, 0.4)).subtract(tR).scale(0.2));
                omegaR = 9;
            }
            double tap = now - tapAt;
            if (tap >= 0 && tap < 0.18) tR = tR.add(0, -0.035 * SceneKit.hump(tap / 0.18), 0);
        }
        double w = SleighChestScene.weight;
        if (SleighChestScene.phase == SleighChestScene.Phase.OUTRO) w = Math.min(w, 1 - SceneKit.window(now - SleighChestScene.phaseAt, 0, 0.45));
        Vec3 hR = SceneKit.hidden(true, cam, yaw), hL = SceneKit.hidden(false, cam, yaw);
        tR = hR.add(tR.subtract(hR).scale(w));
        tL = hL.add(tL.subtract(hL).scale(w));
        double b = Math.sin(now * 1.7) * 0.004;
        RIGHT.step(tR.add(0, b, 0), dt, omegaR);
        LEFT.step(tL.add(0, -b, 0), dt, 15);
        Vec3 f = SceneKit.forward(yaw);
        if (SleighChestScene.phase != SleighChestScene.Phase.OUTRO && (w > 0.02 || RIGHT.pos.distanceToSqr(hR) > 0.001)) {
            SceneKit.arm(ps, buf, cam, RIGHT.pos, SceneKit.shoulder(true, cam, yaw), true, light, f, player, 0.9f);
            SceneKit.arm(ps, buf, cam, LEFT.pos, SceneKit.shoulder(false, cam, yaw), false, light, f, player, 0.9f);
        }
        ItemStack held = SleighChestScene.carried();
        if (!held.isEmpty() && SleighChestScene.phase != SleighChestScene.Phase.OUTRO) {
            Vec3 dir = RIGHT.pos.subtract(SceneKit.shoulder(true, cam, yaw)).normalize();
            SceneKit.item(ps, buf, held, RIGHT.pos.add(dir.scale(0.035)).add(0, -0.025, 0), cam, yaw, 0.36f, light);
        }
    }
}
