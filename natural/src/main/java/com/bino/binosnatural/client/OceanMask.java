package com.bino.binosnatural.client;

import com.bino.binosnatural.BinosNatural;
import com.bino.binosnatural.ocean.OceanColumn;
import com.mojang.blaze3d.platform.NativeImage;
import it.unimi.dsi.fastutil.longs.LongArrayFIFOQueue;
import it.unimi.dsi.fastutil.longs.LongOpenHashSet;
import net.minecraft.client.Minecraft;
import net.minecraft.client.multiplayer.ClientLevel;
import net.minecraft.client.renderer.texture.DynamicTexture;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.level.ChunkPos;

// Mapa do mar em volta do jogador para a placa de video (02/12): uma textura 1024x1024 que da a volta no mundo (o
// pixel de cada coluna e' x mod 1024, z mod 1024, entao nao precisa de "origem"). Por coluna:
//   R = quanto da onda existe (0..255), G = profundidade (blocos x 12), B = distancia ate a terra (blocos x 16, v5),
//   A = 255 se e' mar aberto (o mar novo desenha).
// E' a MESMA regra da OceanColumn (que tambem esconde a face da agua do jogo e calcula a fisica).
// Cada chunk e' lido uma vez quando carrega (poucos por quadro) e de novo aos poucos (um chunk por quadro, em volta do
// jogador), para pegar blocos colocados/quebrados. Registrada como binosnatural:dynamic/ocean_mask - o shaderpack
// tambem pode ler (texture.gbuffers... = binosnatural:dynamic/ocean_mask).
// (02/12) Segunda textura do mesmo jeito: a cor da agua do bioma em cada coluna (binosnatural:dynamic/ocean_color), para
// o mar novo ter a cor do bioma e encontrar a agua do jogo sem a costura de cor.
public final class OceanMask {
    private OceanMask() {}

    public static final int SIZE = 1024;
    public static final ResourceLocation ID = ResourceLocation.fromNamespaceAndPath(BinosNatural.MOD_ID, "dynamic/ocean_mask");
    public static final ResourceLocation COLOR_ID = ResourceLocation.fromNamespaceAndPath(BinosNatural.MOD_ID, "dynamic/ocean_color");
    private static DynamicTexture tex, colTex;
    private static NativeImage img, colImg;
    private static final LongArrayFIFOQueue queue = new LongArrayFIFOQueue();
    private static final LongOpenHashSet queued = new LongOpenHashSet();
    private static int refreshIdx;

    public static int textureId() {
        ensure();
        return tex.getId();
    }

    public static int colorTextureId() {
        ensure();
        return colTex.getId();
    }

    private static void ensure() {
        if (tex != null) return;
        img = new NativeImage(NativeImage.Format.RGBA, SIZE, SIZE, true);
        img.fillRect(0, 0, SIZE, SIZE, 0);
        tex = new DynamicTexture(img);
        Minecraft.getInstance().getTextureManager().register(ID, tex);
        tex.upload();
        colImg = new NativeImage(NativeImage.Format.RGBA, SIZE, SIZE, true);
        colImg.fillRect(0, 0, SIZE, SIZE, 0xFFE4763F);   // ABGR: azul da agua do jogo
        colTex = new DynamicTexture(colImg);
        Minecraft.getInstance().getTextureManager().register(COLOR_ID, colTex);
        colTex.upload();
    }

    /** (03/12) a mascara num ponto do mundo, igual ao shader (bilinear): {onda, profundidade, distancia ate a costa} 0..1 */
    public static float[] sample(double x, double z, float[] out) {
        out[0] = out[1] = out[2] = 0f;
        if (img == null) return out;
        double tx = x - 0.5, tz = z - 0.5;
        int ix = (int) Math.floor(tx), iz = (int) Math.floor(tz);
        float fx = (float) (tx - ix), fz = (float) (tz - iz);
        for (int k = 0; k < 4; k++) {
            int px = img.getPixelRGBA(Math.floorMod(ix + (k & 1), SIZE), Math.floorMod(iz + (k >> 1), SIZE));
            float w = ((k & 1) == 0 ? 1 - fx : fx) * ((k >> 1) == 0 ? 1 - fz : fz);
            out[0] += w * (px & 255) / 255f;
            out[1] += w * (px >> 8 & 255) / 255f;
            out[2] += w * (px >> 16 & 255) / 255f;
        }
        return out;
    }

