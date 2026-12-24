package com.bino.binoschristmas.client.sleigh;

import com.bino.binoschristmas.sleigh.SleighEntity;
import net.minecraft.client.Minecraft;
import net.minecraft.client.player.LocalPlayer;

// (24/12) V (Trocar de lugar): quem esta no treno passa para o proximo banco vago ou com golem de neve.
// Le o teclado e o olhar de quem dirige o treno (W/S acelera, A/D vira no chao; voando o treno segue o olhar, pulo sobe e Ctrl desce)
public final class SleighClient {
    private SleighClient() {}

    public static final net.minecraft.client.KeyMapping SWAP_SEAT = new net.minecraft.client.KeyMapping("key.binoschristmas.sleigh_swap",
            net.neoforged.neoforge.client.settings.KeyConflictContext.IN_GAME, com.mojang.blaze3d.platform.InputConstants.Type.KEYSYM,
            org.lwjgl.glfw.GLFW.GLFW_KEY_V, "key.categories.binoschristmas");

    public static void keyTick() {
        while (SWAP_SEAT.consumeClick()) {
            LocalPlayer p = Minecraft.getInstance().player;
            if (p != null && p.getVehicle() instanceof SleighEntity)
                net.neoforged.neoforge.network.PacketDistributor.sendToServer(new com.bino.binoschristmas.cane.ChristmasPayloads.SleighSwap());
        }
    }

    public static void install() {
        SleighEntity.clientInput = s -> {
            LocalPlayer p = Minecraft.getInstance().player;
            if (p == null || s.getControllingPassenger() != p) { s.inForward = s.inTurn = 0; s.inJump = s.inDown = false; return; }
            s.inForward = p.input.forwardImpulse;
            s.inTurn = p.input.leftImpulse;
            s.inJump = p.input.jumping;
            s.inPitch = p.getXRot();
            s.inYaw = p.getYRot();
            s.inDown = Minecraft.getInstance().options.keySprint.isDown();   // Ctrl freia aos poucos (07/12)
        };
        SleighRiderPose.hideMovementArms();
        SleighEntity.clientAnim = SleighAnim::tick;   // (18/12) animacoes do Blockbench no treno
    }
}
