package com.bino.binoschristmas.winter.client;

import com.bino.binoschristmas.winter.WinterGate;
import net.minecraft.client.Minecraft;
import net.minecraft.client.renderer.LevelRenderer;
import net.minecraft.core.BlockPos;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.tags.BlockTags;
import net.minecraft.util.Mth;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.phys.Vec3;
import net.minecraft.world.phys.shapes.VoxelShape;
import net.neoforged.api.distmarker.Dist;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.fml.common.EventBusSubscriber;
import net.neoforged.neoforge.client.event.ClientPlayerNetworkEvent;
import net.neoforged.neoforge.client.event.ClientTickEvent;

import java.util.HashMap;
import java.util.Iterator;
import java.util.Map;

// Rastro na neve (16/12, pedido do Bino: sem pegadas, so a neve afundada, como na foto dele). Quem anda em cima de neve
// deixa uma trilha azulada continua, da largura do bicho (jogador ~0,6 bloco, vaca mais larga, galinha estreita);
// o treno deixa as duas linhas dos patins. Guardado numa grade de 2x2 px por bloco: cada celula guarda a "fundura"
// (0-255) e um passo novo so aumenta (o maior vale) -> passar duas vezes no mesmo lugar nao escurece em manchas.
// Some aos poucos (~40 s; ~25 s com neve caindo) e junto com a neve embaixo. So no cliente.
@EventBusSubscriber(modid = WinterGate.MODID, value = Dist.CLIENT)
public final class Footprints {
    private Footprints() {}

    static final int N = 8, MAX_BLOCKS = 4000;

    static final class Cell { final float y; final byte[] d = new byte[N * N]; int live; Cell(float y) { this.y = y; } }
    private static final Map<Long, Cell> CELLS = new HashMap<>();
    private static final Map<Integer, Vec3> LAST = new HashMap<>();
    private static final java.util.Set<Long> TOUCHED = new java.util.HashSet<>();

    @SubscribeEvent
    public static void onTick(ClientTickEvent.Post e) {
        Minecraft mc = Minecraft.getInstance();
        if (!WinterGate.active() || mc.level == null || mc.player == null || mc.isPaused()) return;
        Level level = mc.level;
        long now = level.getGameTime();
        if (now % 20 == 0) fade(level, WinterClient.snow > 0.3f ? 10 : 6);
        for (LivingEntity le : level.getEntitiesOfClass(LivingEntity.class, mc.player.getBoundingBox().inflate(32), x -> x.onGround() && !x.isPassenger())) {
            if (le instanceof net.minecraft.world.entity.animal.SnowGolem) continue;   // desliza, nao afunda a neve
            Vec3 at = le.position(), was = LAST.put(le.getId(), at);
            if (was == null || at.distanceToSqr(was) < 0.0025 || at.distanceToSqr(was) > 9) continue;
            // largura do rastro: metade da largura do bicho (filhote menor), entre 2 e 10 px de raio
            float r = Mth.clamp(le.getBbWidth() * 0.45f, 0.12f, 0.62f);
            stroke(level, was, at, r, 255);
        }
        if (LAST.size() > 300) LAST.clear();
        if (now % 2 == 0) {
            for (long k : TOUCHED) refresh(k, CELLS.get(k));
            TOUCHED.clear();
            flushDirty();
        }
        // [treno] (so no Christmas+) os dois patins: linhas finas e fundas
        for (com.bino.binoschristmas.sleigh.SleighEntity sl : level.getEntitiesOfClass(com.bino.binoschristmas.sleigh.SleighEntity.class, mc.player.getBoundingBox().inflate(48))) {
            Vec3 at = sl.position(), was = LAST.put(sl.getId(), at);
            if (was == null || !sl.onGround() || at.distanceToSqr(was) > 9 || at.distanceToSqr(was) < 0.0025) continue;
            Vec3 dir = at.subtract(was);
            float yaw = (float) Math.toDegrees(Math.atan2(-dir.x, dir.z));
            double half = 7.0 / 16 * com.bino.binoschristmas.sleigh.SleighEntity.SCALE * com.bino.binoschristmas.sleigh.SleighEntity.WIDE;
            for (int sd = -1; sd <= 1; sd += 2) {
                Vec3 off = new Vec3(sd * half, 0, 0).yRot(-yaw * Mth.DEG_TO_RAD);
                stroke(level, was.add(off), at.add(off), 0.09f, 255);
            }
        }
        // [/treno]
    }

    // arrasta um "carimbo" redondo de raio r de a ate b (passos de 1/4 do raio, para ficar continuo)
    static void stroke(Level level, Vec3 a, Vec3 b, float r, int depth) {
        double len = Math.sqrt((b.x - a.x) * (b.x - a.x) + (b.z - a.z) * (b.z - a.z));
        int steps = Math.max(1, (int) Math.ceil(len / (r * 0.25)));
        for (int i = 1; i <= steps; i++) stamp(level, a.lerp(b, i / (double) steps), r, depth);
    }

