package com.bino.binosnatural.water;

import com.bino.binosnatural.water.Hydrology.Cell;
import net.minecraft.util.Mth;
import net.minecraft.world.level.ChunkPos;

import java.util.Arrays;
import java.util.HashSet;
import java.util.Set;

// A agua coluna por coluna num chunk (26/12), com 1 bloco de sobra em volta para saber o que encosta na beirada.
// Os riachos sao curvas de uma metade de caminho a outra: assim curvas e encontros saem redondos.
final class StreamPlan {
    static final int SIDE = 18, NONE = Integer.MIN_VALUE;
    static final double BANK = 14;

    final int[] water = new int[SIDE * SIDE];     // y do bloco de cima da agua, ou NONE
    final int[] depth = new int[SIDE * SIDE];
    final byte[] flow = new byte[SIDE * SIDE];    // FlowField.pack
    final boolean[] still = new boolean[SIDE * SIDE];   // agua de lago
    final int[] ceiling = new int[SIDE * SIDE];   // margem: o chao nao passa daqui
    final int[] floor = new int[SIDE * SIDE];     // margem: o chao nao fica abaixo daqui
    final double[] shore = new double[SIDE * SIDE];   // distancia ate a agua
    private final double[] middle = new double[SIDE * SIDE];
    final Set<Hydrology.Lake> lakes = new HashSet<>();
    boolean used;
    private final Hydrology h;
    private final int x0, z0;

    StreamPlan(Hydrology h, ChunkPos chunk) {
        this.h = h;
        x0 = chunk.getMinBlockX();
        z0 = chunk.getMinBlockZ();
        Arrays.fill(water, NONE);
        Arrays.fill(ceiling, Integer.MAX_VALUE);
        Arrays.fill(floor, NONE);
        Arrays.fill(shore, Double.MAX_VALUE);
    }

    static int at(int x, int z) { return (x + 1) + (z + 1) * SIDE; }

    void piece(Cell up, Cell c, Cell down) {
        if (up == null && down == null) return;
        double cx = c.node.x() + 0.5, cz = c.node.z() + 0.5, ax = cx, az = cz, bx = cx, bz = cz, wa = c.half(), wb = wa, wc = wa;
        int[] w = {c.water, c.water, c.water, c.water, c.water};
        if (up != null) {
            ax = (up.node.x() + 0.5 + cx) / 2; az = (up.node.z() + 0.5 + cz) / 2; wa = (up.half() + wc) / 2;
            int[] q = h.between(up, c);
            w[0] = q[1]; w[1] = q[2];
        }
        if (down != null) {
            bx = (down.node.x() + 0.5 + cx) / 2; bz = (down.node.z() + 0.5 + cz) / 2; wb = (down.half() + wc) / 2;
            int[] q = h.between(c, down);
            w[3] = q[0]; w[4] = q[1];
        }
        double reach = Math.max(wc, Math.max(wa, wb)) * 1.2 + BANK + 2;
        if (Math.max(ax, Math.max(bx, cx)) + reach < x0 - 1 || Math.min(ax, Math.min(bx, cx)) - reach > x0 + 17
                || Math.max(az, Math.max(bz, cz)) + reach < z0 - 1 || Math.min(az, Math.min(bz, cz)) - reach > z0 + 17) return;
        double[] px = new double[9], pz = new double[9];
        for (int i = 0; i < 9; i++) {
            double t = i / 8.0, s = 1 - t;
            px[i] = s * s * ax + 2 * s * t * cx + t * t * bx;
            pz[i] = s * s * az + 2 * s * t * cz + t * t * bz;
        }
        for (int z = -1; z <= 16; z++)
            for (int x = -1; x <= 16; x++) {
                int bxw = x0 + x, bzw = z0 + z;
                // entorta o mapa um pouco: tira a cara de curva perfeita
                double wx = bxw + 0.5 + 4 * (h.noise(bxw / 13.0, bzw / 13.0, 10) - 0.5), wz = bzw + 0.5 + 4 * (h.noise(bxw / 13.0, bzw / 13.0, 11) - 0.5);
                double best = Double.MAX_VALUE, t = 0;
                for (int i = 0; i < 8; i++) {
                    double sx = px[i + 1] - px[i], sz = pz[i + 1] - pz[i], len = sx * sx + sz * sz;
                    double k = len < 1e-9 ? 0 : Mth.clamp(((wx - px[i]) * sx + (wz - pz[i]) * sz) / len, 0, 1);
                    double dx = wx - px[i] - sx * k, dz = wz - pz[i] - sz * k, d = dx * dx + dz * dz;
                    if (d < best) { best = d; t = (i + k) / 8; }
                }
                double d = Math.sqrt(best);
                double half = (t < 0.5 ? Mth.lerp(t * 2, wa, wc) : Mth.lerp(t * 2 - 1, wc, wb)) * (0.85 + 0.3 * h.noise(bxw / 7.0, bzw / 7.0, 12));
                half = Math.max(half, 0.9);
                double over = d - half;
                if (over > BANK) continue;
                used = true;
                int i = at(x, z), q = Math.min(3, (int) (t * 4)), drop = w[q] - w[q + 1];
                double f = t * 4 - q;
                // queda alta: cachoeira num lugar so. Baixa: degraus
                int level = drop >= 5 ? f < 0.5 ? w[q] : w[q + 1] : (int) Math.round(w[q] - drop * f);
                // ladeira: a agua desce colada no chao, sem ficar pendurada nem pedir parede
                if (over < 4 && level > w[4]) level = Math.max(w[4], Math.min(level, Mth.floor(h.ground(bxw, bzw)) + (over > 0 ? 0 : 1)));
                if (over > 0) {
                    ceiling[i] = Math.min(ceiling[i], level + 1 + (int) (over * 0.45 + over * over * 0.03));
                    if (over < 4) floor[i] = Math.max(floor[i], level + 1 - (int) over);
                    shore[i] = Math.min(shore[i], over);
                    continue;
                }
                double in = d / half;
                int deep = 1 + (int) (Math.min(2.2, half * 0.4) * (1 - in * in))   /* capilar: 1 bloco; rio grande: ate 3 */;
                if (water[i] != NONE && level > water[i]) continue;
                if (level < water[i] || water[i] == NONE) { water[i] = level; depth[i] = deep; middle[i] = Double.MAX_VALUE; }
                depth[i] = Math.max(depth[i], deep);
                if (in < middle[i]) {   // no encontro de dois riachos vale a correnteza de quem esta mais perto do meio
                    middle[i] = in;
                    double tx = (1 - t) * (cx - ax) + t * (bx - cx), tz = (1 - t) * (cz - az) + t * (bz - cz);
                    flow[i] = FlowField.pack(tx, tz, drop > 0 ? 3 : 2);
                }
            }
    }

    /** lagos: precisam do chao de verdade (ground, igual ao do chunk antes de qualquer mudanca) */
    void fillLakes(int[] ground) {
        for (Hydrology.Lake l : lakes)
            for (int z = -1; z <= 16; z++)
                for (int x = -1; x <= 16; x++) {
                    int i = at(x, z);
                    if (!l.covers(x0 + x, z0 + z) || water[i] != NONE && water[i] >= l.level()) continue;
                    if (ground[i] >= l.level()) { if (ground[i] < l.level() + 2) shore[i] = Math.min(shore[i], 3); continue; }   // beira
                    depth[i] = Math.max(l.level() - ground[i], water[i] == NONE ? 1 : depth[i]);
                    water[i] = l.level();
                    still[i] = true;
                }
    }
}
