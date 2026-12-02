package com.bino.binosnatural.client;

import com.bino.binosnatural.BinosNatural;
import com.bino.binosnatural.NaturalConfig;
import com.bino.binosnatural.NaturalParticles;
import com.bino.binosnatural.ocean.Waves;
import net.minecraft.client.Camera;
import net.minecraft.client.Minecraft;
import net.minecraft.client.multiplayer.ClientLevel;
import net.minecraft.core.particles.ParticleTypes;
import net.minecraft.util.RandomSource;
import net.minecraft.world.entity.vehicle.Boat;
import net.minecraft.world.phys.Vec3;
import net.neoforged.api.distmarker.Dist;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.fml.common.EventBusSubscriber;
import net.neoforged.neoforge.client.event.ClientTickEvent;

// Respingos do mar (02/12): "a onda quebrando" do Sea of Thieves e' a crista pontuda + espuma + respingo.
//  - Cristas: a cada tick sorteia pontos na frente da camera (ate ~40 blocos); onde a crista esta apertando (quase
//    quebrando) solta borrifos brancos (particula nossa, v3; antes era a nuvem do jogo, que ficava enorme e quadrada). Mais pontos e mais respingo na tempestade.
//  - Barcos: gotas na proa quando o barco anda rapido e um estouro quando ele cai de uma onda na agua.
@EventBusSubscriber(modid = BinosNatural.MOD_ID, value = Dist.CLIENT)
public final class OceanSpray {
    private OceanSpray() {}

    @SubscribeEvent
    public static void onTick(ClientTickEvent.Post e) {
        Minecraft mc = Minecraft.getInstance();
        ClientLevel level = mc.level;
        if (level == null || mc.player == null || mc.isPaused() || !NaturalConfig.waves()) return;
        Waves.State s = Waves.state(level, 0f);
        if (!s.active || s.height < 0.6) return;
        Camera cam = mc.gameRenderer.getMainCamera();
        Vec3 c = cam.getPosition();
        int sea = level.getSeaLevel();
        if (Math.abs(c.y - sea) > 48) return;
        RandomSource r = level.random;
        double max = Waves.crestMax(s);
        double thr = 0.62 - 0.3 * s.storm;
        int tries = 8 + (int) (s.storm * 28);
        double yaw = Math.toRadians(cam.getYRot());
        for (int t = 0; t < tries; t++) {
            double a = yaw + (r.nextDouble() - 0.5) * Math.toRadians(150);
            double dist = 3 + r.nextDouble() * 38;
            double x = c.x - Math.sin(a) * dist, z = c.z + Math.cos(a) * dist;
            double ca = Waves.columnAmp(level, x, z);
            if (ca < 0.35) continue;
            if (Waves.crest(s, x, z, ca) / (max * ca) < thr) continue;
            double y = Waves.surface(level, x, z, 0f);
            if (Double.isNaN(y)) continue;
            int n = 2 + (int) (s.storm * 5);
            for (int k = 0; k < n; k++)
                level.addParticle(NaturalParticles.SEA_SPRAY.get(), x + r.nextGaussian() * 0.5, y + 0.1, z + r.nextGaussian() * 0.5,
                        s.windX * 0.06 + r.nextGaussian() * 0.03, 0.08 + r.nextDouble() * 0.1, s.windZ * 0.06 + r.nextGaussian() * 0.03);
        }
        // barcos perto
        for (Boat b : level.getEntitiesOfClass(Boat.class, mc.player.getBoundingBox().inflate(40))) {
            double surf = Waves.surface(level, b.getX(), b.getZ(), 0f);
            if (Double.isNaN(surf) || Math.abs(b.getY() + 0.12 - surf) > 0.9) continue;
            Vec3 v = b.getDeltaMovement();
            double sp = v.horizontalDistance();
            Vec3 dir = sp > 1e-3 ? new Vec3(v.x / sp, 0, v.z / sp) : Vec3.directionFromRotation(0, b.getYRot());
            double bx = b.getX() + dir.x * 1.2, bz = b.getZ() + dir.z * 1.2;
            if (sp > 0.18 && r.nextFloat() < sp * 1.6) {
                for (int k = 0; k < 3; k++)
                    level.addParticle(NaturalParticles.SEA_SPRAY.get(), bx + r.nextGaussian() * 0.3, surf + 0.15, bz + r.nextGaussian() * 0.3,
                            dir.x * 0.08 + r.nextGaussian() * 0.04, 0.12 + r.nextDouble() * 0.08, dir.z * 0.08 + r.nextGaussian() * 0.04);
            }
            if (v.y < -0.14) {   // caiu da onda: estouro
                for (int k = 0; k < 10; k++)
                    level.addParticle(NaturalParticles.SEA_SPRAY.get(), bx + r.nextGaussian() * 0.6, surf + 0.15, bz + r.nextGaussian() * 0.6,
                            r.nextGaussian() * 0.08, 0.15 + r.nextDouble() * 0.12, r.nextGaussian() * 0.08);
                for (int k = 0; k < 4; k++)
                    level.addParticle(ParticleTypes.SPLASH, bx + r.nextGaussian() * 0.6, surf + 0.2, bz + r.nextGaussian() * 0.6, 0, 0.2, 0);
            }
        }
    }
}
