package com.bino.binosdistant.client;

import com.bino.binosdistant.lod.Materials;
import com.bino.binosdistant.lod.Mesher;
import com.bino.binosdistant.lod.Section;
import com.bino.binosdistant.lod.Span;
import com.mojang.blaze3d.vertex.BufferBuilder;
import com.mojang.blaze3d.vertex.ByteBufferBuilder;
import com.mojang.blaze3d.vertex.DefaultVertexFormat;
import com.mojang.blaze3d.vertex.MeshData;
import com.mojang.blaze3d.vertex.VertexBuffer;
import com.mojang.blaze3d.vertex.VertexFormat;
import it.unimi.dsi.fastutil.objects.Object2IntMap;
import net.minecraft.client.renderer.LightTexture;
import net.minecraft.client.renderer.texture.OverlayTexture;
import net.minecraft.client.renderer.texture.TextureAtlasSprite;

// As faces de um pedaco, prontas para a placa de video. Montada em segundo plano (build), enviada no desenho (upload).
// Usa o formato de bloco do jogo: assim o shader do jogo, ou o do shaderpack, trata o terreno distante como terreno.
final class Mesh implements AutoCloseable {
    /** uma das duas partes: solido ou agua */
    static final class Part implements Mesher.Out {
        private static final float[] SHADE = {1, 0.5f, 0.8f, 0.8f, 0.6f, 0.6f};   // o sombreado do jogo por lado
        private static final int[][] NORMAL = {{0, 1, 0}, {0, -1, 0}, {0, 0, -1}, {0, 0, 1}, {-1, 0, 0}, {1, 0, 0}};
        final int[] start;       // primeira face de cada quadro (e o total no fim)
        VertexBuffer vbo;
        private ByteBufferBuilder bytes;
        private BufferBuilder bb;
        private MeshData data;
        private int quads, last = -1;
        private final boolean pack;
        private final Object2IntMap<?> ids;
        private final float u0, u1, v0, v1;
        private final int alpha;
        private float low = Float.MAX_VALUE, high = -Float.MAX_VALUE;

        Part(int tiles, boolean pack, Object2IntMap<?> ids, TextureAtlasSprite white, int alpha) {
            start = new int[tiles + 1];
            this.pack = pack;
            this.ids = ids;
            this.alpha = alpha << 24;
            u0 = white.getU(0.25f); u1 = white.getU(0.75f); v0 = white.getV(0.25f); v1 = white.getV(0.75f);
        }

        @Override
        public void quad(int side, int x0, float y0, int z0, int x1, float y1, int z1, long s) {
            if (bb == null) bb = new BufferBuilder(bytes = new ByteBufferBuilder(1 << 16), VertexFormat.Mode.QUADS, DefaultVertexFormat.BLOCK);
            int mat = Span.material(s);
            if (pack && mat != last) Link.block(bb, Materials.state(last = mat), ids);
            float k = pack ? 1 : SHADE[side];   // com shaderpack, quem sombreia e' ele
            int rgb = Span.rgb(s), c = alpha | (int) ((rgb >> 16) * k) << 16 | (int) ((rgb >> 8 & 255) * k) << 8 | (int) ((rgb & 255) * k);
            int light = LightTexture.pack(Span.light(s), 15);
            switch (side) {   // sempre no sentido contrario ao relogio, visto de fora
                case Mesher.UP -> quad(c, light, side, x0, y0, z0, x0, y0, z1, x1, y0, z1, x1, y0, z0);
                case Mesher.DOWN -> quad(c, light, side, x0, y0, z1, x0, y0, z0, x1, y0, z0, x1, y0, z1);
                case Mesher.NORTH -> quad(c, light, side, x1, y1, z0, x1, y0, z0, x0, y0, z0, x0, y1, z0);
                case Mesher.SOUTH -> quad(c, light, side, x0, y1, z0, x0, y0, z0, x1, y0, z0, x1, y1, z0);
                case Mesher.WEST -> quad(c, light, side, x0, y1, z0, x0, y0, z0, x0, y0, z1, x0, y1, z1);
                default -> quad(c, light, side, x0, y1, z1, x0, y0, z1, x0, y0, z0, x0, y1, z0);
            }
            low = Math.min(low, y0);
            high = Math.max(high, y1);
            quads++;
        }

        private void quad(int c, int light, int side, float ax, float ay, float az, float bx, float by, float bz, float cx, float cy, float cz, float dx, float dy, float dz) {
            int[] n = NORMAL[side];
            bb.addVertex(ax, ay, az, c, u0, v0, OverlayTexture.NO_OVERLAY, light, n[0], n[1], n[2]);
            bb.addVertex(bx, by, bz, c, u0, v1, OverlayTexture.NO_OVERLAY, light, n[0], n[1], n[2]);
            bb.addVertex(cx, cy, cz, c, u1, v1, OverlayTexture.NO_OVERLAY, light, n[0], n[1], n[2]);
            bb.addVertex(dx, dy, dz, c, u1, v0, OverlayTexture.NO_OVERLAY, light, n[0], n[1], n[2]);
        }

        private void upload() {
            if (data == null) return;
            vbo = new VertexBuffer(VertexBuffer.Usage.STATIC);
            vbo.bind();
            vbo.upload(data);   // fecha data
            data = null;
            VertexBuffer.unbind();
            freeBytes();
        }

        private void freeBytes() {
            if (data != null) data.close();
            data = null;
            if (bytes != null) bytes.close();
            bytes = null;
            bb = null;
        }

        private void close() {
            freeBytes();
            if (vbo != null) vbo.close();
            vbo = null;
        }
    }

    final Part solid, water;
    final int side;   // quadros por lado
    float low, high;

    private Mesh(int side, boolean pack, Object2IntMap<?> ids, TextureAtlasSprite white) {
        this.side = side;
        solid = new Part(side * side, pack, ids, white, 255);
        water = new Part(side * side, pack, ids, white, 180);   // a transparencia da agua do jogo
    }

    static Mesh build(Section s, int minY, boolean pack, Object2IntMap<?> ids, TextureAtlasSprite white) {
        int side = Section.SIZE / Mesher.tileCells(s.level);
        Mesh m = new Mesh(side, pack, ids, white);
        try {
            for (int t = 0; t < side * side; t++) {
                Mesher.tile(s, t % side, t / side, minY, m.solid, m.water);
                m.solid.start[t + 1] = m.solid.quads;
                m.water.start[t + 1] = m.water.quads;
            }
            for (Part p : new Part[]{m.solid, m.water}) if (p.bb != null) p.data = p.bb.build();
        } catch (Throwable t) {
            m.close();
            throw t;
        }
        m.low = Math.min(m.solid.low, m.water.low);
        m.high = Math.max(m.solid.high, m.water.high);
        return m;
    }

    boolean empty() { return solid.quads + water.quads == 0; }
    int bytes() { return (solid.quads + water.quads) * 4 * DefaultVertexFormat.BLOCK.getVertexSize(); }

    void upload() {
        solid.upload();
        water.upload();
    }

    @Override
    public void close() {
        solid.close();
        water.close();
    }
}
