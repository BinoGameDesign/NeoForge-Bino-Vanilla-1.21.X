package com.bino.binosnatural.client;

import com.bino.binosnatural.BinosNatural;
import com.bino.binosnatural.ocean.Waves;
import com.mojang.blaze3d.systems.RenderSystem;
import com.mojang.blaze3d.vertex.BufferBuilder;
import com.mojang.blaze3d.vertex.BufferUploader;
import com.mojang.blaze3d.vertex.DefaultVertexFormat;
import com.mojang.blaze3d.vertex.MeshData;
import com.mojang.blaze3d.vertex.Tesselator;
import com.mojang.blaze3d.vertex.VertexBuffer;
import com.mojang.blaze3d.vertex.VertexFormat;
import net.minecraft.client.Camera;
import net.minecraft.client.Minecraft;
import net.minecraft.client.multiplayer.ClientLevel;
import net.minecraft.client.renderer.ShaderInstance;
import net.minecraft.client.renderer.texture.AbstractTexture;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.phys.Vec3;
import net.neoforged.neoforge.client.event.RenderLevelStageEvent;
import org.joml.Matrix4f;
import org.lwjgl.opengl.GL11;
import org.lwjgl.opengl.GL30;

// Desenha o mar novo (02/12). Sem shaderpack e tambem com shaderpack (o Bino usa o Complementary).
//  - Malha "polar" presa na camera: aneis cada vez mais largos (celulas de 1/4 de bloco perto, ~10 blocos a 300),
//    sempre quadradinhas. Anda com a camera em passos de 1/4 de bloco (o desenho nao "escorrega" perto).
//  - A placa de video soma as mesmas ondas da Waves (as fases vem calculadas daqui em double, sem perder precisao
//    longe do 0,0) e le a mascara (OceanMask): fora do mar aberto o pixel e' descartado e a agua do jogo aparece.
//  - Visual (shaders/core/natural_ocean.fsh): cor funda, luz atravessando a crista (verde-agua), espuma onde a crista
//    aperta, reflexo do ceu (mais forte de lado, Fresnel), brilho do sol/lua, detalhe fino da textura de FFT e nevoa.
public final class OceanRenderer {
    private OceanRenderer() {}

    static ShaderInstance shader;
    static ShaderInstance caustics;   // (03/12) luz do sol no fundo vista de dentro da agua
    private static VertexBuffer mesh;
    private static final ResourceLocation DETAIL = ResourceLocation.fromNamespaceAndPath(BinosNatural.MOD_ID, "textures/environment/ocean_detail.png");
    private static final int SEGMENTS = 192, RINGS = 152;
    private static final double SNAP = 0.25;

    private static void buildMesh() {
        double b = Math.PI * 2 / SEGMENTS;   // crescimento por anel = celulas quadradas
        double a = 0.25 / b;
        double[] r = new double[RINGS + 1];
        for (int i = 0; i <= RINGS; i++) r[i] = a * (Math.exp(b * i) - 1);
        BufferBuilder bb = Tesselator.getInstance().begin(VertexFormat.Mode.QUADS, DefaultVertexFormat.POSITION);
        for (int i = 0; i < RINGS; i++)
            for (int j = 0; j < SEGMENTS; j++) {
                double t0 = j * b, t1 = (j + 1) * b;
                double r0 = r[i], r1 = r[i + 1];
                bb.addVertex((float) (Math.cos(t0) * r0), 0f, (float) (Math.sin(t0) * r0));
                bb.addVertex((float) (Math.cos(t0) * r1), 0f, (float) (Math.sin(t0) * r1));
                bb.addVertex((float) (Math.cos(t1) * r1), 0f, (float) (Math.sin(t1) * r1));
                bb.addVertex((float) (Math.cos(t1) * r0), 0f, (float) (Math.sin(t1) * r0));
            }
        MeshData md = bb.build();
        mesh = new VertexBuffer(VertexBuffer.Usage.STATIC);
        mesh.bind();
        if (md != null) mesh.upload(md);
        VertexBuffer.unbind();
    }

