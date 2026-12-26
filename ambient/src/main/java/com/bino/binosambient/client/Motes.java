package com.bino.binosambient.client;

import com.bino.binosambient.AmbientConfig;
import com.mojang.blaze3d.vertex.VertexConsumer;
import net.minecraft.client.Camera;
import net.minecraft.client.Minecraft;
import net.minecraft.client.multiplayer.ClientLevel;
import net.minecraft.client.particle.ParticleRenderType;
import net.minecraft.client.particle.TextureSheetParticle;
import net.minecraft.client.renderer.texture.TextureAtlas;
import net.minecraft.client.renderer.texture.TextureAtlasSprite;
import net.minecraft.core.BlockPos;
import net.minecraft.util.Mth;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.LeavesBlock;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.phys.Vec3;
import org.joml.Quaternionf;

// Particulas soltas: vaga-lume, anel na agua, areia no vento e folha caindo.
// Tambem sem registro: a imagem sai direto do atlas de particulas, que junta a pasta textures/particle de todo mod.
final class Motes {
    private Motes() {}

    private static void add(Mote m) { Minecraft.getInstance().particleEngine.add(m); }

    static void firefly(ClientLevel level, double x, double y, double z, int color) { add(new Firefly(level, x, y, z, color)); }

    static void ring(ClientLevel level, double x, double y, double z, float size) { add(new Ring(level, x, y, z, size)); }

    static void dust(ClientLevel level, double x, double y, double z, Vec3 v, int color, float size, int life) { add(new Dust(level, x, y, z, v, color, size, life)); }

    /** folhas que se soltam quando um passaro pousa ou sai do galho */
    static void shake(ClientLevel level, BlockPos p, float amount) {
        if (AmbientConfig.leaves()) for (int i = 0; i < 1 + amount * 4; i++) leaf(level, p, level.random.nextGaussian() * 0.05, level.random.nextGaussian() * 0.05, amount > 0.4f);
    }

    /** uma folha deste bloco, com a cor dele; top = solta por cima. Nada acontece se nao for folha que cai */
    static void leaf(ClientLevel level, BlockPos p, double vx, double vz, boolean top) {
        BlockState s = level.getBlockState(p);
        if (!(s.getBlock() instanceof LeavesBlock) || s.is(Blocks.CHERRY_LEAVES)) return;   // a cerejeira ja solta petalas no jogo
        if (!top && !level.getBlockState(p.below()).isAir()) return;
        int c = Minecraft.getInstance().getBlockColors().getColor(s, level, p, 0);
        if (c == -1) c = 0x6F9234;
        double y = top ? p.getY() + 1.05 : p.getY() - 0.05;
        add(new Leaf(level, p.getX() + level.random.nextDouble(), y, p.getZ() + level.random.nextDouble(), vx, vz, c));
    }

    private abstract static class Mote extends TextureSheetParticle {
        final float seed = random.nextFloat() * 6.28f;

        Mote(ClientLevel level, double x, double y, double z, String image) {
            super(level, x, y, z);
            image(image);
        }

        final void image(String name) { setSprite(sprite(name)); }

        private static TextureAtlasSprite sprite(String name) {
            return ((TextureAtlas) Minecraft.getInstance().getTextureManager().getTexture(TextureAtlas.LOCATION_PARTICLES)).getSprite(Models.id(name));
        }

        final void tint(int c, float shade) { setColor(Math.min(1, (c >> 16 & 255) / 255f * shade), Math.min(1, (c >> 8 & 255) / 255f * shade), Math.min(1, (c & 255) / 255f * shade)); }

        /** true = ja sumiu */
        final boolean old() {
            xo = x; yo = y; zo = z;
            oRoll = roll;
            if (age++ < lifetime) return false;
            remove();
            return true;
        }

        final float edge(float ticks) { return Mth.clamp(Math.min(age, lifetime - age) / ticks, 0, 1); }

        @Override public ParticleRenderType getRenderType() { return ParticleRenderType.PARTICLE_SHEET_TRANSLUCENT; }
    }

    /** acende subindo, em J, e apaga descendo. O pisca corre pelo campo em ondas: cada um acende um pouco depois do vizinho */
    private static final class Firefly extends Mote {
        private static final int PERIOD = 92, LIT = 26;
        private final float late = random.nextFloat() * 14;
        private double dx, dz;

        Firefly(ClientLevel level, double x, double y, double z, int color) {
            super(level, x, y, z, "glow");
            tint(color, 0.9f + random.nextFloat() * 0.2f);
            lifetime = 260 + random.nextInt(260);
            quadSize = 0.15f + random.nextFloat() * 0.05f;
            alpha = 0;
            hasPhysics = false;   // no jogo, particula que encosta no chao trava para sempre
        }

