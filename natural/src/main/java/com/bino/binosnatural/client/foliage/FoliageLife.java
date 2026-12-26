package com.bino.binosnatural.client.foliage;

import com.bino.binosnatural.BinosNatural;
import com.bino.binosnatural.NaturalParticles;
import net.minecraft.client.multiplayer.ClientLevel;
import net.minecraft.client.particle.ParticleProvider;
import net.minecraft.client.particle.ParticleRenderType;
import net.minecraft.client.particle.SpriteSet;
import net.minecraft.client.particle.TextureSheetParticle;
import net.minecraft.core.BlockPos;
import net.minecraft.core.particles.SimpleParticleType;
import net.minecraft.util.Mth;
import net.minecraft.util.RandomSource;
import net.minecraft.world.level.block.GrassBlock;
import net.minecraft.world.level.levelgen.Heightmap;
import net.neoforged.api.distmarker.Dist;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.fml.ModList;
import net.neoforged.fml.common.EventBusSubscriber;
import net.neoforged.neoforge.client.event.RegisterParticleProvidersEvent;

// Vida em volta da grama (24/12): polen e sementes no vento, borboletas de dia, vaga-lumes a noite. Poucas de cada vez.
@EventBusSubscriber(modid = BinosNatural.MOD_ID, value = Dist.CLIENT)
public final class FoliageLife {
    private FoliageLife() {}

    /** o Ambient+ tem borboletas e vaga-lumes melhores: com ele, os daqui nao nascem */
    private static final boolean AMBIENT = ModList.get().isLoaded("binosambient");

    private static final int[] WINGS = {0xF4D35E, 0xF2F2EC, 0x7FB2F0, 0xF08A4B, 0xD98BD0};

    @SubscribeEvent
    public static void register(RegisterParticleProvidersEvent e) {
        for (Kind k : Kind.values()) e.registerSpriteSet(k.type(), s -> provider(k, s));
    }

    private static ParticleProvider<SimpleParticleType> provider(Kind k, SpriteSet s) {
        return (t, level, x, y, z, vx, vy, vz) -> new Mote(level, x, y, z, vx, vy, vz, k, s);
    }

    static void tick(ClientLevel level, BlockPos cam) {
        RandomSource r = level.random;
        long time = level.getDayTime() % 24000;
        boolean night = time > 13000 && time < 23000, day = time < 12000;
        if (level.getRainLevel(1f) > 0.1f || !level.dimensionType().hasSkyLight()) return;
        for (int i = 0; i < 3; i++) {
            int x = cam.getX() + r.nextInt(41) - 20, z = cam.getZ() + r.nextInt(41) - 20;
            int y = level.getHeight(Heightmap.Types.MOTION_BLOCKING_NO_LEAVES, x, z);
            if (Math.abs(y - cam.getY()) > 16) continue;
            BlockPos ground = new BlockPos(x, y - 1, z);
            if (!(level.getBlockState(ground).getBlock() instanceof GrassBlock)) continue;
            Flora f = Flora.of(level.getBlockState(ground), level.getBiome(ground), ground);
            if (f == null || f == Flora.SNOWY || f == Flora.COLD) continue;
            float roll = r.nextFloat();
            SimpleParticleType type = null;
            if (night) {
                if (f != Flora.SAVANNA && roll < (f == Flora.SWAMP ? 0.30f : 0.12f)) type = NaturalParticles.FIREFLY.get();
            } else if (day) {
                if (roll < (f == Flora.MEADOW ? 0.025f : f == Flora.SAVANNA ? 0 : 0.007f)) type = NaturalParticles.BUTTERFLY.get();
                else if (roll < 0.06f && (f == Flora.PLAINS || f == Flora.MEADOW)) type = NaturalParticles.FLUFF.get();
                else if (roll < 0.20f) type = NaturalParticles.POLLEN.get();
            }
            if (AMBIENT && (night || type == NaturalParticles.BUTTERFLY.get())) continue;
            if (type != null) level.addParticle(type, x + r.nextDouble(), y + 0.3 + r.nextDouble() * 1.2, z + r.nextDouble(), 0, 0, 0);
        }
    }

    enum Kind {
        BIT, POLLEN, FLUFF, FIREFLY, BUTTERFLY;

        SimpleParticleType type() {
            return switch (this) {
                case BIT -> NaturalParticles.GRASS_BIT.get();
                case POLLEN -> NaturalParticles.POLLEN.get();
                case FLUFF -> NaturalParticles.FLUFF.get();
                case FIREFLY -> NaturalParticles.FIREFLY.get();
                case BUTTERFLY -> NaturalParticles.BUTTERFLY.get();
            };
        }
    }

