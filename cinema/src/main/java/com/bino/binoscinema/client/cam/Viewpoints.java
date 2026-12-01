package com.bino.binoscinema.client.cam;

import com.bino.binoscinema.BinosCinema;
import net.minecraft.Util;
import net.minecraft.client.Minecraft;
import net.minecraft.core.BlockPos;
import net.minecraft.network.chat.Component;
import net.minecraft.util.Mth;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.levelgen.Heightmap;
import net.minecraft.world.level.storage.LevelResource;
import net.neoforged.fml.loading.FMLPaths;

import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.List;

// Mirantes (30/11): acha se o jogador esta num cume alto (bem acima de tudo em volta, ceu aberto) e lembra os mirantes
// ja vistos (por mundo, em config/binoscinema/mirantes/) para a cena so acontecer uma vez em cada lugar.
final class Viewpoints {
    private Viewpoints() {}

    private static final double SAME = 160;   // outro mirante a menos disso = o mesmo lugar
    private static String loadedFor;
    private static final List<long[]> seen = new ArrayList<>();   // dimensao (hash), x, z

    /** trocou de mundo: le de novo na proxima vez */
    static void reset() { loadedFor = null; }

    /** o jogador esta num cume? */
    static boolean isSummit(Level lvl, Player p) {
        BlockPos at = p.blockPosition();
        if (!lvl.canSeeSky(at.above())) return false;
        double y = p.getY();
        float nearMax = -1e9f, farSum = 0;
        int farN = 0;
        int[] radii = {6, 12, 24, 40, 64};
        for (int r : radii) {
            for (int i = 0; i < 12; i++) {
                double a = i * Math.PI / 6;
                int x = at.getX() + (int) Math.round(Math.cos(a) * r), z = at.getZ() + (int) Math.round(Math.sin(a) * r);
                if (!lvl.hasChunk(x >> 4, z >> 4)) continue;
                int h = lvl.getHeight(Heightmap.Types.MOTION_BLOCKING_NO_LEAVES, x, z);
                if (r <= 12) nearMax = Math.max(nearMax, h);
                else { farSum += h; farN++; }
            }
        }
        if (farN < 20) return false;
        return y >= nearMax - 1.5 && y - farSum / farN >= 22;
    }

    static boolean seenNear(Minecraft mc, Player p) {
        load(mc);
        long dim = p.level().dimension().location().toString().hashCode();
        for (long[] v : seen)
            if (v[0] == dim && Mth.square(v[1] - p.getX()) + Mth.square(v[2] - p.getZ()) < SAME * SAME) return true;
        return false;
    }

    static void remember(Minecraft mc, Player p) {
        load(mc);
        seen.add(new long[]{p.level().dimension().location().toString().hashCode(), (long) p.getX(), (long) p.getZ()});
        try {
            Path f = file(mc);
            Files.createDirectories(f.getParent());
            StringBuilder sb = new StringBuilder();
            for (long[] v : seen) sb.append(v[0]).append(' ').append(v[1]).append(' ').append(v[2]).append('\n');
            Files.writeString(f, sb.toString());
        } catch (Exception e) {
            BinosCinema.LOGGER.warn("Nao deu para salvar os mirantes", e);
        }
    }

    /** nome para o titulo: a regiao do Vanilla+ (se estiver instalado) ou o bioma */
    static String title(Minecraft mc, Player p) {
        try {
            Class<?> c = Class.forName("com.bino.binosvanillaplus.client.regions.BiomeRegions");
            Object r = c.getMethod("regionAtBlock", int.class, int.class).invoke(null, p.getBlockX(), p.getBlockZ());
            if (r != null) {
                Object n = r.getClass().getField("name").get(r);
                if (n instanceof String s && !s.isBlank()) return s;
            }
        } catch (Throwable ignored) { }
        var key = p.level().getBiome(p.blockPosition()).unwrapKey();
        return key.map(k -> Component.translatable(Util.makeDescriptionId("biome", k.location())).getString()).orElse("");
    }

    private static void load(Minecraft mc) {
        String id = worldId(mc);
        if (id.equals(loadedFor)) return;
        loadedFor = id;
        seen.clear();
        try {
            Path f = file(mc);
            if (!Files.exists(f)) return;
            for (String line : Files.readAllLines(f)) {
                String[] s = line.trim().split(" ");
                if (s.length == 3) seen.add(new long[]{Long.parseLong(s[0]), Long.parseLong(s[1]), Long.parseLong(s[2])});
            }
        } catch (Exception e) {
            BinosCinema.LOGGER.warn("Nao deu para ler os mirantes", e);
        }
    }

    private static Path file(Minecraft mc) {
        return FMLPaths.CONFIGDIR.get().resolve("binoscinema").resolve("mirantes").resolve(worldId(mc) + ".txt");
    }

    private static String worldId(Minecraft mc) {
        String id;
        if (mc.getSingleplayerServer() != null) id = "sp_" + mc.getSingleplayerServer().getWorldPath(LevelResource.ROOT).toAbsolutePath().normalize().getFileName();
        else if (mc.getCurrentServer() != null) id = "mp_" + mc.getCurrentServer().ip;
        else id = "outro";
        return id.replaceAll("[^A-Za-z0-9_.-]", "_");
    }
}
