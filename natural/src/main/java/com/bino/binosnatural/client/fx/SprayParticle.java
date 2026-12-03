package com.bino.binosnatural.client.fx;

import net.minecraft.client.multiplayer.ClientLevel;
import net.minecraft.client.particle.Particle;
import net.minecraft.client.particle.ParticleProvider;
import net.minecraft.client.particle.ParticleRenderType;
import net.minecraft.client.particle.SpriteSet;
import net.minecraft.client.particle.TextureSheetParticle;
import net.minecraft.core.particles.SimpleParticleType;

// Respingo do mar: um borrifo branco que sobe, abre, cai um pouco e some (4 quadros de textura nossa).
public class SprayParticle extends TextureSheetParticle {
    private final SpriteSet sprites;
    private final float size0;

    // (03/12) respingo novo: 6 quadros 16x16 (gotas que abrem e viram nevoa). Quanto mais forte o jato (velocidade
    // inicial), maior o respingo: o da quebra das ondas da costa sai grande, o da proa do barco pequeno.
    protected SprayParticle(ClientLevel level, double x, double y, double z, double vx, double vy, double vz, SpriteSet sprites) {
        super(level, x, y, z, 0, 0, 0);
        this.sprites = sprites;
        this.xd = vx; this.yd = vy; this.zd = vz;
        this.friction = 0.93f;
        this.gravity = 0.55f;
        double force = Math.sqrt(vx * vx + vy * vy + vz * vz);
        float big = (float) Math.min(1.0, Math.max(0.0, (force - 0.15) / 0.35));
        this.lifetime = 18 + random.nextInt(14) + (int) (big * 14);
        this.size0 = (0.14f + random.nextFloat() * 0.14f) * (1f + big * 2.6f);
        this.quadSize = size0;
        setColor(1f, 1f, 1f);
        setAlpha(0.95f);
        setSpriteFromAge(sprites);
    }

    @Override
    public void tick() {
        super.tick();
        if (removed) return;
        float k = (float) age / lifetime;
        quadSize = size0 * (1f + k * 1.6f);
        setAlpha(0.95f * (1f - (float) Math.pow(k, 1.5)));
        setSpriteFromAge(sprites);
    }

    @Override
    public ParticleRenderType getRenderType() { return ParticleRenderType.PARTICLE_SHEET_TRANSLUCENT; }

    public static class Provider implements ParticleProvider<SimpleParticleType> {
        private final SpriteSet sprites;
        public Provider(SpriteSet sprites) { this.sprites = sprites; }

        @Override
        public Particle createParticle(SimpleParticleType type, ClientLevel level, double x, double y, double z, double vx, double vy, double vz) {
            return new SprayParticle(level, x, y, z, vx, vy, vz, sprites);
        }
    }
}
