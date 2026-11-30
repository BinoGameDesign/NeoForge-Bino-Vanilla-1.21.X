package com.bino.binosmovement.client.face;

import com.mojang.blaze3d.platform.NativeImage;
import com.mojang.blaze3d.systems.RenderSystem;
import net.minecraft.client.Minecraft;
import net.minecraft.client.renderer.texture.AbstractTexture;
import net.minecraft.resources.ResourceLocation;
import org.lwjgl.opengl.GL11;

import java.util.HashMap;
import java.util.Map;

// Onde ficam olhos, sobrancelhas, boca e a cor da pele no rosto de uma textura (skin do jogador, zumbi, aldeao...).
// Le os pixels da propria textura (copiada da placa de video uma vez e guardada) e procura:
//  - a cor da pele = a cor que mais aparece no rosto;
//  - a linha dos olhos = a linha (entre a 3a e a 7a) com pixels diferentes da pele nas duas metades do rosto;
//    em cada metade, o pedaco continuo mais perto do meio da metade e' um olho; o pixel mais escuro dele e' a pupila e
//    o mais claro e' o branco do olho (se forem bem diferentes);
//  - sobrancelhas = pixels mais escuros que a pele na linha de cima dos olhos (se a linha inteira for cabelo, nao ha);
//  - boca = a primeira linha abaixo dos olhos com 2+ pixels escuros no meio do rosto.
// Nas skins de jogador, o que a camada de cima (chapeu) cobre conta como o pixel visivel.
// Texturas que nao sao 64 de largura (skins HD) ficam sem rosto animado.
final class FaceMap {
    /** um pixel do rosto que aparece: de onde vem a cor na textura e se e' da camada de cima */
    record Px(int u, int v, boolean hat, int rgb) {}

    final int faceH;            // 8 (jogador/zumbi) ou 10 (aldeao/illager)
    int texH = 64;              // altura da textura (64 ou 32)
    final Px[][] grid;          // [coluna][linha]
    final Px skin;
    final int eyeRow;
    final int[][] eyes;         // {inicio, fim (inclusive), pupila de, pupila ate (ou -1), branco (coluna) ou -1, altura}
    final Px[] lid;             // cor da palpebra de cada olho
    final boolean[] brow;       // colunas com sobrancelha (na linha eyeRow-1)
    final int mouthRow, mouthL, mouthR;
    int eyeH = 1;               // altura do olho mais alto (1 a 3 linhas)

    private FaceMap(int faceH, Px[][] grid, Px skin, int eyeRow, int[][] eyes, Px[] lid, boolean[] brow, int mouthRow, int mouthL, int mouthR) {
        this.faceH = faceH; this.grid = grid; this.skin = skin; this.eyeRow = eyeRow; this.eyes = eyes; this.lid = lid;
        this.brow = brow; this.mouthRow = mouthRow; this.mouthL = mouthL; this.mouthR = mouthR;
    }

    boolean hasBrows() { for (boolean b : brow) if (b) return true; return false; }

    // ---------------------------------------------------------------- cache (uma leitura por textura)
    private static final Map<ResourceLocation, FaceMap> CACHE = new HashMap<>();
    private static final Map<ResourceLocation, Long> FAILED = new HashMap<>();   // tenta de novo depois (skin ainda baixando)
    private static final Map<ResourceLocation, Integer> TRIES = new HashMap<>();

    static void clear() { CACHE.clear(); FAILED.clear(); TRIES.clear(); }

    /** o rosto desta textura, ou null (sem olhos achados / textura diferente) */
    static FaceMap of(ResourceLocation tex, int faceH, boolean hat) {
        FaceMap f = CACHE.get(tex);
        if (f != null) return f;
        long now = System.currentTimeMillis();
        Long failedAt = FAILED.get(tex);
        if (failedAt != null && (now - failedAt < 4000 || TRIES.getOrDefault(tex, 0) >= 4)) return null;
        try {
            f = read(tex, faceH, hat);
        } catch (Throwable t) {
            f = null;
        }
        if (f != null) { CACHE.put(tex, f); FAILED.remove(tex); }
        else { FAILED.put(tex, now); TRIES.merge(tex, 1, Integer::sum); }
        return f;
    }