    private static final class Mote extends TextureSheetParticle {
        private final Kind kind;
        private final SpriteSet sprites;
        private final float phase = random.nextFloat() * 6.28f;
        private double goalX, goalY, goalZ;   // para onde o bichinho esta indo

        Mote(ClientLevel level, double x, double y, double z, double vx, double vy, double vz, Kind kind, SpriteSet sprites) {
            super(level, x, y, z);
            this.kind = kind;
            this.sprites = sprites;
            xd = vx; yd = vy; zd = vz;
            pickSprite(sprites);
            hasPhysics = true;
            gravity = 0;
            switch (kind) {
                case BIT -> { lifetime = 14 + random.nextInt(12); quadSize = 0.05f + random.nextFloat() * 0.03f; }
                case POLLEN -> { lifetime = 100 + random.nextInt(80); quadSize = 0.025f; setColor(1f, 0.93f, 0.60f); alpha = 0; }
                case FLUFF -> { lifetime = 180 + random.nextInt(120); quadSize = 0.07f; alpha = 0; }
                case FIREFLY -> { lifetime = 140 + random.nextInt(140); quadSize = 0.06f; setColor(0.85f, 1f, 0.35f); alpha = 0; }
                case BUTTERFLY -> {
                    lifetime = 300 + random.nextInt(300); quadSize = 0.11f;
                    int c = WINGS[random.nextInt(WINGS.length)];
                    setColor((c >> 16) / 255f, (c >> 8 & 255) / 255f, (c & 255) / 255f);
                }
            }
        }

        @Override
        public void tick() {
            xo = x; yo = y; zo = z;
            oRoll = roll;
            if (age++ >= lifetime) { remove(); return; }
            float edge = Math.min(1, Math.min(age, lifetime - age) / 20f);   // aparece e some devagar
            double wx = Wind.dirX * Wind.strength, wz = Wind.dirZ * Wind.strength;
            switch (kind) {
                case BIT -> { yd -= 0.012; xd = xd * 0.92 + wx * 0.01; zd = zd * 0.92 + wz * 0.01; roll += 0.3f; }
                case POLLEN -> { drift(wx * 0.10, Mth.sin(age * 0.07f + phase) * 0.006, wz * 0.10); alpha = 0.7f * edge; }
                case FLUFF -> { drift(wx * 0.22, 0.004 + Mth.sin(age * 0.05f + phase) * 0.012, wz * 0.22); roll = Mth.sin(age * 0.06f + phase) * 0.4f; alpha = 0.95f * edge; }
                case FIREFLY -> { wander(0.035, 1.5); alpha = edge * Math.max(0, Mth.sin(age * 0.09f + phase)); }
                case BUTTERFLY -> {
                    wander(0.075, 1.3);
                    yd += Mth.sin(age * 0.9f + phase) * 0.012;
                    setSprite(sprites.get(age / 2 % 2, 1));   // bate as asas
                    alpha = edge;
                }
            }
            move(xd, yd, zd);
            if (onGround && kind == Kind.BIT) { xd = 0; zd = 0; roll = oRoll; }
        }

        private void drift(double vx, double vy, double vz) {
            xd += (vx - xd) * 0.06; yd += (vy - yd) * 0.06; zd += (vz - zd) * 0.06;
        }

        // voa de ponto em ponto, sem sair de perto do chao
        private void wander(double speed, double high) {
            if (age % 25 == 1) {
                goalX = x + (random.nextDouble() - 0.5) * 6;
                goalZ = z + (random.nextDouble() - 0.5) * 6;
                goalY = level.getHeight(Heightmap.Types.MOTION_BLOCKING_NO_LEAVES, Mth.floor(goalX), Mth.floor(goalZ)) + 0.4 + random.nextDouble() * high;
            }
            double dx = goalX - x, dy = goalY - y, dz = goalZ - z, d = Math.max(0.5, Math.sqrt(dx * dx + dy * dy + dz * dz));
            drift(dx / d * speed, dy / d * speed, dz / d * speed);
        }

        @Override
        protected int getLightColor(float pt) { return kind == Kind.FIREFLY ? 0xF000F0 : super.getLightColor(pt); }

        @Override
        public ParticleRenderType getRenderType() {
            return kind == Kind.BIT || kind == Kind.BUTTERFLY ? ParticleRenderType.PARTICLE_SHEET_OPAQUE : ParticleRenderType.PARTICLE_SHEET_TRANSLUCENT;
        }
    }
}