        @Override
        public void tick() {
            if (old()) return;
            float k = Mth.positiveModulo(level.getGameTime() + late + (float) (x * 1.3 + z * 0.8), PERIOD) / LIT;   // 0 a 1 = aceso
            if (random.nextInt(30) == 0) { dx = random.nextGaussian() * 0.02; dz = random.nextGaussian() * 0.02; }
            double rise = k < 1 ? Mth.lerp(k, -0.012, 0.045) : -0.0045;
            xd += (dx * (k < 1 ? 1.6 : 1) - xd) * 0.12;
            yd += (rise - yd) * 0.25;
            zd += (dz * (k < 1 ? 1.6 : 1) - zd) * 0.12;
            move(xd, yd, zd);
            if (level.getBlockState(BlockPos.containing(x, y - 0.25, z)).blocksMotion()) { yd = 0.03; dx = -dx; dz = -dz; }
            alpha = (k < 1 ? Mth.sin(k * Mth.PI) * edge(20) : 0);
        }

        @Override protected int getLightColor(float pt) { return 0xF000F0; }
    }

    /** anel deitado na agua */
    private static final class Ring extends Mote {
        private final float wide;

        Ring(ClientLevel level, double x, double y, double z, float size) {
            super(level, x, y + 0.03, z, "ring_0");
            wide = size;
            lifetime = 24;
            alpha = 0.8f;
        }

        @Override
        public void tick() {
            if (old()) return;
            image("ring_" + Math.min(3, age * 4 / lifetime));
            alpha = 0.8f * (1 - age / (float) lifetime);
        }

        @Override public float getQuadSize(float pt) { return wide * (0.5f + (age + pt) / lifetime * 1.4f); }

        @Override
        public void render(VertexConsumer buffer, Camera camera, float pt) {   // os dois lados: da para ver de dentro da agua
            renderRotatedQuad(buffer, camera, new Quaternionf().rotationX(-Mth.HALF_PI), pt);
            renderRotatedQuad(buffer, camera, new Quaternionf().rotationX(Mth.HALF_PI), pt);
        }
    }

    private static final class Dust extends Mote {
        private final float strong;

        Dust(ClientLevel level, double x, double y, double z, Vec3 v, int color, float size, int life) {
            super(level, x, y, z, "dust");
            xd = v.x; yd = v.y; zd = v.z;
            tint(color, 0.95f + random.nextFloat() * 0.15f);
            quadSize = size * (0.7f + random.nextFloat() * 0.6f);
            lifetime = life + random.nextInt(life / 2 + 1);
            strong = 0.35f + random.nextFloat() * 0.25f;
            alpha = 0;
            hasPhysics = false;
        }

        @Override
        public void tick() {
            if (old()) return;
            alpha = strong * edge(8);
            yd *= 0.96;
            quadSize *= 1.01f;
            move(xd, yd, zd);
        }
    }

    /** cai girando de um lado para o outro, pousa, fica um pouco e some */
    private static final class Leaf extends Mote {
        private final float sway = 0.07f + random.nextFloat() * 0.05f;

        Leaf(ClientLevel level, double x, double y, double z, double vx, double vz, int color) {
            super(level, x, y, z, "leaf_" + level.random.nextInt(3));
            xd = vx; zd = vz;
            tint(color, 0.95f + random.nextFloat() * 0.3f);
            quadSize = 0.07f + random.nextFloat() * 0.04f;
            lifetime = 320 + random.nextInt(120);
            roll = oRoll = random.nextFloat() * 6.28f;
            setSize(0.1f, 0.05f);
        }

        @Override
        public void tick() {
            if (old()) return;
            alpha = edge(12);
            if (onGround) { lifetime = Math.min(lifetime, age + 50 + random.nextInt(60)); xd = zd = 0; move(0, -0.01, 0); return; }
            float s = Mth.sin(age * sway + seed);
            xd += (Wind.dir.x * Wind.strength * 0.10 + s * 0.03 - xd) * 0.08;
            zd += (Wind.dir.z * Wind.strength * 0.10 + Mth.cos(age * sway * 0.8f + seed) * 0.03 - zd) * 0.08;
            yd += (-0.03 - Math.abs(s) * 0.025 - yd) * 0.1;
            roll += Mth.cos(age * sway + seed) * 0.09f;
            move(xd, yd, zd);
        }
    }
}
