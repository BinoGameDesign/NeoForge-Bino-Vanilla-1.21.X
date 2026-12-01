package com.bino.binoscinema.client;

import com.bino.binoscinema.BinosCinema;
import com.bino.binoscinema.CinemaConfig;
import net.minecraft.client.Minecraft;
import net.minecraft.util.Mth;
import net.neoforged.api.distmarker.Dist;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.fml.common.EventBusSubscriber;
import net.neoforged.neoforge.client.event.InputEvent;
import net.neoforged.neoforge.client.event.RenderGuiEvent;
import net.neoforged.neoforge.client.event.ViewportEvent;

// Luneta melhor (Cinema+, 30/11), no lugar de uma tecla de zoom - bem vanilla:
//  - o zoom entra e sai suave (no jogo e' de uma vez);
//  - a rodinha do mouse aproxima/afasta enquanto olha (de 2,5x a 50x; o jogo e' 10x fixo) - sem trocar o item;
//  - a imagem balanca de leve com a respiracao/mao; agachado fica bem firme;
//  - a profundidade de campo vira de lente de longo alcance: o que esta fora do foco desfoca muito mais;
//  - o aumento aparece pequeno embaixo (ex.: 10x).
@EventBusSubscriber(modid = BinosCinema.MOD_ID, value = Dist.CLIENT)
public final class Spyglass {
    private Spyglass() {}

    private static float zoom = 1f, target = 0.1f;
    private static long lastNs;

    /** fator do campo de visao agora (1 = normal; 0.1 = 10x) */
    public static float zoomFactor() { return zoom; }

    private static boolean scoping() {
        var p = Minecraft.getInstance().player;
        return p != null && p.isScoping() && Minecraft.getInstance().options.getCameraType().isFirstPerson();
    }

    // (30/11) o zoom e' aplicado no campo de visao final de cada quadro: o jogo devolve 0,1 direto quando esta na
    // luneta e nao chama o evento do modificador (por isso o zoom da rodinha nao funcionava)
    @SubscribeEvent
    public static void onFov(ViewportEvent.ComputeFov e) {
        if (!e.usedConfiguredFov()) return;   // so o mundo (nao a mao)
        Minecraft mc = Minecraft.getInstance();
        if (!CinemaConfig.spyglass()) { zoom = 1f; return; }
        long now = System.nanoTime();
        float dt = lastNs == 0 ? 0f : Mth.clamp((now - lastNs) / 1e9f, 0f, 0.1f);
        lastNs = now;
        boolean on = scoping();
        float want = on ? target : 1f;
        float inv = 1f / zoom, invT = 1f / want;
        inv += (invT - inv) * (1f - (float) Math.exp(-9f * dt));   // em "aumento", entra e sai com a mesma sensacao
        zoom = 1f / inv;
        if (on || zoom < 0.98f) e.setFOV(mc.options.fov().get() * zoom);
    }

    @SubscribeEvent
    public static void onScroll(InputEvent.MouseScrollingEvent e) {
        if (!CinemaConfig.spyglass() || !scoping() || Minecraft.getInstance().screen != null) return;
        double d = e.getScrollDeltaY();
        if (d == 0) return;
        target = Mth.clamp(target * (d > 0 ? 0.8f : 1.25f), 0.02f, 0.4f);
        e.setCanceled(true);
    }

    @SubscribeEvent
    public static void onAngles(ViewportEvent.ComputeCameraAngles e) {
        if (!CinemaConfig.spyglass() || zoom > 0.9f) return;
        var p = Minecraft.getInstance().player;
        float k = (1f - zoom) * (p != null && p.isCrouching() ? 0.25f : 1f);
        float t = (float) (System.nanoTime() / 1e9 % 1000.0);
        // balanco lento (respiracao) + um tremor fino da mao; o angulo e' pequeno, mas com o zoom aparece
        e.setYaw(e.getYaw() + (Mth.sin(t * 0.9f) * 0.03f + Mth.sin(t * 6.3f) * 0.003f) * k);
        e.setPitch(e.getPitch() + (Mth.sin(t * 1.3f + 1f) * 0.025f + Mth.sin(t * 7.1f) * 0.003f) * k);
    }

    @SubscribeEvent
    public static void onHud(RenderGuiEvent.Post e) {
        if (!CinemaConfig.spyglass() || !scoping() || zoom > 0.5f) return;
        var mc = Minecraft.getInstance();
        String s = Math.round(1f / zoom * 10f) / 10f + "x";
        if (s.endsWith(".0x")) s = s.replace(".0x", "x");
        var g = e.getGuiGraphics();
        g.drawString(mc.font, s, g.guiWidth() / 2 - mc.font.width(s) / 2, g.guiHeight() - 34, 0xCCFFFFFF, true);
    }
}
