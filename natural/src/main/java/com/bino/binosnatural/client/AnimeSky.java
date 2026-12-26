package com.bino.binosnatural.client;

import com.bino.binosnatural.BinosNatural;
import com.bino.binosnatural.NaturalConfig;
import com.mojang.blaze3d.pipeline.TextureTarget;
import com.mojang.blaze3d.platform.GlStateManager;
import com.mojang.blaze3d.platform.NativeImage;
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
import net.minecraft.core.BlockPos;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.util.Mth;
import net.minecraft.world.effect.MobEffects;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.LightLayer;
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
import org.joml.Vector4f;
import org.lwjgl.opengl.GL11;
import org.lwjgl.opengl.GL12;
import org.lwjgl.opengl.GL30;

import java.io.IOException;
import java.io.InputStream;
import java.util.ArrayList;
import java.util.Collections;
import java.util.List;
import java.util.Random;

// Ceu de anime do mundo normal (26/12): nuvens pintadas que andam, sol e lua redondos, estrelas, e cores que mudam aos
// poucos o dia inteiro (tabela LOOKS, tirada das referencias do Bino).
//  - Sem shaderpack: desenha logo depois do ceu do jogo, antes do terreno (e do terreno distante do Vanilla+).
//  - Com shaderpack: desenha no fim do quadro, so onde a profundidade do Iris diz que nao ha nada (como o mar).
//  - A agua reflete este ceu: o mar do Ocean+ pelo natural_ocean, a agua do jogo e a do shaderpack pelo natural_water_sky.
//  - Uma nuvem da frente pode tampar o sol: a luz cai um pouco e raios vazam por entre as nuvens (natural_sun_rays).
//  - Cada bioma tinge o ceu, as nuvens e a nevoa e muda a distancia dela (BiomeMood).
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
            new Look(0.370f, 1.00f, 0x030421, 0x041238, 0x0F3D7A, 0x174F85, 0x08244A, 0x1A4F82, 0x4A97CF),   // noite
            new Look(0.640f, 1.00f, 0x030421, 0x041238, 0x0F3D7A, 0x174F85, 0x08244A, 0x1A4F82, 0x4A97CF),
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
        return inBiome(a.mix(b, Mth.clamp((t - a.time) / (b.time - a.time), 0f, 1f)), 0.24f * cover * power(level));
    }

    private static BiomeMood mood = BiomeMood.PLAINS, nextMood = BiomeMood.PLAINS;
    private static long moodTick;

    /** as cores do horario com as do bioma, mais escuras com o sol tampado */
    private static Look inBiome(Look l, float dark) {
        BiomeMood from = BiomeMood.PLAINS;   // a tabela LOOKS e' o ceu da planicie
        // quanto deste horario e' dia, por do sol, noite e nascer do sol (somam 1)
        float dusk = part(l.time, 0.170f, 0.215f) - part(l.time, 0.270f, 0.340f), night = part(l.time, 0.270f, 0.340f) - part(l.time, 0.660f, 0.720f);
        float dawn = part(l.time, 0.660f, 0.720f) - part(l.time, 0.785f, 0.820f), k = 1 - dusk - night - dawn, d = 1 - dark;
        Vec3 tone = mood.dusk().scale(dusk).add(mood.dawn().scale(dawn)).add(mood.night().scale(night));
        float w = mood.own() * (1 - k);
        return new Look(l.time, l.stars, pull(tint(l.zenith, from.sky(), mood.sky(), k, d), tone, w * 0.40f), pull(tint(l.middle, from.sky(), mood.sky(), k, d), tone, w * 0.50f),
                pull(tint(l.low, from.sky().lerp(from.haze(), 0.55), mood.sky().lerp(mood.haze(), 0.55), k, d), tone, w * 0.60f),
                pull(tint(l.haze, from.haze(), mood.haze(), k, d), tone, w * 0.55f), pull(tint(l.cloudDark, from.cloud(), mood.cloud(), k, d), tone, w * 0.45f),
                pull(tint(l.cloudMid, from.cloud(), mood.cloud(), k, d), tone, w * 0.50f), pull(tint(l.cloudLight, from.cloud(), mood.cloud(), k * 0.45f, 1 - dark * 0.7f), tone, w * 0.35f));
    }

    private static float part(float t, float from, float to) { return Mth.clamp((t - from) / (to - from), 0f, 1f); }

    /** puxa c para o tom, guardando a claridade dela (a noite continua escura) */
    private static Vec3 pull(Vec3 c, Vec3 tone, float k) {
        if (k <= 0) return c;
        Vec3 r = c.lerp(tone.scale(bright(c) / Math.max(bright(tone), 0.01)), k);
        return new Vec3(Math.min(r.x, 1), Math.min(r.y, 1), Math.min(r.z, 1));
    }

    /** soma a c a diferenca entre a cor da planicie e a do bioma, na claridade deste horario; light = quanto da luz sobra */
    private static Vec3 tint(Vec3 c, Vec3 plains, Vec3 biome, float k, float light) {
        Vec3 r = c.add(biome.subtract(plains).scale(k * bright(c) / bright(plains)));
        return new Vec3(Mth.clamp(r.x, 0, 1), Mth.clamp(r.y, 0, 1), Mth.clamp(r.z, 0, 1)).scale(light);
    }

    private static double bright(Vec3 c) { return c.x * 0.3 + c.y * 0.59 + c.z * 0.11; }

    /** nuvem solta do alto. Sempre de pe, com a base para o horizonte: gira em volta do jogador na mesma altura, entao nunca
     *  passa por cima da cabeca (ali "para cima" nao existe e ela apareceria deitada ou de ponta-cabeca). Angulos em radianos. */
    private record Puff(int cell, float turn, float up, float half, float opacity, float speed, float seed) {}

    private static final List<Puff> PUFFS = new ArrayList<>();
    static {   // da mais longe (apagada, lenta) para a mais perto; as 16 nuvens da textura: 0-5 grandes, 6-10 medias, 11-15 grupos de pequenas
        Random r = new Random(26);
        // camadas do fundo: muitas e bem transparentes
        ring(r, 16, 30, 44, 24, 38, 0.16f, 0.30f, 0.0010f, 0, 15);
        ring(r, 11, 49, 62, 28, 44, 0.14f, 0.26f, 0.0014f, 0, 15);
        ring(r, 5, 68, 75, 22, 32, 0.12f, 0.22f, 0.0017f, 6, 15);
        // camadas da frente
        ring(r, 13, 24, 34, 20, 31, 0.45f, 0.65f, 0.0022f, 6, 15);
        ring(r, 8, 39, 51, 32, 46, 0.72f, 0.90f, 0.0032f, 0, 10);
        ring(r, 6, 57, 68, 26, 40, 0.86f, 1.00f, 0.0044f, 0, 15);
        ring(r, 4, 71, 76, 22, 30, 0.86f, 0.96f, 0.0050f, 6, 10);   // perto do alto: tampam o sol do meio-dia
    }

    /** uma roda de nuvens em volta do ceu: altura e largura em graus */
    private static void ring(Random r, int count, float low, float high, float narrow, float wide, float faint, float solid, float speed, int firstCell, int lastCell) {
        List<Integer> cells = new ArrayList<>();
        for (int c = firstCell; c <= lastCell; c++) cells.add(c);
        Collections.shuffle(cells, r);
        for (int i = 0; i < count; i++)
            PUFFS.add(new Puff(cells.get(i % cells.size()), (i + 0.6f * (r.nextFloat() - 0.5f)) / count * Mth.TWO_PI,
                    Mth.lerp(r.nextFloat(), low, high) * Mth.DEG_TO_RAD, Mth.lerp(r.nextFloat(), narrow, wide) / 2 * Mth.DEG_TO_RAD,
                    Mth.lerp(r.nextFloat(), faint, solid), speed, r.nextFloat()));
    }

    private static ShaderInstance shader, cloudShader, waterShader, rayShader;
    private static final Matrix4f invProj = new Matrix4f(), invView = new Matrix4f(), viewProj = new Matrix4f();
    private static float pt;
    private static boolean pending;   // com shaderpack: desenhar no fim do quadro
    // ceu refletido na agua: o mesmo ceu desenhado com o mundo de ponta-cabeca, numa imagem com metade do tamanho da tela
    private static final Matrix4f mirrorProj = new Matrix4f();
    private static TextureTarget mirror, solidDepth, waterDepth, cloudMask;
    private static boolean mirrored;
    private static float fogStart, fogEnd, open;

    @SubscribeEvent
    public static void registerShaders(RegisterShadersEvent e) throws IOException {
        e.registerShader(new ShaderInstance(e.getResourceProvider(),
                ResourceLocation.fromNamespaceAndPath(BinosNatural.MOD_ID, "natural_sky"), DefaultVertexFormat.POSITION), s -> shader = s);
        cloudAlpha = null;   // os resource packs podem ter mudado: le de novo
        e.registerShader(new ShaderInstance(e.getResourceProvider(),
                ResourceLocation.fromNamespaceAndPath(BinosNatural.MOD_ID, "natural_sky_cloud"), DefaultVertexFormat.POSITION_TEX_COLOR), s -> cloudShader = s);
        e.registerShader(new ShaderInstance(e.getResourceProvider(),
                ResourceLocation.fromNamespaceAndPath(BinosNatural.MOD_ID, "natural_water_sky"), DefaultVertexFormat.POSITION), s -> waterShader = s);
        e.registerShader(new ShaderInstance(e.getResourceProvider(),
                ResourceLocation.fromNamespaceAndPath(BinosNatural.MOD_ID, "natural_sun_rays"), DefaultVertexFormat.POSITION), s -> rayShader = s);
    }

    private static boolean on(ClientLevel level) {
        return shader != null && cloudShader != null && waterShader != null && rayShader != null && NaturalConfig.sky() && level.dimension() == Level.OVERWORLD
                && (NaturalConfig.skyWithShaders() || !IrisDepth.irisShaders());
    }

    /** onde a nevoa do bioma termina, em blocos; 0 = este ceu esta desligado. O Distant+ le por reflexao: nao mudar o nome */
    public static float hazeEnd() {
        ClientLevel level = Minecraft.getInstance().level;
        return level != null && on(level) ? mood.end() : 0;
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

    // distancia da nevoa conforme o bioma (a da nevasca, depois, so encurta). Com shaderpack, natural_sky usa estas distancias.
    @SubscribeEvent(priority = EventPriority.HIGH)
    public static void onFog(ViewportEvent.RenderFog e) {
        ClientLevel level = Minecraft.getInstance().level;
        if (level == null || e.getMode() != FogRenderer.FogMode.FOG_TERRAIN || e.getType() != FogType.NONE || !on(level) || !clear(e.getCamera())) return;
        float end = Math.min(mood.end(), Minecraft.getInstance().options.getEffectiveRenderDistance() * 16 * 0.97f);
        e.setNearPlaneDistance(Mth.lerp(open, e.getNearPlaneDistance(), Math.min(mood.start(), end * 0.6f)));   // open: numa caverna fica a do jogo
        e.setFarPlaneDistance(Mth.lerp(open, e.getFarPlaneDistance(), end));
        e.setCanceled(true);   // a NeoForge so aplica a neblina mudada com o evento cancelado
    }

    @SubscribeEvent(priority = EventPriority.HIGH)
    public static void onStage(RenderLevelStageEvent e) {
        ClientLevel level = Minecraft.getInstance().level;
        if (mirrored || pending) {
            if (e.getStage() == RenderLevelStageEvent.Stage.AFTER_BLOCK_ENTITIES && !pending) solidDepth = copyDepth(solidDepth);
            if (e.getStage() == RenderLevelStageEvent.Stage.AFTER_TRANSLUCENT_BLOCKS) {
                fogStart = RenderSystem.getShaderFogStart();
                fogEnd = Math.max(RenderSystem.getShaderFogEnd(), fogStart + 1);
                if (!pending && solidDepth != null) {
                    waterDepth = copyDepth(waterDepth);
                    drawWater(level, waterDepth.getDepthTextureId(), solidDepth.getDepthTextureId());
                    rayDepth = waterDepth.getDepthTextureId();
                }
            }
            if (e.getStage() == RenderLevelStageEvent.Stage.AFTER_WEATHER && !pending) drawRays();
        }
        if (e.getStage() != RenderLevelStageEvent.Stage.AFTER_SKY) return;
        pending = mirrored = false;
        rayDepth = -1;
        boolean on = level != null && on(level), iris = IrisDepth.irisShaders();
        hideClouds = on && !iris;
        if (!on) cover = 0;
        if (!on || !clear(e.getCamera())) return;
        pt = e.getPartialTick().getGameTimeDeltaPartialTick(false);
        // shortcut: vale a luz do ceu onde a camera esta (numa caverna, nada reflete); medir na propria agua se isso incomodar
        float ticks = Minecraft.getInstance().getTimer().getRealtimeDeltaTicks();
        float sky = Mth.clamp((level.getBrightness(LightLayer.SKY, BlockPos.containing(e.getCamera().getPosition())) - 1) / 5f, 0f, 1f);
        open += (sky - open) * Math.min(1f, ticks * 0.08f);   // aos poucos: a luz muda de bloco em bloco
        if (Math.abs(level.getGameTime() - moodTick) >= 10) {
            moodTick = level.getGameTime();
            nextMood = BiomeMood.around(level, e.getCamera().getPosition());
        }
        if (mood != nextMood) mood = mood.mix(nextMood, Math.min(1f, ticks * 0.025f));   // uns 4 segundos
        double now = (level.getGameTime() + (double) pt) / 20.0;
        float sunA = level.getSunAngle(pt), dry = 1 - level.getRainLevel(pt), soon = Math.min(1f, ticks * 0.06f);
        cover += (sunCovered(sunA, now) * dry - cover) * soon;
        invProj.set(e.getProjectionMatrix()).invert();
        invView.set(e.getModelViewMatrix()).invert();
        viewProj.set(e.getProjectionMatrix()).mul(e.getModelViewMatrix());
        if (iris) pending = true;
        else {
            draw(level, -1);
            drawMirror(level);
        }
    }

    /** fim do desenho do mundo (GameRendererSkyMixin): com shaderpack, o ceu entra por cima da imagem pronta */
    public static void afterLevel() {
        Minecraft mc = Minecraft.getInstance();
        if (!pending || mc.level == null) return;
        pending = false;
        int depth = IrisDepth.main();
        if (depth < 0) return;
        mc.getMainRenderTarget().bindWrite(true);
        draw(mc.level, depth);
        drawMirror(mc.level);
        int solid = IrisDepth.noTranslucents();
        if (solid >= 0) drawWater(mc.level, depth, solid);
        rayDepth = depth;
    }

    /** raios de sol ou de luar por entre as nuvens do alto: depois de tudo, inclusive do mar */
    public static void drawRays() {
        ClientLevel level = Minecraft.getInstance().level;
        int depth = rayDepth;
        rayDepth = -1;
        if (depth < 0 || level == null) return;
        float sunA = level.getSunAngle(pt), sunX = -Mth.sin(sunA), sunY = Mth.cos(sunA);
        float side = sunY >= 0 ? 1 : -1;   // de noite, a lua: o lado oposto
        Vector4f sun = viewProj.transform(new Vector4f(side * sunX * 100, side * sunY * 100, 0, 1));
        // de costas para a luz nao ha raios; perto dos 90 graus eles somem aos poucos
        float facing = -side * (invView.m20() * sunX + invView.m21() * sunY);
        float strength = Mth.clamp((cover - 0.10f) / 0.50f, 0f, 1f) * Mth.clamp((facing - 0.15f) / 0.35f, 0f, 1f) * Mth.clamp(side * sunY / 0.1f, 0f, 1f) * (1 - level.getRainLevel(pt))
                * (side > 0 ? 1 : 0.55f * power(level));
        if (strength < 0.01f || sun.w <= 0) return;
        var main = Minecraft.getInstance().getMainRenderTarget();
        cloudMask = small(cloudMask, main.width / 4, main.height / 4);
        cloudMask.bindWrite(true);
        RenderSystem.enableBlend();
        RenderSystem.disableDepthTest();
        RenderSystem.depthMask(false);
        RenderSystem.blendFunc(GlStateManager.SourceFactor.ONE, GlStateManager.DestFactor.ONE_MINUS_SRC_ALPHA);
        for (ShaderInstance s : new ShaderInstance[]{cloudShader, rayShader}) {
            s.safeGetUniform("SunDir").set(sunX, sunY, 0f);
            s.safeGetUniform("UseDepth").set(0f);
        }
        cloudShader.safeGetUniform("ViewProj").set(viewProj);
        cloudShader.setSampler("CloudTex", mipmapped(CLOUDS));
        cloudShader.setSampler("SceneDepth", depth);
        drawPuffs((level.getGameTime() + (double) pt) / 20.0);
        main.bindWrite(true);
        rayShader.safeGetUniform("SunPos").set(sun.x / sun.w * 0.5f + 0.5f, sun.y / sun.w * 0.5f + 0.5f);
        rayShader.safeGetUniform("Aspect").set((float) main.width / main.height);
        rayShader.safeGetUniform("Strength").set(strength);
        rayShader.setSampler("Clouds", cloudMask.getColorTextureId());
        rayShader.setSampler("SceneDepth", depth);
        RenderSystem.blendFunc(GlStateManager.SourceFactor.ONE, GlStateManager.DestFactor.ONE_MINUS_SRC_COLOR);   // clareia sem estourar
        fullScreen(rayShader);
        RenderSystem.depthMask(true);
        RenderSystem.enableDepthTest();
        RenderSystem.defaultBlendFunc();
        RenderSystem.disableBlend();
    }

    /** imagem auxiliar, limpa e transparente */
    private static TextureTarget small(TextureTarget to, int w, int h) {
        w = Math.max(1, w);
        h = Math.max(1, h);
        if (to == null) {
            to = new TextureTarget(w, h, false, Minecraft.ON_OSX);
            to.setClearColor(0, 0, 0, 0);
        } else if (to.width != w || to.height != h) to.resize(w, h, Minecraft.ON_OSX);
        to.setFilterMode(GL11.GL_LINEAR);
        to.clear(Minecraft.ON_OSX);
        return to;
    }

    private static void drawMirror(ClientLevel level) {
        if (level.getRainLevel(pt) > 0.996f) return;
        var main = Minecraft.getInstance().getMainRenderTarget();
        mirror = small(mirror, main.width / 2, main.height / 2);
        mirror.bindWrite(true);
        invView.scaleLocal(1, -1, 1);
        viewProj.scale(1, -1, 1);
        mirrorProj.set(viewProj);
        draw(level, -1);
        invView.scaleLocal(1, -1, 1);
        viewProj.scale(1, -1, 1);
        main.bindWrite(true);
        mirrored = true;
    }

    /** o mar do Ocean+ (SkyLink) le o ceu refletido daqui, por reflexao: nao mudar o nome nem os parametros */
    public static void mirrorUniforms(ShaderInstance s) {
        s.safeGetUniform("MirrorOn").set(mirrored ? 1f : 0f);
        s.safeGetUniform("MirrorProj").set(mirrorProj);
        s.setSampler("SkyMirror", mirrored ? mirror.getColorTextureId() : id(CLOUDS));
    }

    private static TextureTarget copyDepth(TextureTarget to) {
        var main = Minecraft.getInstance().getMainRenderTarget();
        if (to == null) to = new TextureTarget(main.width, main.height, true, Minecraft.ON_OSX);
        else if (to.width != main.width || to.height != main.height) to.resize(main.width, main.height, Minecraft.ON_OSX);
        to.copyDepthFrom(main);
        main.bindWrite(false);
        return to;
    }

    /** rios, lagos e pocas (a agua do jogo ou do shaderpack): o ceu refletido entra por cima, so onde ha agua */
    private static void drawWater(ClientLevel level, int depth, int solid) {
        Vec3 cam = Minecraft.getInstance().gameRenderer.getMainCamera().getPosition();
        if (!mirrored || open < 0.01f) return;
        waterShader.safeGetUniform("InvProj").set(invProj);
        waterShader.safeGetUniform("InvView").set(invView);
        waterShader.safeGetUniform("Cam").set((float) wrap(cam.x, 64), (float) wrap(cam.y, 1), (float) wrap(cam.z, 64));
        waterShader.safeGetUniform("Time").set((float) wrap((level.getGameTime() + (double) pt) / 20.0, 200 * Math.PI));
        waterShader.safeGetUniform("Open").set(open);
        waterShader.safeGetUniform("FogRange").set(fogStart, fogEnd);
        waterShader.setSampler("SceneDepth", depth);
        waterShader.setSampler("SolidDepth", solid);
        mirrorUniforms(waterShader);
        RenderSystem.enableBlend();
        RenderSystem.blendFunc(GlStateManager.SourceFactor.ONE, GlStateManager.DestFactor.ONE_MINUS_SRC_ALPHA);
        RenderSystem.disableDepthTest();
        RenderSystem.depthMask(false);
        fullScreen(waterShader);
        RenderSystem.depthMask(true);
        RenderSystem.enableDepthTest();
        RenderSystem.defaultBlendFunc();
        RenderSystem.disableBlend();
    }

    private static void fullScreen(ShaderInstance s) {
        RenderSystem.setShader(() -> s);
        BufferBuilder bb = Tesselator.getInstance().begin(VertexFormat.Mode.QUADS, DefaultVertexFormat.POSITION);
        bb.addVertex(-1f, -1f, 0f);
        bb.addVertex(1f, -1f, 0f);
        bb.addVertex(1f, 1f, 0f);
        bb.addVertex(-1f, 1f, 0f);
        BufferUploader.drawWithShader(bb.buildOrThrow());
    }

    // ---- sol ou lua tampados: vale o que estiver acima do horizonte
    private static final int FINE = 64;   // amostras por nuvem na largura (metade na altura)
    private static byte[] cloudAlpha;     // sky_clouds.png reduzida, para saber o que esta na frente do sol
    private static float cover;   // nuvem na frente do disco
    private static int rayDepth = -1;      // profundidade do quadro para os raios; -1 = sem raios

    private static float alphaAt(int cell, float a, float b) {
        if (a < 0 || a >= 1 || b < 0 || b >= 1) return 0;
        int x = (int) ((cell % 4 + a) * FINE), y = (int) ((cell / 4 + 1 - b) * FINE / 2);
        return (cloudAlpha[Math.min(y, FINE * 2 - 1) * FINE * 4 + x] & 255) / 255f;
    }

    private static void loadAlpha() {
        cloudAlpha = new byte[FINE * 4 * FINE * 2];
        try (InputStream in = Minecraft.getInstance().getResourceManager().open(CLOUDS); NativeImage img = NativeImage.read(in)) {
            for (int y = 0; y < FINE * 2; y++)
                for (int x = 0; x < FINE * 4; x++)
                    cloudAlpha[y * FINE * 4 + x] = (byte) (img.getPixelRGBA((2 * x + 1) * img.getWidth() / (FINE * 8), (2 * y + 1) * img.getHeight() / (FINE * 4)) >>> 24);
        } catch (IOException ex) {
            BinosNatural.LOGGER.warn("Natural+: nao consegui ler as nuvens; o sol nao escurece quando elas passam", ex);
        }
    }

    /** forca da luz: o sol vale 1; a lua, conforme a fase (nova = 0) */
    private static float power(ClientLevel level) {
        return Mth.cos(level.getSunAngle(pt)) >= 0 ? 1 : 0.5f + 0.5f * Mth.cos(level.getMoonPhase() / 8f * Mth.TWO_PI);
    }

    /** quanto do sol (ou da lua, no lado oposto) esta atras das nuvens da frente: media de 9 pontos do disco */
    private static float sunCovered(float sunA, double t) {
        float height = (float) Math.asin(Mth.clamp(Math.abs(Mth.cos(sunA)), 0f, 1f)), east = -Mth.sin(sunA) * Mth.cos(sunA) >= 0 ? 0 : Mth.PI;
        if (cloudAlpha == null) loadAlpha();
        float sum = 0;
        for (int i = 0; i < 9; i++) {
            float up = Math.min(height + (i / 3 - 1) * 0.03f, 1.55f), side = (i % 3 - 1) * 0.03f / Mth.cos(up), open = 1;
            for (Puff p : PUFFS) {
                if (p.opacity < 0.4f) continue;
                double away = wrap(east + side - (p.turn - t * p.speed) + Math.PI, Math.PI * 2) - Math.PI;   // o contrario de corner()
                float a = (float) (away * 0.5 * (Mth.cos(p.up) + Mth.cos(up)) / p.half + 1) / 2, b = ((up - p.up) / (p.half * 0.5f) + 1) / 2;
                open *= 1 - alphaAt(p.cell, a, b);
            }
            sum += 1 - open;
        }
        return sum / 9;
    }

    /** sem shaderpack: a luz do dia cai um pouco com o sol tampado (SkyColorMixin). Com shaderpack, o natural_sky escurece a imagem. */
    public static float dimDay(ClientLevel level, float light) {
        return cover > 0 && on(level) && !IrisDepth.irisShaders() ? light * (1 - 0.42f * cover * power(level)) : light;
    }

    private static void draw(ClientLevel level, int depth) {
        float fade = 1 - level.getRainLevel(pt), sunA = level.getSunAngle(pt);
        if (fade <= 0.004f) return;
        double t = (level.getGameTime() + (double) pt) / 20.0;
        Look look = look(level, pt);
        int cloudsId = mipmapped(CLOUDS);
        for (ShaderInstance s : new ShaderInstance[]{shader, cloudShader}) {
            s.safeGetUniform("SunDir").set(-Mth.sin(sunA), Mth.cos(sunA), 0f);
            color(s, "Haze", look.haze);
            color(s, "CloudDark", look.cloudDark);
            color(s, "CloudMid", look.cloudMid);
            color(s, "CloudLight", look.cloudLight);
            s.safeGetUniform("Fade").set(fade);
            s.safeGetUniform("HazeRise").set(mood.rise());
            s.safeGetUniform("CloudTime").set((float) wrap(t, 72000));
            s.safeGetUniform("SunCover").set(cover);
            s.safeGetUniform("MoonFull").set(0.5f + 0.5f * Mth.cos(level.getMoonPhase() / 8f * Mth.TWO_PI));
            s.safeGetUniform("UseDepth").set(depth >= 0 ? 1f : 0f);
            s.setSampler("SceneDepth", depth >= 0 ? depth : cloudsId);
        }
        shader.safeGetUniform("Shade").set(depth >= 0 ? 0.42f * cover * open * power(level) : 0f);   // open: nada de escurecer dentro de casa ou caverna
        shader.safeGetUniform("FogRange").set(fogStart, fogEnd);
        shader.safeGetUniform("FogOn").set(depth >= 0 ? open : 0f);
        shader.safeGetUniform("InvProj").set(invProj);
        shader.safeGetUniform("InvView").set(invView);
        color(shader, "Zenith", look.zenith);
        color(shader, "Middle", look.middle);
        color(shader, "Low", look.low);
        shader.safeGetUniform("Stars").set(look.stars);
        shader.safeGetUniform("MoonPhase").set(level.getMoonPhase() / 8f);
        shader.safeGetUniform("Time").set((float) wrap(t, 200 * Math.PI));
        shader.safeGetUniform("Turn").set((float) wrap(t * 0.00020, 1));
        shader.setSampler("CumulusTex", id(CUMULUS));
        cloudShader.safeGetUniform("ViewProj").set(viewProj);
        var target = Minecraft.getInstance().getMainRenderTarget();
        cloudShader.safeGetUniform("ScreenSize").set((float) target.width, (float) target.height);
        cloudShader.setSampler("CloudTex", cloudsId);

        RenderSystem.enableBlend();
        RenderSystem.blendFunc(GlStateManager.SourceFactor.ONE, GlStateManager.DestFactor.ONE_MINUS_SRC_ALPHA);
        RenderSystem.disableDepthTest();
        RenderSystem.depthMask(false);
        fullScreen(shader);
        drawPuffs(t);
        RenderSystem.depthMask(true);
        RenderSystem.enableDepthTest();
        RenderSystem.defaultBlendFunc();
        RenderSystem.disableBlend();
    }

    private static void drawPuffs(double t) {
        RenderSystem.disableCull();
        RenderSystem.setShader(() -> cloudShader);
        BufferBuilder bb = Tesselator.getInstance().begin(VertexFormat.Mode.QUADS, DefaultVertexFormat.POSITION_TEX_COLOR);
        for (Puff p : PUFFS) puff(bb, p, t);
        BufferUploader.drawWithShader(bb.buildOrThrow());
        RenderSystem.enableCull();
    }

    private static final int ACROSS = 12, UPWARD = 4;   // pedacos de cada nuvem

    /** a nuvem acompanha a curva do ceu: olhando para cima, as bases formam circulos (num retangulo, formavam um quadrado) */
    private static void puff(BufferBuilder bb, Puff p, double t) {
        double turn = p.turn - t * p.speed;   // mesmo sentido das nuvens do horizonte
        for (int i = 0; i < ACROSS; i++)
            for (int j = 0; j < UPWARD; j++) {
                corner(bb, p, turn, i, j);
                corner(bb, p, turn, i + 1, j);
                corner(bb, p, turn, i + 1, j + 1);
                corner(bb, p, turn, i, j + 1);
            }
    }

    private static void corner(BufferBuilder bb, Puff p, double turn, int i, int j) {
        float a = (float) i / ACROSS, b = (float) j / UPWARD;
        float up = Math.min(p.up + (b * 2 - 1) * p.half * 0.5f, 1.55f);
        // perto do alto o circulo encolhe: metade disso e' compensada, senao o topo da nuvem viraria uma ponta
        double way = turn + (a * 2 - 1) * p.half / (0.5f * (Mth.cos(p.up) + Mth.cos(up)));
        bb.addVertex((float) (Math.cos(way) * Mth.cos(up)), Mth.sin(up), (float) (Math.sin(way) * Mth.cos(up)))
                .setUv((p.cell % 4 + a) / 4f, (p.cell / 4 + 1 - b) / 4f).setColor(p.seed, 1f, 1f, p.opacity);
    }

    private static void color(ShaderInstance shader, String name, Vec3 c) { shader.safeGetUniform(name).set((float) c.x, (float) c.y, (float) c.z); }

    private static double wrap(double v, double period) { return v - Math.floor(v / period) * period; }

    private static int id(ResourceLocation loc) { return Minecraft.getInstance().getTextureManager().getTexture(loc).getId(); }

    /** nuvens de cima com mipmaps, senao cintilam quando pequenas. O jogo desfaz isso quando recarrega os resource packs. */
    private static int mipmapped(ResourceLocation loc) {
        int id = id(loc);
        RenderSystem.bindTexture(id);
        if (GL11.glGetTexParameteri(GL11.GL_TEXTURE_2D, GL12.GL_TEXTURE_MAX_LEVEL) != 4) {
            GL11.glTexParameteri(GL11.GL_TEXTURE_2D, GL12.GL_TEXTURE_MAX_LEVEL, 4);
            GL11.glTexParameteri(GL11.GL_TEXTURE_2D, GL12.GL_TEXTURE_MAX_LOD, 4);
            GL30.glGenerateMipmap(GL11.GL_TEXTURE_2D);
            GL11.glTexParameteri(GL11.GL_TEXTURE_2D, GL11.GL_TEXTURE_MIN_FILTER, GL11.GL_LINEAR_MIPMAP_LINEAR);
        }
        return id;
    }
}
