package com.bino.binoschristmas.client.coat;

import com.bino.binoschristmas.BinosChristmas;
import com.mojang.blaze3d.vertex.VertexConsumer;
import net.minecraft.client.Minecraft;
import net.minecraft.client.renderer.MultiBufferSource;
import net.minecraft.client.renderer.RenderType;
import net.minecraft.client.renderer.texture.OverlayTexture;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.entity.LivingEntity;

// Neve por cima da ARMADURA (16/12, 2a versao). A casca de antes ficava por dentro de armaduras grandes de mods
// (samurai do Bino). Agora: enquanto a camada de armadura desenha, cada face que ela manda para a placa de video e
// anotada; depois a mesma face e desenhada de novo, 0,01 bloco para fora, com a textura de neve (snow_dust.png,
// repetida pela posicao no mundo, 1 pixel = 1 pixel do modelo). Faces viradas para cima: neve cheia; laterais: neve so na parte de cima (some
// para baixo); perto do chao: neve subindo (andar na neve). Serve para qualquer armadura que use o desenho normal
// do jogo (vanilla, mods com modelo proprio, cubos de qualquer tamanho).
public final class SnowArmor {
    private SnowArmor() {}

    static final ResourceLocation DUST = BinosChristmas.id("textures/entity/snow_dust.png");
    public static boolean busy;

    public static Tee begin(LivingEntity e, MultiBufferSource buf) {
        Integer st = SnowCoatLayer.stage(e.getId());
        if (st == null || e.isInvisible()) return null;
        return new Tee(buf, st);
    }

    // altura (em blocos do modelo) do vertice i acima do pe, ao longo do "para cima" da pose
    static float height(float[] d, int i, org.joml.Vector4f feet, float ux, float uy, float uz, float scale) {
        return ((d[i] - feet.x) * ux + (d[i + 1] - feet.y) * uy + (d[i + 2] - feet.z) * uz) / scale;
    }

    public static final class Tee implements MultiBufferSource {
        final MultiBufferSource inner;
        final int st;
        static final int S = 9;
        float[] data = new float[S * 64];   // por vertice: x y z nx ny nz luz(bits) u v (da textura da armadura)
        int n;
        Tee(MultiBufferSource inner, int st) { this.inner = inner; this.st = st; }

        @Override
        public VertexConsumer getBuffer(RenderType rt) {
            VertexConsumer vc = inner.getBuffer(rt);
            // brilho de encantamento e outros desenhos repetidos da mesma armadura: nao anota (senao a neve sai em dobro)
            if (rt.mode() != com.mojang.blaze3d.vertex.VertexFormat.Mode.QUADS || rt.toString().contains("glint")) return vc;
            return new Rec(vc);
        }

        void push() {
            if ((n + 1) * S > data.length) data = java.util.Arrays.copyOf(data, data.length * 2);
            n++;
        }

        final class Rec implements VertexConsumer {
            final VertexConsumer vc;
            Rec(VertexConsumer vc) { this.vc = vc; }
            int at() { return (n - 1) * S; }
            @Override public VertexConsumer addVertex(float x, float y, float z) {
                push(); int i = at(); data[i] = x; data[i + 1] = y; data[i + 2] = z; data[i + 6] = Float.intBitsToFloat(0xF000F0);
                vc.addVertex(x, y, z); return this;
            }
            @Override public VertexConsumer setColor(int r, int g, int b, int a) { vc.setColor(r, g, b, a); return this; }
            @Override public VertexConsumer setUv(float u, float v) { if (n > 0) { data[at() + 7] = u; data[at() + 8] = v; } vc.setUv(u, v); return this; }
            @Override public VertexConsumer setUv1(int u, int v) { vc.setUv1(u, v); return this; }
            @Override public VertexConsumer setUv2(int u, int v) {
                if (n > 0) data[at() + 6] = Float.intBitsToFloat(u | v << 16);
                vc.setUv2(u, v); return this;
            }
            @Override public VertexConsumer setNormal(float x, float y, float z) {
                if (n > 0) { int i = at(); data[i + 3] = x; data[i + 4] = y; data[i + 5] = z; }
                vc.setNormal(x, y, z); return this;
            }
        }

