package com.bino.binoschristmas.client.sleigh;

import com.bino.binoschristmas.BinosChristmas;
import com.bino.binoschristmas.sleigh.SleighEntity;
import net.minecraft.client.Minecraft;
import net.minecraft.util.Mth;
import net.minecraft.world.entity.player.Player;
import net.neoforged.api.distmarker.Dist;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.fml.common.EventBusSubscriber;
import net.neoforged.neoforge.client.event.ViewportEvent;

// (04/12) Camera no treno voando, no espirito da elytra do Cinema+: inclina junto nas curvas e a visao abre com a velocidade.
// Vale para todos que estao no treno. Tudo suave (persegue o alvo), sem tranco.
@EventBusSubscriber(modid = BinosChristmas.MOD_ID, value = Dist.CLIENT)
public final class SleighCamera {
    private SleighCamera() {}

    private static float roll, fov = 1f;

    @SubscribeEvent
    public static void onAngles(ViewportEvent.ComputeCameraAngles e) {
        Player p = Minecraft.getInstance().player;
        float target = 0f;
        if (p != null && p.getVehicle() instanceof SleighEntity s && s.flying()) target = s.bank((float) e.getPartialTick()) * 0.45f;
        roll += (target - roll) * 0.1f;
        if (Math.abs(roll) > 0.01f) e.setRoll(e.getRoll() + roll);   // mesmo lado da elytra do Cinema+
        // (08/12) no chao, em 1a pessoa: a camera treme de leve com o trenó andando (mais rapido = mais tremido)
        if (p != null && p.getVehicle() instanceof SleighEntity s && s.onGround() && !s.floating()
                && Minecraft.getInstance().options.getCameraType().isFirstPerson()) {
            float v = (float) s.visualSpeed();
            float amp = Mth.clamp((v - 0.03f) * 2.2f, 0f, 0.55f);   // graus
            if (amp > 0) {
                float t = (s.tickCount + (float) e.getPartialTick()) * 1.9f;
                e.setPitch(e.getPitch() + amp * (Mth.sin(t * 1.7f) * 0.6f + Mth.sin(t * 3.9f + 1.3f) * 0.4f));
                e.setRoll(e.getRoll() + amp * 0.7f * (Mth.sin(t * 1.3f + 0.4f) * 0.7f + Mth.sin(t * 4.6f) * 0.3f));
            }
        }
    }

    @SubscribeEvent
    public static void onFov(ViewportEvent.ComputeFov e) {
        Player p = Minecraft.getInstance().player;
        float target = 1f;
        if (p != null && p.getVehicle() instanceof SleighEntity s && s.flying()) target = 1f + Mth.clamp(((float) s.speed3d() - 0.3f) * 0.3f, 0f, 0.15f);
        fov += (target - fov) * 0.06f;
        if (Math.abs(fov - 1f) > 0.001f) e.setFOV(e.getFOV() * fov);
    }
}
