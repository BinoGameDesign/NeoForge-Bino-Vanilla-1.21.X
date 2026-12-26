package com.bino.binosnatural.client;

import com.bino.binosnatural.BinosNatural;
import com.bino.binosnatural.NaturalConfig;
import com.mojang.blaze3d.platform.GlStateManager;
import com.mojang.blaze3d.systems.RenderSystem;
import com.mojang.blaze3d.vertex.BufferBuilder;
import com.mojang.blaze3d.vertex.BufferUploader;
import com.mojang.blaze3d.vertex.DefaultVertexFormat;
import com.mojang.blaze3d.vertex.Tesselator;
import com.mojang.blaze3d.vertex.VertexFormat;
import net.minecraft.client.Camera;
import net.minecraft.client.Minecraft;
import net.minecraft.client.multiplayer.ClientLevel;
import net.minecraft.client.renderer.FogRenderer;
import net.minecraft.client.renderer.ShaderInstance;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.util.Mth;
import net.minecraft.world.effect.MobEffects;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.material.FogType;
import net.minecraft.world.phys.Vec3;
import net.neoforged.api.distmarker.Dist;
import net.neoforged.bus.api.EventPriority;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.fml.common.EventBusSubscriber;
import net.neoforged.neoforge.client.event.RegisterShadersEvent;
import net.neoforged.neoforge.client.event.RenderLevelStageEvent;
import net.neoforged.neoforge.client.event.ViewportEvent;
import org.joml.Matrix4f;
import org.lwjgl.opengl.GL11;
import org.lwjgl.opengl.GL12;
import org.lwjgl.opengl.GL30;

import java.io.IOException;

// Ceu de anime do mundo normal (26/12): azul forte, nuvens pintadas que andam, sol redondo e, no horizonte, mar e campos.
//  - Sem shaderpack: desenha logo depois do ceu do jogo, antes do terreno (e do terreno distante do Vanilla+).
//  - Com shaderpack: desenha no fim do quadro, so onde a profundidade do Iris diz que nao ha nada (como o mar), de dia.
//    A noite fica com o ceu do shaderpack.
//  - Some aos poucos na chuva: ai aparece o ceu fechado do jogo.
@EventBusSubscriber(modid = BinosNatural.MOD_ID, value = Dist.CLIENT)
public final class AnimeSky {
    private AnimeSky() {}

    /** esconde as nuvens de bloco do jogo (CloudsOffMixin) */
    public static boolean hideClouds;

    private static final ResourceLocation CUMULUS = ResourceLocation.fromNamespaceAndPath(BinosNatural.MOD_ID, "textures/environment/sky_cumulus.png");
    private static final ResourceLocation CLOUDS = ResourceLocation.fromNamespaceAndPath(BinosNatural.MOD_ID, "textures/environment/sky_clouds.png");
    private static final Vec3 BLUE = new Vec3(0.16, 0.50, 0.92);
    private static final Vec3 HAZE_DAY = new Vec3(0.66, 0.86, 0.98), HAZE_DUSK = new Vec3(0.98, 0.70, 0.54);

    private static ShaderInstance shader;
    private static final Matrix4f invProj = new Matrix4f(), invView = new Matrix4f();
    private static float pt, seam = 192;
    private static boolean pending;   // com shaderpack: desenhar no fim do quadro

    @SubscribeEvent
    public static void registerShaders(RegisterShadersEvent e) throws IOException {
        e.registerShader(new ShaderInstance(e.getResourceProvider(),
                ResourceLocation.fromNamespaceAndPath(BinosNatural.MOD_ID, "natural_sky"), DefaultVertexFormat.POSITION), s -> shader = s);
    }

    private static boolean on(ClientLevel level) {
        return shader != null && NaturalConfig.sky() && level.dimension() == Level.OVERWORLD
                && (NaturalConfig.skyWithShaders() || !OceanClient.irisShaders());
    }

    /** a camera ve o ceu? (nao dentro da agua, da lava ou da neve fofa, nem com cegueira) */
    private static boolean clear(Camera cam) {
        return cam.getFluidInCamera() == FogType.NONE
                && !(cam.getEntity() instanceof LivingEntity le && (le.hasEffect(MobEffects.BLINDNESS) || le.hasEffect(MobEffects.DARKNESS)));
    }

    private static float sunY(ClientLevel level, float pt) { return Mth.cos(level.getSunAngle(pt)); }

    private static float day(float sunY) {
        float t = Mth.clamp((sunY + 0.18f) / 0.20f, 0f, 1f);
        return t * t * (3 - 2 * t);
    }

    private static float dusk(float sunY) { return (float) Math.exp(-sunY * sunY / 0.04f); }

    private static Vec3 haze(float sunY) { return HAZE_DAY.lerp(HAZE_DUSK, dusk(sunY) * 0.7); }

    public static Vec3 skyColor(ClientLevel level, float pt, Vec3 game) {
        if (!on(level)) return game;
        float y = sunY(level, pt);
        return game.lerp(BLUE, 0.85 * day(y) * (1 - dusk(y)) * (1 - level.getRainLevel(pt)));
    }

    // a neblina do terreno termina na mesma cor do horizonte (antes da neblina da nevasca, que manda mais)
    @SubscribeEvent(priority = EventPriority.HIGH)
    public static void onFogColor(ViewportEvent.ComputeFogColor e) {
        ClientLevel level = Minecraft.getInstance().level;
        if (level == null || !on(level) || !clear(e.getCamera())) return;
        float p = (float) e.getPartialTick(), y = sunY(level, p);
        Vec3 c = new Vec3(e.getRed(), e.getGreen(), e.getBlue()).lerp(haze(y), day(y) * (1 - level.getRainLevel(p)));
        e.setRed((float) c.x);
        e.setGreen((float) c.y);
        e.setBlue((float) c.z);
    }

