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

// Ceu de anime do mundo normal (26/12): nuvens pintadas que andam, sol e lua redondos, estrelas, e cores que mudam aos
// poucos o dia inteiro (tabela LOOKS, tirada das referencias do Bino).
//  - Sem shaderpack: desenha logo depois do ceu do jogo, antes do terreno (e do terreno distante do Vanilla+).
//  - Com shaderpack: desenha no fim do quadro, so onde a profundidade do Iris diz que nao ha nada (como o mar).
//  - Some aos poucos na chuva: ai aparece o ceu fechado do jogo.
@EventBusSubscriber(modid = BinosNatural.MOD_ID, value = Dist.CLIENT)
public final class AnimeSky {
    private AnimeSky() {}

    /** esconde as nuvens de bloco do jogo (CloudsOffMixin) */
    public static boolean hideClouds;

    private static final ResourceLocation CUMULUS = ResourceLocation.fromNamespaceAndPath(BinosNatural.MOD_ID, "textures/environment/sky_cumulus.png");
    private static final ResourceLocation CLOUDS = ResourceLocation.fromNamespaceAndPath(BinosNatural.MOD_ID, "textures/environment/sky_clouds.png");

    /** as cores de um horario. time: 0 = meio-dia, 0,25 = por do sol, 0,5 = meia-noite, 0,75 = nascer do sol */
    private record Look(float time, float stars, Vec3 zenith, Vec3 middle, Vec3 low, Vec3 haze, Vec3 cloudDark, Vec3 cloudMid, Vec3 cloudLight) {
        Look(float time, float stars, int zenith, int middle, int low, int haze, int cloudDark, int cloudMid, int cloudLight) {
            this(time, stars, Vec3.fromRGB24(zenith), Vec3.fromRGB24(middle), Vec3.fromRGB24(low), Vec3.fromRGB24(haze),
                    Vec3.fromRGB24(cloudDark), Vec3.fromRGB24(cloudMid), Vec3.fromRGB24(cloudLight));
        }

        Look mix(Look o, float k) {
            return new Look(Mth.lerp(k, time, o.time), Mth.lerp(k, stars, o.stars), zenith.lerp(o.zenith, k), middle.lerp(o.middle, k), low.lerp(o.low, k),
                    haze.lerp(o.haze, k), cloudDark.lerp(o.cloudDark, k), cloudMid.lerp(o.cloudMid, k), cloudLight.lerp(o.cloudLight, k));
        }
    }

    // em ordem de horario; a primeira e a ultima sao iguais (o dia da a volta)
    //                                         alto      meio      baixo     horizonte nuvem: sombra, corpo, borda
    private static final Look[] LOOKS = {
            new Look(0.000f, 0.00f, 0x1A52D9, 0x2178E0, 0x61B8ED, 0xA8DBFA, 0x78ABE6, 0xA8CFF2, 0xFFFFFC),   // dia
            new Look(0.170f, 0.00f, 0x1A52D9, 0x2178E0, 0x61B8ED, 0xA8DBFA, 0x78ABE6, 0xA8CFF2, 0xFFFFFC),
            new Look(0.208f, 0.00f, 0x3861C7, 0x7394D6, 0xF7CC9E, 0xFFDB9E, 0x948FC2, 0xD1B3C7, 0xFFEDCC),   // fim de tarde dourado
            new Look(0.237f, 0.00f, 0x9E94C2, 0xDE99AB, 0xFF9980, 0xFFD98A, 0x8C4761, 0xCC616B, 0xFFA885),   // por do sol rosa
            new Look(0.264f, 0.35f, 0x1C194F, 0x6B387A, 0xDB4F70, 0xFC8C59, 0x4D265C, 0x993D69, 0xF7736B),   // anoitecer roxo
            new Look(0.300f, 0.65f, 0x001F78, 0x053D9E, 0x0885F2, 0x3FA6EB, 0x05388C, 0x1A5CC2, 0x8C9EE6),   // hora azul
            new Look(0.370f, 1.00f, 0x030421, 0x041238, 0x0F3D7A, 0x174F85, 0x031736, 0x0A305C, 0x3D8FCC),   // noite
            new Look(0.640f, 1.00f, 0x030421, 0x041238, 0x0F3D7A, 0x174F85, 0x031736, 0x0A305C, 0x3D8FCC),
            new Look(0.700f, 0.65f, 0x001F78, 0x053D9E, 0x0885F2, 0x3FA6EB, 0x05388C, 0x1A5CC2, 0x8C9EE6),   // hora azul
            new Look(0.736f, 0.20f, 0x4D4D94, 0x9E7AAD, 0xF79E99, 0xFFCC9E, 0x6B5285, 0xB87594, 0xFFBDAD),   // amanhecer lilas
            new Look(0.765f, 0.00f, 0x5C80D6, 0x9EADE0, 0xFFCCB3, 0xFFE6B3, 0x9E94C7, 0xDBBDCC, 0xFFF0D6),   // nascer do sol claro
            new Look(0.820f, 0.00f, 0x1A52D9, 0x2178E0, 0x61B8ED, 0xA8DBFA, 0x78ABE6, 0xA8CFF2, 0xFFFFFC),   // dia
            new Look(1.000f, 0.00f, 0x1A52D9, 0x2178E0, 0x61B8ED, 0xA8DBFA, 0x78ABE6, 0xA8CFF2, 0xFFFFFC),
    };

