package com.bino.binoschristmas.winter.client;

import com.bino.binoschristmas.winter.Winter;
import com.mojang.blaze3d.platform.NativeImage;
import net.minecraft.client.Minecraft;
import net.minecraft.client.renderer.texture.DynamicTexture;
import net.minecraft.resources.ResourceLocation;

import java.io.InputStream;
import java.util.HashMap;
import java.util.Map;

// (16/12, pedido do Bino; ideia do Soft Imprints, codigo nosso) As pegadas viram "marcas afundadas na neve" em vez de
// carimbos escuros: o PNG da pegada (footprint_*.png, que o Bino desenha) so define o FORMATO; a cor e feita aqui, em
// tons de neve: a beira quase branca, o fundo um azul-acinzentado mais forte (mais fundo = mais escuro), com uma
// sombrinha na beira de cima (a parede do buraco) para parecer afundado. Gerado uma vez por textura, no jogo.
public final class Imprints {
    private Imprints() {}

    private static final Map<ResourceLocation, ResourceLocation> CACHE = new HashMap<>();

    public static ResourceLocation of(ResourceLocation shape) {
        ResourceLocation got = CACHE.get(shape);
        if (got != null) return got;
        ResourceLocation id = Winter.id("dynamic/imprint_" + shape.getPath().replace('/', '_').replace(".png", ""));
        try (InputStream in = Minecraft.getInstance().getResourceManager().open(shape); NativeImage src = NativeImage.read(in)) {
            Minecraft.getInstance().getTextureManager().register(id, new DynamicTexture(make(src)));
        } catch (Exception e) {
            id = shape;   // sem a textura: usa o PNG como antes
        }
        CACHE.put(shape, id);
        return id;
    }

    public static void clear() { CACHE.clear(); }

    static NativeImage make(NativeImage src) {
        int w = src.getWidth(), h = src.getHeight();
        NativeImage img = new NativeImage(w, h, true);
        for (int y = 0; y < h; y++) for (int x = 0; x < w; x++) {
            if (!in(src, x, y)) { img.setPixelRGBA(x, y, 0); continue; }
            int d = 1;   // distancia ate a beira (em px)
            while (d < 4 && in(src, x - d, y) && in(src, x + d, y) && in(src, x, y - d) && in(src, x, y + d)) d++;
            int r, g, b, a;
            if (d <= 1) { r = 228; g = 236; b = 245; a = 120; }        // beira: quase so neve
            else if (d == 2) { r = 210; g = 222; b = 237; a = 170; }
            else { r = 192; g = 207; b = 229; a = 205; }               // fundo
            if (!in(src, x, y - 1) || !in(src, x, y - 2) && d > 1) {   // parede de cima do buraco: sombra
                r = r * 86 / 100; g = g * 88 / 100; b = b * 92 / 100; a = Math.min(255, a + 25);
            } else if (!in(src, x, y + 1)) {                             // beira de baixo pega mais luz
                r = Math.min(255, r + 14); g = Math.min(255, g + 12); b = Math.min(255, b + 8);
            }
            img.setPixelRGBA(x, y, a << 24 | b << 16 | g << 8 | r);
        }
        return img;
    }

    private static boolean in(NativeImage s, int x, int y) {
        return x >= 0 && y >= 0 && x < s.getWidth() && y < s.getHeight() && (s.getPixelRGBA(x, y) >>> 24) > 24;
    }
}
