package com.bino.binoscinema.client;

import com.mojang.blaze3d.pipeline.RenderTarget;
import com.mojang.blaze3d.pipeline.TextureTarget;
import com.mojang.blaze3d.platform.GlStateManager;
import net.minecraft.client.Minecraft;
import org.lwjgl.opengl.GL11;
import org.lwjgl.opengl.GL15;
import org.lwjgl.opengl.GL21;
import org.lwjgl.opengl.GL30;

import java.nio.ByteBuffer;

// Fotometro do Cinema+ (30/11): o olho de verdade se acostuma com o que VE, nao com a luz do bloco onde esta.
// A imagem do mundo (antes dos efeitos) e' reduzida para 64x36 e copiada para a memoria sem travar o jogo (dois
// buffers alternados: le o do quadro anterior). Da' a luminancia media ponderada pelo centro da visao (log-media, como
// um fotometro de camera). -1 enquanto nao ha medida.
final class LumaMeter {
    private LumaMeter() {}

    private static final int W = 64, H = 36;
    private static TextureTarget mid, small;
    private static final int[] pbo = new int[2];
    private static int frame;
    private static boolean ready, primed;
    private static float value = -1f;

    static float value() { return value; }

    /** (30/11) a imagem reduzida (256x144, ja suave) - os halos das luzes sao feitos em cima dela; -1 se ainda nao ha */
    static int haloTexture() { return mid == null ? -1 : mid.getColorTextureId(); }

    /** chamar com a imagem do mundo em 'src' (mesmo tamanho da tela) */
    static void measure(RenderTarget src) {
        try {
            if (small == null) {
                mid = new TextureTarget(256, 144, false, Minecraft.ON_OSX);
                small = new TextureTarget(W, H, false, Minecraft.ON_OSX);
                mid.setFilterMode(GL11.GL_LINEAR);
                small.setFilterMode(GL11.GL_LINEAR);
                for (int i = 0; i < 2; i++) {
                    pbo[i] = GL15.glGenBuffers();
                    GL15.glBindBuffer(GL21.GL_PIXEL_PACK_BUFFER, pbo[i]);
                    GL15.glBufferData(GL21.GL_PIXEL_PACK_BUFFER, (long) W * H * 4, GL15.GL_STREAM_READ);
                }
                GL15.glBindBuffer(GL21.GL_PIXEL_PACK_BUFFER, 0);
            }
            // reduz em dois passos (menos "pulo" de pixel)
            GlStateManager._glBindFramebuffer(GL30.GL_READ_FRAMEBUFFER, src.frameBufferId);
            GlStateManager._glBindFramebuffer(GL30.GL_DRAW_FRAMEBUFFER, mid.frameBufferId);
            GlStateManager._glBlitFrameBuffer(0, 0, src.width, src.height, 0, 0, 256, 144, GL11.GL_COLOR_BUFFER_BIT, GL11.GL_LINEAR);
            GlStateManager._glBindFramebuffer(GL30.GL_READ_FRAMEBUFFER, mid.frameBufferId);
            GlStateManager._glBindFramebuffer(GL30.GL_DRAW_FRAMEBUFFER, small.frameBufferId);
            GlStateManager._glBlitFrameBuffer(0, 0, 256, 144, 0, 0, W, H, GL11.GL_COLOR_BUFFER_BIT, GL11.GL_LINEAR);
            // pede a copia deste quadro num buffer e le o do quadro anterior no outro
            int cur = frame & 1, prev = cur ^ 1;
            GlStateManager._glBindFramebuffer(GL30.GL_READ_FRAMEBUFFER, small.frameBufferId);
            GL15.glBindBuffer(GL21.GL_PIXEL_PACK_BUFFER, pbo[cur]);
            GL11.glReadPixels(0, 0, W, H, GL11.GL_RGBA, GL11.GL_UNSIGNED_BYTE, 0L);
            if (primed) {
                GL15.glBindBuffer(GL21.GL_PIXEL_PACK_BUFFER, pbo[prev]);
                ByteBuffer buf = GL15.glMapBuffer(GL21.GL_PIXEL_PACK_BUFFER, GL15.GL_READ_ONLY);
                if (buf != null) {
                    double sum = 0, wsum = 0;
                    for (int y = 0; y < H; y++) for (int x = 0; x < W; x++) {
                        int i = (y * W + x) * 4;
                        float r = (buf.get(i) & 255) / 255f, g = (buf.get(i + 1) & 255) / 255f, b = (buf.get(i + 2) & 255) / 255f;
                        float l = 0.2126f * r + 0.7152f * g + 0.0722f * b;
                        float dx = (x + 0.5f) / W - 0.5f, dy = (y + 0.5f) / H - 0.5f;
                        double w = Math.exp(-(dx * dx * 6 + dy * dy * 9));   // o centro da visao pesa mais
                        sum += w * Math.log(l + 0.02);
                        wsum += w;
                    }
                    GL15.glUnmapBuffer(GL21.GL_PIXEL_PACK_BUFFER);
                    value = (float) (Math.exp(sum / wsum) - 0.02);
                    ready = true;
                }
            }
            primed = true;
            frame++;
        } finally {
            GL15.glBindBuffer(GL21.GL_PIXEL_PACK_BUFFER, 0);
            Minecraft.getInstance().getMainRenderTarget().bindWrite(false);
        }
    }
}