    // onde o terreno some (o terreno distante do Vanilla+ leva a neblina mais longe)
    @SubscribeEvent(priority = EventPriority.LOWEST, receiveCanceled = true)
    public static void onFog(ViewportEvent.RenderFog e) {
        if (e.getMode() == FogRenderer.FogMode.FOG_TERRAIN) seam = Math.max(32f, e.getFarPlaneDistance());
    }

    @SubscribeEvent(priority = EventPriority.HIGH)
    public static void onStage(RenderLevelStageEvent e) {
        if (e.getStage() != RenderLevelStageEvent.Stage.AFTER_SKY) return;
        ClientLevel level = Minecraft.getInstance().level;
        pending = false;
        boolean on = level != null && on(level), iris = OceanClient.irisShaders();
        hideClouds = on && !iris;
        if (!on || !clear(e.getCamera())) return;
        pt = e.getPartialTick().getGameTimeDeltaPartialTick(false);
        invProj.set(e.getProjectionMatrix()).invert();
        invView.set(e.getModelViewMatrix()).invert();
        if (iris) pending = true;
        else draw(level, e.getCamera().getPosition(), -1);
    }

    /** fim do desenho do mundo (GameRendererOceanMixin): com shaderpack, o ceu entra por cima da imagem pronta */
    public static void afterLevel() {
        Minecraft mc = Minecraft.getInstance();
        if (!pending || mc.level == null) return;
        pending = false;
        int depth = IrisDepth.main();
        if (depth < 0) return;
        mc.getMainRenderTarget().bindWrite(true);
        draw(mc.level, mc.gameRenderer.getMainCamera().getPosition(), depth);
    }

    private static void draw(ClientLevel level, Vec3 cam, int depth) {
        float fade = 1 - level.getRainLevel(pt), sunY = sunY(level, pt), sunA = level.getSunAngle(pt);
        if (fade <= 0.004f) return;
        double t = (level.getGameTime() + (double) pt) / 20.0;
        Vec3 haze = haze(sunY);
        shader.safeGetUniform("InvProj").set(invProj);
        shader.safeGetUniform("InvView").set(invView);
        shader.safeGetUniform("CamMod").set((float) wrap(cam.x, 65536), (float) wrap(cam.z, 65536));
        shader.safeGetUniform("Height").set((float) Math.max(8, cam.y - level.getSeaLevel()));
        shader.safeGetUniform("SeamDist").set(seam);
        shader.safeGetUniform("SunDir").set(-Mth.sin(sunA), sunY, 0f);
        shader.safeGetUniform("Haze").set((float) haze.x, (float) haze.y, (float) haze.z);
        // repete a cada 2: os riscos usam metade do deslocamento e tambem precisam fechar a volta
        shader.safeGetUniform("Shift").set((float) wrap(t * 0.0011, 2), (float) wrap(t * 0.0006, 2), (float) wrap(t * 0.00012, 1));
        shader.safeGetUniform("Day").set(day(sunY));
        shader.safeGetUniform("Dusk").set(dusk(sunY));
        shader.safeGetUniform("Fade").set(fade);
        shader.safeGetUniform("Land").set(NaturalConfig.skyHorizon() ? 1f : 0f);
        shader.safeGetUniform("UseDepth").set(depth >= 0 ? 1f : 0f);
        int cloudsId = mipmapped(CLOUDS);
        shader.setSampler("CumulusTex", id(CUMULUS));
        shader.setSampler("CloudTex", cloudsId);
        shader.setSampler("SceneDepth", depth >= 0 ? depth : cloudsId);

        RenderSystem.enableBlend();
        RenderSystem.blendFunc(GlStateManager.SourceFactor.ONE, GlStateManager.DestFactor.ONE_MINUS_SRC_ALPHA);
        RenderSystem.disableDepthTest();
        RenderSystem.depthMask(false);
        RenderSystem.setShader(() -> shader);
        BufferBuilder bb = Tesselator.getInstance().begin(VertexFormat.Mode.QUADS, DefaultVertexFormat.POSITION);
        bb.addVertex(-1f, -1f, 0f);
        bb.addVertex(1f, -1f, 0f);
        bb.addVertex(1f, 1f, 0f);
        bb.addVertex(-1f, 1f, 0f);
        BufferUploader.drawWithShader(bb.buildOrThrow());
        RenderSystem.depthMask(true);
        RenderSystem.enableDepthTest();
        RenderSystem.defaultBlendFunc();
        RenderSystem.disableBlend();
    }

    private static double wrap(double v, double period) { return v - Math.floor(v / period) * period; }

    private static int id(ResourceLocation loc) { return Minecraft.getInstance().getTextureManager().getTexture(loc).getId(); }

    /** nuvens de cima com mipmaps, senao cintilam perto do horizonte. O jogo desfaz isso quando recarrega os resource packs. */
    private static int mipmapped(ResourceLocation loc) {
        int id = id(loc);
        RenderSystem.bindTexture(id);
        if (GL11.glGetTexParameteri(GL11.GL_TEXTURE_2D, GL12.GL_TEXTURE_MAX_LEVEL) != 8) {
            GL11.glTexParameteri(GL11.GL_TEXTURE_2D, GL12.GL_TEXTURE_MAX_LEVEL, 8);
            GL11.glTexParameteri(GL11.GL_TEXTURE_2D, GL12.GL_TEXTURE_MAX_LOD, 8);
            GL30.glGenerateMipmap(GL11.GL_TEXTURE_2D);
            GL11.glTexParameteri(GL11.GL_TEXTURE_2D, GL11.GL_TEXTURE_MIN_FILTER, GL11.GL_LINEAR_MIPMAP_LINEAR);
        }
        return id;
    }
}