    public static void chunkLoaded(int cx, int cz) {
        // o chunk e os vizinhos (a distancia ate a terra atravessa a borda)
        // (03/12) raio 2: a distancia ate a terra vai a ~110 blocos (o resto e' corrigido pela releitura em volta)
        for (int dz = -2; dz <= 2; dz++)
            for (int dx = -2; dx <= 2; dx++) {
                long k = ChunkPos.asLong(cx + dx, cz + dz);
                if (queued.add(k)) queue.enqueue(k);
            }
    }

    public static void chunkUnloaded(int cx, int cz) {
        if (tex == null) return;
        long k = ChunkPos.asLong(cx, cz);
        queued.remove(k);
        int tx = Math.floorMod(cx * 16, SIZE), tz = Math.floorMod(cz * 16, SIZE);
        img.fillRect(tx, tz, 16, 16, 0);
        upload(tx, tz);
    }

    public static void clear() {
        queue.clear();
        queued.clear();
        if (tex == null) return;
        img.fillRect(0, 0, SIZE, SIZE, 0);
        tex.upload();
    }

    /** um pouco por quadro */
    public static void frame(ClientLevel level, int camCx, int camCz) {
        ensure();
        int sea = level.getSeaLevel();
        long until = System.nanoTime() + 1_500_000L;   // ate 1,5 ms por quadro
        for (int n = 0; n < 32 && !queue.isEmpty() && (n < 2 || System.nanoTime() < until); n++) {
            long k = queue.dequeueLong();
            queued.remove(k);
            int cx = ChunkPos.getX(k), cz = ChunkPos.getZ(k);
            if (level.hasChunk(cx, cz)) scan(level, cx, cz, sea);
        }
        // releitura em volta do jogador (raio 4 chunks: 81 chunks, uma volta a cada ~1,3 s)
        int side = 9;
        int i = refreshIdx++ % (side * side);
        int cx = camCx + i % side - side / 2, cz = camCz + i / side - side / 2;
        if (level.hasChunk(cx, cz)) scan(level, cx, cz, sea);
    }

    // (v5) distancia ate a terra em cada coluna de agua (03/12: 0..127,5 blocos, x2 no B da mascara): a espuma da praia e as
    // ondas que chegam na costa usam esse campo; misturado entre colunas ele faz curvas redondas em volta das pedras.
    // (03/12, 3o pedido) as ondas da costa vem de bem longe (~110 blocos): o campo fino (exato, ate 16 blocos) cuida da
    // beira; o grosso (celulas de 2 blocos, ate ~112 blocos) cuida de longe. Mais um campo fino de "qualquer coisa que
    // nao e' mar" (gelo, bloco rente a agua...) so para acalmar as ondas perto dela: antes, no oceano congelado, as
    // ondas subiam por cima do gelo e a malha cortada virava cacos.
    private static final int M = 16, G = 16 + 2 * M;
    private static final float[] dist = new float[G * G];     // ate a costa (bloco acima da agua)
    private static final float[] block = new float[G * G];    // ate qualquer coluna que nao e' mar
    private static final int MC = 112, CS = 2, GC = (16 + 2 * MC) / CS;
    private static final float[] coarse = new float[GC * GC];

    private static boolean land(ClientLevel level, int x, int z, int sea, net.minecraft.core.BlockPos.MutableBlockPos bp) {
        if (!level.hasChunk(x >> 4, z >> 4)) return false;
        bp.set(x, sea - 1, z);
        if (level.getFluidState(bp).is(net.minecraft.tags.FluidTags.WATER)) return false;
        // (03/12, pedido do Bino) costa = bloco pelo menos 1 acima do nivel da agua. Bloco rente a agua (mesmo nivel)
        // nao faz espuma nem para as ondas (vale para qualquer bloco: areia, pedra, gelo)
        bp.set(x, sea, z);
        return !level.getBlockState(bp).isAir() && !level.getFluidState(bp).is(net.minecraft.tags.FluidTags.WATER);
    }

    private static boolean notSea(ClientLevel level, int x, int z, int sea, net.minecraft.core.BlockPos.MutableBlockPos bp) {
        if (!level.hasChunk(x >> 4, z >> 4)) return false;
        bp.set(x, sea - 1, z);
        if (!level.getFluidState(bp).is(net.minecraft.tags.FluidTags.WATER)) return true;   // gelo, bloco rente a agua...
        return !level.getBlockState(bp.set(x, sea, z)).isAir();
    }

