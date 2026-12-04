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
