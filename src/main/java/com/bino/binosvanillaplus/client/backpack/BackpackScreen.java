package com.bino.binosvanillaplus.client.backpack;

import com.bino.binosvanillaplus.backpack.BackpackMenu;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.gui.screens.inventory.AbstractContainerScreen;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.entity.player.Inventory;

// Tela da mochila: igual a um bau do jogo de 3 linhas (usa a mesma textura do bau).
public class BackpackScreen extends AbstractContainerScreen<BackpackMenu> {
    private static final ResourceLocation CHEST = ResourceLocation.withDefaultNamespace("textures/gui/container/generic_54.png");
    private static final int ROWS = 3;

    public BackpackScreen(BackpackMenu menu, Inventory inv, Component title) {
        super(menu, inv, title);
        imageHeight = 114 + ROWS * 18;
        inventoryLabelY = imageHeight - 94;
    }

    @Override
    public void render(GuiGraphics g, int mx, int my, float pt) {
        super.render(g, mx, my, pt);
        renderTooltip(g, mx, my);
    }

    @Override
    protected void renderBg(GuiGraphics g, float pt, int mx, int my) {
        int x = (width - imageWidth) / 2, y = (height - imageHeight) / 2;
        g.blit(CHEST, x, y, 0, 0, imageWidth, ROWS * 18 + 17);
        g.blit(CHEST, x, y + ROWS * 18 + 17, 0, 126, imageWidth, 96);
    }
}
