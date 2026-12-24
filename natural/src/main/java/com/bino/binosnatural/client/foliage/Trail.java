package com.bino.binosnatural.client.foliage;

import com.bino.binosnatural.NaturalParticles;
import it.unimi.dsi.fastutil.longs.Long2ObjectMap;
import it.unimi.dsi.fastutil.longs.Long2ObjectOpenHashMap;
import net.minecraft.client.Minecraft;
import net.minecraft.client.ParticleStatus;
import net.minecraft.client.multiplayer.ClientLevel;
import net.minecraft.client.particle.Particle;
import net.minecraft.client.renderer.BiomeColors;
import net.minecraft.core.BlockPos;
import net.minecraft.util.Mth;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.item.ItemEntity;
import net.minecraft.world.entity.vehicle.VehicleEntity;
import net.minecraft.world.level.block.GrassBlock;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.Vec3;
import org.jetbrains.annotations.Nullable;

// Grama amassada (24/12): quem passa deita a grama para o lado e ela levanta devagar; explosao deita tudo em volta.
// Cada bloco tem 2x2 pedacos; cada pedaco guarda para onde deitou e quanto. So quando muda de verdade o pedaco do
// terreno e' refeito (Foliage.bend), entao grama parada nao custa nada.
final class Trail {
    private Trail() {}

    private static final int DX = 0, DZ = 1, AMOUNT = 2, SHOWN = 3, SIZE = 4;
    private static final double RANGE = 24;
    private static final int MAX = 6000;
    private static final Long2ObjectOpenHashMap<float[]> CELLS = new Long2ObjectOpenHashMap<>();

    static void clear() { CELLS.clear(); }

    /** quanto a grama esta deitada neste ponto: {dx, dz, quanto} em out; false = em pe */
    static boolean sample(double x, int y, double z, boolean wholeBlock, float[] out) {
        if (CELLS.isEmpty()) return false;
        int bx = Mth.floor(x), bz = Mth.floor(z);
        float[] c = CELLS.get(BlockPos.asLong(bx, y, bz));
        if (c == null) return false;
        int o = cell(x - bx, z - bz);
        if (wholeBlock) for (int i = 0; i < c.length; i += SIZE) if (c[i + SHOWN] > c[o + SHOWN]) o = i;   // planta do jogo: vale o pedaco mais amassado
        out[0] = c[o + DX]; out[1] = c[o + DZ]; out[2] = c[o + SHOWN];
        return out[2] > 0;
    }

    private static int cell(double fx, double fz) { return ((fx >= 0.5 ? 1 : 0) + (fz >= 0.5 ? 2 : 0)) * SIZE; }

    private static void press(double x, int y, double z, double dx, double dz, float amount, float speed) {
        int bx = Mth.floor(x), bz = Mth.floor(z);
        long key = BlockPos.asLong(bx, y, bz);
        float[] c = CELLS.get(key);
        if (c == null) {
            if (CELLS.size() >= MAX) return;
            CELLS.put(key, c = new float[4 * SIZE]);
        }
        int o = cell(x - bx, z - bz);
        if (c[o + AMOUNT] < 0.6f) {   // ja deitada: fica para o lado em que estava (nao fica girando embaixo de quem para)
            double len = Math.sqrt(dx * dx + dz * dz);
            if (len < 1e-4) { dx = 1; dz = 0; len = 1; }
            c[o + DX] = (float) (dx / len);
            c[o + DZ] = (float) (dz / len);
        }
        if (c[o + AMOUNT] < amount) c[o + AMOUNT] = Math.min(amount, c[o + AMOUNT] + speed);
    }

    static void tick(Minecraft mc, ClientLevel level, int recoverTicks) {
        Vec3 cam = mc.gameRenderer.getMainCamera().getPosition();
        for (Entity e : level.getEntities((Entity) null, AABB.ofSize(cam, RANGE * 2, RANGE, RANGE * 2), Trail::heavy)) walk(mc, level, e);
        float up = 1f / recoverTicks;
        boolean rise = level.getGameTime() % 5 == 0;   // levantar e' lento: refaz tudo junto, 4 vezes por segundo
        var it = CELLS.long2ObjectEntrySet().fastIterator();
        while (it.hasNext()) {
            Long2ObjectMap.Entry<float[]> en = it.next();
            float[] c = en.getValue();
            boolean alive = false, changed = false;
            for (int o = 0; o < c.length; o += SIZE) {
                c[o + AMOUNT] = Math.max(0, c[o + AMOUNT] - up);
                float d = c[o + AMOUNT] - c[o + SHOWN];
                if (d > 0.06f || rise && (d < -0.06f || d < 0 && c[o + AMOUNT] == 0)) {
                    c[o + SHOWN] = c[o + AMOUNT];
                    changed = true;
                }
                alive |= c[o + AMOUNT] > 0 || c[o + SHOWN] > 0;
            }
            if (changed) {
                long p = en.getLongKey();
                Foliage.bend(BlockPos.getX(p), BlockPos.getY(p), BlockPos.getZ(p));
            }
            if (!alive) it.remove();
        }
    }