    // o que foi capturado no meio do desenho do mundo (para desenhar depois, com shaderpack)
    private static final Matrix4f capMv = new Matrix4f(), capProj = new Matrix4f();
    private static Vec3 capCam = Vec3.ZERO;
    private static float capPt;
    private static float fogStart, fogEnd, fogShape;
    private static final float[] fogColor = new float[4];
    private static boolean captured, mipmapped;
    private static com.mojang.blaze3d.pipeline.TextureTarget depthCopy;

    /** no meio do desenho do mundo (depois da agua do jogo): guarda camera, matrizes e nevoa */
    static void capture(RenderLevelStageEvent e, float pt) {
        capMv.set(e.getModelViewMatrix());
        capProj.set(e.getProjectionMatrix());
        capCam = e.getCamera().getPosition();
        capPt = pt;
        fogStart = RenderSystem.getShaderFogStart();
        fogEnd = RenderSystem.getShaderFogEnd();
        fogShape = RenderSystem.getShaderFogShape().getIndex();
        float[] fc = RenderSystem.getShaderFogColor();
        System.arraycopy(fc, 0, fogColor, 0, 4);
        captured = true;
    }

    /**
     * Desenha o mar. Sem shaderpack: logo depois da agua do jogo (com a profundidade do mundo).
     * Com shaderpack (Iris): depois que o shaderpack terminou a imagem (02/12 v3 - antes, desenhado no meio do quadro
     * do Iris, o mar ficava invisivel). A profundidade do mundo vem do proprio Iris (IrisDepth): o mar some atras do
     * que estiver na frente (terreno, barco, a mao).
     */
    static void draw(ClientLevel level, boolean iris) {
        if (shader == null || !captured) return;
        if (mesh == null) buildMesh();
        Minecraft mc = Minecraft.getInstance();
        Vec3 cp = capCam;
        float pt = capPt;
        Waves.State s = Waves.state(level, pt);

        double ax = Math.floor(cp.x / 4096) * 4096, az = Math.floor(cp.z / 4096) * 4096;
        double sx = Math.floor(cp.x / SNAP) * SNAP, sz = Math.floor(cp.z / SNAP) * SNAP;
        double base = level.getSeaLevel() - 1 + com.bino.binosnatural.ocean.OceanColumn.SURFACE;
        shader.safeGetUniform("CamMod").set((float) (cp.x - ax), (float) (cp.z - az));
        shader.safeGetUniform("SnapRel").set((float) (sx - cp.x), (float) (sz - cp.z));
        shader.safeGetUniform("SurfaceRel").set((float) (base - cp.y));
        shader.safeGetUniform("MaxDist").set((float) Math.min(500, mc.options.getEffectiveRenderDistance() * 16 + 8));
        for (int i = 0; i < Waves.COUNT; i++) {
            double off = s.k[i] * (s.dx[i] * ax + s.dz[i] * az) - s.omega[i] * s.t + s.seed[i];
            off = off - Math.floor(off / (Math.PI * 2)) * Math.PI * 2;
            float amp = s.active ? (float) s.amp[i] : 0f;
            shader.safeGetUniform("WaveA" + i).set((float) s.dx[i], (float) s.dz[i], (float) s.k[i], amp);
            shader.safeGetUniform("WaveB" + i).set((float) off, s.active ? (float) s.qa[i] : 0f, (float) s.omega[i], (float) s.gweight[i]);
        }
        for (int sr = 0; sr < 2; sr++)
            for (int g = 0; g < 2; g++) {   // conjuntos de ondas (v4)
                double off = s.gk[sr][g] * (s.gdx[sr][g] * ax + s.gdz[sr][g] * az) - s.gomega[sr][g] * s.t + s.gseed[sr][g];
                off = off - Math.floor(off / (Math.PI * 2)) * Math.PI * 2;
                shader.safeGetUniform("Group" + sr + g).set((float) s.gdx[sr][g], (float) s.gdz[sr][g], (float) s.gk[sr][g], (float) off);
            }
        // perto/longe da camera (para ler a profundidade do mundo: espuma onde a agua encosta em qualquer coisa)
        float m22 = capProj.m22(), m32 = capProj.m32();
        shader.safeGetUniform("Near").set(m32 / (m22 - 1f));
        shader.safeGetUniform("Far").set(m32 / (m22 + 1f));
        float sunA = level.getSunAngle(pt);
        shader.safeGetUniform("SunDir").set((float) -Math.sin(sunA), (float) Math.cos(sunA), 0f);
        Vec3 sky = level.getSkyColor(cp, pt);
        shader.safeGetUniform("SkyCol").set((float) sky.x, (float) sky.y, (float) sky.z);
        shader.safeGetUniform("DayLight").set(level.getSkyDarken(pt));
        shader.safeGetUniform("Storm").set(s.storm);
        shader.safeGetUniform("Rain").set(level.getRainLevel(pt));
        shader.safeGetUniform("Time").set((float) s.t);
        shader.safeGetUniform("Wind").set((float) s.windX, (float) s.windZ);
        shader.safeGetUniform("WaveH").set((float) Math.max(0.3, s.height));
        // (v5) ondas da costa: altura pelo clima; velocidade arredondada para repetir junto com o mar (LOOP)
        shader.safeGetUniform("ShoreH").set(s.active ? (float) Math.min(2.8, 0.9 + 0.35 * s.height) : 0f);   // (02/12 noite) maiores: quebram na linha de quebra
        shader.safeGetUniform("ShoreW").set((float) (Math.round(0.9 * Waves.LOOP / (Math.PI * 2)) * Math.PI * 2 / Waves.LOOP));
        shader.safeGetUniform("OFogStart").set(fogStart);
        shader.safeGetUniform("OFogEnd").set(fogEnd);
        shader.safeGetUniform("OFogColor").set(fogColor[0], fogColor[1], fogColor[2], fogColor[3]);
        shader.safeGetUniform("OFogShape").set((int) fogShape);
        AnimeSky.mirrorUniforms(shader);
        shader.setSampler("MaskTex", OceanMask.textureId());
        shader.setSampler("ColorTex", OceanMask.colorTextureId());
        AbstractTexture detail = mc.getTextureManager().getTexture(DETAIL);
        if (!mipmapped) {   // mipmaps do detalhe: sem eles, longe o detalhe vira chuvisco
            mipmapped = true;
            detail.bind();
            GL30.glGenerateMipmap(GL11.GL_TEXTURE_2D);
            GL11.glTexParameteri(GL11.GL_TEXTURE_2D, GL11.GL_TEXTURE_MIN_FILTER, GL11.GL_LINEAR_MIPMAP_LINEAR);
            GL11.glTexParameteri(GL11.GL_TEXTURE_2D, GL11.GL_TEXTURE_MAG_FILTER, GL11.GL_LINEAR);
        }
        shader.setSampler("DetailTex", detail.getId());
        int w = mc.getWindow().getWidth(), h = mc.getWindow().getHeight();
        shader.safeGetUniform("ScreenSize").set((float) w, (float) h);
        int depthA, depthB;
        if (iris) {
            depthA = IrisDepth.noTranslucents();   // (02/12 noite) a agua do jogo fica embaixo: nao pode esconder o mar
            if (depthA < 0) depthA = IrisDepth.main();
            depthB = IrisDepth.noHand();
            if (depthA < 0 && depthB < 0) return;   // sem a profundidade do Iris nao da para desenhar por cima
            if (depthA < 0) depthA = depthB;
            if (depthB < 0) depthB = depthA;
        } else {
            // (v4) copia da profundidade do mundo (terreno, barcos, mobs...) antes do mar: espuma onde encosta
            var main = mc.getMainRenderTarget();
            if (depthCopy == null) depthCopy = new com.mojang.blaze3d.pipeline.TextureTarget(main.width, main.height, true, Minecraft.ON_OSX);
            else if (depthCopy.width != main.width || depthCopy.height != main.height) depthCopy.resize(main.width, main.height, Minecraft.ON_OSX);
            depthCopy.copyDepthFrom(main);
            main.bindWrite(false);
            depthA = depthB = depthCopy.getDepthTextureId();
        }
        shader.safeGetUniform("UseSceneDepth").set(iris ? 1f : 0f);
        shader.setSampler("SceneDepth", depthA);
        shader.setSampler("SceneDepth2", depthB);

        RenderSystem.enableBlend();
        RenderSystem.defaultBlendFunc();
        RenderSystem.enableDepthTest();
        RenderSystem.depthMask(true);
        RenderSystem.disableCull();
        if (iris) {
            // a imagem pronta do Iris: a profundidade da tela nao e' a do mundo; o mar usa a dele (so contra si mesmo)
            mc.getMainRenderTarget().bindWrite(true);
            RenderSystem.clear(GL11.GL_DEPTH_BUFFER_BIT, Minecraft.ON_OSX);
        }
        mesh.bind();
        mesh.drawWithShader(new Matrix4f(capMv), new Matrix4f(capProj), shader);
        VertexBuffer.unbind();
        RenderSystem.enableCull();
        RenderSystem.disableBlend();
        if (iris) RenderSystem.clear(GL11.GL_DEPTH_BUFFER_BIT, Minecraft.ON_OSX);
    }

