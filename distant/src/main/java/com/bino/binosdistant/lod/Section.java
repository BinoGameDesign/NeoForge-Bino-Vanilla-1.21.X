package com.bino.binosdistant.lod;

import net.minecraft.commands.arguments.blocks.BlockStateParser;
import net.minecraft.core.registries.BuiltInRegistries;

import java.io.DataInput;
import java.io.DataOutput;
import java.io.IOException;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.HashMap;
import java.util.List;
import java.util.Map;

// Um pedaco do terreno distante: 64 x 64 colunas. No nivel 0 cada coluna e' 1 bloco; a cada nivel dobra (nivel 6 = 64 blocos).
// As colunas nunca sao mudadas por dentro, so trocadas inteiras: quem le de outra thread ve a antiga ou a nova.
public final class Section {
    public static final int SIZE = 64, MAX_LEVEL = 6;
    static final byte UNKNOWN = 0, GUESS = 1, REAL = 2;   // REAL = blocos de verdade; GUESS = estimado pela semente do mundo
    private static final int FORMAT = 5;   // mudou o jeito de montar as colunas: aumentar, e o terreno gravado e' refeito

    public final int level, x, z;
    final long[][] cols = new long[SIZE * SIZE][];
    final byte[] kind = new byte[SIZE * SIZE];
    long[] plants;   // so na copia de Mesher.light: o capim de cada coluna, separado do chao
    boolean dirty;

    Section(int level, int x, int z) {
        this.level = level;
        this.x = x;
        this.z = z;
    }

    public static long key(int level, int x, int z) { return (long) level << 60 | (x & 0x3FFFFFFFL) << 30 | z & 0x3FFFFFFFL; }

    /** true se mudou. Uma estimativa nunca apaga blocos de verdade */
    boolean set(int i, long[] col, byte k) {
        if (k < kind[i] || k == kind[i] && Arrays.equals(col, cols[i])) return false;
        cols[i] = col;
        kind[i] = k;
        return dirty = true;
    }

    public static final float NO_HEIGHT = -9999;

    /** altura de cada coluna, para as sombras. Agua e vazio nao fazem sombra */
    public float[] heights() {
        float[] h = new float[cols.length];
        for (int i = 0; i < h.length; i++) h[i] = cols[i] == null || cols[i].length == 0 ? NO_HEIGHT : Span.top(cols[i][0]);
        return h;
    }

    boolean hasUnknown() {
        for (byte k : kind) if (k == UNKNOWN) return true;
        return false;
    }

    // ------------------------------------------------------------------ reduzir

    /** refaz a coluna i deste pedaco com as 4 do nivel de baixo. Vale a segunda mais alta: guarda morros e copas sem exagerar */
    boolean reduce(int i, Section child, int cx, int cz) {
        int[] four = {cz * SIZE + cx, cz * SIZE + cx + 1, (cz + 1) * SIZE + cx, (cz + 1) * SIZE + cx + 1};
        byte best = UNKNOWN;
        for (int c : four) best = (byte) Math.max(best, child.kind[c]);
        if (best == UNKNOWN) return false;
        List<long[]> ok = new ArrayList<>(4);
        for (int c : four) if (child.kind[c] == best) ok.add(bare(child.cols[c]));
        ok.sort((a, b) -> Integer.compare(height(b), height(a)));
        long[] rep = ok.get(Math.min(1, ok.size() - 1));
        if (rep.length == 0) return set(i, rep, best);
        int r = 0, g = 0, b = 0, n = 0, mat = Span.material(rep[0]);
        for (long[] c : ok)
            if (c.length > 0 && (mat == Materials.WATER) == Span.water(c[0])) {   // grama com poucas arvores fica um pouco mais escura
                int rgb = Span.rgb(c[0]);
                r += rgb >> 16; g += rgb >> 8 & 255; b += rgb & 255; n++;
            }
        long[] col = rep.clone();
        col[0] = Span.withRgb(col[0], r / n << 16 | g / n << 8 | b / n);
        return set(i, fit(col, 1 << level), best);
    }

