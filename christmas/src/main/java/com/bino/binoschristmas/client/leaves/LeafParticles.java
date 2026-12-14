package com.bino.binoschristmas.client.leaves;

import com.bino.binoschristmas.BinosChristmas;
import com.bino.binoschristmas.ChristmasRegistry;
import com.bino.binoschristmas.leaves.FallenLeavesBlock;
import com.bino.binoschristmas.leaves.LeafKind;
import net.minecraft.client.Minecraft;
import net.minecraft.client.multiplayer.ClientLevel;
import net.minecraft.client.particle.Particle;
import net.minecraft.client.particle.ParticleProvider;
import net.minecraft.client.particle.ParticleRenderType;
import net.minecraft.client.particle.SpriteSet;
import net.minecraft.client.particle.TextureSheetParticle;
import net.minecraft.client.renderer.BiomeColors;
import net.minecraft.core.BlockPos;
import net.minecraft.core.particles.SimpleParticleType;
import net.minecraft.util.Mth;
import net.minecraft.util.RandomSource;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.level.BlockAndTintGetter;
import net.minecraft.world.level.FoliageColor;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.phys.Vec3;
import net.neoforged.api.distmarker.Dist;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.fml.common.EventBusSubscriber;
import net.neoforged.neoforge.client.event.RegisterColorHandlersEvent;
import net.neoforged.neoforge.client.event.RegisterParticleProvidersEvent;
import org.jetbrains.annotations.Nullable;

// (14/12) Folhinhas: caindo das folhas (LeavesFallMixin), levantadas pelos passos e pelo vento nas folhas caidas.
// Cor = a mesma da folha de onde vieram. Caem balancando, seguem o vento do inverno (mais forte na tempestade),
// pousam e ficam um pouco no chao antes de sumir.
@EventBusSubscriber(modid = BinosChristmas.MOD_ID, value = Dist.CLIENT, bus = EventBusSubscriber.Bus.MOD)
public final class LeafParticles {
    private LeafParticles() {}

    private static SpriteSet sprites;

    @SubscribeEvent
    public static void register(RegisterParticleProvidersEvent e) {
        e.registerSpriteSet(ChristmasRegistry.FALLING_LEAF.get(), s -> { sprites = s; return new Provider(s); });
    }

    @SubscribeEvent
    public static void colors(RegisterColorHandlersEvent.Block e) {
        e.register((st, level, pos, tint) -> color(st.getValue(FallenLeavesBlock.KIND), level, pos), ChristmasRegistry.FALLEN_LEAVES.get());
    }

    public static int color(LeafKind k, @Nullable BlockAndTintGetter level, @Nullable BlockPos pos) {
        return switch (k) {
            case SPRUCE -> FoliageColor.getEvergreenColor();
            case BIRCH -> FoliageColor.getBirchColor();
            case MANGROVE -> FoliageColor.getMangroveColor();
            case AZALEA -> 0x6F9234;
            default -> level != null && pos != null ? BiomeColors.getAverageFoliageColor(level, pos) : FoliageColor.getDefaultColor();
        };
    }

    // cor da folha (bloco de folhas do jogo): a do proprio jogo (bioma), ou fixa para as sem cor de bioma
    static int leafColor(BlockState leaves, Level level, BlockPos pos) {
        LeafKind k = LeafKind.of(leaves.getBlock());
        if (k == LeafKind.AZALEA) return 0x6F9234;
        int c = Minecraft.getInstance().getBlockColors().getColor(leaves, level, pos, 0);
        return c == -1 ? 0x59AE30 : c;
    }

    // ---------------------------------------------------------------- quem chama
    // folha do jogo (animateTick): de vez em quando solta uma folhinha por baixo; com vento forte, bem mais
    public static void fromLeaves(BlockState s, Level level, BlockPos pos, RandomSource r) {
        if (sprites == null || LeafKind.of(s.getBlock()) == null) return;
        float wind = (float) com.bino.binoschristmas.winter.client.WinterClient.wind().length() / 0.22f;   // ~0.1 calmo .. ~1 tempestade
        float chance = 0.012f + 0.06f * Mth.clamp(wind, 0, 1.2f);
        if (r.nextFloat() > chance) return;
        BlockPos below = pos.below();
        if (!level.getBlockState(below).isAir()) return;
        spawn(level, pos.getX() + r.nextDouble(), pos.getY() - 0.05, pos.getZ() + r.nextDouble(), 0, -0.02, 0, leafColor(s, level, pos), false);
    }

