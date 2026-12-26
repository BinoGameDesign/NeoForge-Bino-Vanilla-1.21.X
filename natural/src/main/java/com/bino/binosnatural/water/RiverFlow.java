package com.bino.binosnatural.water;

import net.minecraft.core.Holder;
import net.minecraft.tags.BiomeTags;
import net.minecraft.util.Mth;
import net.minecraft.world.level.ChunkPos;
import net.minecraft.world.level.biome.Biome;

import java.util.Arrays;
import java.util.Map;
import java.util.PriorityQueue;
import java.util.concurrent.ConcurrentHashMap;

// Para onde correm os rios do jogo (e os de outros mods) (26/12): cada ponto de rio sabe a distancia, por dentro do rio,
// ate o oceano, e a agua anda para o lado em que ela diminui. Um ponto a cada 8 blocos, lido do bioma.
// Rio sem oceano a menos de ~1000 blocos fica parado.
final class RiverFlow {
    private static final int TILE = 16, REACH = 8, STEP = 8, SPAN = (REACH * 2 + 1) * TILE;
    private static final int DRY = 6;   // atravessar terra custa isto: rio cortado em pedacos tambem aponta para o mar
    private static final byte LAND = 0, RIVER = 1, OCEAN = 2;
    private static final float[] STILL = new float[0];

    private final Hydrology h;
    private final Map<Long, byte[]> kinds = new ConcurrentHashMap<>();
    private final Map<Long, float[]> flows = new ConcurrentHashMap<>();

    RiverFlow(Hydrology h) { this.h = h; }

    private byte[] kinds(int tx, int tz) {
        return kinds.computeIfAbsent(ChunkPos.asLong(tx, tz), k -> {
            byte[] out = new byte[TILE * TILE];
            for (int i = 0; i < out.length; i++) {
                Holder<Biome> b = h.biome((tx * TILE + i % TILE) * STEP, h.sea, (tz * TILE + i / TILE) * STEP);
                out[i] = b.is(BiomeTags.IS_OCEAN) ? OCEAN : b.is(BiomeTags.IS_RIVER) ? RIVER : LAND;
            }
            return out;
        });
    }

    /** direcao da agua do rio neste ponto (nao normalizada), ou null */
    double[] at(int x, int z) {
        int nx = Math.floorDiv(x, STEP), nz = Math.floorDiv(z, STEP), tx = Math.floorDiv(nx, TILE), tz = Math.floorDiv(nz, TILE);
        float[] f = flows.computeIfAbsent(ChunkPos.asLong(tx, tz), k -> solve(tx, tz));
        if (f == STILL) return null;
        int i = ((nx - tx * TILE) + (nz - tz * TILE) * (TILE + 1)) * 2, row = (TILE + 1) * 2;
        double fx = (x - nx * STEP) / (double) STEP, fz = (z - nz * STEP) / (double) STEP;
        double dx = Mth.lerp2(fx, fz, f[i], f[i + 2], f[i + row], f[i + row + 2]);
        double dz = Mth.lerp2(fx, fz, f[i + 1], f[i + 3], f[i + row + 1], f[i + row + 3]);
        return dx * dx + dz * dz < 0.01 ? null : new double[]{dx, dz};
    }

    private float[] solve(int tx, int tz) {
        boolean river = false;
        for (int dx = 0; dx <= 1; dx++)
            for (int dz = 0; dz <= 1; dz++) for (byte b : kinds(tx + dx, tz + dz)) river |= b == RIVER;
        if (!river) return STILL;

        byte[] kind = new byte[SPAN * SPAN];
        for (int dz = 0; dz <= REACH * 2; dz++)
            for (int dx = 0; dx <= REACH * 2; dx++) {
                byte[] k = kinds(tx - REACH + dx, tz - REACH + dz);
                for (int r = 0; r < TILE; r++) System.arraycopy(k, r * TILE, kind, (dz * TILE + r) * SPAN + dx * TILE, TILE);
            }
        float[] dist = new float[SPAN * SPAN];
        Arrays.fill(dist, Float.MAX_VALUE);
        record Step(int i, float d) {}
        PriorityQueue<Step> todo = new PriorityQueue<>((a, b) -> Float.compare(a.d, b.d));
        for (int i = 0; i < kind.length; i++) if (kind[i] == OCEAN) { dist[i] = 0; todo.add(new Step(i, 0)); }
        while (!todo.isEmpty()) {
            Step s = todo.poll();
            if (s.d > dist[s.i]) continue;
            int x = s.i % SPAN, z = s.i / SPAN;
            for (int dz = -1; dz <= 1; dz++)
                for (int dx = -1; dx <= 1; dx++) {
                    int px = x + dx, pz = z + dz, p = px + pz * SPAN;
                    if (px < 0 || pz < 0 || px >= SPAN || pz >= SPAN || kind[p] == OCEAN) continue;
                    float d = s.d + (dx != 0 && dz != 0 ? 1.4142f : 1) * (kind[p] == LAND ? DRY : 1);
                    if (d < dist[p]) { dist[p] = d; todo.add(new Step(p, d)); }
                }
        }

        // direcao em cada ponto do rio e nas margens em volta, depois alisada
        int from = REACH * TILE - 1, n = TILE + 3;
        float[] v = new float[n * n * 2];
        for (int z = 0; z < n; z++)
            for (int x = 0; x < n; x++) {
                int c = from + x + (from + z) * SPAN;
                if (kind[c] != RIVER || dist[c] == Float.MAX_VALUE) continue;
                double sx = 0, sz = 0;
                for (int dz = -1; dz <= 1; dz++)
                    for (int dx = -1; dx <= 1; dx++) {
                        float d = dist[c + dx + dz * SPAN];
                        if (d == Float.MAX_VALUE || kind[c + dx + dz * SPAN] == LAND || dx == 0 && dz == 0) continue;
                        double w = (dist[c] - d) / (dx * dx + dz * dz);
                        sx += dx * w; sz += dz * w;
                    }
                double len = Math.sqrt(sx * sx + sz * sz);
                if (len < 1e-3) continue;
                v[(x + z * n) * 2] = (float) (sx / len);
                v[(x + z * n) * 2 + 1] = (float) (sz / len);
            }
        float[] out = new float[(TILE + 1) * (TILE + 1) * 2];
        boolean any = false;
        for (int z = 0; z <= TILE; z++)
            for (int x = 0; x <= TILE; x++)
                for (int a = 0; a < 2; a++) {
                    float s = 0;
                    for (int dz = 0; dz <= 2; dz++) for (int dx = 0; dx <= 2; dx++) s += v[(x + dx + (z + dz) * n) * 2 + a];
                    out[(x + z * (TILE + 1)) * 2 + a] = s / 3;
                    any |= s != 0;
                }
        return any ? out : STILL;
    }
}
