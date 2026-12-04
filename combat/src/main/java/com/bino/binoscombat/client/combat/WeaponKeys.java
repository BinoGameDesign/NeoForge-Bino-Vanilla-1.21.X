package com.bino.binoscombat.client.combat;

import com.bino.binoscombat.BinosCombat;
import com.bino.binoscombat.combat.CombatEvents;
import com.mojang.blaze3d.platform.InputConstants;
import net.minecraft.client.KeyMapping;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.client.player.LocalPlayer;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.network.protocol.game.ServerboundPlayerActionPacket;
import net.minecraft.world.InteractionHand;
import net.neoforged.api.distmarker.Dist;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.fml.common.EventBusSubscriber;
import net.neoforged.neoforge.client.event.ClientTickEvent;
import net.neoforged.neoforge.client.event.RegisterKeyMappingsEvent;
import net.neoforged.neoforge.client.settings.KeyConflictContext;
import org.lwjgl.glfw.GLFW;

// Teclas com arma na mao (espada, machado, bengala doce e outras armas que contam como espada/machado):
//   F (tecla de trocar de mao do jogo) = habilidade da arma (a da bengala fica no Christmas+; espada e machado ainda nao tem)
//   H = trocar de mao     G = soltar o item     Q = rolar (DodgeRoll)
// Sem arma na mao, F e Q voltam ao normal do jogo e H/G nao fazem nada.
@EventBusSubscriber(modid = BinosCombat.MOD_ID, value = Dist.CLIENT)
public final class WeaponKeys {
    private WeaponKeys() {}

    public static final KeyMapping SWAP = new KeyMapping("key.binoscombat.weapon_swap", KeyConflictContext.IN_GAME,
            InputConstants.Type.KEYSYM, GLFW.GLFW_KEY_H, "key.categories.binoscombat");
    public static final KeyMapping DROP = new KeyMapping("key.binoscombat.weapon_drop", KeyConflictContext.IN_GAME,
            InputConstants.Type.KEYSYM, GLFW.GLFW_KEY_G, "key.categories.binoscombat");

    public static boolean armed(LocalPlayer p) {
        return p != null && CombatEvents.weapon(p.getMainHandItem()) != CombatEvents.Weapon.NONE;
    }

    @EventBusSubscriber(modid = BinosCombat.MOD_ID, value = Dist.CLIENT, bus = EventBusSubscriber.Bus.MOD)
    public static final class Reg {
        @SubscribeEvent
        public static void keys(RegisterKeyMappingsEvent e) { e.register(SWAP); e.register(DROP); }
    }

    @SubscribeEvent
    public static void onTick(ClientTickEvent.Pre e) {
        Minecraft mc = Minecraft.getInstance();
        LocalPlayer p = mc.player;
        if (p == null) return;
        boolean armed = armed(p);
        // com arma, o F do jogo nao troca de mao (vira a tecla de habilidade)
        if (armed) while (mc.options.keySwapOffhand.consumeClick()) { }
        while (SWAP.consumeClick()) {
            if (armed && !p.isSpectator() && mc.getConnection() != null)
                mc.getConnection().send(new ServerboundPlayerActionPacket(ServerboundPlayerActionPacket.Action.SWAP_ITEM_WITH_OFFHAND, BlockPos.ZERO, Direction.DOWN));
        }
        while (DROP.consumeClick()) {
            if (armed && !p.isSpectator() && p.drop(Screen.hasControlDown())) p.swing(InteractionHand.MAIN_HAND);
        }
    }
}
