package com.bino.binoscinema.client;

import com.bino.binoscinema.BinosCinema;
import com.bino.binoscinema.CinemaConfig;
import com.mojang.blaze3d.pipeline.RenderTarget;
import com.mojang.blaze3d.pipeline.TextureTarget;
import com.mojang.blaze3d.platform.GlStateManager;
import com.mojang.blaze3d.systems.RenderSystem;
import com.mojang.blaze3d.vertex.BufferBuilder;
import com.mojang.blaze3d.vertex.DefaultVertexFormat;
import com.mojang.blaze3d.vertex.MeshData;
import com.mojang.blaze3d.vertex.Tesselator;
import com.mojang.blaze3d.vertex.VertexBuffer;
import com.mojang.blaze3d.vertex.VertexFormat;
import net.minecraft.client.Camera;
import net.minecraft.client.Minecraft;
import net.minecraft.client.renderer.ShaderInstance;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.util.Mth;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.projectile.ProjectileUtil;
import net.minecraft.world.level.ClipContext;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.BlockHitResult;
import net.minecraft.world.phys.EntityHitResult;
import net.minecraft.world.phys.HitResult;
import net.minecraft.world.phys.Vec3;
import net.neoforged.api.distmarker.Dist;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.fml.common.EventBusSubscriber;
import net.neoforged.neoforge.client.event.RegisterShadersEvent;
import org.joml.Matrix4f;
import org.lwjgl.opengl.GL11;
import org.lwjgl.opengl.GL30;

import java.io.IOException;

// Profundidade de campo (Cinema+, 30/11), sem shaderpack ou junto com ele.
// FOCO como o olho humano: o que esta no meio da tela (bloco ou criatura, ate 256 blocos; ceu = longe) e' o ponto de
// foco. O olho "acomoda" suave: perto -> longe demora um pouco mais que longe -> perto, e ha um pequeno atraso.
// Em terceira pessoa (opcao) o foco fica no proprio personagem.
// DESFOQUE: cada pixel desfoca pelo quanto esta fora do foco (|distancia - foco| / distancia): focando perto, o fundo
// desfoca muito; focando longe, so o que esta bem perto desfoca. Amostras em espiral (angulo de ouro) num disco = bokeh
// redondo; pontos claros pesam mais (bolinhas de luz). O que esta na frente espalha por cima do que esta em foco, o
// fundo nao "vaza" para o que esta em foco.
// A mao/item da primeira pessoa e o visor ficam nitidos (o efeito entra antes deles).
@EventBusSubscriber(modid = BinosCinema.MOD_ID, value = Dist.CLIENT)
public final class DepthOfField {
    private DepthOfField() {}

    private static ShaderInstance shader, post;
    private static TextureTarget copy;
    private static VertexBuffer quad;
    private static float focus = 8f, focusTarget = 8f;
    private static long lastNs;
    private static boolean failed;

    @SubscribeEvent
    public static void registerShaders(RegisterShadersEvent e) throws IOException {
        e.registerShader(new ShaderInstance(e.getResourceProvider(),
                ResourceLocation.fromNamespaceAndPath(BinosCinema.MOD_ID, "cinema_dof"), DefaultVertexFormat.POSITION), s -> shader = s);
        e.registerShader(new ShaderInstance(e.getResourceProvider(),
                ResourceLocation.fromNamespaceAndPath(BinosCinema.MOD_ID, "cinema_post"), DefaultVertexFormat.POSITION), s -> post = s);
    }

    /** a camera esta fora da cabeca do jogador (terceira pessoa, cena de camera)? */
    public static boolean offEye() {
        Minecraft mc = Minecraft.getInstance();
        Entity e = mc.getCameraEntity();
        if (e == null) return false;
        Camera cam = mc.gameRenderer.getMainCamera();
        return cam.isDetached() || cam.getPosition().distanceToSqr(e.getEyePosition(1f)) > 0.6 * 0.6;
    }

    /** distancia do foco agora (blocos) - para outros efeitos/mods */
    public static float focusDistance() { return focus; }

    public static void apply(float pt) {
        Minecraft mc = Minecraft.getInstance();
        if (!CinemaConfig.enabled()) return;   // mod desligado na tela de opcoes
        if (failed || shader == null || post == null || mc.level == null || mc.getCameraEntity() == null) return;
        try {
            updateFocus(mc, pt);
            CameraFx.update(mc, pt);
            render(mc, pt);
        } catch (Throwable t) {
            failed = true;   // nao derruba o jogo: desliga o efeito e avisa no log
            BinosCinema.LOGGER.error("Profundidade de campo falhou; desligada ate reiniciar", t);
            mc.getMainRenderTarget().bindWrite(true);
        }
    }

