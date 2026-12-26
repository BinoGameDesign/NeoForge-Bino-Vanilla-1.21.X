package com.bino.binosnatural.client.water;

import net.minecraft.client.multiplayer.ClientLevel;
import net.minecraft.client.particle.ParticleRenderType;
import net.minecraft.client.particle.SpriteSet;
import net.minecraft.client.particle.TextureSheetParticle;
import net.minecraft.util.Mth;
import net.minecraft.world.phys.Vec3;

// Particulas da agua (26/12): o respingo voa e cai; o resto deita na superficie e desce com a correnteza.
final class WaterMote extends TextureSheetParticle {
    enum Kind { SPRAY, FOAM, BUBBLE, LEAF, TWIG }

    private final Kind kind;
    private final SpriteSet sprites;
    private final float size, yaw, spin;
    private float turn, lastTurn;

    WaterMote(ClientLevel level, double x, double y, double z, double vx, double vy, double vz, Kind kind, SpriteSet sprites) {
        super(level, x, y, z);
        this.kind = kind;
        this.sprites = sprites;
        xd = vx; yd = vy; zd = vz;
        yaw = random.nextFloat() * Mth.TWO_PI;
        spin = (random.nextFloat() - 0.5f) * 0.03f;
        hasPhysics = false;
        gravity = 0;
        switch (kind) {
            case SPRAY -> { lifetime = 12 + random.nextInt(10); size = 0.10f + random.nextFloat() * 0.10f + (float) Math.max(0, vy) * 1.6f; gravity = 0.45f; friction = 0.94f; }
            case FOAM -> { lifetime = 50 + random.nextInt(50); size = 0.18f + random.nextFloat() * 0.20f; }
            case BUBBLE -> { lifetime = 40 + random.nextInt(50); size = 0.05f + random.nextFloat() * 0.04f; }
            case LEAF -> { lifetime = 200 + random.nextInt(200); size = 0.09f + random.nextFloat() * 0.05f; }
            default -> { lifetime = 200 + random.nextInt(200); size = 0.16f + random.nextFloat() * 0.06f; }
        }
        quadSize = size;
        alpha = kind == Kind.SPRAY ? 0.85f : 0;
        if (kind == Kind.SPRAY) setSpriteFromAge(sprites);
        else pickSprite(sprites);
    }

    @Override
    public void tick() {
        if (kind == Kind.SPRAY) {
            super.tick();
            if (removed) return;
            float k = (float) age / lifetime;
            quadSize = size * (1 + k * 1.2f);
            alpha = 0.85f * (1 - k * k);
            setSpriteFromAge(sprites);
            return;
        }
        xo = x; yo = y; zo = z;
        lastTurn = turn;
        if (age++ >= lifetime) { remove(); return; }
        int bx = Mth.floor(x), bz = Mth.floor(z), top = WaterFx.surface(bx, bz);
        double water = top == Short.MIN_VALUE ? Double.NaN : WaterFx.top(level, bx, top, bz);
        if (Double.isNaN(water) || y - water > 12) {   // encostou na margem: para ali e some
            xd = zd = 0;
            lifetime = Math.min(lifetime, age + 20);
        } else {
            Vec3 f = WaterFx.flow(bx, bz);
            double speed = f == null ? 0 : 0.11;
            xd += ((f == null ? 0 : f.x * speed) - xd) * 0.12;
            zd += ((f == null ? 0 : f.z * speed) - zd) * 0.12;
            y += Mth.clamp(water + 0.02 - y, -0.35, 0.35);   // desce as quedas junto com a agua
        }
        double nx = x + xd, nz = z + zd;
        if (WaterFx.surface(Mth.floor(nx), Mth.floor(nz)) == Short.MIN_VALUE) { xd *= -0.2; zd *= -0.2; }   // bate na margem
        else { x = nx; z = nz; }
        setPos(x, y, z);
        turn += spin;
        float edge = Math.min(1, Math.min(age, lifetime - age) / 15f);
        alpha = edge * (kind == Kind.FOAM ? 0.6f : kind == Kind.BUBBLE ? 0.7f : 1);
        if (kind == Kind.FOAM) quadSize = size * (1 + 0.6f * age / lifetime);
    }

    /** deitado na agua, virado para cima */
    @Override
    public FacingCameraMode getFacingCameraMode() {
        if (kind == Kind.SPRAY) return FacingCameraMode.LOOKAT_XYZ;
        return (q, camera, pt) -> q.rotationY(yaw + Mth.lerp(pt, lastTurn, turn)).rotateX(-Mth.HALF_PI);
    }

    @Override
    public ParticleRenderType getRenderType() { return ParticleRenderType.PARTICLE_SHEET_TRANSLUCENT; }
}
