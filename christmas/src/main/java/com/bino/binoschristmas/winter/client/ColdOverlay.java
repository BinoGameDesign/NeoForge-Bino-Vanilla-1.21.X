package com.bino.binoschristmas.winter.client;

import com.bino.binoschristmas.winter.Winter;
import com.bino.binoschristmas.winter.WinterGate;
import com.mojang.blaze3d.systems.RenderSystem;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.util.Mth;
import net.neoforged.api.distmarker.Dist;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.fml.common.EventBusSubscriber;
import net.neoforged.neoforge.client.event.RenderGuiEvent;

// Sinal de frio na tela: gelo vindo das bordas (cresce com o frio do corpo) e um floco de neve pulsando
// acima da barra de itens (1 a 3 flocos conforme o frio). Some suave quando esquenta.
@EventBusSubscriber(modid = WinterGate.MODID, value = Dist.CLIENT)
public final class ColdOverlay {
    private ColdOverlay() {}

    static final ResourceLocation FROST = Winter.id("textures/winter/frost_overlay.png");
    static final ResourceLocation ICON = Winter.id("textures/winter/cold_icon.png");
    private static float shown;

    @SubscribeEvent
    public static void onGui(RenderGuiEvent.Pre e) {
        Minecraft mc = Minecraft.getInstance();
        if (!WinterGate.active() || mc.player == null || mc.options.hideGui) return;
        float target = Mth.clamp((WinterClient.bodyCold - 0.3f) / 0.7f, 0f, 1f);
        shown += (target - shown) * 0.02f;
        if (shown < 0.01f) return;
        GuiGraphics g = e.getGuiGraphics();
        int w = g.guiWidth(), h = g.guiHeight();
        RenderSystem.enableBlend();
        g.setColor(1f, 1f, 1f, Math.min(1f, shown * 0.9f));
        g.blit(FROST, 0, 0, 0, 0, w, h, w, h);
        // floco(s) acima da barra de itens, do lado esquerdo
        int flakes = shown > 0.75f ? 3 : shown > 0.4f ? 2 : 1;
        float pulse = 0.75f + 0.25f * Mth.sin((mc.player.tickCount + e.getPartialTick().getGameTimeDeltaPartialTick(false)) * 0.12f);
        g.setColor(1f, 1f, 1f, Math.min(1f, shown * 1.5f) * pulse);
        for (int i = 0; i < flakes; i++) g.blit(ICON, w / 2 - 91 - 20 - i * 12, h - 20, 0, 0, 11, 11, 11, 11);
        g.setColor(1f, 1f, 1f, 1f);
        RenderSystem.disableBlend();
    }
}
