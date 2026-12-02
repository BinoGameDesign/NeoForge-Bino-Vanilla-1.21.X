package com.bino.binosnatural.client;

import com.bino.binosnatural.BinosNatural;
import com.bino.binosnatural.ocean.Waves;
import com.mojang.blaze3d.systems.RenderSystem;
import com.mojang.blaze3d.vertex.BufferBuilder;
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

// Desenha o mar novo (02/12) - so sem shaderpack (com o Bino Shaders o proprio shaderpack ondula a agua).
//  - Malha "polar" presa na camera: aneis cada vez mais largos (celulas de 1/4 de bloco perto, ~10 blocos a 300),
//    sempre quadradinhas. Anda com a camera em passos de 1/4 de bloco (o desenho nao "escorrega" perto).
//  - A placa de video soma as mesmas ondas da Waves (as fases vem calculadas daqui em double, sem perder precisao
//    longe do 0,0) e le a mascara (OceanMask): fora do mar aberto o pixel e' descartado e a agua do jogo aparece.
//  - Visual (shaders/core/natural_ocean.fsh): cor funda, luz atravessando a crista (verde-agua), espuma onde a crista
//    aperta, reflexo do ceu (mais forte de lado, Fresnel), brilho do sol/lua, detalhe fino da textura de FFT e nevoa.
public final class OceanRenderer {
    private OceanRenderer() {}

    static ShaderInstance shader;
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

    static void render(RenderLevelStageEvent e, ClientLevel level, float pt) {
        if (shader == null) return;
        if (mesh == null) buildMesh();
        Minecraft mc = Minecraft.getInstance();
        Camera cam = e.getCamera();
        Vec3 cp = cam.getPosition();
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
            shader.safeGetUniform("WaveB" + i).set((float) off, s.active ? (float) s.qa[i] : 0f, (float) s.omega[i], 0f);
        }
        float sunA = level.getSunAngle(pt);
        shader.safeGetUniform("SunDir").set((float) -Math.sin(sunA), (float) Math.cos(sunA), 0f);
        Vec3 sky = level.getSkyColor(cp, pt);
        shader.safeGetUniform("SkyCol").set((float) sky.x, (float) sky.y, (float) sky.z);
        int wc = net.minecraft.client.renderer.BiomeColors.getAverageWaterColor(level, cam.getBlockPosition());
        shader.safeGetUniform("WaterCol").set((wc >> 16 & 255) / 255f, (wc >> 8 & 255) / 255f, (wc & 255) / 255f);
        shader.safeGetUniform("DayLight").set(level.getSkyDarken(pt));
        shader.safeGetUniform("Storm").set(s.storm);
        shader.safeGetUniform("Rain").set(level.getRainLevel(pt));
        shader.safeGetUniform("Time").set((float) s.t);
        shader.safeGetUniform("Wind").set((float) s.windX, (float) s.windZ);
        shader.setSampler("MaskTex", OceanMask.textureId());
        AbstractTexture detail = mc.getTextureManager().getTexture(DETAIL);
        shader.setSampler("DetailTex", detail.getId());

        RenderSystem.enableBlend();
        RenderSystem.defaultBlendFunc();
        RenderSystem.enableDepthTest();
        RenderSystem.depthMask(true);
        RenderSystem.disableCull();
        mesh.bind();
        mesh.drawWithShader(new Matrix4f(e.getModelViewMatrix()), new Matrix4f(e.getProjectionMatrix()), shader);
        VertexBuffer.unbind();
        RenderSystem.enableCull();
        RenderSystem.disableBlend();
    }
}
