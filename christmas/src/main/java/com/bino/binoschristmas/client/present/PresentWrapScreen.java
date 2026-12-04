package com.bino.binoschristmas.client.present;

import com.bino.binoschristmas.ChristmasRegistry;
import com.bino.binoschristmas.cane.ChristmasPayloads.WrapPresent;
import com.bino.binoschristmas.present.Wrap;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.gui.components.Button;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.network.chat.Component;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.item.DyeColor;
import net.minecraft.world.item.ItemStack;
import net.neoforged.neoforge.network.PacketDistributor;

// Tela de embrulho (abre clicando no tear com um presente na mao): cor do papel, estampa, cor da estampa e cor da fita.
// Visual dos menus do jogo (painel cinza, desenhado com retangulos). A previa mostra o presente de frente.
public class PresentWrapScreen extends Screen {
    static final int W = 250, H = 200, SW = 11;   // painel e quadradinho de cor
    private final InteractionHand hand;
    private int paper, pattern, patternColor, ribbon;
    private int left, top;

    public PresentWrapScreen(InteractionHand hand, Wrap start) {
        super(Component.translatable("screen.binoschristmas.wrap"));
        this.hand = hand;
        Wrap w = start.clamp();
        paper = w.paper(); pattern = w.pattern(); patternColor = w.patternColor(); ribbon = w.ribbon();
    }

    public static void open(InteractionHand hand) {
        Minecraft mc = Minecraft.getInstance();
        if (mc.player == null) return;
        ItemStack s = mc.player.getItemInHand(hand);
        mc.setScreen(new PresentWrapScreen(hand, s.getOrDefault(ChristmasRegistry.WRAP.get(), Wrap.DEFAULT)));
    }

    @Override
    protected void init() {
        left = (width - W) / 2;
        top = (height - H) / 2;
        addRenderableWidget(Button.builder(Component.translatable("screen.binoschristmas.wrap.done"), b -> {
            PacketDistributor.sendToServer(new WrapPresent(hand == InteractionHand.OFF_HAND, new Wrap(paper, pattern, patternColor, ribbon)));
            onClose();
        }).bounds(left + W - 84, top + H - 26, 76, 20).build());
        addRenderableWidget(Button.builder(Component.translatable("gui.cancel"), b -> onClose()).bounds(left + 8, top + H - 26, 76, 20).build());
    }

    // linhas de escolha: y de cada uma
    private int rowY(int i) { return top + 22 + i * 36; }
    private int colX(int i) { return left + 98 + (i % 8) * (SW + 2); }
    private int colY(int row, int i) { return rowY(row) + 10 + (i / 8) * (SW + 2); }

    @Override
    public void render(GuiGraphics g, int mx, int my, float pt) {
        super.render(g, mx, my, pt);   // fundo, painel (renderBackground) e botoes
        g.drawString(font, title, left + 8, top + 6, 0x404040, false);
        String[] labels = {"paper", "pattern", "pattern_color", "ribbon"};
        for (int r = 0; r < 4; r++) g.drawString(font, Component.translatable("screen.binoschristmas.wrap." + labels[r]), left + 98, rowY(r), 0x404040, false);
        // cores
        int[] sel = {paper, -1, patternColor, ribbon};
        for (int r : new int[]{0, 2, 3})
            for (int i = 0; i < 16; i++) {
                int x = colX(i), y = colY(r, i);
                boolean on = sel[r] == i, hover = in(mx, my, x, y, SW, SW);
                g.fill(x - 1, y - 1, x + SW + 1, y + SW + 1, on ? 0xFFFEC400 : hover ? 0xFFFFFFFF : 0xFF373737);
                g.fill(x, y, x + SW, y + SW, PresentRenderer.color(i));
            }
        // estampas
        for (int i = 0; i < Wrap.PATTERNS.length; i++) {
            int x = left + 98 + i * 20, y = rowY(1) + 10;
            boolean on = pattern == i, hover = in(mx, my, x, y, 19, 19);
            g.fill(x - 1, y - 1, x + 20, y + 20, on ? 0xFFFEC400 : hover ? 0xFFFFFFFF : 0xFF373737);
            g.fill(x, y, x + 19, y + 19, PresentRenderer.color(paper));
            if (i > 0) tinted(g, PresentRenderer.pattern(i), x, y, 19, 19, PresentRenderer.color(patternColor));
        }
        preview(g, left + 12, top + 34, 74, 64);
        if (in(mx, my, left + 98, rowY(1) + 10, Wrap.PATTERNS.length * 20, 19)) {
            int i = (mx - left - 98) / 20;
            if (i >= 0 && i < Wrap.PATTERNS.length) g.renderTooltip(font, Component.translatable("present.binoschristmas.pattern." + Wrap.PATTERNS[i]), mx, my);
        }
    }