    // ---------------------------------------------------------------- foco
    private static void updateFocus(Minecraft mc, float pt) {
        long now = System.nanoTime();
        float dt = lastNs == 0 ? 0f : Mth.clamp((now - lastNs) / 1e9f, 0f, 0.1f);
        lastNs = now;
        Camera cam = mc.gameRenderer.getMainCamera();
        Entity viewer = mc.getCameraEntity();
        float target;
        if (!cam.isDetached() || !CinemaConfig.thirdPersonOnPlayer()) target = focusPoint(mc, cam, viewer);
        else target = (float) cam.getPosition().distanceTo(viewer.getEyePosition(pt).add(0, -0.3, 0));
        float forced = com.bino.binoscinema.client.cam.CineCam.focus();   // cena de camera manda no foco
        if (forced > 0f) target = forced;
        focusTarget = target;
        // acomodacao do olho: para perto e' mais rapido que para longe (e quanto maior o salto, mais "procura")
        boolean nearer = focusTarget < focus;
        float speed = nearer ? 7f : 4.5f;
        // trabalha em dioptrias (1/distancia), como o olho: perto muda muito, longe quase nada
        float d = 1f / Math.max(0.15f, focus), dt2 = 1f / Math.max(0.15f, focusTarget);
        d += (dt2 - d) * (1f - (float) Math.exp(-speed * dt));
        focus = 1f / d;
    }

    // (30/11) o olho foca no que esta no centro da visao, nao num pixel: 5 raios (centro e um pouco em volta) e fica a
    // distancia do meio (mediana) - uma cerca fina ou um tufo de grama nao fazem o foco pular
    private static float focusPoint(Minecraft mc, Camera cam, Entity viewer) {
        org.joml.Vector3f look = cam.getLookVector(), up = cam.getUpVector(), left = cam.getLeftVector();
        float k = 0.035f;   // ~2 graus
        float[] d = new float[5];
        d[0] = rayDistance(mc, cam, viewer, new Vec3(look));
        d[1] = rayDistance(mc, cam, viewer, new Vec3(new org.joml.Vector3f(look).add(new org.joml.Vector3f(up).mul(k))));
        d[2] = rayDistance(mc, cam, viewer, new Vec3(new org.joml.Vector3f(look).sub(new org.joml.Vector3f(up).mul(k))));
        d[3] = rayDistance(mc, cam, viewer, new Vec3(new org.joml.Vector3f(look).add(new org.joml.Vector3f(left).mul(k))));
        d[4] = rayDistance(mc, cam, viewer, new Vec3(new org.joml.Vector3f(look).sub(new org.joml.Vector3f(left).mul(k))));
        float center = d[0];
        java.util.Arrays.sort(d);
        // o centro manda se a mediana for parecida (olhando para algo de verdade); senao a mediana
        return Math.abs(1f / center - 1f / d[2]) < 0.15f ? center : d[2];
    }

    private static float rayDistance(Minecraft mc, Camera cam, Entity viewer, Vec3 dirRaw) {
        Vec3 from = cam.getPosition();
        Vec3 dir = dirRaw.normalize();
        double max = 256.0;
        Vec3 to = from.add(dir.scale(max));
        BlockHitResult bh = mc.level.clip(new ClipContext(from, to, ClipContext.Block.VISUAL, ClipContext.Fluid.NONE, viewer));
        double dist = bh.getType() == HitResult.Type.MISS ? max : bh.getLocation().distanceTo(from);
        Vec3 end = from.add(dir.scale(dist));
        EntityHitResult eh = ProjectileUtil.getEntityHitResult(viewer, from, end, new AABB(from, end).inflate(1.0),
                en -> !en.isSpectator() && en.isPickable() && en != viewer, dist * dist);
        if (eh != null) dist = Math.min(dist, eh.getLocation().distanceTo(from));
        return (float) Math.max(0.2, dist);
    }

