package com.bino.binoschristmas.winter.client;

import com.bino.binoschristmas.winter.Winter;
import net.minecraft.client.Minecraft;
import net.minecraft.client.resources.sounds.AbstractTickableSoundInstance;
import net.minecraft.client.resources.sounds.SoundInstance;
import net.minecraft.sounds.SoundSource;

// Assobio do vento forte: um som em loop que acompanha o jogador; volume e tom seguem o vento (WinterClient).
// O som em si e o evento winter.wind (sounds.json; por enquanto o vento do elitro, mais grave).
public class WindSound extends AbstractTickableSoundInstance {
    private float vol;

    public WindSound() {
        super(Winter.WIND.get(), SoundSource.WEATHER, SoundInstance.createUnseededRandom());
        looping = true;
        delay = 0;
        volume = 0.01f;
        relative = true;
    }

    @Override
    public void tick() {
        float target = WinterClient.windVolume();
        vol += (target - vol) * 0.05f;
        volume = Math.max(0.001f, vol);
        pitch = WinterClient.windPitch();
        if (Minecraft.getInstance().player == null || target < 0.01f && vol < 0.01f) stop();
    }

    @Override public boolean canStartSilent() { return true; }
}
