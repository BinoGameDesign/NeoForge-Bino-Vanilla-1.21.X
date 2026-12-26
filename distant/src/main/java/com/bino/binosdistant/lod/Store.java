package com.bino.binosdistant.lod;

import com.bino.binosdistant.BinosDistant;
import net.minecraft.resources.ResourceKey;
import net.minecraft.world.level.ChunkPos;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.chunk.storage.RegionFile;
import net.minecraft.world.level.chunk.storage.RegionStorageInfo;

import java.io.DataInputStream;
import java.io.DataOutputStream;
import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.LinkedHashMap;
import java.util.Map;

// Os pedacos no disco, no mesmo formato de regiao dos mundos do jogo (32 x 32 pedacos comprimidos por arquivo), uma pasta por nivel.
// Quem chama ja segura a trava do LodStore.
final class Store {
    private static final int OPEN = 48;
    private final Path dir;
    private final RegionStorageInfo info;
    private final LinkedHashMap<Long, RegionFile> files = new LinkedHashMap<>(16, 0.75f, true);

    private final int stamp;   // de que gerador veio a estimativa: se ele mudar, o pedaco gravado e' ignorado e refeito

    Store(Path dir, ResourceKey<Level> dimension, int stamp) {
        this.dir = dir;
        this.stamp = stamp;
        this.info = new RegionStorageInfo("distant", dimension, "distant");
    }

    private RegionFile file(int level, ChunkPos pos, boolean create) throws IOException {
        long key = Section.key(level, pos.getRegionX(), pos.getRegionZ());
        RegionFile f = files.get(key);
        if (f != null) return f;
        Path folder = dir.resolve("L" + level), path = folder.resolve("r." + pos.getRegionX() + "." + pos.getRegionZ() + ".mca");
        if (!create && !Files.exists(path)) return null;
        Files.createDirectories(folder);
        if (files.size() >= OPEN) {
            Map.Entry<Long, RegionFile> old = files.pollFirstEntry();
            old.getValue().close();
        }
        f = new RegionFile(info, path, folder, false);
        files.put(key, f);
        return f;
    }

    Section read(int level, int x, int z) {
        ChunkPos pos = new ChunkPos(x, z);
        try {
            RegionFile f = file(level, pos, false);
            if (f != null) try (DataInputStream in = f.getChunkDataInputStream(pos)) {
                if (in != null && in.readInt() == stamp) return Section.read(level, x, z, in);
            }
        } catch (Exception e) {
            BinosDistant.LOGGER.warn("Distant+: pedaco {} {} {} ilegivel, vai ser refeito", level, x, z, e);
        }
        return new Section(level, x, z);
    }

    void write(Section s) {
        ChunkPos pos = new ChunkPos(s.x, s.z);
        try (DataOutputStream out = file(s.level, pos, true).getChunkDataOutputStream(pos)) {
            out.writeInt(stamp);
            s.write(out);
            s.dirty = false;
        } catch (IOException e) {
            BinosDistant.LOGGER.warn("Distant+: nao consegui salvar o terreno distante", e);
        }
    }

    void close() {
        for (RegionFile f : files.values())
            try { f.close(); } catch (IOException e) { BinosDistant.LOGGER.warn("Distant+: erro ao fechar um arquivo", e); }
        files.clear();
    }
}
