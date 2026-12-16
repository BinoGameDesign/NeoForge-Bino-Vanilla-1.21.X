package com.bino.binoschristmas.client.coat;

import com.bino.binoschristmas.BinosChristmas;
import com.mojang.blaze3d.vertex.VertexConsumer;
import net.minecraft.client.Minecraft;
import net.minecraft.client.renderer.MultiBufferSource;
import net.minecraft.client.renderer.RenderType;
import net.minecraft.client.renderer.texture.OverlayTexture;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.phys.Vec3;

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

    public static final class Tee implements MultiBufferSource {
        final MultiBufferSource inner;
        final int st;
        float[] data = new float[8 * 64];   // por vertice: x y z nx ny nz luz(bits) livre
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
            if ((n + 1) * 8 > data.length) data = java.util.Arrays.copyOf(data, data.length * 2);
            n++;
        }

        final class Rec implements VertexConsumer {
            final VertexConsumer vc;
            Rec(VertexConsumer vc) { this.vc = vc; }
            int at() { return (n - 1) * 8; }
            @Override public VertexConsumer addVertex(float x, float y, float z) {
                push(); int i = at(); data[i] = x; data[i + 1] = y; data[i + 2] = z; data[i + 6] = Float.intBitsToFloat(0xF000F0);
                vc.addVertex(x, y, z); return this;
            }
            @Override public VertexConsumer setColor(int r, int g, int b, int a) { vc.setColor(r, g, b, a); return this; }
            @Override public VertexConsumer setUv(float u, float v) { vc.setUv(u, v); return this; }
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
        public void flush(LivingEntity e, float partial) {
            int quads = n / 4;
            if (quads == 0) return;
            int head = st & 7, upper = st >> 3 & 7, legs = st >> 6 & 7;
            Vec3 cam = Minecraft.getInstance().gameRenderer.getMainCamera().getPosition();
            Vec3 pos = e.getPosition(partial);
            float feet = (float) (pos.y - cam.y);
            float tall = e.getBbHeight();
            boolean firstPerson = e == Minecraft.getInstance().getCameraEntity() && Minecraft.getInstance().options.getCameraType().isFirstPerson();
            VertexConsumer out = inner.getBuffer(RenderType.entityTranslucentCull(DUST));
            for (int q = 0; q < quads; q++) {
                int b = q * 32;
                float ny = (data[b + 4] + data[b + 12] + data[b + 20] + data[b + 28]) / 4;
                float maxY = Math.max(Math.max(data[b + 1], data[b + 9]), Math.max(data[b + 17], data[b + 25]));
                float minY = Math.min(Math.min(data[b + 1], data[b + 9]), Math.min(data[b + 17], data[b + 25]));
                float hMid = ((maxY + minY) / 2 - feet) / tall;   // 0 = pes, 1 = topo da cabeca
                if (firstPerson && hMid > 0.78f) continue;          // nada na frente do olho
                int zone = hMid > 0.75f ? head : hMid > 0.42f ? upper : legs;
                if (ny < -0.5f) continue;                            // face de baixo: sem neve
                int[] a = new int[4];
                boolean any = false;
                for (int k = 0; k < 4; k++) {
                    int i = b + k * 8;
                    float h = data[i + 1] - feet;
                    int alpha;
                    if (ny > 0.55f) alpha = zone == 0 ? 0 : 70 + zone * 45;   // topo: neve cheia
                    else {
                        // lateral: de cima para baixo pela face (alto = mais neve) + de baixo para cima perto do chao
                        float span = Math.max(0.001f, maxY - minY), t = (data[i + 1] - minY) / span;
                        int top = zone == 0 ? 0 : (int) ((t - (1 - zone * 0.16f)) / (zone * 0.16f) * (60 + zone * 40));
                        int low = legs == 0 ? 0 : (int) ((1 - h / (0.09f * legs)) * (90 + legs * 35));
                        alpha = Math.max(0, Math.min(235, Math.max(top, low)));
                    }
                    a[k] = alpha;
                    any |= alpha > 0;
                }
                if (!any) continue;
                for (int k = 0; k < 4; k++) {
                    int i = b + k * 8;
                    float nx = data[i + 3], nyv = data[i + 4], nz = data[i + 5];
                    float x = data[i] + nx * 0.012f, y = data[i + 1] + nyv * 0.012f, z = data[i + 2] + nz * 0.012f;
                    double wx = x + cam.x, wy = y + cam.y, wz = z + cam.z;
                    float u, v;
                    if (Math.abs(nyv) > 0.55f) { u = (float) wx; v = (float) wz; }
                    else if (Math.abs(nx) > Math.abs(nz)) { u = (float) wz; v = (float) -wy; }
                    else { u = (float) wx; v = (float) -wy; }
                    int light = Float.floatToRawIntBits(data[i + 6]);
                    out.addVertex(x, y, z).setColor(255, 255, 255, a[k]).setUv(u, v).setOverlay(OverlayTexture.NO_OVERLAY)
                            .setLight(light).setNormal(nx, nyv, nz);
                }
            }
        }
    }
}
