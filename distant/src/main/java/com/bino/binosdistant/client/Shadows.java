package com.bino.binosdistant.client;

import com.bino.binosdistant.lod.Section;
import com.mojang.blaze3d.platform.GlStateManager;
import com.mojang.blaze3d.systems.RenderSystem;
import net.minecraft.world.phys.Vec3;
import org.lwjgl.opengl.GL11;
import org.lwjgl.opengl.GL30;
import org.lwjgl.system.MemoryUtil;

import java.nio.FloatBuffer;
import java.util.HashMap;
import java.util.Map;
import java.util.Set;
import java.util.concurrent.ConcurrentHashMap;
import java.util.concurrent.ConcurrentLinkedQueue;

// Mapa de alturas do mundo em volta (1 ponto a cada 16 blocos), numa textura que da a volta: 1024 pontos = 16 km, e cada
// lugar do mundo cai sempre no mesmo ponto. A nevoa (distant_haze) anda por ele em direcao ao sol: se bater num morro, e' sombra.
final class Shadows implements AutoCloseable {
    static final int LEVEL = 4, SIZE = 1024;   // nivel 4: colunas de 16 blocos
    private static final int GRID = SIZE / Section.SIZE;

    interface Job { void read(int x, int z); }
    private record Patch(int x, int z, float[] heights) {}

    private final Map<Long, Long> asked = new HashMap<>();   // pedaco -> quando foi pedido
    private final Set<Long> stale = ConcurrentHashMap.newKeySet();
    private final ConcurrentLinkedQueue<Patch> done = new ConcurrentLinkedQueue<>();
    private int texture = -1;
    private long tick;

    void changed(long key) { stale.add(key); }

    /** 1 pedido por tick, do mais perto para o mais longe */
    void request(Vec3 eye, int range, Job job) {
        tick++;
        int size = Section.SIZE << LEVEL, cx = (int) Math.floor(eye.x / size), cz = (int) Math.floor(eye.z / size), r = Math.min(GRID / 2 - 1, range / size + 1);
        for (int ring = 0; ring <= r; ring++)
            for (int x = cx - ring; x <= cx + ring; x++)
                for (int z = cz - ring; z <= cz + ring; z += Math.abs(x - cx) == ring ? 1 : Math.max(1, ring * 2)) {
                    long key = Section.key(LEVEL, x, z);
                    Long when = asked.get(key);
                    if (when != null && (tick - when < 200 || !stale.contains(key))) continue;
                    stale.remove(key);
                    asked.put(key, tick);
                    job.read(x, z);
                    return;
                }
        // longe demais: o lugar dele na textura ja e' de outro
        if (tick % 200 == 0) asked.keySet().removeIf(k -> {
            int x = (int) (k << 4 >> 34), z = (int) (k << 34 >> 34);
            return Math.max(Math.abs(x - cx), Math.abs(z - cz)) > GRID / 2;
        });
    }

    /** em segundo plano */
    void read(Section s) { done.add(new Patch(s.x, s.z, s.heights())); }

    /** a textura, com o que ficou pronto; -1 enquanto nao ha nada */
    int texture() {
        Patch p = done.poll();
        if (p == null) return texture;
        if (texture < 0) {
            texture = GlStateManager._genTexture();
            RenderSystem.bindTexture(texture);
            FloatBuffer low = MemoryUtil.memAllocFloat(SIZE * SIZE);
            for (int i = 0; i < SIZE * SIZE; i++) low.put(i, Section.NO_HEIGHT);
            unpack();
            GL11.glTexImage2D(GL11.GL_TEXTURE_2D, 0, GL30.GL_R32F, SIZE, SIZE, 0, GL11.GL_RED, GL11.GL_FLOAT, low);
            MemoryUtil.memFree(low);
            GlStateManager._texParameter(GL11.GL_TEXTURE_2D, GL11.GL_TEXTURE_MIN_FILTER, GL11.GL_LINEAR);
            GlStateManager._texParameter(GL11.GL_TEXTURE_2D, GL11.GL_TEXTURE_MAG_FILTER, GL11.GL_LINEAR);
            GlStateManager._texParameter(GL11.GL_TEXTURE_2D, GL11.GL_TEXTURE_WRAP_S, GL11.GL_REPEAT);
            GlStateManager._texParameter(GL11.GL_TEXTURE_2D, GL11.GL_TEXTURE_WRAP_T, GL11.GL_REPEAT);
        }
        RenderSystem.bindTexture(texture);
        unpack();
        for (int i = 0; p != null && i < 8; i++, p = i < 8 ? done.poll() : null)
            GL11.glTexSubImage2D(GL11.GL_TEXTURE_2D, 0, Math.floorMod(p.x, GRID) * Section.SIZE, Math.floorMod(p.z, GRID) * Section.SIZE, Section.SIZE, Section.SIZE, GL11.GL_RED, GL11.GL_FLOAT, p.heights);
        return texture;
    }

    /** o jogo deixa estes ajustes de copia como a ultima textura precisou */
    private static void unpack() {
        GlStateManager._pixelStore(GL11.GL_UNPACK_ROW_LENGTH, 0);
        GlStateManager._pixelStore(GL11.GL_UNPACK_SKIP_ROWS, 0);
        GlStateManager._pixelStore(GL11.GL_UNPACK_SKIP_PIXELS, 0);
        GlStateManager._pixelStore(GL11.GL_UNPACK_ALIGNMENT, 4);
    }

    @Override
    public void close() {
        if (texture >= 0) RenderSystem.deleteTexture(texture);
        texture = -1;
    }
}
