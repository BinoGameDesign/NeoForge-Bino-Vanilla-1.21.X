package com.bino.binosdistant.lod;

import net.minecraft.resources.ResourceKey;
import net.minecraft.world.level.Level;

import java.nio.file.Path;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.function.LongConsumer;

// Os pedacos de um mundo: memoria (os usados por ultimo) + disco. Pode ser usado de varias threads.
// Um chunk de verdade entra no nivel 0 e sobe reduzido ate o ultimo nivel.
public final class LodStore {
    private static final int KEEP = 320;   // uns 150 KB cada
    private final Store disk;
    private final LongConsumer changed;    // recebe Section.key de cada pedaco que mudou
    private final LinkedHashMap<Long, Section> memory = new LinkedHashMap<>(64, 0.75f, true);
    private boolean closed;

    public LodStore(Path dir, ResourceKey<Level> dimension, int stamp, LongConsumer changed) {
        this.disk = new Store(dir, dimension, stamp);
        this.changed = changed;
    }

    public synchronized Section get(int level, int x, int z) {
        long key = Section.key(level, x, z);
        Section s = memory.get(key);
        if (s != null) return s;
        s = closed ? new Section(level, x, z) : disk.read(level, x, z);
        memory.put(key, s);
        while (memory.size() > KEEP) {
            Map.Entry<Long, Section> old = memory.pollFirstEntry();
            if (old.getValue().dirty) disk.write(old.getValue());
        }
        return s;
    }

    /** le o pedaco e, se houver gerador, estima o que falta (a conta e' feita fora da trava) */
    public Section complete(int level, int x, int z, Guess guess) {
        Section s = get(level, x, z);
        if (guess == null || !s.hasUnknown()) return s;
        return fill(level, x, z, guess.columns(level, x, z, s.kind));
    }

    /** estimativa pronta: preenche so o que continua desconhecido. Devolve o pedaco atual */
    private synchronized Section fill(int level, int x, int z, long[][] cols) {
        Section s = get(level, x, z);
        for (int i = 0; i < cols.length; i++) if (cols[i] != null && s.kind[i] == Section.UNKNOWN) s.set(i, cols[i], Section.GUESS);
        return s;
    }

    /** chunk de verdade ja importado? (olha o nivel 4, em que uma coluna e' um chunk) */
    public synchronized boolean hasChunk(int cx, int cz) {
        return get(4, cx >> 6, cz >> 6).kind[(cz & 63) * 64 + (cx & 63)] == Section.REAL;
    }

    public synchronized void putChunk(int cx, int cz, long[][] cols) {
        if (closed) return;
        Section below = get(0, cx >> 2, cz >> 2);
        boolean any = false;
        for (int i = 0; i < 256; i++)
            any |= below.set(((cz & 3) * 16 + (i >> 4)) * 64 + (cx & 3) * 16 + (i & 15), cols[i], Section.REAL);
        if (!any) return;
        changed.accept(Section.key(0, below.x, below.z));
        for (int l = 1; l <= Section.MAX_LEVEL; l++) {
            int x0 = cx * 16 >> l, z0 = cz * 16 >> l, n = Math.max(1, 16 >> l);   // celulas deste nivel que o chunk toca
            Section up = get(l, x0 >> 6, z0 >> 6);
            any = false;
            for (int z = z0; z < z0 + n; z++)
                for (int x = x0; x < x0 + n; x++)
                    any |= up.reduce((z & 63) * 64 + (x & 63), below, x * 2 & 63, z * 2 & 63);
            if (!any) return;
            changed.accept(Section.key(l, up.x, up.z));
            below = up;
        }
    }

    public synchronized void save() {
        if (closed) return;
        List<Section> all = new ArrayList<>(memory.values());
        for (Section s : all) if (s.dirty) disk.write(s);
    }

    public synchronized void close() {
        save();
        closed = true;
        disk.close();
        memory.clear();
    }
}