    private static boolean heavy(Entity e) {
        return e.onGround() && !e.isSpectator() && (e instanceof LivingEntity || e instanceof ItemEntity || e instanceof VehicleEntity);
    }

    private static void walk(Minecraft mc, ClientLevel level, Entity e) {
        double r = Math.min(e.getBbWidth(), 3) * 0.5 + 0.2;
        float amount = e.isShiftKeyDown() || e.getBbWidth() < 0.5f ? 0.55f : 1f;
        double vx = e.getX() - e.xo, vz = e.getZ() - e.zo;
        int y = Mth.floor(e.getY() + 0.1);
        for (double x = Math.floor((e.getX() - r) * 2) / 2 + 0.25; x < e.getX() + r; x += 0.5)
            for (double z = Math.floor((e.getZ() - r) * 2) / 2 + 0.25; z < e.getZ() + r; z += 0.5) {
                double dx = x - e.getX(), dz = z - e.getZ();
                if (dx * dx + dz * dz <= r * r) press(x, y, z, dx + vx * 3, dz + vz * 3, amount, 0.4f);
            }
        // pedacinhos de grama voando de quem corre
        if (vx * vx + vz * vz > 0.06 && level.random.nextFloat() < 0.25f && Foliage.opts().particles()) bits(mc, level, e, y, vx, vz);
    }

    private static void bits(Minecraft mc, ClientLevel level, Entity e, int y, double vx, double vz) {
        if (mc.options.particles().get() == ParticleStatus.MINIMAL) return;
        BlockPos ground = BlockPos.containing(e.getX(), y - 1, e.getZ());
        if (!(level.getBlockState(ground).getBlock() instanceof GrassBlock)) return;
        Particle p = mc.particleEngine.createParticle(NaturalParticles.GRASS_BIT.get(), e.getX() + (level.random.nextDouble() - 0.5) * 0.6, y + 0.3,
                e.getZ() + (level.random.nextDouble() - 0.5) * 0.6, vx * 0.4, 0.09, vz * 0.4);
        if (p == null) return;
        int c = BiomeColors.getAverageGrassColor(level, ground);
        p.setColor((c >> 16 & 255) / 255f * 0.75f, (c >> 8 & 255) / 255f * 0.75f, (c & 255) / 255f * 0.75f);
    }

    /** explosao: deita a grama para fora (ExplosionFoliageMixin) */
    static void blast(@Nullable Vec3 at, float radius) {
        if (at == null || !Foliage.opts().trail()) return;
        double r = Math.min(10, radius * 2.2);
        for (double x = Math.floor((at.x - r) * 2) / 2 + 0.25; x < at.x + r; x += 0.5)
            for (double z = Math.floor((at.z - r) * 2) / 2 + 0.25; z < at.z + r; z += 0.5) {
                double dx = x - at.x, dz = z - at.z, d = Math.sqrt(dx * dx + dz * dz);
                if (d > r) continue;
                float amount = (float) Math.min(1, 1.3 * (1 - d / r));
                for (int y = Mth.floor(at.y) - 2; y <= Mth.floor(at.y) + 1; y++)
                    if (Foliage.has(Mth.floor(x), y, Mth.floor(z)) && !useless(x, y, z)) press(x, y, z, dx, dz, amount, 1f);
            }
    }

    // so onde ha chao embaixo e espaco para grama (nao enche a memoria com ar e pedra)
    private static boolean useless(double x, int y, double z) {
        ClientLevel l = Minecraft.getInstance().level;
        BlockPos p = BlockPos.containing(x, y, z);
        return l == null || l.getBlockState(p).isSolidRender(l, p) || l.getBlockState(p.below()).isAir();
    }
}
