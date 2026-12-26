package com.bino.binosdistant.client;

import com.bino.binosdistant.BinosDistant;
import com.bino.binosdistant.DistantConfig;
import com.mojang.blaze3d.pipeline.RenderTarget;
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
import org.lwjgl.opengl.GL30;

import java.io.IOException;

// A nevoa da visao humana: o que limita a vista de verdade e' o ar, nao uma parede de nevoa. Um passo so, em cima da
// imagem, pela profundidade de cada pixel (vale para o terreno do jogo, o distante, a agua e os bichos, sem emenda):
//  - o contraste cai exponencialmente com a distancia; "alcance visual" = onde sobram 2% dele (o limiar do olho)
//  - o ar rareia com a altura: vale fechado, pico limpo
//  - o que esta longe primeiro azula (cor do ceu) e so depois some na cor do horizonte; perto do sol, a nevoa acende
//  - chuva, trovoada e o comeco da manha encurtam a vista
// As cores e a densidade por bioma vem do evento de neblina do jogo, que o Natural+ ja pinta.
@EventBusSubscriber(modid = BinosDistant.MOD_ID, value = Dist.CLIENT)
public final class Haze {
    private Haze() {}

    private static final float OPEN_AIR = 440;   // fim da nevoa do bioma mais comum do Natural+: vira "ar normal"
    private static final float HUGE = 1e8f;

    private static ShaderInstance shader;
    private static int fbo = -1;
    private static boolean pending;
    private static final Matrix4f view = new Matrix4f(), projection = new Matrix4f();   // com shaderpack: guardados ate o fim do quadro
    private static boolean last;
    private static float red, green, blue, near, far, squeeze;

    @SubscribeEvent
    public static void registerShaders(RegisterShadersEvent e) throws IOException {
        e.registerShader(new ShaderInstance(e.getResourceProvider(),
                ResourceLocation.fromNamespaceAndPath(BinosDistant.MOD_ID, "distant_haze"), DefaultVertexFormat.POSITION), s -> shader = s);
    }

    // por ultimo, para ver o que o Natural+ e a nevasca decidiram
    @SubscribeEvent(priority = EventPriority.LOWEST)
    public static void onColor(ViewportEvent.ComputeFogColor e) {
        red = e.getRed();
        green = e.getGreen();
        blue = e.getBlue();
    }

    @SubscribeEvent(priority = EventPriority.LOWEST, receiveCanceled = true)
    public static void onFog(ViewportEvent.RenderFog e) {
        if (e.getMode() != FogRenderer.FogMode.FOG_TERRAIN) return;
        pending = false;
        if (e.getType() != FogType.NONE || !LodRenderer.active() || blind(e.getCamera())) return;
        near = e.getNearPlaneDistance();
        far = e.getFarPlaneDistance();
        float mood = Link.moodEnd(), game = Minecraft.getInstance().options.getEffectiveRenderDistance() * 16 * 0.97f;
        // 1 = a neblina normal do lugar; menos = algo a fechou (nevasca, neblina de chefe, dimensao fechada)
        squeeze = Mth.clamp(far / (mood > 0 ? Math.min(mood, game) : game), 0.01f, 1);
        // com shaderpack sem o ceu do Natural+, a nevoa e' a do shaderpack
        pending = DistantConfig.haze() && shader != null && (mood > 0 || !Link.pack());
        if (pending) {
            e.setNearPlaneDistance(HUGE);
            e.setFarPlaneDistance(HUGE * 2);
        } else {   // a neblina do jogo, esticada ate o fim do terreno distante
            float open = squeeze * squeeze * squeeze * squeeze;
            e.setNearPlaneDistance(Mth.lerp(open, near, DistantConfig.blocks() * 0.4f));
            e.setFarPlaneDistance(Mth.lerp(open, far, DistantConfig.blocks()));
        }
        e.setCanceled(true);   // a NeoForge so aplica a neblina mudada com o evento cancelado
    }