    @Override
    public void renderBackground(GuiGraphics g, int mx, int my, float pt) {
        super.renderBackground(g, mx, my, pt);
        panel(g, left, top, W, H);
    }

    // previa: presente de frente (papel, estampa, fita em cruz, laco)
    private void preview(GuiGraphics g, int x, int y, int w, int h) {
        int lid = 12;
        g.fill(x, y + lid, x + w, y + h, PresentRenderer.color(paper));
        if (pattern > 0) tinted(g, PresentRenderer.pattern(pattern), x, y + lid, w, h - lid, PresentRenderer.color(patternColor));
        g.fill(x - 3, y, x + w + 3, y + lid, PresentRenderer.color(paper));
        if (pattern > 0) tinted(g, PresentRenderer.pattern(pattern), x - 3, y, w + 6, lid, PresentRenderer.color(patternColor));
        int rc = PresentRenderer.color(ribbon), cx = x + w / 2;
        g.fill(cx - 4, y, cx + 4, y + h, rc);
        g.fill(x, y + lid + (h - lid) / 2 - 3, x + w, y + lid + (h - lid) / 2 + 3, rc);
        g.fill(cx - 14, y - 9, cx - 3, y, rc);     // laco
        g.fill(cx + 3, y - 9, cx + 14, y, rc);
        g.fill(cx - 3, y - 5, cx + 3, y + 1, rc);
        g.fill(x, y + h, x + w, y + h + 1, 0x40000000);
    }

    private static void tinted(GuiGraphics g, net.minecraft.resources.ResourceLocation tex, int x, int y, int w, int h, int col) {
        g.setColor(((col >> 16) & 255) / 255f, ((col >> 8) & 255) / 255f, (col & 255) / 255f, 1f);
        com.mojang.blaze3d.systems.RenderSystem.enableBlend();
        g.blit(tex, x, y, 0, 0, w, h, 16, 16);
        g.setColor(1f, 1f, 1f, 1f);
    }

    // painel cinza do jogo (como no VanillaUi: borda preta, brilho em cima/esquerda, sombra embaixo/direita)
    private static void panel(GuiGraphics g, int x, int y, int w, int h) {
        g.fill(x + 1, y, x + w - 1, y + h, 0xFF000000);
        g.fill(x, y + 1, x + w, y + h - 1, 0xFF000000);
        g.fill(x + 1, y + 1, x + w - 1, y + h - 1, 0xFFC6C6C6);
        g.fill(x + 1, y + 1, x + w - 3, y + 3, 0xFFFFFFFF);
        g.fill(x + 1, y + 1, x + 3, y + h - 3, 0xFFFFFFFF);
        g.fill(x + 3, y + h - 3, x + w - 1, y + h - 1, 0xFF555555);
        g.fill(x + w - 3, y + 3, x + w - 1, y + h - 1, 0xFF555555);
    }

    private static boolean in(double mx, double my, int x, int y, int w, int h) { return mx >= x && my >= y && mx < x + w && my < y + h; }

    @Override
    public boolean mouseClicked(double mx, double my, int button) {
        for (int i = 0; i < 16; i++) {
            if (in(mx, my, colX(i), colY(0, i), SW, SW)) { paper = i; click(); return true; }
            if (in(mx, my, colX(i), colY(2, i), SW, SW)) { patternColor = i; click(); return true; }
            if (in(mx, my, colX(i), colY(3, i), SW, SW)) { ribbon = i; click(); return true; }
        }
        for (int i = 0; i < Wrap.PATTERNS.length; i++)
            if (in(mx, my, left + 98 + i * 20, rowY(1) + 10, 19, 19)) { pattern = i; click(); return true; }
        return super.mouseClicked(mx, my, button);
    }

    private void click() { minecraft.getSoundManager().play(net.minecraft.client.resources.sounds.SimpleSoundInstance.forUI(SoundEvents.UI_LOOM_SELECT_PATTERN, 1f)); }

    @Override public boolean isPauseScreen() { return false; }

    @SuppressWarnings("unused") private static String colorName(int i) { return DyeColor.byId(i).getName(); }
}