    // passos: andando por cima, levanta folhinhas
    public static void kick(BlockState s, Level level, BlockPos pos, Entity e) {
        if (sprites == null) return;
        Vec3 v = e.getDeltaMovement();
        double sp = v.horizontalDistance();
        if (sp < 0.03 || level.random.nextFloat() > 0.25f + sp * 2) return;
        int c = color(s.getValue(FallenLeavesBlock.KIND), level, pos);
        int n = 1 + level.random.nextInt(e.isSprinting() ? 3 : 2);
        for (int i = 0; i < n; i++)
            spawn(level, e.getX() + (level.random.nextDouble() - 0.5) * 0.6, pos.getY() + 0.1, e.getZ() + (level.random.nextDouble() - 0.5) * 0.6,
                    v.x * 0.6 + (level.random.nextDouble() - 0.5) * 0.08, 0.12 + level.random.nextDouble() * 0.1, v.z * 0.6 + (level.random.nextDouble() - 0.5) * 0.08, c, true);
    }

    // chuva/tempestade: o vento arranca folhinhas do chao
    public static void gust(BlockState s, Level level, BlockPos pos, RandomSource r) {
        if (sprites == null) return;
        Vec3 w = com.bino.binoschristmas.winter.client.WinterClient.wind();
        float k = (float) w.length() / 0.22f;
        if (r.nextFloat() > 0.05f + 0.35f * Mth.clamp(k - 0.3f, 0, 1)) return;
        spawn(level, pos.getX() + r.nextDouble(), pos.getY() + 0.1, pos.getZ() + r.nextDouble(), w.x * 3, 0.08 + r.nextDouble() * 0.12 * k, w.z * 3,
                color(s.getValue(FallenLeavesBlock.KIND), level, pos), true);
    }

    static void spawn(Level level, double x, double y, double z, double vx, double vy, double vz, int color, boolean kicked) {
        if (!(level instanceof ClientLevel cl)) return;
        Minecraft.getInstance().particleEngine.add(new Leaf(cl, x, y, z, vx, vy, vz, sprites, color, kicked));
    }

    // ---------------------------------------------------------------- a particula
    static class Leaf extends TextureSheetParticle {
        private final float swayPhase = random.nextFloat() * 6.28f, swaySpeed = 0.06f + random.nextFloat() * 0.06f;
        private float spin = (random.nextFloat() - 0.5f) * 0.25f;
        private final boolean kicked;
        private int grounded = -1;

        Leaf(ClientLevel level, double x, double y, double z, double vx, double vy, double vz, SpriteSet s, int color, boolean kicked) {
            super(level, x, y, z);
            pickSprite(s);
            xd = vx; yd = vy; zd = vz;
            this.kicked = kicked;
            float shade = 0.85f + random.nextFloat() * 0.2f;   // umas mais claras, outras mais escuras
            rCol = Math.min(1, (color >> 16 & 255) / 255f * shade);
            gCol = Math.min(1, (color >> 8 & 255) / 255f * shade);
            bCol = Math.min(1, (color & 255) / 255f * shade);
            quadSize = 0.06f + random.nextFloat() * 0.05f;
            lifetime = 260 + random.nextInt(140);
            gravity = 0;
            hasPhysics = true;
            roll = random.nextFloat() * 6.28f;
        }

        @Override
        public void tick() {
            xo = x; yo = y; zo = z;
            oRoll = roll;
            if (age++ >= lifetime) { remove(); return; }
            if (onGround) {   // pousou: fica parada um tempo e some
                if (grounded < 0) { grounded = age; lifetime = Math.min(lifetime, age + 60 + random.nextInt(60)); }
                xd *= 0.5; zd *= 0.5;
                Vec3 w = com.bino.binoschristmas.winter.client.WinterClient.wind();
                if (w.length() > 0.12 && random.nextFloat() < 0.02f) { yd = 0.08; xd = w.x * 3; zd = w.z * 3; onGround = false; }   // rajada levanta de novo
                else { move(0, -0.01, 0); fade(); return; }
            }
            roll += spin;
            Vec3 w = com.bino.binoschristmas.winter.client.WinterClient.wind();
            float sway = Mth.sin(age * swaySpeed + swayPhase);
            // cai balancando de um lado para o outro, como folha de verdade; o vento empurra
            xd += (w.x * 1.4 - xd) * 0.05 + sway * 0.006;
            zd += (w.z * 1.4 - zd) * 0.05 + Mth.cos(age * swaySpeed + swayPhase) * 0.004;
            yd += ((kicked ? -0.06 : -0.035 - Math.abs(sway) * 0.01) - yd) * (kicked ? 0.08 : 0.06);
            spin += (random.nextFloat() - 0.5f) * 0.02f;
            move(xd, yd, zd);
            fade();
        }

        private void fade() { alpha = age > lifetime - 20 ? (lifetime - age) / 20f : 1f; }

        @Override public ParticleRenderType getRenderType() { return ParticleRenderType.PARTICLE_SHEET_TRANSLUCENT; }
    }

    record Provider(SpriteSet sprites) implements ParticleProvider<SimpleParticleType> {
        @Override
        public Particle createParticle(SimpleParticleType t, ClientLevel level, double x, double y, double z, double vx, double vy, double vz) {
            return new Leaf(level, x, y, z, vx, vy, vz, sprites, 0x59AE30, false);
        }
    }
}
