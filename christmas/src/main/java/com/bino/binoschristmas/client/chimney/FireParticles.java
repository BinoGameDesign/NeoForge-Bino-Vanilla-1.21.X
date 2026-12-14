package com.bino.binoschristmas.client.chimney;

import com.bino.binoschristmas.BinosChristmas;
import com.bino.binoschristmas.ChristmasRegistry;
import net.minecraft.client.multiplayer.ClientLevel;
import net.minecraft.client.particle.Particle;
import net.minecraft.client.particle.ParticleProvider;
import net.minecraft.client.particle.ParticleRenderType;
import net.minecraft.client.particle.SpriteSet;
import net.minecraft.client.particle.TextureSheetParticle;
import net.minecraft.core.particles.SimpleParticleType;
import net.neoforged.api.distmarker.Dist;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.fml.common.EventBusSubscriber;
import net.neoforged.neoforge.client.event.RegisterParticleProvidersEvent;

// (14/12) Particulas da lareira acesa:
//  - fireplace_flame: foguinho que sobe devagar dentro da boca, passando pelos quadros da animacao
//    (textures/particle/fireplace_flame_0..N, do Bino) e encolhendo; brilha no escuro;
//  - fireplace_spark: faisca (textura do Bino) que pula para fora nos estalos da madeira, cai em arco, quica e apaga
//    avermelhando.
@EventBusSubscriber(modid = BinosChristmas.MOD_ID, value = Dist.CLIENT, bus = EventBusSubscriber.Bus.MOD)
public final class FireParticles {
    private FireParticles() {}

    @SubscribeEvent
    public static void register(RegisterParticleProvidersEvent e) {
        e.registerSpriteSet(ChristmasRegistry.FIREPLACE_FLAME.get(), Flame.Provider::new);
        e.registerSpriteSet(ChristmasRegistry.FIREPLACE_SPARK.get(), Spark.Provider::new);
    }

    static class Flame extends TextureSheetParticle {
        private final SpriteSet sprites;
        Flame(ClientLevel l, double x, double y, double z, double vx, double vy, double vz, SpriteSet s) {
            super(l, x, y, z, vx, vy, vz);
            sprites = s;
            xd = vx; yd = vy; zd = vz;
            quadSize = 0.07f + random.nextFloat() * 0.05f;
            lifetime = 10 + random.nextInt(8);
            hasPhysics = false;
            setSpriteFromAge(s);
        }
        @Override public void tick() {
            super.tick();
            if (!removed) setSpriteFromAge(sprites);
        }
        @Override public float getQuadSize(float pt) { float t = (age + pt) / lifetime; return quadSize * (1f - t * t * 0.6f); }
        @Override public int getLightColor(float pt) { return 0xF000F0; }
        @Override public ParticleRenderType getRenderType() { return ParticleRenderType.PARTICLE_SHEET_TRANSLUCENT; }
        record Provider(SpriteSet s) implements ParticleProvider<SimpleParticleType> {
            @Override public Particle createParticle(SimpleParticleType t, ClientLevel l, double x, double y, double z, double vx, double vy, double vz) {
                return new Flame(l, x, y, z, vx, vy, vz, s);
            }
        }
    }

    static class Spark extends TextureSheetParticle {
        private int bounces;
        Spark(ClientLevel l, double x, double y, double z, double vx, double vy, double vz, SpriteSet s) {
            super(l, x, y, z, vx, vy, vz);
            pickSprite(s);
            xd = vx; yd = vy; zd = vz;
            quadSize = 0.035f + random.nextFloat() * 0.02f;   // textura do Bino: 8x8 com a faisca de 4x4 no meio
            lifetime = 14 + random.nextInt(18);
            gravity = 0.9f;
            friction = 0.96f;
            hasPhysics = true;
            color(0f);
        }
        private void color(float t) {   // a textura ja e colorida (do Bino): so vai avermelhando e escurecendo ao apagar
            rCol = 1f - t * 0.25f;
            gCol = 1f - t * 0.6f;
            bCol = 1f - t * 0.8f;
        }
        @Override public void tick() {
            super.tick();
            if (removed) return;
            if (onGround && bounces++ < 1) { yd = 0.05; xd *= 0.5; zd *= 0.5; onGround = false; }   // quica uma vez
            float t = (float) age / lifetime;
            color(t);
            alpha = t > 0.75f ? (1f - t) / 0.25f : 1f;
        }
        @Override public int getLightColor(float pt) { return 0xF000F0; }
        @Override public ParticleRenderType getRenderType() { return ParticleRenderType.PARTICLE_SHEET_TRANSLUCENT; }
        record Provider(SpriteSet s) implements ParticleProvider<SimpleParticleType> {
            @Override public Particle createParticle(SimpleParticleType t, ClientLevel l, double x, double y, double z, double vx, double vy, double vz) {
                return new Spark(l, x, y, z, vx, vy, vz, s);
            }
        }
    }
}