    private static Look look(ClientLevel level, float pt) {
        float t = Mth.positiveModulo(level.getTimeOfDay(pt), 1f);
        int i = 1;
        while (i < LOOKS.length - 1 && t > LOOKS[i].time) i++;
        Look a = LOOKS[i - 1], b = LOOKS[i];
        return a.mix(b, Mth.clamp((t - a.time) / (b.time - a.time), 0f, 1f));
    }

    private static ShaderInstance shader;
    private static final Matrix4f invProj = new Matrix4f(), invView = new Matrix4f();
    private static float pt;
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

    public static Vec3 skyColor(ClientLevel level, float pt, Vec3 game) {
        return on(level) ? game.lerp(look(level, pt).middle, 0.85 * (1 - level.getRainLevel(pt))) : game;
    }

    // a neblina do terreno termina na mesma cor do horizonte (antes da neblina da nevasca, que manda mais)
    @SubscribeEvent(priority = EventPriority.HIGH)
    public static void onFogColor(ViewportEvent.ComputeFogColor e) {
        ClientLevel level = Minecraft.getInstance().level;
        if (level == null || !on(level) || !clear(e.getCamera())) return;
        float p = (float) e.getPartialTick();
        Vec3 c = new Vec3(e.getRed(), e.getGreen(), e.getBlue()).lerp(look(level, p).haze, 1 - level.getRainLevel(p));
        e.setRed((float) c.x);
        e.setGreen((float) c.y);
        e.setBlue((float) c.z);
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
        else draw(level, -1);
    }

    /** fim do desenho do mundo (GameRendererOceanMixin): com shaderpack, o ceu entra por cima da imagem pronta */
    public static void afterLevel() {
        Minecraft mc = Minecraft.getInstance();
        if (!pending || mc.level == null) return;
        pending = false;
        int depth = IrisDepth.main();
        if (depth < 0) return;
        mc.getMainRenderTarget().bindWrite(true);
        draw(mc.level, depth);
    }

    private static void draw(ClientLevel level, int depth) {
        float fade = 1 - level.getRainLevel(pt), sunA = level.getSunAngle(pt);
        if (fade <= 0.004f) return;
        double t = (level.getGameTime() + (double) pt) / 20.0;
        Look look = look(level, pt);
        shader.safeGetUniform("InvProj").set(invProj);
        shader.safeGetUniform("InvView").set(invView);
        shader.safeGetUniform("SunDir").set(-Mth.sin(sunA), Mth.cos(sunA), 0f);
        color("Zenith", look.zenith);
        color("Middle", look.middle);
        color("Low", look.low);
        color("Haze", look.haze);
        color("CloudDark", look.cloudDark);
        color("CloudMid", look.cloudMid);
        color("CloudLight", look.cloudLight);
        shader.safeGetUniform("Stars").set(look.stars);
        shader.safeGetUniform("MoonPhase").set(level.getMoonPhase() / 8f);
        shader.safeGetUniform("Time").set((float) wrap(t, 200 * Math.PI));
        shader.safeGetUniform("Shift").set((float) wrap(t * 0.0011, 1), (float) wrap(t * 0.0006, 1), (float) wrap(t * 0.00012, 1));
        shader.safeGetUniform("Fade").set(fade);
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

    private static void color(String name, Vec3 c) { shader.safeGetUniform(name).set((float) c.x, (float) c.y, (float) c.z); }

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
