package com.bino.binosnatural.client.foliage;

import com.mojang.blaze3d.vertex.BufferBuilder;
import com.mojang.blaze3d.vertex.ByteBufferBuilder;
import com.mojang.blaze3d.vertex.DefaultVertexFormat;
import com.mojang.blaze3d.vertex.MeshData;
import com.mojang.blaze3d.vertex.VertexBuffer;
import com.mojang.blaze3d.vertex.VertexFormat;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.List;
import net.minecraft.client.renderer.texture.OverlayTexture;
import net.minecraft.util.Mth;
import net.minecraft.world.level.block.state.BlockState;

// Faces de um pedaco de folhagem (24/12). Guarda as plantas EM PE; ao enviar para a placa de video, deita as que estao
// amassadas (Trail). Assim, quando alguem passa, so' o envio e' refeito, e nao a conta de onde nasce cada planta.
final class FoliageMesh {
    private static final int V = 20;   // por face: 4 x (x, y, z, u, v)
    private static final int Q = 4;    // por face: raiz x, raiz z, chao y, quanto deita
    private static final ByteBufferBuilder BYTES = new ByteBufferBuilder(1 << 18);

    private float[] verts = new float[V * 64], root = new float[Q * 64];
    private int[] color = new int[4 * 64], light = new int[4 * 64];
    private final List<BlockState> state = new ArrayList<>();
    private VertexBuffer vbo;
    private boolean filled;

    int size() { return state.size(); }
    boolean filled() { return filled; }

    void reset() { state.clear(); }

    /** nova face; devolve onde escrever os 4 vertices (vert) */
    int face(BlockState as, float rootX, float rootZ, float floor, float bends) {
        int i = state.size();
        if (i * V == verts.length) {
            verts = Arrays.copyOf(verts, verts.length * 2);
            root = Arrays.copyOf(root, root.length * 2);
            color = Arrays.copyOf(color, color.length * 2);
            light = Arrays.copyOf(light, light.length * 2);
        }
        state.add(as);
        root[i * Q] = rootX; root[i * Q + 1] = rootZ; root[i * Q + 2] = floor; root[i * Q + 3] = bends;
        return i;
    }

    void vert(int face, int n, float x, float y, float z, float u, float v, int argb, int packedLight) {
        int o = face * V + n * 5;
        verts[o] = x; verts[o + 1] = y; verts[o + 2] = z; verts[o + 3] = u; verts[o + 4] = v;
        color[face * 4 + n] = argb;
        light[face * 4 + n] = packedLight;
    }

    /** x0, y0, z0 = canto do pedaco no mundo; pack = shaderpack ligado */
    void upload(int x0, int y0, int z0, boolean pack) {
        filled = false;
        if (state.isEmpty()) return;
        BufferBuilder bb = new BufferBuilder(BYTES, VertexFormat.Mode.QUADS, DefaultVertexFormat.BLOCK);
        float[] t = new float[3];
        BlockState last = null;
        int lx = 0, ly = 0, lz = 0;
        for (int i = 0; i < state.size(); i++) {
            float rx = root[i * Q], rz = root[i * Q + 1], floor = root[i * Q + 2], bends = root[i * Q + 3];
            boolean flat = bends > 0 && Trail.sample(x0 + rx, y0 + Math.round(floor), z0 + rz, bends < 1, t);
            float amount = flat ? t[2] * bends : 0;
            if (pack) {   // so quando muda de bloco: as faces de um bloco vem juntas
                int bx = Mth.floor(rx), by = Math.round(floor), bz = Mth.floor(rz);
                if (state.get(i) != last || bx != lx || by != ly || bz != lz) IrisTerrain.block(bb, last = state.get(i), lx = bx, ly = by, lz = bz);
            }
            for (int n = 0; n < 4; n++) {
                int o = i * V + n * 5, c = color[i * 4 + n];
                float x = verts[o], y = verts[o + 1], z = verts[o + 2], h = Math.max(0, y - floor);
                if (flat) {
                    x += t[0] * h * 0.85f * amount;
                    z += t[1] * h * 0.85f * amount;
                    y -= h * 0.72f * amount;
                    h = y - floor;
                }
                // sem shaderpack, a transparencia da cor leva a altura (0 a 2 blocos): o nosso shader balanca por ela
                if (!pack) c = c & 0xFFFFFF | (bends > 0 ? Mth.clamp((int) (h * 127.5f), 0, 255) : 0) << 24;
                bb.addVertex(x, y, z, c, verts[o + 3], verts[o + 4], OverlayTexture.NO_OVERLAY, light[i * 4 + n], 0, 1, 0);
            }
        }
        MeshData md = bb.build();
        if (md == null) return;
        if (vbo == null) vbo = new VertexBuffer(VertexBuffer.Usage.DYNAMIC);
        vbo.bind();
        vbo.upload(md);
        VertexBuffer.unbind();
        filled = true;
    }

    void draw() {
        vbo.bind();
        vbo.draw();
    }

    void close() {
        if (vbo != null) vbo.close();
        vbo = null;
        filled = false;
        state.clear();
    }
}
