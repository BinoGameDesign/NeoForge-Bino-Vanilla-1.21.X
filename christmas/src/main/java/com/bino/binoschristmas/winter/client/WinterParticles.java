package com.bino.binoschristmas.winter.client;

import com.bino.binoschristmas.winter.Winter;
import com.bino.binoschristmas.winter.WinterGate;
import net.minecraft.client.multiplayer.ClientLevel;
import net.minecraft.client.particle.Particle;
import net.minecraft.client.particle.ParticleProvider;
import net.minecraft.client.particle.ParticleRenderType;
import net.minecraft.client.particle.SpriteSet;
import net.minecraft.client.particle.TextureSheetParticle;
import net.minecraft.core.particles.SimpleParticleType;
import net.minecraft.util.Mth;
import net.neoforged.api.distmarker.Dist;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.fml.common.EventBusSubscriber;
import net.neoforged.neoforge.client.event.RegisterParticleProvidersEvent;

// Particulas do inverno: floco de neve (4 desenhos, gira e balanca no vento) e baforada da respiracao (cresce e some)
@EventBusSubscriber(modid = WinterGate.MODID, value = Dist.CLIENT, bus = EventBusSubscriber.Bus.MOD)
public final class WinterParticles {
    private WinterParticles() {}

    @SubscribeEvent
    public static void register(RegisterParticleProvidersEvent e) {
        e.registerSpriteSet(Winter.SNOWFLAKE.get(), Flake.Provider::new);
        e.registerSpriteSet(Winter.BREATH.get(), Breath.Provider::new);
    }

    // floco: cai devagar, segue o vento com atraso, balanca; some ao tocar o chao
    static class Flake extends TextureSheetParticle {
        private final float swayPhase = random.nextFloat() * 6.28f, swaySpeed = 0.05f + random.nextFloat() * 0.08f;
        private final float spin = (random.nextFloat() - 0.5f) * 0.2f;

        Flake(ClientLevel level, double x, double y, double z, double vx, double vy, double vz, SpriteSet sprites) {
            super(level, x, y, z);
            pickSprite(sprites);
            xd = vx; yd = vy; zd = vz;
            quadSize = 0.035f + random.nextFloat() * 0.06f;
            lifetime = 120 + random.nextInt(80);
            gravity = 0;
            hasPhysics = true;
            alpha = 0.95f;
            roll = random.nextFloat() * 6.28f;
        }

        @Override
        public void tick() {
            xo = x; yo = y; zo = z;
            oRoll = roll;
            roll += spin;
            if (onGround && age < lifetime - 10) age = lifetime - 10;   // tocou o chao: some em meio segundo
            if (age++ >= lifetime) { remove(); return; }
            var w = WinterClient.wind;
            float sway = Mth.sin(age * swaySpeed + swayPhase) * 0.012f;
            xd += (w.x - xd) * 0.04 + sway;
            zd += (w.z - zd) * 0.04 + sway * 0.6;
            yd += (-0.045 - yd) * 0.05;
            move(xd, yd, zd);
            if (age > lifetime - 10) alpha = (lifetime - age) / 10f * 0.95f;
        }

        @Override public ParticleRenderType getRenderType() { return ParticleRenderType.PARTICLE_SHEET_TRANSLUCENT; }

        record Provider(SpriteSet sprites) implements ParticleProvider<SimpleParticleType> {
            @Override
            public Particle createParticle(SimpleParticleType t, ClientLevel level, double x, double y, double z, double vx, double vy, double vz) {
                return new Flake(level, x, y, z, vx, vy, vz, sprites);
            }
        }
    }

    // baforada: sai da boca, cresce e se desfaz em ~1 s
    static class Breath extends TextureSheetParticle {
        private final float start;

        Breath(ClientLevel level, double x, double y, double z, double vx, double vy, double vz, SpriteSet sprites) {
            super(level, x, y, z);
            pickSprite(sprites);
            xd = vx + (random.nextDouble() - 0.5) * 0.01; yd = vy; zd = vz + (random.nextDouble() - 0.5) * 0.01;
            start = 0.05f + random.nextFloat() * 0.04f;
            quadSize = start;
            lifetime = 18 + random.nextInt(10);
            gravity = -0.002f;
            hasPhysics = false;
            alpha = 0.55f;
            roll = random.nextFloat() * 6.28f;
            oRoll = roll;
        }

        @Override
        public void tick() {
            super.tick();
            xd *= 0.92; zd *= 0.92;
            float k = (float) age / lifetime;
            quadSize = start * (1 + k * 2.5f);
            alpha = 0.55f * (1 - k);
        }

        @Override public ParticleRenderType getRenderType() { return ParticleRenderType.PARTICLE_SHEET_TRANSLUCENT; }

        record Provider(SpriteSet sprites) implements ParticleProvider<SimpleParticleType> {
            @Override
            public Particle createParticle(SimpleParticleType t, ClientLevel level, double x, double y, double z, double vx, double vy, double vz) {
                return new Breath(level, x, y, z, vx, vy, vz, sprites);
            }
        }
    }
}
