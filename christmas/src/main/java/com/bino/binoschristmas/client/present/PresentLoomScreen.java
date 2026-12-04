package com.bino.binoschristmas.client.present;

import com.bino.binoschristmas.present.PresentLoomMenu;
import com.bino.binoschristmas.present.Wrap;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.gui.screens.inventory.AbstractContainerScreen;
import net.minecraft.client.resources.sounds.SimpleSoundInstance;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.world.entity.player.Inventory;
import net.minecraft.world.item.DyeItem;

// Tela do tear da caixa de presente: o fundo e o do tear do jogo (o proprio arquivo do Minecraft). Na grade de
// desenhos ficam as opcoes (papel, fita, estampas, tirar estampa) e, no lugar da bandeira, a previa da caixa.
public class PresentLoomScreen extends AbstractContainerScreen<PresentLoomMenu> {
    static final ResourceLocation BG = ResourceLocation.withDefaultNamespace("textures/gui/container/loom.png");
    static final ResourceLocation BTN = ResourceLocation.withDefaultNamespace("container/loom/pattern");
    static final ResourceLocation BTN_SEL = ResourceLocation.withDefaultNamespace("container/loom/pattern_selected");
    static final ResourceLocation BTN_HOV = ResourceLocation.withDefaultNamespace("container/loom/pattern_highlighted");
    static final int GX = 60, GY = 13, CELL = 14, COLS = 4;

    public PresentLoomScreen(PresentLoomMenu m, Inventory inv, Component title) {
        super(m, inv, title);
        titleLabelY -= 2;
    }

    @Override
    public void render(GuiGraphics g, int mx, int my, float pt) {
        super.render(g, mx, my, pt);
        renderTooltip(g, mx, my);
        int o = optionAt(mx, my);
        if (o >= 0) g.renderTooltip(font, Component.translatable("loom.binoschristmas.option." + key(o)), mx, my);
    }

    static String key(int o) {
        return o == PresentLoomMenu.PAPER ? "paper" : o == PresentLoomMenu.RIBBON ? "ribbon" : o == PresentLoomMenu.CLEAR ? "clear" : Wrap.PATTERNS[o - 1];
    }

    @Override
    protected void renderBg(GuiGraphics g, float pt, int mx, int my) {
        g.blit(BG, leftPos, topPos, 0, 0, imageWidth, imageHeight);
        boolean ready = !menu.present().isEmpty();
        int dye = menu.dye().getItem() instanceof DyeItem d ? d.getDyeColor().getId() : -1;
        if (ready) for (int o = 0; o < PresentLoomMenu.OPTIONS; o++) {
            int x = leftPos + GX + (o % COLS) * CELL, y = topPos + GY + (o / COLS) * CELL;
            boolean hover = mx >= x && my >= y && mx < x + CELL && my < y + CELL;
            g.blitSprite(o == menu.selected() ? BTN_SEL : hover ? BTN_HOV : BTN, x, y, CELL, CELL);
            icon(g, o, x + 1, y + 1, dye);
        }
        // previa: a caixa como vai ficar (no lugar da bandeira)
        Wrap w = menu.preview(menu.selected());
        if (w == null && ready) w = menu.present().getOrDefault(com.bino.binoschristmas.ChristmasRegistry.WRAP.get(), Wrap.DEFAULT).clamp();
        if (w != null) box(g, leftPos + 141, topPos + 14, 20, 20, w);
    }

    // icone de cada opcao (12x12)
    private void icon(GuiGraphics g, int o, int x, int y, int dye) {
        int c = dye >= 0 ? PresentRenderer.color(dye) : 0xFFB0B0B0;
        if (o == PresentLoomMenu.PAPER) { g.fill(x + 1, y + 3, x + 11, y + 11, c); g.fill(x, y + 1, x + 12, y + 4, c); }
        else if (o == PresentLoomMenu.RIBBON) { g.fill(x + 5, y, x + 7, y + 12, c); g.fill(x, y + 6, x + 12, y + 8, c); g.fill(x + 2, y, x + 5, y + 2, c); g.fill(x + 7, y, x + 10, y + 2, c); }
        else if (o == PresentLoomMenu.CLEAR) { g.fill(x + 1, y + 1, x + 11, y + 11, 0xFFE0E0E0); for (int i = 1; i < 11; i++) g.fill(x + i, y + i, x + i + 1, y + i + 1, 0xFFCC3030); }
        else { g.fill(x, y, x + 12, y + 12, 0xFF6B6B6B); tinted(g, PresentRenderer.pattern(o - 1), x, y, 12, 12, c); }
    }

    private static void box(GuiGraphics g, int x, int y, int w, int h, Wrap wr) {
        int lid = 5;
        g.fill(x + 1, y + lid, x + w - 1, y + h, PresentRenderer.color(wr.paper()));
        if (wr.pattern() > 0) tinted(g, PresentRenderer.pattern(wr.pattern()), x + 1, y + lid, w - 2, h - lid, PresentRenderer.color(wr.patternColor()));
        g.fill(x, y + 1, x + w, y + lid, PresentRenderer.color(wr.paper()));
        if (wr.pattern() > 0) tinted(g, PresentRenderer.pattern(wr.pattern()), x, y + 1, w, lid - 1, PresentRenderer.color(wr.patternColor()));
        int rc = PresentRenderer.color(wr.ribbon()), cx = x + w / 2;
        g.fill(cx - 2, y + 1, cx + 2, y + h, rc);
        g.fill(x + 1, y + lid + (h - lid) / 2 - 1, x + w - 1, y + lid + (h - lid) / 2 + 2, rc);
        g.fill(cx - 6, y - 3, cx - 1, y + 1, rc);
        g.fill(cx + 1, y - 3, cx + 6, y + 1, rc);
    }

    private static void tinted(GuiGraphics g, ResourceLocation tex, int x, int y, int w, int h, int col) {
        g.setColor(((col >> 16) & 255) / 255f, ((col >> 8) & 255) / 255f, (col & 255) / 255f, 1f);
        com.mojang.blaze3d.systems.RenderSystem.enableBlend();
        g.blit(tex, x, y, 0, 0, w, h, 16, 16);
        g.setColor(1f, 1f, 1f, 1f);
    }

    private int optionAt(double mx, double my) {
        if (menu.present().isEmpty()) return -1;
        for (int o = 0; o < PresentLoomMenu.OPTIONS; o++) {
            int x = leftPos + GX + (o % COLS) * CELL, y = topPos + GY + (o / COLS) * CELL;
            if (mx >= x && my >= y && mx < x + CELL && my < y + CELL) return o;
        }
        return -1;
    }

    @Override
    public boolean mouseClicked(double mx, double my, int button) {
        int o = optionAt(mx, my);
        if (o >= 0 && menu.clickMenuButton(minecraft.player, o)) {
            minecraft.getSoundManager().play(SimpleSoundInstance.forUI(SoundEvents.UI_LOOM_SELECT_PATTERN, 1f));
            minecraft.gameMode.handleInventoryButtonClick(menu.containerId, o);
            return true;
        }
        return super.mouseClicked(mx, my, button);
    }
}