    /** a coluna sem o capim de cima: ele so existe no nivel 0 */
    static long[] bare(long[] c) { return c != null && c.length > 0 && Ground.plant(Span.material(c[0])) ? Arrays.copyOfRange(c, 1, c.length) : c; }

    private static int height(long[] c) { return c.length == 0 ? Integer.MIN_VALUE : Span.top(c[0]); }

    /** ajusta uma coluna a uma celula de `cell` blocos de largura. Muda col no lugar, mas pode devolver outra */
    static long[] fit(long[] col, int cell) {
        // a camada da superficie (grama, areia, neve) engrossa junto: senao todo degrau distante mostraria pedra
        for (int i = 0; i + 1 < col.length; i++) {
            long a = col[i], b = col[i + 1];
            if (Span.water(a) || Span.water(b) || Span.bottom(a) != Span.top(b)) continue;
            int cut = Math.max(Span.bottom(b), Span.top(a) - cell);
            if (cut >= Span.bottom(a)) continue;
            col[i] = Span.withBottom(a, cut);
            col[i + 1] = Span.withTop(b, cut);
        }
        // de longe a copa encosta no chao: senao a floresta vira uma placa no ar. O tronco some: teria a largura da celula
        if (cell >= 4 && col.length > 1 && Ground.leaves(Span.material(col[0]))) {
            int floor = col.length - 1;
            while (floor > 1 && Span.top(col[floor]) == Span.bottom(col[floor - 1])) floor--;
            while (floor < col.length - 1 && Ground.trunk(Span.material(col[floor]))) floor++;
            if (Span.top(col[floor]) <= Span.bottom(col[0]) && !Span.water(col[floor])) {
                long[] out = new long[col.length - floor + 1];
                out[0] = Span.withBottom(col[0], Span.top(col[floor]));
                System.arraycopy(col, floor, out, 1, col.length - floor);
                return out;
            }
        }
        return col;
    }

    // ------------------------------------------------------------------ disco

    void write(DataOutput out) throws IOException {
        Map<Integer, Integer> local = new HashMap<>();
        List<String> names = new ArrayList<>();
        for (long[] c : cols)
            if (c != null) for (long s : c)
                local.computeIfAbsent(Span.material(s), m -> {
                    names.add(BlockStateParser.serialize(Materials.state(m)));
                    return names.size() - 1;
                });
        out.writeByte(FORMAT);
        out.writeShort(names.size());
        for (String n : names) out.writeUTF(n);
        for (int i = 0; i < cols.length; i++) {
            out.writeByte(kind[i]);
            if (kind[i] == UNKNOWN) continue;
            out.writeByte(cols[i].length);
            for (long s : cols[i]) out.writeLong(Span.withMaterial(s, local.get(Span.material(s))));
        }
    }

    static Section read(int level, int x, int z, DataInput in) throws IOException {
        Section s = new Section(level, x, z);
        if (in.readByte() != FORMAT) return s;
        int[] mats = new int[in.readUnsignedShort()];
        for (int i = 0; i < mats.length; i++) mats[i] = parse(in.readUTF());
        for (int i = 0; i < s.cols.length; i++) {
            s.kind[i] = in.readByte();
            if (s.kind[i] == UNKNOWN) continue;
            long[] c = new long[in.readUnsignedByte()];
            for (int k = 0; k < c.length; k++) {
                long v = in.readLong();
                c[k] = Span.withMaterial(v, mats[Span.material(v)]);
            }
            s.cols[i] = c.length == 0 ? Span.NONE : c;
        }
        return s;
    }

    private static int parse(String name) {
        try {
            return Materials.id(BlockStateParser.parseForBlock(BuiltInRegistries.BLOCK.asLookup(), name, false).blockState());
        } catch (Exception removed) {   // bloco de um mod que saiu
            return Materials.STONE;
        }
    }
}
