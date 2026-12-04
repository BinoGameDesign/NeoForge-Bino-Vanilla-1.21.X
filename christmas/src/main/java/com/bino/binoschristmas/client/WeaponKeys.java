package com.bino.binoschristmas.client;

import com.bino.binoschristmas.BinosChristmas;
import com.mojang.blaze3d.platform.InputConstants;
import net.minecraft.client.KeyMapping;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.client.player.LocalPlayer;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.network.protocol.game.ServerboundPlayerActionPacket;
import net.minecraft.world.InteractionHand;
import net.neoforged.neoforge.client.settings.KeyConflictContext;
import org.lwjgl.glfw.GLFW;

// Teclas da bengala quando o Bino's Combat NAO esta instalado (com ele, o Combat faz isso para todas as armas):
//   F = habilidade (CaneClient), H = trocar de mao, G = soltar o item
public final class WeaponKeys {
    private WeaponKeys() {}

    public static final KeyMapping SWAP = new KeyMapping("key.binoschristmas.weapon_swap", KeyConflictContext.IN_GAME,
            InputConstants.Type.KEYSYM, GLFW.GLFW_KEY_H, "key.categories.binoschristmas");
    public static final KeyMapping DROP = new KeyMapping("key.binoschristmas.weapon_drop", KeyConflictContext.IN_GAME,
            InputConstants.Type.KEYSYM, GLFW.GLFW_KEY_G, "key.categories.binoschristmas");

    static void tick(Minecraft mc) {
        LocalPlayer p = mc.player;
        if (p == null) return;
        boolean cane = CaneClient.holdingCane(p);
        while (SWAP.consumeClick()) {
            if (cane && !p.isSpectator() && mc.getConnection() != null)
                mc.getConnection().send(new ServerboundPlayerActionPacket(ServerboundPlayerActionPacket.Action.SWAP_ITEM_WITH_OFFHAND, BlockPos.ZERO, Direction.DOWN));
        }
        while (DROP.consumeClick()) {
            if (cane && !p.isSpectator() && p.drop(Screen.hasControlDown())) p.swing(InteractionHand.MAIN_HAND);
        }
    }
}
