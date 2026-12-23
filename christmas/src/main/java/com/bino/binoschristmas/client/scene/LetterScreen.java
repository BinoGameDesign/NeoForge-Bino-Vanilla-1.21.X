package com.bino.binoschristmas.client.scene;

import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.network.chat.CommonComponents;
import net.minecraft.network.chat.Component;

// Tela invisivel da LetterScene: solta o mouse, mostra a dica e fecha com clique, Esc ou a tecla do inventario.
class LetterScreen extends Screen {
    private final Component page;
    LetterScreen(Component title, Component page) { super(title); this.page = page; }

    @Override public boolean isPauseScreen() { return false; }
    @Override public void renderBackground(GuiGraphics g, int mx, int my, float pt) {}
    @Override public Component getNarrationMessage() { return CommonComponents.joinForNarration(title, page); }
    @Override public void removed() { LetterScene.end(); }

    @Override
    public void render(GuiGraphics g, int mx, int my, float pt) {
        if (LetterScene.opened()) g.drawCenteredString(font, Component.translatable("letter.binoschristmas.scene.close"), width / 2, height - 12, 0xFFFFFFFF);
    }

    @Override
    public boolean mouseClicked(double x, double y, int button) {   // abrindo: apressa; aberta: fecha
        if (LetterScene.opened()) onClose(); else LetterScene.hurry();
        return true;
    }

    @Override
    public boolean keyPressed(int key, int scan, int mods) {
        if (Minecraft.getInstance().options.keyInventory.matches(key, scan)) { onClose(); return true; }
        return super.keyPressed(key, scan, mods);
    }
}
