package com.bino.binosnatural.client;

import com.bino.binosnatural.BinosNatural;
import com.bino.binosnatural.NaturalConfig;
import com.mojang.blaze3d.platform.GlStateManager;
import com.mojang.blaze3d.systems.RenderSystem;
import com.mojang.blaze3d.vertex.BufferBuilder;
import com.mojang.blaze3d.vertex.BufferUploader;
import com.mojang.blaze3d.vertex.DefaultVertexFormat;
import com.mojang.blaze3d.vertex.MeshData;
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
import org.joml.Vector3f;
import org.lwjgl.opengl.GL11;
import org.lwjgl.opengl.GL12;
import org.lwjgl.opengl.GL30;

import java.io.IOException;
import java.util.ArrayList;
import java.util.Collections;
import java.util.Comparator;
import java.util.List;
import java.util.Random;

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

    // nuvens soltas do alto: espalhadas num teto a altura 1 que da a volta a cada AREA, andando com o vento
    private static final float AREA = 8.4f, REACH = AREA / 2;
    private static final int GRID = 9;

    /** cell = qual das 16 nuvens da textura; near = 0 longe (pequena, apagada, lenta) a 1 perto; tilt = inclinacao; squash = altura */
    private record Puff(int cell, float x, float z, float near, float tilt, float squash) {
        boolean wispy() { return cell >= 10; }

        float size() { return wispy() ? 1.5f + 0.9f * near : 0.75f + 1.35f * near * near; }

        float opacity() { return (wispy() ? 0.75f : 1f) * (0.35f + 0.65f * near); }
    }

    private static final List<Puff> PUFFS = new ArrayList<>();
    static {
        Random r = new Random(26);
        List<Integer> bag = new ArrayList<>();
        for (int i = 0; i < GRID * GRID; i++) {
            if (r.nextFloat() > 0.78f) continue;
            if (bag.isEmpty()) {   // so repete um formato depois de usar todos
                for (int c = 0; c < 16; c++) bag.add(c);
                Collections.shuffle(bag, r);
            }
            float cell = AREA / GRID;
            PUFFS.add(new Puff(bag.removeLast(), (i % GRID + 0.15f + 0.7f * r.nextFloat()) * cell, (i / GRID + 0.15f + 0.7f * r.nextFloat()) * cell,
                    r.nextFloat(), (r.nextFloat() - 0.5f) * 0.7f, 0.8f + 0.4f * r.nextFloat()));
        }
        PUFFS.sort(Comparator.comparing((Puff p) -> !p.wispy()).thenComparing(Puff::near));   // fiapos atras, depois da mais longe para a mais perto
    }

    private static ShaderInstance shader, cloudShader;
    private static final Matrix4f invProj = new Matrix4f(), invView = new Matrix4f(), viewProj = new Matrix4f();
    private static float pt;
    private static boolean pending;   // com shaderpack: desenhar no fim do quadro

    @SubscribeEvent
    public static void registerShaders(RegisterShadersEvent e) throws IOException {
        e.registerShader(new ShaderInstance(e.getResourceProvider(),
                ResourceLocation.fromNamespaceAndPath(BinosNatural.MOD_ID, "natural_sky"), DefaultVertexFormat.POSITION), s -> shader = s);
        e.registerShader(new ShaderInstance(e.getResourceProvider(),
                ResourceLocation.fromNamespaceAndPath(BinosNatural.MOD_ID, "natural_sky_cloud"), DefaultVertexFormat.POSITION_TEX_COLOR), s -> cloudShader = s);
    }

    private static boolean on(ClientLevel level) {
        return shader != null && cloudShader != null && NaturalConfig.sky() && level.dimension() == Level.OVERWORLD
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
        viewProj.set(e.getProjectionMatrix()).mul(e.getModelViewMatrix());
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
        int cloudsId = mipmapped(CLOUDS);
        for (ShaderInstance s : new ShaderInstance[]{shader, cloudShader}) {
            s.safeGetUniform("SunDir").set(-Mth.sin(sunA), Mth.cos(sunA), 0f);
            color(s, "Haze", look.haze);
            color(s, "CloudDark", look.cloudDark);
            color(s, "CloudMid", look.cloudMid);
            color(s, "CloudLight", look.cloudLight);
            s.safeGetUniform("Fade").set(fade);
            s.safeGetUniform("UseDepth").set(depth >= 0 ? 1f : 0f);
            s.setSampler("SceneDepth", depth >= 0 ? depth : cloudsId);
        }
        shader.safeGetUniform("InvProj").set(invProj);
        shader.safeGetUniform("InvView").set(invView);
        color(shader, "Zenith", look.zenith);
        color(shader, "Middle", look.middle);
        color(shader, "Low", look.low);
        shader.safeGetUniform("Stars").set(look.stars);
        shader.safeGetUniform("MoonPhase").set(level.getMoonPhase() / 8f);
        shader.safeGetUniform("Time").set((float) wrap(t, 200 * Math.PI));
        shader.safeGetUniform("Turn").set((float) wrap(t * 0.00012, 1));
        shader.setSampler("CumulusTex", id(CUMULUS));
        cloudShader.safeGetUniform("ViewProj").set(viewProj);
        var target = Minecraft.getInstance().getMainRenderTarget();
        cloudShader.safeGetUniform("ScreenSize").set((float) target.width, (float) target.height);
        cloudShader.setSampler("CloudTex", cloudsId);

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
        RenderSystem.disableCull();
        RenderSystem.setShader(() -> cloudShader);
        bb = Tesselator.getInstance().begin(VertexFormat.Mode.QUADS, DefaultVertexFormat.POSITION_TEX_COLOR);
        for (Puff p : PUFFS) puff(bb, p, t);
        MeshData puffs = bb.build();
        if (puffs != null) BufferUploader.drawWithShader(puffs);
        RenderSystem.enableCull();
        RenderSystem.depthMask(true);
        RenderSystem.enableDepthTest();
        RenderSystem.defaultBlendFunc();
        RenderSystem.disableBlend();
    }

    /** uma nuvem do alto: de pe e virada para a camera (deitada no teto, ela ficaria achatada e esticada) */
    private static void puff(BufferBuilder bb, Puff p, double t) {
        double way = t * (0.5 + 0.5 * p.near);   // as de longe andam mais devagar
        float x = (float) wrap(p.x + way * 0.0028, AREA) - REACH, z = (float) wrap(p.z + way * 0.0015, AREA) - REACH;
        float dist = Mth.sqrt(x * x + z * z);
        float alpha = Mth.clamp((REACH - dist) / (REACH * 0.45f), 0f, 1f) * p.opacity();
        if (alpha <= 0) return;
        Vector3f dir = new Vector3f(x, 1, z).normalize();
        // "para cima" quase o zenite: exatamente nele, a nuvem giraria ao passar por cima da cabeca
        Vector3f up = new Vector3f(0.30f, 1, 0.15f);
        up.sub(new Vector3f(dir).mul(up.dot(dir))).normalize().rotateAxis(p.tilt, dir.x, dir.y, dir.z);
        Vector3f right = new Vector3f(dir).cross(up);
        float half = p.size() / 2 / (0.8f + 0.6f * Mth.sqrt(1 + dist * dist));
        right.mul(half);
        up.mul(half * 0.5f * p.squash * (0.6f + 0.4f * dir.y));
        float u = (p.cell % 4) / 4f, v = (p.cell / 4) / 4f;
        corner(bb, dir, right, up, -1, -1, u, v + 0.25f, alpha);
        corner(bb, dir, right, up, 1, -1, u + 0.25f, v + 0.25f, alpha);
        corner(bb, dir, right, up, 1, 1, u + 0.25f, v, alpha);
        corner(bb, dir, right, up, -1, 1, u, v, alpha);
    }

    private static void corner(BufferBuilder bb, Vector3f dir, Vector3f right, Vector3f up, int a, int b, float u, float v, float alpha) {
        bb.addVertex(dir.x + right.x * a + up.x * b, dir.y + right.y * a + up.y * b, dir.z + right.z * a + up.z * b).setUv(u, v).setColor(1f, 1f, 1f, alpha);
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
