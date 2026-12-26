package com.bino.binosambient.client;

import net.minecraft.client.multiplayer.ClientLevel;
import net.minecraft.core.particles.ParticleTypes;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.util.Mth;
import net.minecraft.world.phys.Vec3;

// Peixe que pula: sai da agua num arco, cai com respingo e aneis, e as vezes pula de novo logo adiante.
final class Fish extends Critter {
    private final ResourceLocation look;
    private final float scale;
    private final double surface;
    private int again;

    Fish(ClientLevel level, double x, double surface, double z, String kind) {
        super(level, x, surface - 0.4, z);
        look = Models.texture("fish_" + kind);
        this.surface = surface;
        scale = (kind.equals("salmon") ? 0.95f : kind.equals("tropical") ? 0.55f : 0.65f) * (0.85f + r.nextFloat() * 0.4f);
        again = r.nextInt(4) == 0 ? 1 + r.nextInt(2) : 0;
        jump(r.nextDouble() * 6.28);
    }

    private void jump(double a) {
        double far = 0.07 + r.nextDouble() * 0.08;
        v = new Vec3(Math.cos(a) * far, 0.27 + r.nextDouble() * 0.10, Math.sin(a) * far);
        yaw = yawO = (float) (Mth.atan2(-v.x, v.z) * Mth.RAD_TO_DEG);
        climb = climbO = 70;
    }

    @Override
    void tick() {
        boolean under = y < surface;
        v = v.scale(0.99).add(0, -0.038, 0);
        move();
        climb = (float) (Mth.atan2(v.y, v.horizontalDistance()) * Mth.RAD_TO_DEG);
        bank = Mth.sin(age * 0.35f + seed) * 22;
        if (under != y < surface) splash(under ? 0.5f : 1);
        if (y > surface - 0.6 || v.y > 0) return;
        if (again-- > 0 && !Double.isNaN(Ground.water(level, x + v.x * 20, z + v.z * 20, 2))) jump(Mth.atan2(v.z, v.x));
        else gone = true;
    }

    private void splash(float k) {
        Motes.ring(level, x, surface, z, 0.55f * scale + 0.2f * k);
        for (int i = 0; i < 8 * k + 3; i++)
            level.addParticle(ParticleTypes.SPLASH, x + r.nextGaussian() * 0.12, surface + 0.05, z + r.nextGaussian() * 0.12, r.nextGaussian() * 0.06, 0.12 * k, r.nextGaussian() * 0.06);
        level.playLocalSound(x, surface, z, SoundEvents.FISHING_BOBBER_SPLASH, Soundscape.SOURCE, 0.10f + 0.14f * k * scale, 1.2f + r.nextFloat() * 0.5f, true);
    }

    @Override Models.Model model() { return Models.get("fish"); }
    @Override ResourceLocation texture() { return look; }
    @Override float size(float pt) { return scale; }
    @Override double range() { return 64; }
    @Override boolean thin() { return true; }

    @Override
    void pose(Models.Model m, float pt) {
        float w = Mth.sin((age + pt) * 1.3f);
        m.part("tail").yRot = w * 0.6f;
        m.part("body").yRot = -w * 0.15f;
    }
}