    private static boolean blind(Camera cam) {
        return cam.getEntity() instanceof LivingEntity le && (le.hasEffect(MobEffects.BLINDNESS) || le.hasEffect(MobEffects.DARKNESS));
    }

    @SubscribeEvent(priority = EventPriority.LOWEST)
    public static void onStage(RenderLevelStageEvent e) {
        if (!pending) return;
        boolean pack = Link.pack();
        if (e.getStage() != (pack ? RenderLevelStageEvent.Stage.AFTER_LEVEL : RenderLevelStageEvent.Stage.AFTER_TRANSLUCENT_BLOCKS)) return;
        pending = false;
        view.set(e.getModelViewMatrix());
        projection.set(e.getProjectionMatrix());
        last = pack;
        if (pack) return;
        draw();
        // nuvens, chuva e particulas, desenhadas depois, seguem com a neblina do jogo
        RenderSystem.setShaderFogStart(near);
        RenderSystem.setShaderFogEnd(far);
    }

    /** fim do quadro (GameRendererMixin). Com shaderpack, o Natural+ poe o reflexo do ceu na agua so aqui: a nevoa vem depois dele */
    public static void afterLevel() {
        if (last && Minecraft.getInstance().level != null) draw();
        last = false;
    }

    /** ate onde o olho enxerga agora, em blocos */
    private static float visibility(ClientLevel level, float pt, float range) {
        float mood = Link.moodEnd(), t = level.getTimeOfDay(pt);
        // nevoeiro da manha: cresce no fim da madrugada e o sol o desfaz (0,75 = nascer do sol)
        float dawn = Mth.clamp((t - 0.68f) / 0.08f, 0, 1) * (1 - Mth.clamp((t - 0.79f) / 0.08f, 0, 1));
        float v = range * 4 * (mood > 0 ? (float) Math.pow(Mth.clamp(mood / OPEN_AIR, 0.25f, 1.1f), 1.5) : 1) * DistantConfig.clarity()
                * (1 - 0.72f * level.getRainLevel(pt)) * (1 - 0.5f * level.getThunderLevel(pt)) * (1 - 0.45f * dawn);
        return squeeze < 1 ? Math.max(far * 0.8f, v * squeeze * squeeze * squeeze) : v;
    }

