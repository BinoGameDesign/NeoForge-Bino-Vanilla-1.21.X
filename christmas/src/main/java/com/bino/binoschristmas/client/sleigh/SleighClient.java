package com.bino.binoschristmas.client.sleigh;

import com.bino.binoschristmas.sleigh.SleighEntity;
import net.minecraft.client.Minecraft;
import net.minecraft.client.player.LocalPlayer;

// Le o teclado de quem dirige o treno (W/S acelera, A/D vira, pulo sobe quando voa; a inclinacao do olhar sobe/desce)
public final class SleighClient {
    private SleighClient() {}

    public static void install() {
        SleighEntity.clientInput = s -> {
            LocalPlayer p = Minecraft.getInstance().player;
            if (p == null || s.getControllingPassenger() != p) { s.inForward = s.inTurn = 0; s.inJump = false; return; }
            s.inForward = p.input.forwardImpulse;
            s.inTurn = p.input.leftImpulse;
            s.inJump = p.input.jumping;
            s.inPitch = p.getXRot();
        };
    }
}