        // desenha a neve das faces anotadas (depois da armadura, na mesma camada de desenho do mundo)
        public void flush(LivingEntity e, com.mojang.blaze3d.vertex.PoseStack ps) {
            int quads = n / 4;
            if (quads == 0) return;
            int head = st & 7, upper = st >> 3 & 7, legs = st >> 6 & 7;
            // (16/12) "para cima" e "pe" tirados da propria pose do desenho: vale no mundo e no inventario/retrato do HUD
            // (no HUD o boneco e desenhado de cabeca para baixo e em outra escala; a posicao no mundo dava tudo errado)
            org.joml.Matrix4f m = ps.last().pose();
            org.joml.Vector4f feetP = m.transform(new org.joml.Vector4f(0, 1.5f, 0, 1));   // modelo: y = 1,5 e o chao
            org.joml.Vector4f upV = m.transform(new org.joml.Vector4f(0, -1, 0, 0));       // modelo: y para baixo
            float scale = (float) Math.sqrt(upV.x * upV.x + upV.y * upV.y + upV.z * upV.z);
            if (scale < 1e-6f) return;
            float ux = upV.x / scale, uy = upV.y / scale, uz = upV.z / scale;
            org.joml.Vector3f upN = ps.last().normal().transform(new org.joml.Vector3f(0, -1, 0)).normalize();
            boolean firstPerson = SnowCoatLayer.hideHead(e);
            VertexConsumer out = inner.getBuffer(RenderType.entityTranslucentCull(DUST));
            for (int q = 0; q < quads; q++) {
                int b = q * 4 * S;
                float ny = 0, hSum = 0, hMax = -99, hMin = 99;
                for (int k = 0; k < 4; k++) {
                    int i = b + k * S;
                    ny += (data[i + 3] * upN.x + data[i + 4] * upN.y + data[i + 5] * upN.z) / 4;
                    float h = height(data, i, feetP, ux, uy, uz, scale);
                    hSum += h; hMax = Math.max(hMax, h); hMin = Math.min(hMin, h);
                }
                float hMid = hSum / 4 / 2f;   // 0 = pes, 1 = topo da cabeca (modelo de 2 blocos)
                if (firstPerson && hMid > 0.78f) continue;          // nada na frente do olho
                int zone = hMid > 0.75f ? head : hMid > 0.42f ? upper : legs;
                if (ny < -0.5f) continue;                            // face de baixo: sem neve
                int[] a = new int[4];
                boolean any = false;
                for (int k = 0; k < 4; k++) {
                    int i = b + k * S;
                    float h = height(data, i, feetP, ux, uy, uz, scale);
                    int alpha;
                    if (ny > 0.55f) alpha = zone == 0 ? 0 : 70 + zone * 45;   // topo: neve cheia
                    else {
                        // lateral: de cima para baixo pela face (alto = mais neve) + de baixo para cima perto do chao
                        float span = Math.max(0.001f, hMax - hMin), t = (h - hMin) / span;
                        int top = zone == 0 ? 0 : (int) ((t - (1 - zone * 0.16f)) / (zone * 0.16f) * (60 + zone * 40));
                        int low = legs == 0 ? 0 : (int) ((1 - h / (0.09f * legs)) * (90 + legs * 35));
                        alpha = Math.max(0, Math.min(235, Math.max(top, low)));
                    }
                    a[k] = alpha;
                    any |= alpha > 0;
                }
                if (!any) continue;
                for (int k = 0; k < 4; k++) {
                    int i = b + k * S;
                    float nx = data[i + 3], nyv = data[i + 4], nz = data[i + 5];
                    float x = data[i] + nx * 0.012f * scale, y = data[i + 1] + nyv * 0.012f * scale, z = data[i + 2] + nz * 0.012f * scale;
                    // (16/12) textura da neve presa nos pixels da propria armadura (antes era pela posicao no mundo e no
                    // retrato do HUD virava chuvisco): armadura 64 px de largura -> 4 repeticoes da neve de 16 px
                    float u = data[i + 7] * 4, v = data[i + 8] * 4;
                    int light = Float.floatToRawIntBits(data[i + 6]);
                    out.addVertex(x, y, z).setColor(255, 255, 255, a[k]).setUv(u, v).setOverlay(OverlayTexture.NO_OVERLAY)
                            .setLight(light).setNormal(nx, nyv, nz);
                }
            }
        }
    }
}
