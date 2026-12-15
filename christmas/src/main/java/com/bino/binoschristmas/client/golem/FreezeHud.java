package com.bino.binoschristmas.client.golem;

import com.bino.binoschristmas.BinosChristmas;
import com.bino.binoschristmas.golem.Freeze;
import net.minecraft.client.DeltaTracker;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.util.Mth;
import net.neoforged.api.distmarker.Dist;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.fml.common.EventBusSubscriber;
import net.neoforged.neoforge.client.event.ClientPlayerNetworkEvent;
import net.neoforged.neoforge.client.event.ClientTickEvent;
import net.neoforged.neoforge.client.event.RegisterGuiLayersEvent;
import net.neoforged.neoforge.client.gui.VanillaGuiLayers;
import net.neoforged.neoforge.common.NeoForge;

// Barra de gelo das bolas de neve: fininha, embaixo da mira. Enche a cada bola; congelado, ela pisca e vai esvaziando
// conforme o gelo derrete. Some sozinha quando vazia.
@EventBusSubscriber(modid = BinosChristmas.MOD_ID, value = Dist.CLIENT, bus = EventBusSubscriber.Bus.MOD)
public final class FreezeHud {
    private FreezeHud() {}

    private static int build, frozen, frozenMax;
    private static float shown, fade;
    private static boolean hooked;

    public static void sync(Freeze.Sync m) {
        build = m.build();
        if (m.frozen() > 0 && frozen <= 0) { frozen = m.frozen(); frozenMax = Math.max(1, m.frozenMax()); }
        if (m.frozen() <= 0) frozen = 0;
    }

    @SubscribeEvent
    public static void layers(RegisterGuiLayersEvent e) {
        e.registerAbove(VanillaGuiLayers.CROSSHAIR, BinosChristmas.id("snow_freeze"), FreezeHud::render);
        if (!hooked) {
            hooked = true;
            NeoForge.EVENT_BUS.addListener(FreezeHud::tick);
            NeoForge.EVENT_BUS.addListener((ClientPlayerNetworkEvent.LoggingOut ev) -> { build = frozen = 0; shown = fade = 0; });
        }
    }

    private static void tick(ClientTickEvent.Post e) {
        if (frozen > 0) frozen--;
        boolean on = build > 0 || frozen > 0;
        fade = Mth.clamp(fade + (on ? 0.2f : -0.08f), 0f, 1f);
    }

    private static void render(GuiGraphics gg, DeltaTracker dt) {
        Minecraft mc = Minecraft.getInstance();
        if (fade <= 0 || mc.options.hideGui || mc.player == null || mc.player.isSpectator()) return;
        float pt = dt.getGameTimeDeltaPartialTick(false);
        float target = frozen > 0 ? Math.max(0, (frozen - pt) / frozenMax) : build / 100f;
        shown = Mth.lerp(0.25f, shown, target);
        int w = 34, h = 3;
        int x = gg.guiWidth() / 2 - w / 2 + 3, y = gg.guiHeight() / 2 + 9;
        int a = (int) (fade * 255);
        int a2 = (int) (fade * 140);
        // fundo e borda
        gg.fill(x - 1, y - 1, x + w + 1, y + h + 1, a2 << 24);
        int fill = Math.round(w * shown);
        int col;
        if (frozen > 0) {   // congelado: pisca branco/azul
            float blink = 0.5f + 0.5f * Mth.sin((mc.player.tickCount + pt) * 0.6f);
            col = lerpColor(0x7FD4FF, 0xF2FCFF, blink);
        } else col = lerpColor(0x5AB4E6, 0xBEEBFF, shown);
        if (fill > 0) {
            gg.fill(x, y, x + fill, y + h, (a << 24) | col);
            gg.fill(x, y, x + fill, y + 1, (a << 24) | lerpColor(col, 0xFFFFFF, 0.5f));   // brilho em cima
        }
        // floquinho do lado esquerdo (5x5, pixel a pixel)
        int fx = x - 8, fy = y - 1, c = (a << 24) | 0xDDF4FF;
        gg.fill(fx + 2, fy, fx + 3, fy + 5, c);
        gg.fill(fx, fy + 2, fx + 5, fy + 3, c);
        gg.fill(fx, fy, fx + 1, fy + 1, c); gg.fill(fx + 4, fy, fx + 5, fy + 1, c);
        gg.fill(fx, fy + 4, fx + 1, fy + 5, c); gg.fill(fx + 4, fy + 4, fx + 5, fy + 5, c);
    }

    private static int lerpColor(int a, int b, float t) {
        int r = (int) Mth.lerp(t, (a >> 16) & 255, (b >> 16) & 255);
        int g = (int) Mth.lerp(t, (a >> 8) & 255, (b >> 8) & 255);
        int bl = (int) Mth.lerp(t, a & 255, b & 255);
        return (r << 16) | (g << 8) | bl;
    }
}
