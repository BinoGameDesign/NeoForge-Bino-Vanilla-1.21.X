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
// Skins HD (17/12): texturas com largura multipla de 64 (128, 256...) sao lidas na resolucao delas; as medidas acima
// (linhas, colunas) crescem na mesma escala, e as pecas do rosto andam em pixels HD.
final class FaceMap {
    /** um pixel do rosto que aparece: de onde vem a cor na textura e se e' da camada de cima */
    record Px(int u, int v, boolean hat, int rgb) {}

    final int faceH;            // 8 (jogador/zumbi) ou 10 (aldeao/illager), em pixels de skin 64
    final int s;                // escala da skin: 1 (64), 2 (128), 4 (256)...
    final int rows;             // linhas do rosto na textura (faceH * s)
    int texW = 64, texH = 64;   // tamanho da textura
    final Px[][] grid;          // [coluna][linha], em pixels da textura (8*s colunas)
    final Px skin;
    final int eyeRow;
    final int[][] eyes;         // {inicio, fim (inclusive), pupila de, pupila ate (ou -1), branco (coluna) ou -1, altura}
    final Px[] lid;             // cor da palpebra de cada olho
    final boolean[] brow;       // colunas com sobrancelha
    int browTop = -1, browBot = -1;   // linhas da sobrancelha (browBot exclusivo)
    final int mouthRow, mouthL, mouthR;
    int eyeH = 1;               // altura do olho mais alto (1 a 3 linhas)

