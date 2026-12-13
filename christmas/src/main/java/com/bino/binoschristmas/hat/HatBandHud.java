package com.bino.binoschristmas.hat;

import com.bino.binoschristmas.BinosChristmas;
import com.bino.binoschristmas.ChristmasRegistry;
import net.minecraft.client.DeltaTracker;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.util.Mth;
import net.minecraft.world.entity.EquipmentSlot;
import net.minecraft.world.entity.player.Player;

// (13/12, pedido do Bino) Primeira pessoa com a toca: uma faixinha da toca no alto da tela (a barra branca e um fio do
// vermelho), balancando com os passos como a camera. A toca 3D em si some em primeira pessoa (SantaHatModel).
// Desenhada com a propria textura da toca (frente da barra e frente do cone).
public final class HatBandHud {
    private HatBandHud() {}

    public static final ResourceLocation ID = BinosChristmas.id("santa_hat_band");
    private static final ResourceLocation TEX = BinosChristmas.id("textures/entity/santa_hat.png");
    private static final int P = 3;   // tamanho de um pixel da toca, em unidades da tela do jogo

    public static void render(GuiGraphics g, DeltaTracker dt) {
        Minecraft mc = Minecraft.getInstance();
        if (mc.player == null || !mc.options.getCameraType().isFirstPerson() || mc.player.isScoping()) return;
        if (!mc.player.getItemBySlot(EquipmentSlot.HEAD).is(ChristmasRegistry.SANTA_HAT.get())) return;
        float pt = dt.getGameTimeDeltaPartialTick(false);
        // balanco igual ao da camera do jogo (view bobbing): a faixa sobe um pouquinho a cada passo
        float lift = 0;
        if (mc.options.bobView().get() && mc.getCameraEntity() instanceof Player p) {
            float walk = -(p.walkDist + (p.walkDist - p.walkDistO) * pt);
            float bob = Mth.lerp(pt, p.oBob, p.bob);
            lift = Math.abs(Mth.cos(walk * Mth.PI) * bob) * 10f;
        }
        // olhando para cima a aba entra um pouco mais na tela; para baixo, sai
        float pitch = mc.player.getViewXRot(pt);
        int y = P + Math.round(-lift + Mth.clamp(-pitch / 90f, -0.6f, 1f) * P * 2);
        int w = g.guiWidth();
        int tile = 10 * P;
        for (int x = 0; x < w; x += tile) {
            g.blit(TEX, x, y - P, tile, P, 8f, 23f, 8, 1, 64, 64);           // fio do vermelho (ultima linha da frente do cone)
            g.blit(TEX, x, y, tile, 2 * P, 10f, 10f, 10, 2, 64, 64);         // barra branca (frente)
        }
    }
}
