package com.bino.binoschristmas.client;

import com.bino.binoschristmas.ChristmasRegistry;
import net.minecraft.client.player.LocalPlayer;
import net.minecraft.client.resources.sounds.AbstractTickableSoundInstance;
import net.minecraft.client.resources.sounds.SoundInstance;
import net.minecraft.sounds.SoundSource;
import net.minecraft.world.entity.Entity;

// (07/12) Sons em loop da bengala doce (do Bino): carregando (segue quem carrega, some suave ao soltar/cancelar) e o
// percurso da bola (segue a bola no ar e para quando ela cai).
public final class CaneSounds {
    private CaneSounds() {}

    public static final class Charge extends AbstractTickableSoundInstance {
        private final LocalPlayer p;
        private float fade = 1f;

        public Charge(LocalPlayer p) {
            super(ChristmasRegistry.CANE_CHARGE.get(), SoundSource.PLAYERS, SoundInstance.createUnseededRandom());
            this.p = p;
            looping = true;
            delay = 0;
            volume = 0.8f;
            relative = false;
            x = p.getX(); y = p.getY(); z = p.getZ();
        }

        @Override
        public void tick() {
            if (p.isRemoved()) { stop(); return; }
            x = p.getX(); y = p.getEyeY(); z = p.getZ();
            if (!CaneClient.aiming()) {
                fade -= 0.2f;   // some em 1/4 de segundo
                if (fade <= 0f) { stop(); return; }
            }
            volume = 0.8f * fade;
            pitch = 0.95f + 0.1f * CaneClient.chargeLevel();   // sobe um pouquinho enquanto carrega
        }
    }

    public static final class Flight extends AbstractTickableSoundInstance {
        private final Entity ball;

        public Flight(Entity ball) {
            super(ChristmasRegistry.CANE_FLIGHT.get(), SoundSource.PLAYERS, SoundInstance.createUnseededRandom());
            this.ball = ball;
            looping = true;
            delay = 0;
            volume = 0.9f;
            x = ball.getX(); y = ball.getY(); z = ball.getZ();
        }

        @Override
        public void tick() {
            if (!ball.isAlive()) { stop(); return; }
            x = ball.getX(); y = ball.getY(); z = ball.getZ();
        }
    }
}
