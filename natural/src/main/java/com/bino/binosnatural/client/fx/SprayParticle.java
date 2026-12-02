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

    protected SprayParticle(ClientLevel level, double x, double y, double z, double vx, double vy, double vz, SpriteSet sprites) {
        super(level, x, y, z, 0, 0, 0);
        this.sprites = sprites;
        this.xd = vx; this.yd = vy; this.zd = vz;
        this.friction = 0.9f;
        this.gravity = 0.35f;
        this.lifetime = 16 + random.nextInt(16);
        this.size0 = 0.12f + random.nextFloat() * 0.12f;
        this.quadSize = size0;
        float g = 0.92f + random.nextFloat() * 0.08f;
        setColor(g, g, g + 0.02f);
        setAlpha(0.9f);
        setSpriteFromAge(sprites);
    }

    @Override
    public void tick() {
        super.tick();
        if (removed) return;
        float k = (float) age / lifetime;
        quadSize = size0 * (1f + k * 2.2f);
        setAlpha(0.9f * (1f - k * k));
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