    static void stamp(Level level, Vec3 at, float r, int depth) {
        int x0 = Mth.floor((at.x - r) * N), x1 = Mth.floor((at.x + r) * N), z0 = Mth.floor((at.z - r) * N), z1 = Mth.floor((at.z + r) * N);
        for (int cx = x0; cx <= x1; cx++) for (int cz = z0; cz <= z1; cz++) {
            double dx = (cx + 0.5) / N - at.x, dz = (cz + 0.5) / N - at.z, q = (dx * dx + dz * dz) / (r * r);
            if (q >= 1) continue;
            // fundo no meio, beirada suave
            int v = (int) (depth * Math.min(1, (1 - q) * 1.8));
            if (v <= 0) continue;
            int bx = Math.floorDiv(cx, N), bz = Math.floorDiv(cz, N);
            Double top = snowTop(level, new Vec3(bx + 0.5, at.y, bz + 0.5));
            if (top == null) continue;
            BlockPos p = BlockPos.containing(bx, top - 0.001, bz);
            Cell c = CELLS.get(p.asLong());
            if (c == null) {
                if (CELLS.size() >= MAX_BLOCKS) continue;
                CELLS.put(p.asLong(), c = new Cell(top.floatValue()));
            }
            int k = Math.floorMod(cz, N) * N + Math.floorMod(cx, N), old = c.d[k] & 255;
            if (v > old) { if (old == 0) c.live++; c.d[k] = (byte) v; if (tier(v) != tier(old)) TOUCHED.add(p.asLong()); }
        }
    }

    // a neve caindo e o vento vao enchendo o rastro; some junto se a neve embaixo sumir
    static void fade(Level level, int by) {
        for (Iterator<Map.Entry<Long, Cell>> it = CELLS.entrySet().iterator(); it.hasNext(); ) {
            Map.Entry<Long, Cell> en = it.next();
            Cell c = en.getValue();
            BlockPos p = BlockPos.of(en.getKey());
            Double t = snowTop(level, new Vec3(p.getX() + 0.5, c.y + 0.005, p.getZ() + 0.5));
            if (t == null || Math.abs(t - c.y) > 0.03) { it.remove(); refresh(en.getKey(), null); continue; }
            for (int k = 0; k < N * N; k++) {
                int v = c.d[k] & 255;
                if (v == 0) continue;
                v = Math.max(0, v - by);
                c.d[k] = (byte) v;
                if (v == 0) c.live--;
            }
            if (c.live <= 0) { it.remove(); refresh(en.getKey(), null); }
            else refresh(en.getKey(), c);
        }
    }

    // altura da superficie de neve nesse ponto (null = nao e neve)
    static Double snowTop(Level level, Vec3 at) {
        BlockPos p = BlockPos.containing(at.x, at.y + 0.01, at.z);
        BlockState s = level.getBlockState(p);
        if (s.is(Blocks.SNOW)) { VoxelShape v = s.getShape(level, p); return p.getY() + (v.isEmpty() ? 0.125 : v.max(net.minecraft.core.Direction.Axis.Y)); }
        BlockState below = level.getBlockState(p.below());
        if (below.is(Blocks.SNOW)) { VoxelShape v = below.getShape(level, p.below()); return p.getY() - 1 + (v.isEmpty() ? 0.125 : v.max(net.minecraft.core.Direction.Axis.Y)); }
        if (below.is(BlockTags.SNOW)) return (double) p.getY();
        return null;
    }

    @SubscribeEvent
    public static void onLogout(ClientPlayerNetworkEvent.LoggingOut e) { CELLS.clear(); LAST.clear(); LEVELS.clear(); DIRTY.clear(); TOUCHED.clear(); FrostGlass.clear(); com.bino.binoschristmas.winter.ColdSnap.clientReset(); }

    // ---------------------------------------------------------------- rastro no proprio bloco de neve (16/12)
    // Como no Soft Imprints (ideia; codigo nosso): o rastro vira parte do modelo do bloco (SnowEdgeModel), com a textura
    // da neve do jogo em 3 tons de azul clarinho. Assim o shader desenha como terreno, igual a neve em volta.
    private static final Map<Long, long[]> LEVELS = new java.util.concurrent.ConcurrentHashMap<>();
    private static final java.util.Set<Long> DIRTY = new java.util.HashSet<>();

    /** niveis (2 bits por celula 8x8) do rastro nesse bloco de neve, ou null */
    public static long[] levels(BlockPos p) { return LEVELS.get(p.asLong()); }

    static int tier(int v) { return v > 150 ? 3 : v > 80 ? 2 : v > 22 ? 1 : 0; }

    static void refresh(long key, Cell c) {
        long[] now = null;
        if (c != null) for (int k = 0; k < N * N; k++) {
            int lv = tier(c.d[k] & 255);
            if (lv == 0) continue;
            if (now == null) now = new long[2];
            now[k >> 5] |= (long) lv << ((k & 31) * 2);
        }
        long[] old = LEVELS.get(key);
        if (java.util.Arrays.equals(old, now)) return;
        if (now == null) LEVELS.remove(key); else LEVELS.put(key, now);
        DIRTY.add(key);
    }

    static void flushDirty() {
        if (DIRTY.isEmpty()) return;
        LevelRenderer lr = Minecraft.getInstance().levelRenderer;
        for (long k : DIRTY) { BlockPos p = BlockPos.of(k); lr.setBlocksDirty(p.getX(), p.getY(), p.getZ(), p.getX(), p.getY(), p.getZ()); }
        DIRTY.clear();
    }
}
