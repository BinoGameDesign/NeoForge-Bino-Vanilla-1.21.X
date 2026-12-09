package com.bino.binoschristmas.client.scene;

import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.network.chat.Component;
import net.minecraft.world.inventory.ChestMenu;
import net.minecraft.world.item.ItemStack;

import java.util.ArrayList;
import java.util.List;

// Tela "invisivel" da cena do bau do treno (igual a do bau normal): barra do inventario embaixo ("+" abre o resto),
// numero das pilhas dentro do bau, contador de espacos, nome do item sob o mouse e as dicas.
public class SleighChestScreen extends Screen {
    private static final int SLOT = 20, GAP = 2, BOTTOM = 8;
    private boolean expanded;
    private float open;

    public SleighChestScreen(Component title) { super(title); }
    @Override public boolean isPauseScreen() { return false; }
    @Override public void renderBackground(GuiGraphics g, int mouseX, int mouseY, float partialTick) {}

    private record Cell(int x, int y, int slot) {}
    private float slide() { return (float) SceneKit.inOutCubic(SleighChestScene.phase == SleighChestScene.Phase.ACTIVE ? 1 : SleighChestScene.weight); }
    private int x0() { return width / 2 - (9 * (SLOT + GAP) - GAP + SLOT + GAP) / 2; }
    private int y0() { return height - BOTTOM - SLOT + (int) ((1 - slide()) * 34); }

    private List<Cell> cells() {
        List<Cell> out = new ArrayList<>();
        int inv = SleighChestScene.chestSlots(), x0 = x0(), y0 = y0();
        for (int i = 0; i < 9; i++) out.add(new Cell(x0 + i * (SLOT + GAP), y0, inv + 27 + i));
        open += ((expanded ? 1f : 0f) - open) * 0.25f;
        if (open > 0.02f)
            for (int r = 0; r < 3; r++)
                for (int c = 0; c < 9; c++)
                    out.add(new Cell(x0 + c * (SLOT + GAP), y0 - (int) ((3 - r) * (SLOT + GAP) * open) - (int) (4 * open), inv + r * 9 + c));
        return out;
    }
    private int[] plus() { return new int[]{x0() + 9 * (SLOT + GAP), y0()}; }
    private static boolean in(double mx, double my, int x, int y) { return mx >= x && my >= y && mx < x + SLOT && my < y + SLOT; }
    private boolean overUi(double mx, double my, List<Cell> cells) {
        for (Cell c : cells) if (in(mx, my, c.x, c.y)) return true;
        int[] p = plus();
        return in(mx, my, p[0], p[1]);
    }