    // shortcut: nos graficos "Fabulosos" a agua ainda nao esta na profundidade principal e recebe a nevoa do fundo dela;
    // tratar se alguem jogar assim
    private static void draw() {
        Minecraft mc = Minecraft.getInstance();
        ClientLevel level = mc.level;
        Vec3 cam = mc.gameRenderer.getMainCamera().getPosition();
        float pt = mc.getTimer().getGameTimeDeltaPartialTick(false);
        RenderTarget main = mc.getMainRenderTarget();
        float range = DistantConfig.blocks(), day = level.getSunAngle(pt);
        Vec3 air = level.effects().skyType() == net.minecraft.client.renderer.DimensionSpecialEffects.SkyType.NORMAL
                ? level.getSkyColor(cam, pt) : new Vec3(red, green, blue);
        float[] dusk = level.effects().getSunriseColor(level.getTimeOfDay(pt), pt);
        float glow = dusk == null ? 0 : dusk[3] * (1 - level.getRainLevel(pt));

        shader.safeGetUniform("InvProj").set(new Matrix4f(projection).invert());
        shader.safeGetUniform("InvView").set(new Matrix4f(view).invert());
        shader.safeGetUniform("Height").set((float) (cam.y - level.getSeaLevel()));
        shader.safeGetUniform("Density").set(3.912f / visibility(level, pt, range));   // ln(1/0,02)
        shader.safeGetUniform("Thin").set(squeeze);
        shader.safeGetUniform("Edge").set(range * 0.74f, range * 0.97f);
        shader.safeGetUniform("Horizon").set(red, green, blue);
        shader.safeGetUniform("Air").set((float) air.x, (float) air.y, (float) air.z);
        shader.safeGetUniform("SunDir").set(-Mth.sin(day), Mth.cos(day), 0f);
        // sol de dia, lua de noite; no nascer e no por do sol a sombra some antes de trocar de lado
        int heights = LodRenderer.heights();
        float sunY = Mth.cos(day), side = sunY >= 0 ? 1 : -1;
        float power = heights < 0 || !level.dimensionType().hasSkyLight() || level.effects().skyType() != net.minecraft.client.renderer.DimensionSpecialEffects.SkyType.NORMAL ? 0
                : Mth.clamp((Math.abs(sunY) - 0.04f) / 0.12f, 0, 1) * (side > 0 ? 0.55f : 0.3f) * (1 - level.getRainLevel(pt));
        shader.safeGetUniform("Shadow").set(power);
        shader.safeGetUniform("LightDir").set(side * -Mth.sin(day), Math.abs(sunY), 0f);
        // a textura da a volta a cada 16384 blocos: guardar so o resto mantem a precisao longe da origem
        shader.safeGetUniform("Cam").set((float) Mth.positiveModulo(cam.x, 16384), (float) cam.y, (float) Mth.positiveModulo(cam.z, 16384));
        shader.safeGetUniform("ShadowStart").set(Link.pack() ? 150f : 40f);   // mais perto, a sombra e' a do shaderpack
        shader.safeGetUniform("DetailStart").set(mc.options.getEffectiveRenderDistance() * 16f);
        shader.setSampler("Heights", heights < 0 ? main.getDepthTextureId() : heights);
        shader.safeGetUniform("Glow").set(dusk == null ? 0 : dusk[0], dusk == null ? 0 : dusk[1], dusk == null ? 0 : dusk[2], glow);

        shader.setSampler("SceneDepth", main.getDepthTextureId());
        // alvo so com a cor: ler a profundidade do mesmo alvo em que se desenha nao e' permitido
        if (fbo < 0) fbo = GlStateManager.glGenFramebuffers();
        GlStateManager._glBindFramebuffer(GL30.GL_FRAMEBUFFER, fbo);
        GlStateManager._glFramebufferTexture2D(GL30.GL_FRAMEBUFFER, GL30.GL_COLOR_ATTACHMENT0, GL11.GL_TEXTURE_2D, main.getColorTextureId(), 0);
        GlStateManager._viewport(0, 0, main.width, main.height);
        RenderSystem.enableBlend();
        RenderSystem.blendFuncSeparate(GlStateManager.SourceFactor.ONE, GlStateManager.DestFactor.ONE_MINUS_SRC_ALPHA,
                GlStateManager.SourceFactor.ZERO, GlStateManager.DestFactor.ONE);
        RenderSystem.disableDepthTest();
        // o Iris termina com a escrita da profundidade desligada, e so por isso o jogo, ao limpar a profundidade para
        // desenhar a mao, nao apaga a do mundo (que o ceu do Natural+ le logo depois): devolver como estava
        boolean mask = GL11.glGetBoolean(GL11.GL_DEPTH_WRITEMASK);
        RenderSystem.depthMask(false);
        RenderSystem.setShader(() -> shader);
        BufferBuilder bb = Tesselator.getInstance().begin(VertexFormat.Mode.QUADS, DefaultVertexFormat.POSITION);
        bb.addVertex(-1f, -1f, 0f);
        bb.addVertex(1f, -1f, 0f);
        bb.addVertex(1f, 1f, 0f);
        bb.addVertex(-1f, 1f, 0f);
        BufferUploader.drawWithShader(bb.buildOrThrow());
        RenderSystem.depthMask(mask);
        RenderSystem.enableDepthTest();
        RenderSystem.defaultBlendFunc();
        RenderSystem.disableBlend();
        main.bindWrite(true);
    }
}