    private static FaceMap read(ResourceLocation tex, int faceH, boolean hat) {
        AbstractTexture t = Minecraft.getInstance().getTextureManager().getTexture(tex);
        int id = t.getId();
        if (id <= 0) return null;
        RenderSystem.bindTexture(id);
        int w = GL11.glGetTexLevelParameteri(GL11.GL_TEXTURE_2D, 0, GL11.GL_TEXTURE_WIDTH);
        int h = GL11.glGetTexLevelParameteri(GL11.GL_TEXTURE_2D, 0, GL11.GL_TEXTURE_HEIGHT);
        if (w != 64 || h < 32) return null;
        try (NativeImage img = new NativeImage(w, h, false)) {
            img.downloadTexture(0, false);
            FaceMap f = analyse(img, faceH, hat && h >= 64);
            if (f != null) f.texH = h;
            return f;
        }
    }

    /** pixel que pode ser olho: diferente da pele e nao e' cabelo descendo pela borda */
    // (30/11) cabelo = parecido com alguma cor das 2 linhas de cima E ligado a borda do rosto por pixels de cabelo
    // (ou com cabelo logo acima): assim a mecha roxa da borda nao vira parte do olho
    private static boolean eyeish(Px[][] g, int c, int r, int skin, int[] hair, int edge) {
        int px = g[c][r].rgb();
        if (dist(px, skin) < 40) return false;
        return !hairy(g, c, r, hair, edge, 0);
    }

    private static boolean hairLike(int px, int[] hair) {
        for (int h : hair) if (dist(px, h) < 45) return true;
        return false;
    }

    private static boolean hairy(Px[][] g, int c, int r, int[] hair, int edge, int depth) {
        if (!hairLike(g[c][r].rgb(), hair)) return false;
        if (c == edge) return true;
        if (r > 0 && hairLike(g[c][r - 1].rgb(), hair) && r - 1 <= 1) return true;
        int out = edge == 0 ? c - 1 : c + 1;   // vizinho do lado da borda
        return depth < 3 && out >= 0 && out < 8 && hairy(g, out, r, hair, edge, depth + 1);
    }

    // NativeImage guarda ABGR
    private static int rgb(int abgr) { return ((abgr & 0xFF) << 16) | (abgr & 0xFF00) | ((abgr >> 16) & 0xFF); }
    private static int alpha(int abgr) { return (abgr >>> 24) & 0xFF; }
    static int lum(int rgb) { return (((rgb >> 16) & 255) * 299 + ((rgb >> 8) & 255) * 587 + (rgb & 255) * 114) / 1000; }
    private static int dist(int a, int b) {
        return Math.abs(((a >> 16) & 255) - ((b >> 16) & 255)) + Math.abs(((a >> 8) & 255) - ((b >> 8) & 255)) + Math.abs((a & 255) - (b & 255));
    }

