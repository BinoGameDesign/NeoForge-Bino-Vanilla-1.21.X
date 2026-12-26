package com.bino.binosdistant.lod;

import java.util.Arrays;

// Transforma um pedaco em faces. Junta faces vizinhas iguais, dentro de quadros de 1 chunk (ou de 4 x 4 colunas nos
// niveis grossos), porque o desenho esconde o terreno distante quadro a quadro onde o jogo ja desenha os chunks.
public final class Mesher {
    public static final int UP = 0, DOWN = 1, NORTH = 2, SOUTH = 3, WEST = 4, EAST = 5;

    /** x e z em blocos a partir do canto do pedaco; y no mundo. Nos lados norte/sul z0 == z1; leste/oeste x0 == x1 */
    public interface Out { void quad(int side, int x0, float y0, int z0, int x1, float y1, int z1, long span);
        /** capim ou flor na coluna (x, z) do nivel 0 */
        default void plant(int x, int y, int z, long span) {}
    }

    private Mesher() {}

    /** ate aqui as faces levam a textura do bloco; dai em diante so a cor, e o granulado vem da nevoa (distant_haze.fsh) */
    public static final int TEXTURED = 1;

    /** quantas colunas uma face pode juntar: com textura, nenhuma, senao ela estica */
    private static int join(int level) { return level > TEXTURED ? Section.SIZE : 1; }

    /** copia do pedaco com luz: o que tem vizinho mais alto em volta escurece (vaos entre copas, vales, pe de barranco) */
    public static Section light(Section s) {
        Section out = new Section(s.level, s.x, s.z);
        int cell = 1 << s.level, n = Section.SIZE;
        long[][] cols = s.cols;
        if (s.level == 0) {
            out.plants = new long[cols.length];
            cols = new long[cols.length][];
            for (int i = 0; i < cols.length; i++) {
                cols[i] = Section.bare(s.cols[i]);
                if (cols[i] != s.cols[i]) out.plants[i] = s.cols[i][0];
            }
        }
        if (s.level > 1) cols = canopy(cols);
        for (int i = 0; i < cols.length; i++) {
            long[] c = cols[i];
            if (c == null || c.length == 0 || Span.water(c[0])) {
                out.cols[i] = c;
                continue;
            }
            int x = i % n, z = i / n, top = Span.top(c[0]);
            float shut = 0;
            for (int k = 0; k < 16; k++) {   // 8 vizinhos colados e 8 a tres colunas
                int d = k < 8 ? 1 : 3, q = k & 7, dx = q < 3 ? -1 : q < 5 ? 0 : 1, dz = q < 3 ? q - 1 : q < 5 ? q * 2 - 7 : q - 6;
                int nx = Math.clamp(x + dx * d, 0, n - 1), nz = Math.clamp(z + dz * d, 0, n - 1);
                long[] o = cols[nz * n + nx];
                if (o != null && o.length > 0) shut += Math.clamp((Span.top(o[0]) - top) / (float) (2 * d * cell + 2), 0f, 1f);
            }
            float light = 1 - 0.45f * Math.round(shut) / 16f;
            long[] lit = c.clone();
            for (int k = 0; k < c.length; k++) lit[k] = Span.withRgb(c[k], dim(Span.rgb(c[k]), k == 0 ? light : light * 0.7f));   // debaixo de uma copa e' sombra
            if (out.plants != null && out.plants[i] != 0) out.plants[i] = Span.withRgb(out.plants[i], dim(Span.rgb(out.plants[i]), light));
            out.cols[i] = lit;
        }
        return out;
    }

    /** de longe cada copa ocupa uma celula inteira e parecia um cubo solto: a altura dela vira a media com as vizinhas */
    private static long[][] canopy(long[][] cols) {
        long[][] out = cols.clone();
        int n = Section.SIZE;
        for (int i = 0; i < cols.length; i++) {
            long[] c = cols[i];
            if (c == null || c.length == 0 || !Ground.leaves(Span.material(c[0]))) continue;
            int top = Span.top(c[0]), sum = top * 4;
            for (int k = 0; k < 9; k++) {
                if (k == 4) continue;
                long[] o = cols[Math.clamp(i / n + k / 3 - 1, 0, n - 1) * n + Math.clamp(i % n + k % 3 - 1, 0, n - 1)];
                int t = o == null || o.length == 0 ? top : Span.top(o[0]);
                sum += Math.abs(t - top) > 24 ? top : t;   // beira de penhasco: nao puxa a copa para baixo
            }
            out[i] = c.clone();
            out[i][0] = Span.withTop(c[0], Math.max(Span.bottom(c[0]) + 1, Math.round(sum / 12f)));
        }
        return out;
    }

