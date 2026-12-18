package com.bino.binoschristmas.client.sleigh;

import com.bino.binoschristmas.sleigh.SleighEntity;
import net.minecraft.client.Minecraft;
import net.minecraft.client.player.LocalPlayer;

// Le o teclado e o olhar de quem dirige o treno (W/S acelera, A/D vira no chao; voando o treno segue o olhar, pulo sobe e Ctrl desce)
public final class SleighClient {
    private SleighClient() {}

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
        SleighEntity.clientAnim = SleighAnim::tick;   // (18/12) animacoes do Blockbench no treno
    }
}