    @Override
    public void render(GuiGraphics g, int mouseX, int mouseY, float partialTick) {
        SleighChestScene.updateHover();
        List<Cell> cells = cells();
        boolean ui = overUi(mouseX, mouseY, cells);
        if (ui) SleighChestScene.hoverSlot = -1;
        SleighChestScene.overBar = ui && SleighChestScene.phase == SleighChestScene.Phase.ACTIVE;
        ItemStack tip = ItemStack.EMPTY;
        if (SleighChestScene.phase == SleighChestScene.Phase.ACTIVE) {
            for (int i = 0; i < SleighChestScene.chestSlots(); i++) {
                ItemStack s = SleighChestScene.slot(i);
                if (s.isEmpty()) continue;
                double[] p = SceneKit.project(SleighChestScene.cellPoint(i).add(0, 0.02, 0));
                if (p == null) continue;
                if (s.getCount() > 1) SceneKit.text(g, font, String.valueOf(s.getCount()), (float) p[0] + 3, (float) p[1] + 1, 0.75f, 0xFFFFFFFF, true);
                if (i == SleighChestScene.hoverSlot) tip = s;
            }
        }
        int minY = Integer.MAX_VALUE;
        for (Cell c : cells) minY = Math.min(minY, c.y);
        int[] pl = plus();
        SceneKit.panel(g, x0() - 4, minY - 4, 10 * (SLOT + GAP) - GAP + 8, y0() + SLOT - minY + 8);
        ChestMenu menu = SleighChestScene.menu();
        for (Cell c : cells) {
            ItemStack s = menu == null ? ItemStack.EMPTY : menu.getSlot(c.slot).getItem();
            SceneKit.slot(g, c.x, c.y, SLOT);
            g.renderItem(s, c.x + 2, c.y + 2);
            g.renderItemDecorations(font, s, c.x + 2, c.y + 2);
            if (in(mouseX, mouseY, c.x, c.y)) { SceneKit.slotHover(g, c.x, c.y, SLOT); tip = s; }
        }
        SceneKit.slot(g, pl[0], pl[1], SLOT);
        String t = expanded ? "-" : "+";
        SceneKit.text(g, font, t, pl[0] + SLOT / 2f - font.width(t), pl[1] + 3, 2f, SceneKit.TEXT, false);
        if (in(mouseX, mouseY, pl[0], pl[1])) SceneKit.slotHover(g, pl[0], pl[1], SLOT);

        double[] cp = menu == null || SleighChestScene.phase != SleighChestScene.Phase.ACTIVE ? null
                : SceneKit.project(SleighChestScene.local(0, SleighChestScene.FLOOR + 0.25, -SleighChestScene.HALF_DEPTH - 0.06));
        if (cp != null) {
            int used = 0, total = SleighChestScene.chestSlots();
            for (int i = 0; i < total; i++) if (!menu.getSlot(i).getItem().isEmpty()) used++;
            String t2 = used + "/" + total;
            int col = used >= total ? 0xFFFF7A6B : used >= total * 0.8 ? 0xFFFFD36B : 0xFFFFFFFF;
            g.drawString(font, t2, (int) cp[0] - font.width(t2) / 2, (int) cp[1] - 4, col, true);
        }
        float a = slide(), sc = 0.75f;
        String hint = SleighChestScene.hint();
        float ha = SleighChestScene.hintAlpha(hint);
        if (ha > 0.02f) {
            String s = Component.translatable(hint).getString();
            SceneKit.text(g, font, s, width / 2f - font.width(s) * sc / 2f, 14, sc, alpha(hint.endsWith(".full") ? 0xFFFF7A6B : 0xFFFFFFFF, a * ha), true);
        }
        float la = SleighChestScene.leaveAlpha();
        if (la > 0.02f) {
            String s = Component.translatable("scene.binoschristmas.hint.leave").getString();
            SceneKit.text(g, font, s, width / 2f - font.width(s) * sc / 2f, 26, sc, alpha(SceneKit.TEXT_DIM, a * 0.9f * la), true);
        }
        if (!tip.isEmpty() && SleighChestScene.carried().isEmpty()) g.renderTooltip(font, tip, mouseX, mouseY);
    }

    @Override
    public boolean mouseClicked(double mx, double my, int button) {
        int[] pl = plus();
        if (in(mx, my, pl[0], pl[1])) { expanded = !expanded; SceneKit.click(); return true; }
        for (Cell c : cells()) if (in(mx, my, c.x, c.y)) { SleighChestScene.barClick(c.slot, button, hasShiftDown()); return true; }
        SleighChestScene.updateHover();
        if (my < plus()[1] - 12 && SleighChestScene.outside()) { SleighChestScene.leave(); return true; }
        SleighChestScene.click(button, hasShiftDown());
        return true;
    }

    @Override
    public boolean keyPressed(int keyCode, int scanCode, int modifiers) {
        if (keyCode == 256 || Minecraft.getInstance().options.keyInventory.matches(keyCode, scanCode)) { SleighChestScene.leave(); return true; }
        return super.keyPressed(keyCode, scanCode, modifiers);
    }
    @Override public boolean shouldCloseOnEsc() { return false; }
    @Override public void removed() { SleighChestScene.screenClosed(); }

    private static int alpha(int argb, float a) {
        int al = (int) (((argb >>> 24) & 255) * Math.max(0, Math.min(1, a)));
        return (al << 24) | (argb & 0xFFFFFF);
    }
}