    private static int dim(int rgb, float k) { return (int) ((rgb >> 16) * k) << 16 | (int) ((rgb >> 8 & 255) * k) << 8 | (int) ((rgb & 255) * k); }

    /** colunas por lado de um quadro */
    public static int tileCells(int level) { return level < 2 ? 16 >> level : 4; }

    private static final int LAYERS = 8;

    /** um quadro (tx, tz). As faces de agua vao para `water`; o resto para `solid` */
    public static void tile(Section s, int tx, int tz, int minY, Out solid, Out water) {
        int cell = 1 << s.level, tc = tileCells(s.level), x0 = tx * tc, z0 = tz * tc;
        long[] keys = new long[tc * tc];
        for (int layer = 0; layer < LAYERS; layer++) {
            boolean any = false;
            for (int face = 0; face < (s.level < 3 ? 2 : 1); face++) {   // de longe ninguem ve a face de baixo
                boolean found = false;
                for (int i = 0; i < keys.length; i++) {
                    long[] c = s.cols[(z0 + i / tc) * Section.SIZE + x0 + i % tc];
                    keys[i] = 0;
                    if (c == null || layer >= c.length) continue;
                    any = true;
                    boolean show = face == 0 ? topShows(c, layer) : bottomShows(c, layer, minY);
                    if (show) {
                        keys[i] = faceKey(c[layer], face);
                        found = true;
                    }
                }
                if (found) flat(keys, tc, join(s.level), x0, z0, cell, face == 0 ? UP : DOWN, solid, water);
            }
            if (!any) break;
        }
        for (int side = NORTH; side <= EAST; side++)
            for (int row = 0; row < tc; row++) walls(s, side, x0, z0, row, tc, cell, solid);
        if (s.plants != null) for (int z = z0; z < z0 + tc; z++) for (int x = x0; x < x0 + tc; x++) {
            long p = s.plants[z * Section.SIZE + x];
            if (p != 0) solid.plant(x, Span.bottom(p), z, p);
        }
    }

    private static boolean topShows(long[] c, int i) {
        if (i == 0) return true;
        return Span.bottom(c[i - 1]) > Span.top(c[i]) || Span.water(c[i - 1]) && !Span.water(c[i]);
    }

    private static boolean bottomShows(long[] c, int i, int minY) {
        if (Span.water(c[i]) || Span.bottom(c[i]) <= minY) return false;
        return i + 1 == c.length || Span.top(c[i + 1]) < Span.bottom(c[i]);
    }

    /** o que precisa ser igual para juntar: altura, cor (sem os ultimos bits), material e luz. O bit 40 evita o zero */
    private static long faceKey(long s, int face) {
        long k = s & ~(0xFFFL << 40) & ~(0x030303L << 16);
        return face == 0 ? k | 1L << 40 : (k & ~(0xFFFL << 52)) | (s >>> 40 & 0xFFF) << 52 | 1L << 40;
    }

    private static void flat(long[] keys, int tc, int join, int x0, int z0, int cell, int side, Out solid, Out water) {
        for (int z = 0; z < tc; z++)
            for (int x = 0; x < tc; x++) {
                long k = keys[z * tc + x];
                if (k == 0) continue;
                int w = 1, h = 1, max = Span.water(k) ? tc : join;
                while (w < max && x + w < tc && keys[z * tc + x + w] == k) w++;
                grow:
                while (h < max && z + h < tc) {
                    for (int i = 0; i < w; i++) if (keys[(z + h) * tc + x + i] != k) break grow;
                    h++;
                }
                for (int j = 0; j < h; j++) Arrays.fill(keys, (z + j) * tc + x, (z + j) * tc + x + w, 0);
                boolean wet = Span.water(k);
                float y = Span.top(k) - (wet ? 1 / 9f : 0);   // a agua do jogo fica a 8/9 do bloco
                (wet ? water : solid).quad(side, (x0 + x) * cell, y, (z0 + z) * cell, (x0 + x + w) * cell, y, (z0 + z + h) * cell, k);
            }
    }

