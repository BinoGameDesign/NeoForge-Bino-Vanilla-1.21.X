package com.bino.binoschristmas.client.chimney;

import com.bino.binoschristmas.BinosChristmas;
import net.minecraft.client.DeltaTracker;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.Font;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.network.chat.Component;
import net.neoforged.api.distmarker.Dist;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.fml.common.EventBusSubscriber;
import net.neoforged.neoforge.client.event.RegisterGuiLayersEvent;
import net.neoforged.neoforge.client.gui.VanillaGuiLayers;

// (15/12) Painel do projeto da chamine, acima da barra de itens (no lugar do texto na barra de acao, que nao cabia):
// titulo com a altura (vermelho se tem bloco no caminho) e 3 linhas de tecla + acao, no padrao de UI do Bino
// (painel escuro #1B1E1C ~88%, destaque amarelo #FEC400, texto secundario #8A8A8A).
@EventBusSubscriber(modid = BinosChristmas.MOD_ID, value = Dist.CLIENT, bus = EventBusSubscriber.Bus.MOD)
public final class ChimneyPlannerHud {
    private ChimneyPlannerHud() {}

    @SubscribeEvent
    public static void register(RegisterGuiLayersEvent e) {
        e.registerAbove(VanillaGuiLayers.HOTBAR, BinosChristmas.id("chimney_planner"), ChimneyPlannerHud::render);
    }

    static void render(GuiGraphics g, DeltaTracker dt) {
        if (!ChimneyPlanner.active()) return;
        Minecraft mc = Minecraft.getInstance();
        if (mc.options.hideGui) return;
        Font f = mc.font;
        boolean bad = ChimneyPlanner.isBlocked();
        Component title = Component.translatable(bad ? "chimney.binoschristmas.hud.blocked" : "chimney.binoschristmas.hud.title", ChimneyPlanner.height());
        String[][] rows = {{"chimney.binoschristmas.hud.key.scroll", "chimney.binoschristmas.hud.scroll"},
                {"chimney.binoschristmas.hud.key.right", "chimney.binoschristmas.hud.build"},
                {"chimney.binoschristmas.hud.key.left", "chimney.binoschristmas.hud.cancel"}};
        int keyW = 0, actW = 0;
        for (String[] r : rows) {
            keyW = Math.max(keyW, f.width(Component.translatable(r[0])));
            actW = Math.max(actW, f.width(Component.translatable(r[1])));
        }
        int pad = 6, rowH = 13;
        int w = Math.max(f.width(title), keyW + 8 + 6 + actW) + pad * 2;
        int h = pad + 10 + 4 + rows.length * rowH + pad - 2;
        int x = (g.guiWidth() - w) / 2, y = g.guiHeight() - 59 - h;
        g.fill(x, y, x + w, y + h, 0xE01B1E1C);
        g.fill(x, y, x + w, y + 1, bad ? 0xFFE05050 : 0xFFFEC400);   // filete de cima: amarelo (ou vermelho)
        g.drawString(f, title, x + (w - f.width(title)) / 2, y + pad, bad ? 0xFFFF7070 : 0xFFFFFFFF, true);
        int ry = y + pad + 14;
        for (String[] r : rows) {
            Component k = Component.translatable(r[0]), a = Component.translatable(r[1]);
            int kx = x + pad;
            g.fill(kx, ry - 2, kx + keyW + 8, ry + 10, 0xFF3A3F3C);   // "tecla"
            g.fill(kx, ry + 9, kx + keyW + 8, ry + 10, 0xFF262927);
            g.drawString(f, k, kx + 4 + (keyW - f.width(k)) / 2, ry, 0xFFFEC400, false);
            g.drawString(f, a, kx + keyW + 8 + 6, ry, 0xFFD0D0D0, false);
            ry += rowH;
        }
    }
}