    private FaceMap(int faceH, int s, Px[][] grid, Px skin, int eyeRow, int[][] eyes, Px[] lid, boolean[] brow, int mouthRow, int mouthL, int mouthR) {
        this.faceH = faceH; this.s = s; this.rows = faceH * s; this.grid = grid; this.skin = skin; this.eyeRow = eyeRow; this.eyes = eyes; this.lid = lid;
        this.brow = brow; this.mouthRow = mouthRow; this.mouthL = mouthL; this.mouthR = mouthR;
    }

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
        int s = w / 64;
        if (s < 1 || w % 64 != 0 || h < 32 * s) return null;
        try (NativeImage img = new NativeImage(w, h, false)) {
            img.downloadTexture(0, false);
            FaceMap f = analyse(img, faceH, hat && h >= 64 * s, s);
            if (f != null) { f.texW = w; f.texH = h; }
            return f;
        }
    }

    /** pixel que pode ser olho: diferente da pele e nao e' cabelo descendo pela borda */
    // (30/11) cabelo = parecido com alguma cor das 2 linhas de cima E ligado a borda do rosto por pixels de cabelo
    // (ou com cabelo logo acima): assim a mecha roxa da borda nao vira parte do olho
    private static boolean eyeish(Px[][] g, int c, int r, int skin, int[] hair, int edge, int s) {
        int px = g[c][r].rgb();
        if (dist(px, skin) < 40) return false;
        return !hairy(g, c, r, hair, edge, 0, s);
    }

    private static boolean hairLike(int px, int[] hair) {
        for (int h : hair) if (dist(px, h) < 45) return true;
        return false;
    }

    private static boolean hairy(Px[][] g, int c, int r, int[] hair, int edge, int depth, int s) {
        if (!hairLike(g[c][r].rgb(), hair)) return false;
        if (c == edge) return true;
        if (r > 0 && hairLike(g[c][r - 1].rgb(), hair) && r - 1 <= 2 * s - 1) return true;
        int out = edge == 0 ? c - 1 : c + 1;   // vizinho do lado da borda
        return depth < 3 * s && out >= 0 && out < g.length && hairy(g, out, r, hair, edge, depth + 1, s);
    }

    // NativeImage guarda ABGR
    private static int rgb(int abgr) { return ((abgr & 0xFF) << 16) | (abgr & 0xFF00) | ((abgr >> 16) & 0xFF); }
    private static int alpha(int abgr) { return (abgr >>> 24) & 0xFF; }
    static int lum(int rgb) { return (((rgb >> 16) & 255) * 299 + ((rgb >> 8) & 255) * 587 + (rgb & 255) * 114) / 1000; }
    private static int dist(int a, int b) {
        return Math.abs(((a >> 16) & 255) - ((b >> 16) & 255)) + Math.abs(((a >> 8) & 255) - ((b >> 8) & 255)) + Math.abs((a & 255) - (b & 255));
    }

    static FaceMap analyse(NativeImage img, int faceH, boolean hat, int s) {
        int W = 8 * s, R = faceH * s, half = 4 * s;
        Px[][] g = new Px[W][R];
        for (int c = 0; c < W; c++) for (int r = 0; r < R; r++) {
            int u = 8 * s + c, v = 8 * s + r;
            if (hat) {
                int hp = img.getPixelRGBA(40 * s + c, v);
                if (alpha(hp) > 128) { g[c][r] = new Px(40 * s + c, v, true, rgb(hp)); continue; }
            }
            g[c][r] = new Px(u, v, false, rgb(img.getPixelRGBA(u, v)));
        }
        // cor da pele: a mais comum (cores parecidas contam juntas), olhando da linha dos olhos para baixo
        // (17/12) em skin HD compara um pixel de cada bloco s x s: o mesmo custo da skin 64
        int bestC = -1, bestR = -1, bestN = 0;
        for (int c = 0; c < W; c += s) for (int r = 2 * s; r < R; r += s) {
            int n = 0;
            for (int c2 = 0; c2 < W; c2 += s) for (int r2 = 2 * s; r2 < R; r2 += s) if (dist(g[c][r].rgb(), g[c2][r2].rgb()) < 30) n++;
            if (n > bestN) { bestN = n; bestC = c; bestR = r; }
        }
        if (bestC < 0) return null;
        Px skin = g[bestC][bestR];
        int skinRgb = skin.rgb(), skinLum = lum(skinRgb);

        // linha dos olhos
        int eyeRow = -1, eyeScore = -1;
        for (int r = 2 * s; r < Math.min(7 * s, R - 2 * s); r++) {
            int left = 0, right = 0;
            for (int c = 0; c < half; c++) if (dist(g[c][r].rgb(), skinRgb) >= 40) left++;
            for (int c = half; c < W; c++) if (dist(g[c][r].rgb(), skinRgb) >= 40) right++;
            if (left == 0 || right == 0 || left == half || right == half) continue;   // linha inteira de outra cor = cabelo/franja
            int score = left + right + (r == 4 * s ? 1 : 0);
            if (score > eyeScore) { eyeScore = score; eyeRow = r; }
        }
        if (eyeRow < 0) return null;
        int[][] eyes = new int[2][];
        Px[] lid = new Px[2];
        // (30/11) olho de qualquer tamanho: em cada metade, o pedaco continuo de "nao-pele" mais perto do meio da metade
        // (sem contar cabelo que desce pela borda do rosto); a altura vai descendo enquanto as linhas de baixo tambem
        // forem olho. Pupila = as colunas mais escuras; branco = a mais clara (se forem bem diferentes).
        // cores do cabelo: as das 2 linhas de cima do rosto (o cabelo costuma descer pelas bordas)
        int[] hair = new int[2 * s * W];
        for (int c = 0; c < W; c++) for (int r = 0; r < 2 * s; r++) hair[r * W + c] = g[c][r].rgb();
        int maxH = 1;
        for (int side = 0; side < 2; side++) {
            int c0 = side * half, mid = side == 0 ? 2 * s : 5 * s, edge = side == 0 ? 0 : W - 1;
            int bs = -1, be = -1, bd = 999;
            for (int c = c0; c < c0 + half; c++) {
                if (!eyeish(g, c, eyeRow, skinRgb, hair, edge, s)) continue;
                int e = c;
                while (e + 1 < c0 + half && eyeish(g, e + 1, eyeRow, skinRgb, hair, edge, s)) e++;
                int d = Math.abs((c + e) / 2 - mid);
                if (d < bd) { bd = d; bs = c; be = e; }
                c = e;
            }
            if (bs < 0) return null;
            // (17/12) altura antes da pupila: na skin HD o olho tem faixas de cor (cilio, iris, branco), entao a troca
            // de cor entre linhas nao encerra o olho e a pupila sai do brilho medio de cada coluna
            int h = 1;
            for (int r = eyeRow + 1; r < Math.min(R - 1, eyeRow + 3 * s); r++) {
                boolean all = true;
                for (int c = bs; c <= be; c++)
                    if (!eyeish(g, c, r, skinRgb, hair, edge, s) || (s == 1 && dist(g[c][r].rgb(), g[c][r - 1].rgb()) > 70)) all = false;
                if (!all) break;
                h++;
            }
            int pr = s == 1 ? 1 : h;
            int[] cl = new int[W];
            for (int c = bs; c <= be; c++) { for (int r = 0; r < pr; r++) cl[c] += lum(g[c][eyeRow + r].rgb()); cl[c] /= pr; }
            int dark = bs, light = bs;
            for (int c = bs; c <= be; c++) {
                if (cl[c] < cl[dark]) dark = c;
                if (cl[c] > cl[light]) light = c;
            }
            int pL = -1, pR = -1, white = -1;
            if (light != dark && cl[light] - cl[dark] > 40) {
                int dl = cl[dark];
                pL = dark; pR = dark;
                while (pL - 1 >= bs && cl[pL - 1] - dl < 20) pL--;
                while (pR + 1 <= be && cl[pR + 1] - dl < 20) pR++;
                white = light;
                if (pL == bs && pR == be) { pL = pR = white = -1; }
            }
            maxH = Math.max(maxH, h);
            eyes[side] = new int[]{bs, be, pL, pR, white, h};
            Px above = eyeRow > 0 ? g[bs][eyeRow - 1] : null;
            lid[side] = above != null && dist(above.rgb(), skinRgb) < 50 ? above : skin;
        }
        // sobrancelhas (acima dos olhos, mais escuras que a pele, nao a linha inteira). Na skin 64 e' a linha de cima
        // dos olhos; na HD, a linha com mais sobrancelha entre as s de cima, e a espessura sobe enquanto continuar escuro
        boolean[] brow = new boolean[W];
        int browRow = -1, browN = 0;
        for (int r = eyeRow - 1; r >= Math.max(0, eyeRow - s); r--) {
            boolean[] b = new boolean[W];
            int n = 0;
            for (int side = 0; side < 2; side++)
                for (int c = Math.max(side * half, eyes[side][0] - s); c <= Math.min(side * half + half - 1, eyes[side][1] + s); c++)
                    if (browish(g[c][r].rgb(), skinRgb, skinLum)) { b[c] = true; n++; }
            if (n > browN) { browN = n; brow = b; browRow = r; }
        }
        if (browN >= W - 1) { brow = new boolean[W]; browRow = -1; }   // franja inteira, nao sobrancelha
        // boca
        int mouthRow = -1, mL = -1, mR = -1;
        for (int r = eyeRow + maxH + s; r < R && mouthRow < 0; r++) {
            int l = -1, rr = -1;
            for (int c = 2 * s; c < 6 * s; c++) {
                int px = g[c][r].rgb();
                if (dist(px, skinRgb) >= 40 && lum(px) < skinLum) { if (l < 0) l = c; rr = c; }
            }
            if (l >= 0 && rr > l) { mouthRow = r; mL = l; mR = rr; }
        }
        FaceMap fm = new FaceMap(faceH, s, g, skin, eyeRow, eyes, lid, brow, mouthRow, mL, mR);
        fm.eyeH = maxH;
        if (browRow >= 0) {
            int first = 0;
            while (!brow[first]) first++;
            int top = browRow;
            while (top - 1 >= 0 && browRow - top + 1 < s && browish(g[first][top - 1].rgb(), skinRgb, skinLum)) top--;
            fm.browTop = top; fm.browBot = browRow + 1;
        }
        return fm;
    }

    private static boolean browish(int px, int skinRgb, int skinLum) { return dist(px, skinRgb) >= 40 && lum(px) < skinLum - 15; }
}