    // ---------------------------------------------------------------- desenho
    private static void render(Minecraft mc, float pt) {
        RenderTarget main = mc.getMainRenderTarget();
        int w = main.width, h = main.height;
        if (copy == null) {
            copy = new TextureTarget(w, h, true, Minecraft.ON_OSX);
            copy.setFilterMode(GL11.GL_LINEAR);
        } else if (copy.width != w || copy.height != h) {
            copy.resize(w, h, Minecraft.ON_OSX);
            copy.setFilterMode(GL11.GL_LINEAR);
        }
        if (main.isStencilEnabled() && !copy.isStencilEnabled()) copy.enableStencil();
        if (quad == null) {
            BufferBuilder bb = Tesselator.getInstance().begin(VertexFormat.Mode.QUADS, DefaultVertexFormat.POSITION);
            bb.addVertex(-1f, -1f, 0f); bb.addVertex(1f, -1f, 0f); bb.addVertex(1f, 1f, 0f); bb.addVertex(-1f, 1f, 0f);
            MeshData md = bb.build();
            quad = new VertexBuffer(VertexBuffer.Usage.STATIC);
            quad.bind();
            if (md != null) quad.upload(md);
            VertexBuffer.unbind();
        }
        // copia a imagem e a profundidade do mundo
        GlStateManager._glBindFramebuffer(GL30.GL_READ_FRAMEBUFFER, main.frameBufferId);
        GlStateManager._glBindFramebuffer(GL30.GL_DRAW_FRAMEBUFFER, copy.frameBufferId);
        GlStateManager._glBlitFrameBuffer(0, 0, w, h, 0, 0, w, h, GL11.GL_COLOR_BUFFER_BIT, GL11.GL_NEAREST);
        GlStateManager._glBlitFrameBuffer(0, 0, w, h, 0, 0, w, h, GL11.GL_DEPTH_BUFFER_BIT, GL11.GL_NEAREST);
        main.bindWrite(false);

        Matrix4f proj = new Matrix4f(RenderSystem.getProjectionMatrix());
        float wakeBlur = com.bino.binoscinema.client.cam.CineCam.blur();   // acordando: tudo desfocado e voltando
        if (CinemaConfig.dof() || wakeBlur > 0.01f) dofPass(main, w, h, proj);
        // efeitos de filme por cima (copia de novo a imagem ja desfocada; a profundidade continua a do mundo)
        GlStateManager._glBindFramebuffer(GL30.GL_READ_FRAMEBUFFER, main.frameBufferId);
        GlStateManager._glBindFramebuffer(GL30.GL_DRAW_FRAMEBUFFER, copy.frameBufferId);
        GlStateManager._glBlitFrameBuffer(0, 0, w, h, 0, 0, w, h, GL11.GL_COLOR_BUFFER_BIT, GL11.GL_NEAREST);
        main.bindWrite(false);
        // o que o olho esta vendo (para se acostumar) e a imagem reduzida que os halos das luzes usam
        if (CinemaConfig.autoExposure() || CinemaConfig.halos() > 0f) LumaMeter.measure(copy);
        main.bindWrite(false);
        CameraFx.setUniforms(post, mc, pt, proj, w, h);
        post.setSampler("ColorTex", copy.getColorTextureId());
        post.setSampler("DepthTex", copy.getDepthTextureId());
        int halo = LumaMeter.haloTexture();
        post.setSampler("HaloTex", halo >= 0 ? halo : copy.getColorTextureId());
        draw(post, main);
    }

    private static void dofPass(RenderTarget main, int w, int h, Matrix4f proj) {
        CinemaConfig.Preset p = CinemaConfig.preset();
        // forca = quanto desfoca por dioptria de diferenca (1 dioptria = foco a 1 bloco com o fundo longe)
        // (30/11) mais forte: em dioptrias o desfoque tinha ficado fraco demais (parecia desligado)
        float strength = p == CinemaConfig.Preset.SUBTLE ? 1.2f : p == CinemaConfig.Preset.DRAMATIC ? 3.2f : 2.0f;
        float radius = (p == CinemaConfig.Preset.SUBTLE ? 7f : p == CinemaConfig.Preset.DRAMATIC ? 18f : 12f) * h / 1080f;
        // luneta: lente de longo alcance, o fundo e a frente desfocam bem mais
        float zoom = Spyglass.zoomFactor();
        if (zoom < 0.9f) { strength *= 1f + 0.8f * (1f - zoom); }   // (30/11) bem menos: dentro da luneta ficava tudo borrado
        // (01/12) camera fora da cabeca (terceira pessoa, cenas do baú e de outros mods): bem menos desfoque - o Bino
        // achou tudo muito borrado. As cenas do Cinema+ mandam no foco e ficam com 60%.
        if (offEye()) strength *= com.bino.binoscinema.client.cam.CineCam.live() ? 0.6f : 0.4f;
        float wake = com.bino.binoscinema.client.cam.CineCam.blur();
        if (wake > 0.01f) { strength += wake * 10f; radius = Math.max(radius, 18f * h / 1080f * wake); }
        Matrix4f inv = new Matrix4f(proj).invert();

        shader.setSampler("ColorTex", copy.getColorTextureId());
        shader.setSampler("DepthTex", copy.getDepthTextureId());
        shader.safeGetUniform("InvProj").set(inv);
        shader.safeGetUniform("ScreenSize").set((float) w, (float) h);
        shader.safeGetUniform("Focus").set(focus);
        shader.safeGetUniform("Strength").set(strength);
        shader.safeGetUniform("MaxRadius").set(radius);
        shader.safeGetUniform("NearBlur").set(CinemaConfig.nearBlur() ? 1f : 0f);
        shader.safeGetUniform("Bokeh").set(CinemaConfig.bokeh() ? 1f : 0f);

        draw(shader, main);
        main.bindWrite(false);
    }

    private static void draw(ShaderInstance sh, RenderTarget main) {
        RenderSystem.disableDepthTest();
        RenderSystem.depthMask(false);
        RenderSystem.disableBlend();
        quad.bind();
        quad.drawWithShader(new Matrix4f(), new Matrix4f(), sh);
        VertexBuffer.unbind();
        RenderSystem.depthMask(true);
        RenderSystem.enableDepthTest();
        main.bindWrite(true);
    }
}
