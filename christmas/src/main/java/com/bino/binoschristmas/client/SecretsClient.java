package com.bino.binoschristmas.client;

import com.bino.binoschristmas.BinosChristmas;
import com.bino.binoschristmas.missions.Secrets;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.screens.advancements.AdvancementsScreen;
import net.minecraft.client.resources.sounds.SimpleSoundInstance;
import net.minecraft.sounds.SoundEvents;
import net.neoforged.api.distmarker.Dist;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.fml.common.EventBusSubscriber;
import net.neoforged.neoforge.client.event.ScreenEvent;
import net.neoforged.neoforge.network.PacketDistributor;

// (23/12) clique numa missao secreta ("???") na aba de conquistas: pede ao servidor a carta do Papai Noel com a dica.
// A tela so desenha a caixinha de quem esta embaixo do mouse, entao a ultima secreta desenhada ha pouco e a do clique.
@EventBusSubscriber(modid = BinosChristmas.MOD_ID, value = Dist.CLIENT)
public final class SecretsClient {
    private SecretsClient() {}

    private static String hovered;
    private static long hoveredAt;

    public static boolean isSecret(String path) { return Secrets.isSecret(path); }

    public static void hovered(String path) { hovered = path; hoveredAt = System.currentTimeMillis(); }

    @SubscribeEvent
    public static void onClick(ScreenEvent.MouseButtonPressed.Pre e) {
        if (!(e.getScreen() instanceof AdvancementsScreen) || e.getButton() != 0 || hovered == null) return;
        if (System.currentTimeMillis() - hoveredAt > 150) return;
        PacketDistributor.sendToServer(new Secrets.HintRequest(hovered));
        Minecraft.getInstance().getSoundManager().play(SimpleSoundInstance.forUI(SoundEvents.BOOK_PAGE_TURN, 1f));
        hovered = null;
    }
}
