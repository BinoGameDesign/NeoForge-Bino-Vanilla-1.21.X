package com.bino.binosnatural.client;

import com.bino.binosnatural.BinosNatural;
import com.bino.binosnatural.NaturalConfig;
import com.bino.binosnatural.NaturalParticles;
import com.bino.binosnatural.ocean.Waves;
import net.minecraft.client.Camera;
import net.minecraft.client.Minecraft;
import net.minecraft.client.multiplayer.ClientLevel;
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
        shoreBreak(level, s, c, r, yaw);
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

            }
        }
    }

    // ---------------------------------------------------------------- (03/12) a onda da costa quebrando
    // As mesmas contas do shader (gen_ocean_shader.py): distancia ate a costa (mascara), fase da onda, trechos com e sem
    // crista. Onde a crista esta quebrando agora (na linha de quebra), um jato de respingos grandes para cima e para a
    // frente (em direcao a praia): de longe parece a onda batendo.
    private static final double K_SHORE = 0.3141593;
    private static final float[] M0 = new float[3], M1 = new float[3], M2 = new float[3], M3 = new float[3], M4 = new float[3];

    private static float fract(float v) { return v - (float) Math.floor(v); }

    private static float h21(float qx, float qy) {
        float px = fract(qx * 0.1031f), py = fract(qy * 0.1031f), pz = fract(qx * 0.1031f);
        float d = px * (py + 33.33f) + py * (pz + 33.33f) + pz * (px + 33.33f);
        px += d; py += d; pz += d;
        return fract((px + py) * pz);
    }

    private static float vnoise(float qx, float qy) {
        float ix = (float) Math.floor(qx), iy = (float) Math.floor(qy), fx = qx - ix, fy = qy - iy;
        fx = fx * fx * (3 - 2 * fx); fy = fy * fy * (3 - 2 * fy);
        float a = h21(ix, iy), b = h21(ix + 1, iy), c = h21(ix, iy + 1), d = h21(ix + 1, iy + 1);
        return (a + (b - a) * fx) + ((c + (d - c) * fx) - (a + (b - a) * fx)) * fy;
    }

    private static double smooth(double e0, double e1, double v) {
        double t = Math.max(0, Math.min(1, (v - e0) / (e1 - e0)));
        return t * t * (3 - 2 * t);
    }

    private static void shoreBreak(ClientLevel level, Waves.State s, Vec3 c, RandomSource r, double yaw) {
        double t = s.t;
        double w = Math.round(0.9 * Waves.LOOP / (Math.PI * 2)) * Math.PI * 2 / Waves.LOOP;   // = ShoreW do shader
        double breakD = 36 + 8 * s.storm;
        double shoreH = Math.min(2.8, 0.9 + 0.35 * s.height);
        double ax = Math.floor(c.x / 4096) * 4096, az = Math.floor(c.z / 4096) * 4096;
        int tries = 40 + (int) (s.storm * 40);
        for (int k = 0; k < tries; k++) {
            double a = yaw + (r.nextDouble() - 0.5) * Math.toRadians(170);
            double dist = 4 + r.nextDouble() * 90;
            double x = c.x - Math.sin(a) * dist, z = c.z + Math.cos(a) * dist;
            float[] m = OceanMask.sample(x, z, M0);
            if (m[0] < 0.12f) continue;
            double sd = m[2] * 255.0 / 2.0;
            if (sd < breakD - 3 || sd > breakD + 2.5) continue;   // so na linha de quebra
            float px = (float) (x - ax), pz = (float) (z - az);
            double crestN = smooth(0.3, 0.7, vnoise(px / 34f + (float) (t * 0.015), pz / 34f));
            if (crestN < 0.55) continue;   // trecho sem crista
            double sph = -(K_SHORE * sd + w * t) + 2.2 * (vnoise(px / 70f, pz / 70f) - 0.5);
            if (Math.sin(sph - 0.25) < 0.9) continue;   // a crista nao esta aqui agora
            // para onde a onda anda (em direcao a terra)
            float gx = OceanMask.sample(x + 1, z, M1)[2] - OceanMask.sample(x - 1, z, M2)[2];
            float gz = OceanMask.sample(x, z + 1, M3)[2] - OceanMask.sample(x, z - 1, M4)[2];
            double gl = Math.sqrt(gx * gx + gz * gz);
            if (gl < 1e-4) continue;
            double dx = -gx / gl, dz = -gz / gl;
            double base = Waves.surface(level, x, z, 0f);
            if (Double.isNaN(base)) continue;
            double y = base + shoreH * crestN * Math.sin(sph) * 0.8;
            int n = 5 + (int) (s.storm * 6 + shoreH * 2);
            for (int i = 0; i < n; i++) {
                double up = 0.22 + r.nextDouble() * 0.22 + s.storm * 0.12;
                double fw = 0.08 + r.nextDouble() * 0.12;
                level.addParticle(NaturalParticles.SEA_SPRAY.get(),
                        x + r.nextGaussian() * 0.9 - dz * r.nextGaussian() * 1.2, y + r.nextDouble() * 0.4, z + r.nextGaussian() * 0.9 + dx * r.nextGaussian() * 1.2,
                        dx * fw + r.nextGaussian() * 0.04, up, dz * fw + r.nextGaussian() * 0.04);
            }
        }
    }
}
