package com.bino.binosvanillaplus.client.ui;

import net.minecraft.client.gui.Font;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.resources.ResourceLocation;

// Visual "do jogo" (01/12, pedido do Bino): as barras da bancada, bigorna, mesa de lapidacao e bau saem do vidro e ficam
// iguais aos menus do Minecraft - painel cinza com borda preta, brilho em cima/esquerda e sombra embaixo/direita;
// espacos cinza-escuro afundados; botao e campo de texto do jogo. Desenhado com retangulos (nada copiado).
public final class VanillaUi {
    private VanillaUi() {}

    public static final int TEXT = 0xFF404040;   // texto sobre o painel cinza (como "Inventario" nos menus do jogo)

    /** painel cinza dos menus */
    public static void panel(GuiGraphics g, float xf, float yf, float wf, float hf) {
        int x = Math.round(xf), y = Math.round(yf), w = Math.round(wf), h = Math.round(hf);
        int k = 0xFF000000;
        // borda preta sem o pixel do canto (cantos "arredondados" como no jogo)
        g.fill(x + 2, y, x + w - 2, y + 1, k);
        g.fill(x + 2, y + h - 1, x + w - 2, y + h, k);
        g.fill(x, y + 2, x + 1, y + h - 2, k);
        g.fill(x + w - 1, y + 2, x + w, y + h - 2, k);
        g.fill(x + 1, y + 1, x + 2, y + 2, k);
        g.fill(x + w - 2, y + 1, x + w - 1, y + 2, k);
        g.fill(x + 1, y + h - 2, x + 2, y + h - 1, k);
        g.fill(x + w - 2, y + h - 2, x + w - 1, y + h - 1, k);
        g.fill(x + 1, y + 2, x + w - 1, y + h - 2, 0xFFC6C6C6);
        g.fill(x + 2, y + 1, x + w - 2, y + h - 1, 0xFFC6C6C6);
        // brilho (cima/esquerda) e sombra (baixo/direita), 2 px
        g.fill(x + 2, y + 1, x + w - 3, y + 3, 0xFFFFFFFF);
        g.fill(x + 1, y + 2, x + 3, y + h - 3, 0xFFFFFFFF);
        g.fill(x + 3, y + h - 3, x + w - 2, y + h - 1, 0xFF555555);
        g.fill(x + w - 3, y + 3, x + w - 1, y + h - 2, 0xFF555555);
    }

    /** espaco de item afundado */
    public static void slot(GuiGraphics g, int x, int y, int size) {
        g.fill(x, y, x + size, y + size, 0xFF8B8B8B);
        g.fill(x, y, x + size - 1, y + 1, 0xFF373737);
        g.fill(x, y, x + 1, y + size - 1, 0xFF373737);
        g.fill(x + 1, y + size - 1, x + size, y + size, 0xFFFFFFFF);
        g.fill(x + size - 1, y + 1, x + size, y + size, 0xFFFFFFFF);
    }

    /** brilho branco do espaco sob o mouse (por cima do item, como no jogo) */
    public static void slotHover(GuiGraphics g, int x, int y, int size) {
        g.pose().pushPose();
        g.pose().translate(0, 0, 300);
        g.fill(x + 1, y + 1, x + size - 1, y + size - 1, 0x80FFFFFF);
        g.pose().popPose();
    }

    /** botao do jogo (com o texto branco centralizado) */
    public static void button(GuiGraphics g, Font font, String text, int x, int y, int w, int h, boolean hover) {
        g.blitSprite(ResourceLocation.withDefaultNamespace(hover ? "widget/button_highlighted" : "widget/button"), x, y, w, h);
        g.drawString(font, text, x + w / 2 - font.width(text) / 2, y + (h - 8) / 2, hover ? 0xFFFFFFA0 : 0xFFFFFFFF, true);
    }

    /** fundo do campo de texto (como o nome da bigorna): preto com borda cinza */
    public static void textField(GuiGraphics g, int x, int y, int w, int h, boolean focused) {
        g.fill(x, y, x + w, y + h, focused ? 0xFFFFFFFF : 0xFFA0A0A0);
        g.fill(x + 1, y + 1, x + w - 1, y + h - 1, 0xFF000000);
    }
}