    /** distancia chanfrada (duas passadas) num quadro n x n; passo = tamanho da celula em blocos */
    private static void chamfer(float[] f, int n, float step) {
        final float d1 = step, d2 = 1.4142f * step;
        for (int z = 0; z < n; z++)
            for (int x = 0; x < n; x++) {
                float v = f[z * n + x];
                if (x > 0) v = Math.min(v, f[z * n + x - 1] + d1);
                if (z > 0) {
                    v = Math.min(v, f[(z - 1) * n + x] + d1);
                    if (x > 0) v = Math.min(v, f[(z - 1) * n + x - 1] + d2);
                    if (x < n - 1) v = Math.min(v, f[(z - 1) * n + x + 1] + d2);
                }
                f[z * n + x] = v;
            }
        for (int z = n - 1; z >= 0; z--)
            for (int x = n - 1; x >= 0; x--) {
                float v = f[z * n + x];
                if (x < n - 1) v = Math.min(v, f[z * n + x + 1] + d1);
                if (z < n - 1) {
                    v = Math.min(v, f[(z + 1) * n + x] + d1);
                    if (x < n - 1) v = Math.min(v, f[(z + 1) * n + x + 1] + d2);
                    if (x > 0) v = Math.min(v, f[(z + 1) * n + x - 1] + d2);
                }
                f[z * n + x] = v;
            }
    }

    private static void shoreField(ClientLevel level, int cx, int cz, int sea, net.minecraft.core.BlockPos.MutableBlockPos bp) {
        int x0 = cx * 16 - M, z0 = cz * 16 - M;
        for (int z = 0; z < G; z++)
            for (int x = 0; x < G; x++) {
                dist[z * G + x] = land(level, x0 + x, z0 + z, sea, bp) ? 0f : 9999f;
                block[z * G + x] = notSea(level, x0 + x, z0 + z, sea, bp) ? 0f : 9999f;
            }
        chamfer(dist, G, 1f);
        chamfer(block, G, 1f);
        int c0x = cx * 16 - MC, c0z = cz * 16 - MC;
        for (int z = 0; z < GC; z++)
            for (int x = 0; x < GC; x++)
                coarse[z * GC + x] = land(level, c0x + x * CS + 1, c0z + z * CS + 1, sea, bp) ? 0f : 9999f;
        chamfer(coarse, GC, CS);
    }

    /** distancia ate a costa na coluna (x,z) do chunk: fina perto, grossa longe */
    private static float shoreDist(int x, int z) {
        float f = dist[(z + M) * G + x + M];
        if (f < 14f) return f;
        float c = coarse[((z + MC) / CS) * GC + (x + MC) / CS];
        return Math.max(f < 9000f ? f : 14f, c);
    }

    private static void scan(ClientLevel level, int cx, int cz, int sea) {
        int tx = Math.floorMod(cx * 16, SIZE), tz = Math.floorMod(cz * 16, SIZE);
        boolean changed = false, colChanged = false;
        shoreField(level, cx, cz, sea, new net.minecraft.core.BlockPos.MutableBlockPos());
        net.minecraft.core.BlockPos.MutableBlockPos bp = new net.minecraft.core.BlockPos.MutableBlockPos();
        for (int z = 0; z < 16; z++)
            for (int x = 0; x < 16; x++) {
                int d = OceanColumn.depth(level, cx * 16 + x, cz * 16 + z, sea);
                if (d >= 0) {
                    int wc = net.minecraft.client.renderer.BiomeColors.getAverageWaterColor(level, bp.set(cx * 16 + x, sea - 1, cz * 16 + z));
                    int c = 0xFF000000 | (wc & 255) << 16 | (wc >> 8 & 255) << 8 | (wc >> 16 & 255);   // RGB -> ABGR
                    if (colImg.getPixelRGBA(tx + x, tz + z) != c) { colImg.setPixelRGBA(tx + x, tz + z, c); colChanged = true; }
                }
                int px;
                if (d < 0) px = 0;
                else {
                    // perto de gelo / bloco rente a agua a onda some (sem subir por cima dele)
                    float calm = Math.min(1f, Math.max(0f, (block[(z + M) * G + x + M] - 1f) / 5f));
                    int r = (int) Math.round(OceanColumn.ampOf(d) * calm * 255);
                    int g = Math.min(255, d * 12);
                    int b = (int) Math.min(255, shoreDist(x, z) * 2f);   // (03/12) x2: ate ~127 blocos
                    px = 0xFF000000 | (b << 16) | (g << 8) | r;   // NativeImage guarda ABGR
                }
                if (img.getPixelRGBA(tx + x, tz + z) != px) { img.setPixelRGBA(tx + x, tz + z, px); changed = true; }
            }
        if (changed) upload(tx, tz);
        if (colChanged) {
            colTex.bind();
            colImg.upload(0, tx, tz, tx, tz, 16, 16, false, false, false, false);
        }
    }

    private static void upload(int tx, int tz) {
        tex.bind();
        img.upload(0, tx, tz, tx, tz, 16, 16, false, false, false, false);
    }
}