    /**
     * (03/12) Luz do sol desenhando no fundo, vista de DENTRO da agua (com e sem shaderpack). Um desenho da tela inteira
     * que acha o fundo pela profundidade do mundo e soma a luz so em cima dos blocos do mar aberto.
     * Sem shaderpack: logo depois do mar (usa a copia da profundidade feita em draw). Com shaderpack: no fim do quadro.
     */
    static void drawCaustics(ClientLevel level, boolean iris) {
        if (caustics == null || !captured) return;
        Minecraft mc = Minecraft.getInstance();
        float pt = capPt;
        float sunY = (float) Math.cos(level.getSunAngle(pt));
        float sunUp = Math.max(0f, Math.min(1f, (sunY + 0.05f) / 0.3f));
        float day = Math.max(0f, Math.min(1f, (level.getSkyDarken(pt) - 0.2f) / 0.8f));
        float strength = sunUp * day * (1f - level.getRainLevel(pt) * 0.8f) * 0.55f;
        if (strength < 0.01f) return;
        int depth;
        if (iris) {
            depth = IrisDepth.noTranslucents();
            if (depth < 0) depth = IrisDepth.main();
            if (depth < 0) return;
        } else {
            if (depthCopy == null) return;
            depth = depthCopy.getDepthTextureId();
        }
        Vec3 cp = capCam;
        double ax = Math.floor(cp.x / 4096) * 4096, az = Math.floor(cp.z / 4096) * 4096;
        double base = level.getSeaLevel() - 1 + com.bino.binosnatural.ocean.OceanColumn.SURFACE;
        Waves.State s = Waves.state(level, pt);
        caustics.safeGetUniform("InvProj").set(new Matrix4f(capProj).invert());
        caustics.safeGetUniform("InvView").set(new Matrix4f(capMv).invert());
        caustics.safeGetUniform("CamMod").set((float) (cp.x - ax), (float) (cp.z - az));
        caustics.safeGetUniform("SurfaceRel").set((float) (base - cp.y));
        caustics.safeGetUniform("Time").set((float) s.t);
        caustics.safeGetUniform("Strength").set(strength);
        caustics.setSampler("SceneDepth", depth);
        caustics.setSampler("MaskTex", OceanMask.textureId());
        caustics.setSampler("DetailTex", mc.getTextureManager().getTexture(DETAIL).getId());

        if (iris) mc.getMainRenderTarget().bindWrite(true);
        RenderSystem.enableBlend();
        RenderSystem.blendFunc(com.mojang.blaze3d.platform.GlStateManager.SourceFactor.ONE, com.mojang.blaze3d.platform.GlStateManager.DestFactor.ONE);
        RenderSystem.disableDepthTest();
        RenderSystem.depthMask(false);
        RenderSystem.setShader(() -> caustics);
        BufferBuilder bb = Tesselator.getInstance().begin(VertexFormat.Mode.QUADS, DefaultVertexFormat.POSITION);
        bb.addVertex(-1f, -1f, 0f);
        bb.addVertex(1f, -1f, 0f);
        bb.addVertex(1f, 1f, 0f);
        bb.addVertex(-1f, 1f, 0f);
        MeshData md = bb.build();
        if (md != null) BufferUploader.drawWithShader(md);
        RenderSystem.depthMask(true);
        RenderSystem.enableDepthTest();
        RenderSystem.defaultBlendFunc();
        RenderSystem.disableBlend();
    }
}
