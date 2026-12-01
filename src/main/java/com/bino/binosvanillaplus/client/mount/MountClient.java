package com.bino.binosvanillaplus.client.mount;

import com.bino.binosvanillaplus.BinosVanillaMod;
import com.bino.binosvanillaplus.mount.Mounts;
import com.bino.binosvanillaplus.network.GallopPayload;
import com.bino.binosvanillaplus.network.MountBreathPayload;
import net.minecraft.Util;
import net.minecraft.client.Minecraft;
import net.minecraft.client.player.LocalPlayer;
import net.minecraft.core.particles.ParticleTypes;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.sounds.SoundSource;
import net.minecraft.util.Mth;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.phys.Vec3;
import net.neoforged.api.distmarker.Dist;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.fml.common.EventBusSubscriber;
import net.neoforged.neoforge.client.event.ClientTickEvent;
import net.neoforged.neoforge.network.PacketDistributor;

// Montaria no cliente (01/12): toque duplo no W pede o galope (o servidor decide - Gallop); guarda o folego que o
// servidor manda (o HUD mostra no anel) e faz a montaria BUFAR (vapor pelo nariz + som) com o folego baixo/cansada.
@EventBusSubscriber(modid = BinosVanillaMod.MOD_ID, value = Dist.CLIENT)
public final class MountClient {
    private MountClient() {}

    private static float breath = 1f;
    private static boolean tired, gallop, want, lastDown;
    private static int mountId = -1;
    private static long lastTap, nextSnort;

    public static float breath() { return breath; }
    public static boolean tired() { return tired; }
    public static boolean galloping() { return gallop; }

    public static void receive(MountBreathPayload p) {
        mountId = p.entity();
        breath = p.breath();
        tired = p.tired();
        gallop = p.gallop();
    }

    @SubscribeEvent
    public static void onTick(ClientTickEvent.Post e) {
        Minecraft mc = Minecraft.getInstance();
        LocalPlayer p = mc.player;
        Entity v = p == null ? null : p.getVehicle();
        Mounts.Spec spec = Mounts.of(v);
        if (v == null || !spec.breath() || mc.getConnection() == null) {
            if (want) setWant(false);
            breath = 1f; tired = false; gallop = false; mountId = -1;
            return;
        }
        if (v.getId() != mountId) { breath = 1f; tired = false; gallop = false; }
        // toque duplo no W (o segundo toque em ate 0,3 s) = galope enquanto segurar
        boolean down = mc.options.keyUp.isDown() && mc.screen == null;
        long now = Util.getMillis();
        if (spec.gallop() && down && !lastDown) {
            if (now - lastTap < 300) setWant(true);
            lastTap = now;
        }
        if (!down && want) setWant(false);
        lastDown = down;
        // bufando: folego baixo ou cansada
        if ((tired || breath < 0.3f) && now > nextSnort) {
            nextSnort = now + 900 + p.getRandom().nextInt(700);
            float yaw = v.getYRot() * Mth.DEG_TO_RAD;
            Vec3 fwd = new Vec3(-Mth.sin(yaw), 0, Mth.cos(yaw));
            Vec3 nose = v.position().add(fwd.scale(v.getBbWidth() * 0.5 + 0.55)).add(0, v.getEyeHeight() - 0.2, 0);
            for (int i = 0; i < 4; i++)
                mc.level.addParticle(ParticleTypes.POOF, nose.x, nose.y, nose.z,
                        fwd.x * 0.06 + (p.getRandom().nextFloat() - 0.5f) * 0.02, 0.01 + p.getRandom().nextFloat() * 0.02,
                        fwd.z * 0.06 + (p.getRandom().nextFloat() - 0.5f) * 0.02);
            mc.level.playLocalSound(nose.x, nose.y, nose.z, SoundEvents.HORSE_BREATHE, SoundSource.NEUTRAL, 0.7f, 0.85f + p.getRandom().nextFloat() * 0.2f, false);
        }
    }

    private static void setWant(boolean on) {
        want = on;
        if (Minecraft.getInstance().getConnection() != null) PacketDistributor.sendToServer(new GallopPayload(on));
    }
}
