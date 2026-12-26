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
        private final BlockPaint paint;
        private final boolean textured;
        private final float over;
        private final int level;
        private float low = Float.MAX_VALUE, high = -Float.MAX_VALUE;

        Part(int tiles, boolean pack, Object2IntMap<?> ids, TextureAtlasSprite white, BlockPaint paint, boolean textured, int level) {
            this.level = level;
            over = 0.005f * (1 << level);
            start = new int[tiles + 1];
            this.pack = pack;
            this.ids = ids;
            this.paint = paint;
            this.textured = textured;
            u0 = white.getU(0.25f); u1 = white.getU(0.75f); v0 = white.getV(0.25f); v1 = white.getV(0.75f);
        }

        @Override
        public void quad(int side, int x0, float y0, int z0, int x1, float y1, int z1, long s) {
            if (bb == null) bb = new BufferBuilder(bytes = new ByteBufferBuilder(1 << 16), VertexFormat.Mode.QUADS, DefaultVertexFormat.BLOCK);
            int mat = Span.material(s);
            if (pack && mat != last) Link.block(bb, Materials.state(last = mat), ids);
            boolean flat = side == Mesher.UP || side == Mesher.DOWN;
            BlockPaint.Look look = paint.look(mat, flat);
            int rgb = Span.rgb(s), r = rgb >> 16, g = rgb >> 8 & 255, b = rgb & 255;
            boolean hollow = textured && level == 0 && !look.full();   // folhas: textura furada, com um fundo escuro atras para nao ver o ceu
            boolean image = textured && look.full() || hollow || Span.water(s);
            if (image) {   // a textura ja traz a cor dela: o vertice leva so o tom que falta
                r = look.own() ? Math.min(255, r * 255 / look.r()) : 235;
                g = look.own() ? Math.min(255, g * 255 / look.g()) : 235;
                b = look.own() ? Math.min(255, b * 255 / look.b()) : 235;
            } else if (!look.own()) { r = look.r() * 235 / 255; g = look.g() * 235 / 255; b = look.b() * 235 / 255; }   // lado da grama: terra
            float k = pack ? 1 : SHADE[side];   // com shaderpack, quem sombreia e' ele
            int c = 255 << 24 | (int) (r * k) << 16 | (int) (g * k) << 8 | (int) (b * k), light = LightTexture.pack(Span.light(s), 15);
            low = Math.min(low, y0);
            high = Math.max(high, y1);
            if (!image) {
                face(side, x0, y0, z0, x1, y1, z1, c, light, u0, u1, v0, v1);
                return;
            }
            if (hollow) {
                float in = -0.15f, ix = NORMAL[side][0] * in, iy = NORMAL[side][1] * in, iz = NORMAL[side][2] * in, d = 0.55f * k;
                int back = 255 << 24 | (int) ((rgb >> 16) * d) << 16 | (int) ((rgb >> 8 & 255) * d) << 8 | (int) ((rgb & 255) * d);
                face(side, x0 + ix, y0 + iy, z0 + iz, x1 + ix, y1 + iy, z1 + iz, back, light, u0, u1, v0, v1);
            }
            float v = look.v1();
            if (flat) face(side, x0, y0, z0, x1, y1, z1, c, light, look.u0(), look.u1(), look.v0(), v);
            else {   // parede alta: repete a textura, para nao esticar
                float tall = y1 - y0, wide = Math.max(x1 - x0, z1 - z0), rows = Math.clamp(tall / wide, 1f, 12f);
                int n = (int) rows;
                if (tall < wide) v = look.v0() + (v - look.v0()) * tall / wide;
                for (int i = 0; i < n; i++) face(side, x0, y1 - tall * (i + 1) / n, z0, x1, y1 - tall * i / n, z1, c, light, look.u0(), look.u1(), look.v0(), v);
            }
        }

        /** um plano na diagonal, visto dos dois lados: a esta distancia parece igual ao X do jogo */
        @Override
        public void plant(int x, int y, int z, long s) {
            if (bb == null) bb = new BufferBuilder(bytes = new ByteBufferBuilder(1 << 16), VertexFormat.Mode.QUADS, DefaultVertexFormat.BLOCK);
            int mat = Span.material(s);
            if (pack && mat != last) Link.block(bb, Materials.state(last = mat), ids);
            BlockPaint.Look look = paint.look(mat, true);
            int rgb = Span.rgb(s), c = 255 << 24 | Math.min(255, (rgb >> 16) * 255 / look.r()) << 16
                    | Math.min(255, (rgb >> 8 & 255) * 255 / look.g()) << 8 | Math.min(255, (rgb & 255) * 255 / look.b());
            int light = LightTexture.pack(Span.light(s), 15), turn = (x * 31 ^ z * 17) >> 2 & 1;   // metade em cada diagonal
            high = Math.max(high, y + 1);
            for (int side = 0; side < 2; side++) for (int i = 0; i < 4; i++) {
                boolean right = i > 1 ^ side == 1, top = i == 0 || i == 3;
                bb.addVertex(right ? x + 0.9f : x + 0.1f, top ? y + 1 : y, right ^ turn == 1 ? z + 0.9f : z + 0.1f, c,
                        right ? look.u1() : look.u0(), top ? look.v0() : look.v1(), OverlayTexture.NO_OVERLAY, light, 0, 1, 0);
            }
            quads += 2;
        }

        private void face(int side, float x0, float y0, float z0, float x1, float y1, float z1, int c, int light, float ua, float ub, float va, float vb) {
            // cada face passa um fio da vizinha: faces de tamanhos diferentes lado a lado deixavam pontinhos abertos entre elas
            if (x0 != x1) { x0 -= over; x1 += over; }
            if (y0 != y1) { y0 -= over; y1 += over; }
            if (z0 != z1) { z0 -= over; z1 += over; }
            float[] p = switch (side) {   // sempre no sentido contrario ao relogio, visto de fora, comecando em cima a esquerda
                case Mesher.UP -> new float[]{x0, y0, z0, x0, y0, z1, x1, y0, z1, x1, y0, z0};
                case Mesher.DOWN -> new float[]{x0, y0, z1, x0, y0, z0, x1, y0, z0, x1, y0, z1};
                case Mesher.NORTH -> new float[]{x1, y1, z0, x1, y0, z0, x0, y0, z0, x0, y1, z0};
                case Mesher.SOUTH -> new float[]{x0, y1, z0, x0, y0, z0, x1, y0, z0, x1, y1, z0};
                case Mesher.WEST -> new float[]{x0, y1, z0, x0, y0, z0, x0, y0, z1, x0, y1, z1};
                default -> new float[]{x0, y1, z1, x0, y0, z1, x0, y0, z0, x0, y1, z0};
            };
            int[] n = NORMAL[side];
            for (int i = 0; i < 4; i++)
                bb.addVertex(p[i * 3], p[i * 3 + 1], p[i * 3 + 2], c, i < 2 ? ua : ub, i == 0 || i == 3 ? va : vb, OverlayTexture.NO_OVERLAY, light, n[0], n[1], n[2]);
            quads++;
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

    private Mesh(int side, boolean pack, Object2IntMap<?> ids, TextureAtlasSprite white, BlockPaint paint, int level) {
        this.side = side;
        solid = new Part(side * side, pack, ids, white, paint, level <= Mesher.TEXTURED, level);
        water = new Part(side * side, pack, ids, white, paint, true, level);   // a transparencia da agua vem da textura
    }

    static Mesh build(Section s, int minY, boolean pack, Object2IntMap<?> ids, TextureAtlasSprite white, BlockPaint paint) {
        int side = Section.SIZE / Mesher.tileCells(s.level);
        Mesh m = new Mesh(side, pack, ids, white, paint, s.level);
        s = Mesher.light(s);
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
