package com.bino.binoschristmas.client.reindeer;

import com.bino.binoschristmas.BinosChristmas;
import com.bino.binoschristmas.ChristmasRegistry;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.player.LocalPlayer;
import net.minecraft.network.chat.Component;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.sounds.SoundSource;
import net.minecraft.util.Mth;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.phys.Vec3;
import net.neoforged.api.distmarker.Dist;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.fml.common.EventBusSubscriber;
import net.neoforged.neoforge.client.event.ClientTickEvent;
import net.neoforged.neoforge.client.event.MovementInputUpdateEvent;
import net.neoforged.neoforge.client.event.RenderFrameEvent;
import net.neoforged.neoforge.client.event.RenderGuiEvent;
import net.neoforged.neoforge.client.event.RenderGuiLayerEvent;
import net.neoforged.neoforge.client.event.ViewportEvent;

// Primeira vez que voce ve um Rudolph: a camera vira devagar para ele, aproxima, as barras de cinema entram,
// o HUD some, toca um jingle (original, com os sinos do proprio jogo) e aparece o nome. Dura ~5,5 s.
@EventBusSubscriber(modid = BinosChristmas.MOD_ID, value = Dist.CLIENT)
public final class RudolphCinematic {
    private RudolphCinematic() {}

    static final int LENGTH = 110, EASE = 22;
    // jingle: {tick, nota (0-24 como no bloco musical), 0 = sino / 1 = carrilhao}
    static final int[][] JINGLE = {{0, 6, 0}, {4, 10, 0}, {8, 13, 0}, {12, 18, 1}, {20, 15, 0}, {24, 18, 0}, {28, 22, 0}, {36, 18, 1}, {37, 22, 1}, {38, 25 - 1, 1}};

    private static int target = -1;
    private static int t;

    public static void start(int entityId) {
        target = entityId;
        t = 0;
    }

    public static boolean active() { return target != -1; }

    private static float k(float pt) {   // 0 -> 1 -> 0 com entrada e saida suaves
        float x = t + pt;
        float in = Mth.clamp(x / EASE, 0, 1), out = Mth.clamp((LENGTH - x) / EASE, 0, 1);
        float v = Math.min(in, out);
        return v * v * (3 - 2 * v);
    }

    @SubscribeEvent
    public static void onTick(ClientTickEvent.Post e) {
        if (!active()) return;
        Minecraft mc = Minecraft.getInstance();
        if (mc.player == null || mc.level == null || mc.level.getEntity(target) == null) { target = -1; return; }
        for (int[] n : JINGLE) if (n[0] == t) {
            float pitch = (float) Math.pow(2, (n[1] - 12) / 12.0);
            mc.player.playSound(n[2] == 0 ? SoundEvents.NOTE_BLOCK_BELL.value() : SoundEvents.NOTE_BLOCK_CHIME.value(), 0.9f, pitch);
        }
        if (t == 14) mc.level.playLocalSound(mc.player.blockPosition(), ChristmasRegistry.RUDOLPH_CHIME.get(), SoundSource.NEUTRAL, 0.7f, 1.2f, false);
        if (++t >= LENGTH) target = -1;
    }

    // a camera vira para o Rudolph (o mouse fica preso durante a cena)
    @SubscribeEvent
    public static void onFrame(RenderFrameEvent.Pre e) {
        Minecraft mc = Minecraft.getInstance();
        LocalPlayer p = mc.player;
        if (!active() || p == null || mc.level == null) return;
        Entity r = mc.level.getEntity(target);
        if (r == null) return;
        float pt = e.getPartialTick().getGameTimeDeltaPartialTick(false);
        Vec3 eye = p.getEyePosition(pt);
        Vec3 to = r.getPosition(pt).add(0, r.getBbHeight() * 0.8, 0).subtract(eye);
        float yaw = (float) (Mth.atan2(to.z, to.x) * Mth.RAD_TO_DEG) - 90f;
        float pitch = (float) -(Mth.atan2(to.y, to.horizontalDistance()) * Mth.RAD_TO_DEG);
        float f = Math.min(1f, (t + pt) / EASE) * 0.18f + (t > EASE ? 0.3f : 0f);   // primeiro devagar, depois "trava" nele
        float ny = Mth.rotLerp(Math.min(1f, f), p.getYRot(), yaw), nx = Mth.lerp(Math.min(1f, f), p.getXRot(), pitch);
        p.setYRot(ny); p.setXRot(nx); p.yRotO = ny; p.xRotO = nx; p.setYHeadRot(ny);
    }

    @SubscribeEvent
    public static void onFov(ViewportEvent.ComputeFov e) {
        if (active()) e.setFOV(e.getFOV() * (1 - 0.28 * k((float) e.getPartialTick())));
    }

    @SubscribeEvent
    public static void onInput(MovementInputUpdateEvent e) {
        if (!active()) return;
        var in = e.getInput();
        in.forwardImpulse = 0; in.leftImpulse = 0; in.up = in.down = in.left = in.right = false; in.jumping = false; in.shiftKeyDown = false;
    }

    @SubscribeEvent
    public static void onHud(RenderGuiLayerEvent.Pre e) { if (active()) e.setCanceled(true); }

    // barras de cinema e o nome
    @SubscribeEvent
    public static void onGui(RenderGuiEvent.Post e) {
        if (!active()) return;
        GuiGraphics g = e.getGuiGraphics();
        float pt = e.getPartialTick().getGameTimeDeltaPartialTick(false);
        float k = k(pt);
        int w = g.guiWidth(), h = g.guiHeight();
        int bar = (int) (h * 0.13f * k);
        g.fill(0, 0, w, bar, 0xFF000000);
        g.fill(0, h - bar, w, h, 0xFF000000);
        float textA = Mth.clamp((t + pt - 30) / 15f, 0, 1) * k;
        if (textA > 0.05f) {
            Minecraft mc = Minecraft.getInstance();
            int a = (int) (textA * 255) << 24;
            Component title = Component.translatable("cinematic.binoschristmas.rudolph.title");
            Component sub = Component.translatable("cinematic.binoschristmas.rudolph.subtitle");
            g.pose().pushPose();
            g.pose().translate(w / 2f, h - bar / 2f - 9, 0);
            g.pose().scale(1.6f, 1.6f, 1);
            g.drawCenteredString(mc.font, title, 0, 0, a | 0xFF3A30);
            g.pose().popPose();
            g.drawCenteredString(mc.font, sub, w / 2, h - bar / 2 + 7, a | 0xE8E2D4);
        }
    }
}