    // ------------------------------------------------------------------ paredes

    private static final int OPEN = 12;

    /** paredes de uma fileira, juntando as iguais lado a lado */
    private static void walls(Section s, int side, int x0, int z0, int row, int tc, int cell, Out out) {
        boolean alongX = side == NORTH || side == SOUTH;
        int dx = side == WEST ? -1 : side == EAST ? 1 : 0, dz = side == NORTH ? -1 : side == SOUTH ? 1 : 0;
        long[] span = new long[OPEN];
        int[] from = new int[OPEN], end = new int[OPEN], lo = new int[OPEN], hi = new int[OPEN];
        int open = 0;
        for (int a = 0; a <= tc; a++) {
            if (a < tc) {
                int x = x0 + (alongX ? a : row), z = z0 + (alongX ? row : a);
                long[] c = s.cols[z * Section.SIZE + x];
                int nx = x + dx, nz = z + dz;
                boolean edge = nx < 0 || nz < 0 || nx >= Section.SIZE || nz >= Section.SIZE;
                long[] n = edge ? null : s.cols[nz * Section.SIZE + nx];
                if (c != null) for (int i = 0; i < c.length; i++) {
                    if (Span.water(c[i])) continue;
                    int top = Span.top(c[i]), bottom = Span.bottom(c[i]);
                    // na borda o vizinho pode estar em outro nivel: uma saia desce um pouco e tampa a fresta
                    if (n == null) bottom = Math.max(bottom, Span.top(c[0]) - 4 * cell - 8);
                    int y = top;
                    if (n != null) for (long b : n) {   // tira o que o vizinho tapa, de cima para baixo
                        if (Span.water(b) || Span.bottom(b) >= y) continue;
                        if (Span.top(b) <= bottom) break;
                        if (Span.top(b) < y) open = wall(span, from, end, lo, hi, open, a, c[i], Span.top(b), y, side, x0, z0, row, cell, out);
                        y = Span.bottom(b);
                        if (y <= bottom) break;
                    }
                    if (y > bottom) open = wall(span, from, end, lo, hi, open, a, c[i], bottom, y, side, x0, z0, row, cell, out);
                }
            }
            for (int i = 0; i < open; i++)   // as que nao continuaram nesta coluna estao prontas
                if (end[i] <= a || end[i] - from[i] >= join(s.level)) {
                    emit(side, x0, z0, row, from[i], end[i], lo[i], hi[i], span[i], cell, out);
                    open--;
                    span[i] = span[open]; from[i] = from[open]; end[i] = end[open]; lo[i] = lo[open]; hi[i] = hi[open];
                    i--;
                }
        }
    }

    private static int wall(long[] span, int[] from, int[] end, int[] lo, int[] hi, int open, int a, long s, int y0, int y1,
                            int side, int x0, int z0, int row, int cell, Out out) {
        long look = s & 0xFCFCFCFFFFL;
        for (int i = 0; i < open; i++)
            if (end[i] == a && lo[i] == y0 && hi[i] == y1 && (span[i] & 0xFCFCFCFFFFL) == look) {
                end[i] = a + 1;
                return open;
            }
        if (open == OPEN) {
            emit(side, x0, z0, row, a, a + 1, y0, y1, s, cell, out);
            return open;
        }
        span[open] = s; from[open] = a; end[open] = a + 1; lo[open] = y0; hi[open] = y1;
        return open + 1;
    }

    private static void emit(int side, int x0, int z0, int row, int a0, int a1, int y0, int y1, long s, int cell, Out out) {
        switch (side) {
            case NORTH, SOUTH -> {
                int z = (z0 + row + (side == SOUTH ? 1 : 0)) * cell;
                out.quad(side, (x0 + a0) * cell, y0, z, (x0 + a1) * cell, y1, z, s);
            }
            default -> {
                int x = (x0 + row + (side == EAST ? 1 : 0)) * cell;
                out.quad(side, x, y0, (z0 + a0) * cell, x, y1, (z0 + a1) * cell, s);
            }
        }
    }
}