    private static FaceMap analyse(NativeImage img, int faceH, boolean hat) {
        Px[][] g = new Px[8][faceH];
        for (int c = 0; c < 8; c++) for (int r = 0; r < faceH; r++) {
            int u = 8 + c, v = 8 + r;
            if (hat) {
                int hp = img.getPixelRGBA(40 + c, 8 + r);
                if (alpha(hp) > 128) { g[c][r] = new Px(40 + c, 8 + r, true, rgb(hp)); continue; }
            }
            g[c][r] = new Px(u, v, false, rgb(img.getPixelRGBA(u, v)));
        }
        // cor da pele: a mais comum (cores parecidas contam juntas), olhando da linha dos olhos para baixo
        int best = -1, bestN = 0;
        for (int c = 0; c < 8; c++) for (int r = 2; r < faceH; r++) {
            int n = 0;
            for (int c2 = 0; c2 < 8; c2++) for (int r2 = 2; r2 < faceH; r2++) if (dist(g[c][r].rgb(), g[c2][r2].rgb()) < 30) n++;
            if (n > bestN) { bestN = n; best = c * 100 + r; }
        }
        if (best < 0) return null;
        Px skin = g[best / 100][best % 100];
        int skinRgb = skin.rgb(), skinLum = lum(skinRgb);

        // linha dos olhos
        int eyeRow = -1, eyeScore = -1;
        for (int r = 2; r <= Math.min(6, faceH - 3); r++) {
            int left = 0, right = 0;
            for (int c = 0; c < 4; c++) if (dist(g[c][r].rgb(), skinRgb) >= 40) left++;
            for (int c = 4; c < 8; c++) if (dist(g[c][r].rgb(), skinRgb) >= 40) right++;
            if (left == 0 || right == 0 || left == 4 || right == 4) continue;   // linha inteira de outra cor = cabelo/franja
            int score = left + right + (r == 4 ? 1 : 0);
            if (score > eyeScore) { eyeScore = score; eyeRow = r; }
        }
        if (eyeRow < 0) return null;
        int[][] eyes = new int[2][];
        Px[] lid = new Px[2];
        // (30/11) olho de qualquer tamanho: em cada metade, o pedaco continuo de "nao-pele" mais perto do meio da metade
        // (sem contar cabelo que desce pela borda do rosto); a altura vai descendo enquanto as linhas de baixo tambem
        // forem olho. Pupila = as colunas mais escuras; branco = a mais clara (se forem bem diferentes).
        // cores do cabelo: as das 2 linhas de cima do rosto (o cabelo costuma descer pelas bordas)
        int[] hair = new int[16];
        for (int c = 0; c < 8; c++) { hair[c] = g[c][0].rgb(); hair[8 + c] = g[c][1].rgb(); }
        int maxH = 1;
        for (int side = 0; side < 2; side++) {
            int c0 = side * 4, mid = side == 0 ? 2 : 5, edge = side == 0 ? 0 : 7;
            int bs = -1, be = -1, bd = 99;
            for (int c = c0; c < c0 + 4; c++) {
                if (!eyeish(g, c, eyeRow, skinRgb, hair, edge)) continue;
                int e = c;
                while (e + 1 < c0 + 4 && eyeish(g, e + 1, eyeRow, skinRgb, hair, edge)) e++;
                int d = Math.abs((c + e) / 2 - mid);
                if (d < bd) { bd = d; bs = c; be = e; }
                c = e;
            }
            if (bs < 0) return null;
            int dark = bs, light = bs;
            for (int c = bs; c <= be; c++) {
                if (lum(g[c][eyeRow].rgb()) < lum(g[dark][eyeRow].rgb())) dark = c;
                if (lum(g[c][eyeRow].rgb()) > lum(g[light][eyeRow].rgb())) light = c;
            }
            int pL = -1, pR = -1, white = -1;
            if (light != dark && lum(g[light][eyeRow].rgb()) - lum(g[dark][eyeRow].rgb()) > 40) {
                int dl = lum(g[dark][eyeRow].rgb());
                pL = dark; pR = dark;
                while (pL - 1 >= bs && lum(g[pL - 1][eyeRow].rgb()) - dl < 20) pL--;
                while (pR + 1 <= be && lum(g[pR + 1][eyeRow].rgb()) - dl < 20) pR++;
                white = light;
                if (pL == bs && pR == be) { pL = pR = white = -1; }
            }
            int h = 1;
            for (int r = eyeRow + 1; r < Math.min(faceH - 1, eyeRow + 3); r++) {
                boolean all = true;
                for (int c = bs; c <= be; c++)
                    if (!eyeish(g, c, r, skinRgb, hair, edge) || dist(g[c][r].rgb(), g[c][r - 1].rgb()) > 70) all = false;
                if (!all) break;
                h++;
            }
            maxH = Math.max(maxH, h);
            eyes[side] = new int[]{bs, be, pL, pR, white, h};
            Px above = eyeRow > 0 ? g[bs][eyeRow - 1] : null;
            lid[side] = above != null && dist(above.rgb(), skinRgb) < 50 ? above : skin;
        }
        // sobrancelhas (linha de cima dos olhos, mais escuras que a pele, nao a linha inteira)
        boolean[] brow = new boolean[8];
        int browN = 0;
        if (eyeRow > 0) {
            for (int side = 0; side < 2; side++) {
                for (int c = Math.max(side * 4, eyes[side][0] - 1); c <= Math.min(side * 4 + 3, eyes[side][1] + 1); c++) {
                    int px = g[c][eyeRow - 1].rgb();
                    if (dist(px, skinRgb) >= 40 && lum(px) < skinLum - 15) { brow[c] = true; browN++; }
                }
            }
            if (browN >= 7) brow = new boolean[8];   // franja inteira, nao sobrancelha
        }
        // boca
        int mouthRow = -1, mL = -1, mR = -1;
        for (int r = eyeRow + maxH + 1; r < faceH && mouthRow < 0; r++) {
            int l = -1, rr = -1;
            for (int c = 2; c <= 5; c++) {
                int px = g[c][r].rgb();
                if (dist(px, skinRgb) >= 40 && lum(px) < skinLum) { if (l < 0) l = c; rr = c; }
            }
            if (l >= 0 && rr > l) { mouthRow = r; mL = l; mR = rr; }
        }
        FaceMap fm = new FaceMap(faceH, g, skin, eyeRow, eyes, lid, brow, mouthRow, mL, mR);
        fm.eyeH = maxH;
        return fm;
    }
}
