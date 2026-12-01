package com.bino.binoscinema.client.cam;

import com.bino.binoscinema.BinosCinema;
import com.bino.binoscinema.CinemaConfig;
import com.mojang.blaze3d.pipeline.RenderTarget;
import com.mojang.blaze3d.pipeline.TextureTarget;
import com.mojang.blaze3d.platform.GlStateManager;
import com.mojang.blaze3d.systems.RenderSystem;
import com.mojang.blaze3d.vertex.BufferBuilder;
import com.mojang.blaze3d.vertex.BufferUploader;
import com.mojang.blaze3d.vertex.DefaultVertexFormat;
import com.mojang.blaze3d.vertex.Tesselator;
import com.mojang.blaze3d.vertex.VertexFormat;
import com.mojang.math.Axis;
import net.minecraft.Util;
import net.minecraft.client.DeltaTracker;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.renderer.GameRenderer;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.util.Mth;
import net.neoforged.api.distmarker.Dist;
import net.neoforged.bus.api.EventPriority;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.fml.common.EventBusSubscriber;
import net.neoforged.neoforge.client.event.RegisterGuiLayersEvent;
import net.neoforged.neoforge.client.event.RenderGuiEvent;
import org.joml.Matrix4f;
import org.lwjgl.opengl.GL11;
import org.lwjgl.opengl.GL30;

// Foto da conquista (30/11, so o efeito): ao ganhar uma conquista, um clique de camera - flash branco, a imagem congela
// numa moldura de foto inclinada no meio da tela por ~1 s e depois escorrega para o canto e some. Nada e' salvo.
public final class PhotoMoment {
    private PhotoMoment() {}

    private static boolean pending;
    private static long shotAt = -1;
    private static TextureTarget photo;

    /** chamado pelo ToastPhotoMixin quando aparece o aviso de conquista */
    public static void trigger() {
        if (CinemaConfig.photoMoment()) pending = true;
    }

    // tira a foto antes do visor ser desenhado (o mundo sem o HUD)
    @EventBusSubscriber(modid = BinosCinema.MOD_ID, value = Dist.CLIENT)
    public static final class Capture {
        @SubscribeEvent(priority = EventPriority.HIGHEST)
        public static void onGui(RenderGuiEvent.Pre e) {
            if (!pending) return;
            pending = false;
            try {
                RenderTarget main = Minecraft.getInstance().getMainRenderTarget();
                if (photo == null) photo = new TextureTarget(main.width, main.height, false, Minecraft.ON_OSX);
                else if (photo.width != main.width || photo.height != main.height) photo.resize(main.width, main.height, Minecraft.ON_OSX);
                photo.setFilterMode(GL11.GL_LINEAR);
                GlStateManager._glBindFramebuffer(GL30.GL_READ_FRAMEBUFFER, main.frameBufferId);
                GlStateManager._glBindFramebuffer(GL30.GL_DRAW_FRAMEBUFFER, photo.frameBufferId);
                GlStateManager._glBlitFrameBuffer(0, 0, main.width, main.height, 0, 0, main.width, main.height, GL11.GL_COLOR_BUFFER_BIT, GL11.GL_LINEAR);
                main.bindWrite(true);
                shotAt = Util.getMillis();
            } catch (Throwable t) {
                BinosCinema.LOGGER.warn("Foto da conquista falhou", t);
            }
        }
    }

    @EventBusSubscriber(modid = BinosCinema.MOD_ID, value = Dist.CLIENT, bus = EventBusSubscriber.Bus.MOD)
    public static final class Layers {
        @SubscribeEvent
        public static void register(RegisterGuiLayersEvent e) {
            e.registerAboveAll(ResourceLocation.fromNamespaceAndPath(BinosCinema.MOD_ID, "photo"), PhotoMoment::render);
        }
    }

    private static void render(GuiGraphics g, DeltaTracker dt) {
        if (shotAt < 0 || photo == null) return;
        float te = (Util.getMillis() - shotAt) / 1000f;
        if (te > 1.9f) { shotAt = -1; return; }
        int w = g.guiWidth(), h = g.guiHeight();
        // foto: grande -> moldura no meio -> escorrega para o canto
        float s, rot, cx = w / 2f, cy = h / 2f, a = 1f;
        if (te < 0.25f) { float k = CamPose.out(te / 0.25f); s = Mth.lerp(k, 1f, 0.55f); rot = -4f * k; }
        else if (te < 1.3f) { s = 0.55f; rot = -4f; }
        else {
            float k = CamPose.inOut((te - 1.3f) / 0.6f);
            s = Mth.lerp(k, 0.55f, 0.2f); rot = Mth.lerp(k, -4f, 6f);
            cx = Mth.lerp(k, cx, w * 0.88f); cy = Mth.lerp(k, cy, h * 0.82f);
            a = 1f - k;
        }
        float pw = w * s, ph = h * s, border = te < 0.25f ? Mth.lerp(te / 0.25f, 0f, pw * 0.035f) : pw * 0.035f;
        g.flush();
        RenderSystem.disableDepthTest();
        RenderSystem.enableBlend();
        g.pose().pushPose();
        g.pose().translate(cx, cy, 0f);
        g.pose().mulPose(Axis.ZP.rotationDegrees(rot));
        int al = Mth.clamp((int) (a * 255), 0, 255);
        // sombra e moldura branca (mais grossa embaixo, como foto instantanea)
        g.fill((int) (-pw / 2 - border + 3), (int) (-ph / 2 - border + 4), (int) (pw / 2 + border + 3), (int) (ph / 2 + border * 3 + 4), (al / 3) << 24);
        g.fill((int) (-pw / 2 - border), (int) (-ph / 2 - border), (int) (pw / 2 + border), (int) (ph / 2 + border * 3), (al << 24) | 0xF4F1E8);
        g.flush();
        RenderSystem.setShader(GameRenderer::getPositionTexShader);
        RenderSystem.setShaderTexture(0, photo.getColorTextureId());
        RenderSystem.setShaderColor(1f, 1f, 1f, a);
        Matrix4f m = g.pose().last().pose();
        BufferBuilder bb = Tesselator.getInstance().begin(VertexFormat.Mode.QUADS, DefaultVertexFormat.POSITION_TEX);
        bb.addVertex(m, -pw / 2, -ph / 2, 0f).setUv(0f, 1f);
        bb.addVertex(m, -pw / 2, ph / 2, 0f).setUv(0f, 0f);
        bb.addVertex(m, pw / 2, ph / 2, 0f).setUv(1f, 0f);
        bb.addVertex(m, pw / 2, -ph / 2, 0f).setUv(1f, 1f);
        BufferUploader.drawWithShader(bb.buildOrThrow());
        RenderSystem.setShaderColor(1f, 1f, 1f, 1f);
        g.pose().popPose();
        // flash
        if (te < 0.18f) g.fill(0, 0, w, h, ((int) (0.7f * (1f - te / 0.18f) * 255) << 24) | 0xFFFFFF);
        RenderSystem.enableDepthTest();
    }
}
