package com.bino.binoschristmas.client.sleigh;

import com.bino.binoschristmas.ChristmasRegistry;
import com.bino.binoschristmas.sleigh.SleighEntity;
import net.minecraft.client.Minecraft;
import net.minecraft.client.resources.sounds.AbstractTickableSoundInstance;
import net.minecraft.client.resources.sounds.SoundInstance;
import net.minecraft.sounds.SoundEvent;
import net.minecraft.sounds.SoundSource;
import net.minecraft.util.Mth;

import java.util.HashMap;
import java.util.Map;

// (24/12) Sons continuos do treno, que seguem o treno e sobem com a velocidade: patins arrastando na neve, arrastando
// na terra/pedra e vento voando. Os de uma vez (decolar, pousar, degrau) tocam no SleighEntity.shakeTick.
public final class SleighSounds {
    private SleighSounds() {}
    static final int SNOW = 0, GROUND = 1, WIND = 2;
    private static final Map<Long, Loop> PLAYING = new HashMap<>();

    /** chamado a cada tick de cada treno no cliente (pelo SleighAnim) */
    static void tick(SleighEntity s) {
        for (int k = 0; k < 3; k++) {
            long key = s.getId() * 3L + k;
            Loop l = PLAYING.get(key);
            if (l != null && l.isStopped()) { PLAYING.remove(key); l = null; }
            if (l == null && target(s, k) > 0.02f) {
                l = new Loop(s, k);
                PLAYING.put(key, l);
                Minecraft.getInstance().getSoundManager().play(l);
            }
        }
    }

    /** volume que o som k deveria ter agora (0 = calado) */
    static float target(SleighEntity s, int k) {
        if (s.isRemoved()) return 0;
        if (k == WIND) return s.flyK() * Mth.clamp((float) s.speed3d() * 1.6f, 0.12f, 1f);
        boolean slide = s.onGround() && !s.floating() && (s.surface() > 1) == (k == SNOW);
        return slide ? Mth.clamp((float) s.visualSpeed() * 4.5f, 0f, 1f) : 0f;
    }

    static class Loop extends AbstractTickableSoundInstance {
        final SleighEntity s; final int kind;
        Loop(SleighEntity s, int kind) {
            super(event(kind), SoundSource.NEUTRAL, SoundInstance.createUnseededRandom());
            this.s = s; this.kind = kind;
            looping = true; delay = 0; volume = 0.01f;
            x = s.getX(); y = s.getY(); z = s.getZ();
        }
        static SoundEvent event(int k) {
            return (k == SNOW ? ChristmasRegistry.SLEIGH_SLIDE_SNOW : k == GROUND ? ChristmasRegistry.SLEIGH_SLIDE_GROUND : ChristmasRegistry.SLEIGH_WIND).get();
        }
        @Override public boolean canStartSilent() { return true; }
        @Override public void tick() {
            float t = target(s, kind);
            volume += (t - volume) * 0.15f;   // entra e sai suave
            if (s.isRemoved() || (t <= 0 && volume < 0.01f)) { stop(); return; }
            float v = (float) (kind == WIND ? s.speed3d() : s.visualSpeed());
            pitch = kind == WIND ? 0.7f + v * 0.9f : 0.8f + v * 1.4f;
            x = s.getX(); y = s.getY(); z = s.getZ();
        }
    }
}
