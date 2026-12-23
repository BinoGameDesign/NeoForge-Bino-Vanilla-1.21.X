package com.bino.binoschristmas.client.scene;

import com.bino.binoschristmas.BinosChristmas;
import com.bino.binoschristmas.missions.Missions;
import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.blaze3d.vertex.VertexConsumer;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.Font;
import net.minecraft.client.gui.screens.inventory.BookViewScreen;
import net.minecraft.client.player.LocalPlayer;
import net.minecraft.client.renderer.LevelRenderer;
import net.minecraft.client.renderer.LightTexture;
import net.minecraft.client.renderer.MultiBufferSource;
import net.minecraft.client.renderer.RenderType;
import net.minecraft.client.renderer.texture.OverlayTexture;
import net.minecraft.client.resources.sounds.SimpleSoundInstance;
import net.minecraft.core.BlockPos;
import net.minecraft.core.component.DataComponents;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.sounds.SoundEvent;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.util.FormattedCharSequence;
import net.minecraft.util.Mth;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.phys.Vec3;
import net.neoforged.api.distmarker.Dist;
import net.neoforged.bus.api.EventPriority;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.fml.common.EventBusSubscriber;
import net.neoforged.neoforge.client.event.ClientPlayerNetworkEvent;
import net.neoforged.neoforge.client.event.RenderGuiEvent;
import net.neoforged.neoforge.client.event.RenderHandEvent;
import net.neoforged.neoforge.client.event.RenderLevelStageEvent;
import net.neoforged.neoforge.client.event.RenderPlayerEvent;
import net.neoforged.neoforge.client.event.ScreenEvent;
import net.neoforged.neoforge.client.event.ViewportEvent;
import org.jetbrains.annotations.Nullable;
import org.joml.Matrix3f;
import org.joml.Quaternionf;
import org.joml.Vector3f;

import java.util.List;

// (23/12, pedido do Bino) Ler a Carta do Papai Noel em primeira pessoa: as maos erguem o pergaminho enrolado, a direita
// puxa a fita, o papel desenrola e a camera chega perto. Troca a janela de livro so para a carta; os outros livros nao mudam.
// Arte: textures/entity/santa_letter.png (regioes em tools/christmas/gen_letter.py).
@EventBusSubscriber(modid = BinosChristmas.MOD_ID, value = Dist.CLIENT)
public final class LetterScene {
    private LetterScene() {}

    // linha do tempo da abertura (segundos)
    static final double RAISED = 0.55, GRAB = 0.75, PULLED = 1.15, UNROLL = 1.45, OPEN = 2.4;
    static final double CLOSE = 0.75;
    // tudo fica nesta escala em volta dos olhos: na tela da na mesma, e a carta nao entra na parede a frente do jogador
    static final float K = 0.5f;
    static final float PX = 0.0025f, W = 128, H = 160, CURL = 12;   // px da textura -> bloco; o que sobra enrolado embaixo
    static final float CORE = 2.5f, THICK = 2.4f;                   // raio do miolo do rolo e folga entre as voltas (px)
    static final int SIDES = 8;                                     // faces do rolo e da fita (menos = mais quadrado)
    static final float FACE = Mth.TWO_PI / SIDES;
    static final float TEXT_LEFT = 15, TEXT_TOP = 21, TEXT_W = 98, TEXT_H = 109, TEXT_SCALE = 0.75f;
    static final float PITCH = 35;
    static final ResourceLocation TEX = BinosChristmas.id("textures/entity/santa_letter.png");

    @Nullable private static Component page;
    private static double t, last, closing = -1;   // closing: segundos desde que mandou fechar
    private static boolean fast;
    static double weight;
    private static Vec3 eye = Vec3.ZERO;
    private static float yaw;

    public static boolean active() { return page != null; }
    static boolean opened() { return t >= OPEN; }
    static void hurry() { fast = true; }
    static void end() { if (page != null && closing < 0) { closing = 0; if (t > UNROLL) sound(SoundEvents.BOOK_PAGE_TURN, 0.8f); } }

    // ---------------------------------------------------------------- entrada
    @SubscribeEvent
    public static void onScreen(ScreenEvent.Opening e) {
        LocalPlayer p = Minecraft.getInstance().player;
        if (p == null || e.getNewScreen() == null || e.getNewScreen().getClass() != BookViewScreen.class) return;   // atril e outra classe
        ItemStack s = p.getMainHandItem().is(Items.WRITTEN_BOOK) ? p.getMainHandItem() : p.getOffhandItem();
        var model = s.get(DataComponents.CUSTOM_MODEL_DATA);
        var book = s.get(DataComponents.WRITTEN_BOOK_CONTENT);
        if (model == null || model.value() != Missions.LETTER_MODEL || book == null || book.pages().isEmpty()) return;
        page = book.getPages(false).getFirst();   // a carta tem sempre uma pagina (Missions.letter)
        t = 0; closing = -1; fast = false; last = SceneKit.clock();
        e.setNewScreen(new LetterScreen(s.getHoverName(), page));
    }

    @SubscribeEvent
    public static void onLogout(ClientPlayerNetworkEvent.LoggingOut e) { page = null; weight = 0; }

    // ---------------------------------------------------------------- tempo
    static double raise() { return SceneKit.inOutCubic(t / RAISED) * (1 - SceneKit.inOutCubic(SceneKit.window(closing, 0.25, 0.65))); }
    static float open() { return (float) ((H - CURL) * SceneKit.inOutCubic(SceneKit.window(t, UNROLL, OPEN)) * (1 - SceneKit.inOutCubic(closing / 0.4))); }

    private static void step() {
        double now = SceneKit.clock(), dt = Math.min(0.1, now - last), before = t;
        last = now;
        if (closing >= 0) { closing += dt; if (closing >= CLOSE) { page = null; weight = 0; } return; }
        t += fast && t < OPEN ? dt * 4 : dt;
        if (before < GRAB && t >= GRAB) sound(SoundEvents.ARMOR_EQUIP_LEATHER.value(), 1.5f);
        if (before < UNROLL && t >= UNROLL) sound(SoundEvents.BOOK_PAGE_TURN, 1f);
    }

    private static void sound(SoundEvent s, float pitch) { Minecraft.getInstance().getSoundManager().play(SimpleSoundInstance.forUI(s, pitch, 0.9f)); }

    // ---------------------------------------------------------------- camera
    static Vec3 at(double side, double up, double front) {
        Vec3 f = SceneKit.forward(yaw);
        return SceneKit.rightOf(f).scale(side).add(f.scale(front)).add(0, up, 0);
    }
    static Vec3 normal() { double a = Math.toRadians(PITCH); return at(0, Math.sin(a), -Math.cos(a)); }   // do papel para os olhos
    static Vec3 paperUp() { double a = Math.toRadians(PITCH); return at(0, Math.cos(a), Math.sin(a)); }
    // meio do papel em relacao aos olhos: respira de leve e sobe de fora da tela
    static Vec3 center() { return at(0, -0.29 + Math.sin(t * 1.7) * 0.003, 0.41).add(paperUp().scale(-0.5 * (1 - raise()))); }
    static Vec3 top() { return center().add(paperUp().scale(H * PX / 2)); }

    public record Pose(Vec3 pos, float yaw, float pitch) {}

    @Nullable
    public static Pose override(Vec3 live, float liveYaw, float livePitch, float pt) {
        LocalPlayer p = Minecraft.getInstance().player;
        step();
        if (p == null || page == null) { page = null; weight = 0; return null; }
        eye = p.getEyePosition(pt);
        yaw = p.getViewYRot(pt);
        weight = SceneKit.inOutCubic(t / 0.5) * (1 - SceneKit.inOutCubic(SceneKit.window(closing, 0.15, CLOSE)));
        // comeca de lado e por cima do rolo; enquanto o papel desce, desliza para a frente dele
        double m = near();
        Vec3 rest = at(0, -0.29, 0.41);
        Vec3 roll = rest.add(paperUp().scale(H * PX / 2 - 0.02));
        Vec3 cam = at(0.17, 0.13, -0.06).lerp(rest.add(normal().scale(0.5)), m);
        Vec3 look = roll.lerp(rest, m).subtract(cam);
        float ly = (float) Math.toDegrees(Math.atan2(-look.x, look.z)), lp = (float) -Math.toDegrees(Math.atan2(look.y, Math.hypot(look.x, look.z)));
        return new Pose(live.lerp(eye.add(cam.scale(K)), weight), liveYaw + Mth.wrapDegrees(ly - liveYaw) * (float) weight, Mth.lerp((float) weight, livePitch, lp));
    }
    private static double near() { return SceneKit.inOutCubic(SceneKit.window(t, PULLED, OPEN + 0.1)); }

    @SubscribeEvent
    public static void onFov(ViewportEvent.ComputeFov e) {
        if (active() && e.usedConfiguredFov()) e.setFOV(Mth.lerp(weight, e.getFOV(), Mth.lerp(near(), 58, 50)));
    }

    // a mao do jogo, o proprio corpo (Movement, com a carta na mao) e o HUD saem: os bracos sao os da cena
    @SubscribeEvent
    public static void onHand(RenderHandEvent e) { if (active()) e.setCanceled(true); }
    @SubscribeEvent(priority = EventPriority.HIGHEST)   // antes de o Movement/Combat empilharem a pose
    public static void onBody(RenderPlayerEvent.Pre e) { if (weight > 0.3 && e.getEntity() == Minecraft.getInstance().player) e.setCanceled(true); }
    @SubscribeEvent
    public static void onGui(RenderGuiEvent.Pre e) { if (weight > 0.3) e.setCanceled(true); }

    // ---------------------------------------------------------------- desenho
    @SubscribeEvent
    public static void onRender(RenderLevelStageEvent e) {
        if (!active() || e.getStage() != RenderLevelStageEvent.Stage.AFTER_ENTITIES) return;
        var mc = Minecraft.getInstance();
        LocalPlayer p = mc.player;
        if (p == null) return;
        MultiBufferSource.BufferSource buf = mc.renderBuffers().bufferSource();
        int world = LevelRenderer.getLightColor(mc.level, BlockPos.containing(eye));
        int light = LightTexture.pack(Math.max(LightTexture.block(world), 11), LightTexture.sky(world));   // da para ler no escuro
        Vec3 cam = e.getCamera().getPosition().subtract(eye).scale(1 / K);
        PoseStack ps = e.getPoseStack();
        ps.pushPose();
        ps.scale(K, K, K);

        Vec3 r = at(1, 0, 0), u = paperUp(), n = normal(), o = top();
        float open = open(), radius = radius(H - open);
        ps.pushPose();
        ps.translate(o.x - cam.x, o.y - cam.y, o.z - cam.z);
        ps.mulPose(new Matrix3f(vec(r), vec(u), vec(n)).getNormalizedRotation(new Quaternionf()));
        ps.scale(PX, PX, PX);   // daqui para dentro: pixels do papel, x para a direita, y para cima, z para os olhos
        paper(ps, buf.getBuffer(RenderType.entityCutout(TEX)), open, light);
        double pull = SceneKit.inOutCubic(SceneKit.window(t, GRAB, PULLED));
        if (t < PULLED) ribbon(ps, buf.getBuffer(RenderType.entityCutoutNoCull(TEX)), (float) pull * 95, (float) (-60 * pull * pull), radius, light);
        text(ps, buf, mc.font, open, light);
        ps.popPose();

        // maos: a esquerda segura a ponta do rolo e depois a lateral; a direita puxa a fita, volta e desce com o rolo
        double grab = SceneKit.inOutCubic(SceneKit.window(t, RAISED - 0.2, GRAB)), back = SceneKit.inOutCubic(SceneKit.window(t, PULLED, UNROLL));
        Vec3 onRibbon = new Vec3(8 + 95 * pull, -60 * pull * pull - 4, radius * 2), onRoll = new Vec3(W / 2 + 1, -open, radius);
        Vec3 right = onRoll.lerp(onRibbon, grab * (1 - back)), left = new Vec3(-W / 2 - 1, -open * 0.72, radius * (1 - open / H));
        for (boolean side : new boolean[]{true, false}) {
            Vec3 h = side ? right : left;
            Vec3 hand = o.add(r.scale(h.x * PX)).add(u.scale(h.y * PX)).add(n.scale(h.z * PX));
            Vec3 shoulder = at(side ? 0.42 : -0.42, -0.62, 0.02);
            SceneKit.arm(ps, buf, cam, hand, shoulder, side, light, SceneKit.forward(yaw), p);
        }
        ps.popPose();
        buf.endBatch();
    }

    private static Vector3f vec(Vec3 v) { return new Vector3f((float) v.x, (float) v.y, (float) v.z); }

    /** raio de fora de um rolo com esse tanto de papel */
    static float radius(float rolled) { return Mth.sqrt(CORE * CORE + rolled * THICK / Mth.PI); }

    // folha lisa ate "open" e, dali para baixo, uma espiral facetada que enrola para o lado dos olhos (mostra o verso)
    private static void paper(PoseStack ps, VertexConsumer vc, float open, int light) {
        if (open > 0) strip(ps, vc, 0, 0, 0, open, -open, 0, 0, light);
        float s = open, r0 = radius(H - open), y = -open, z = 0;
        for (int i = 0; s < H; i++) {   // cada volta tem SIDES faces planas; a primeira (meia face) continua a folha lisa
            float r = Math.max(CORE, r0 - THICK * i / SIDES), a = (i + 0.5f) * FACE, side = r * Mth.sin(FACE / 2) / Mth.cos(FACE / 2);
            float s2 = Math.min(H, s + (i == 0 ? side : side * 2));
            float y2 = -open - r / Mth.cos(FACE / 2) * Mth.sin(a), z2 = r0 - r / Mth.cos(FACE / 2) * Mth.cos(a);
            strip(ps, vc, s, y, z, s2, y2, z2, i * FACE, light);
            s = s2; y = y2; z = z2;
        }
    }

    // faixa plana do papel entre as alturas s0 e s1 da textura, virada no angulo a: frente e verso
    private static void strip(PoseStack ps, VertexConsumer vc, float s0, float y0, float z0, float s1, float y1, float z1, float a, int light) {
        float x = W / 2, ny = Mth.sin(a), nz = Mth.cos(a);
        v(ps, vc, -x, y0, z0, 0, s0, ny, nz, light); v(ps, vc, -x, y1, z1, 0, s1, ny, nz, light);
        v(ps, vc, x, y1, z1, W, s1, ny, nz, light); v(ps, vc, x, y0, z0, W, s0, ny, nz, light);
        v(ps, vc, x, y0, z0, W * 2, s0, -ny, -nz, light); v(ps, vc, x, y1, z1, W * 2, s1, -ny, -nz, light);
        v(ps, vc, -x, y1, z1, W, s1, -ny, -nz, light); v(ps, vc, -x, y0, z0, W, s0, -ny, -nz, light);
    }

    private static void ribbon(PoseStack ps, VertexConsumer vc, float x, float y, float radius, int light) {
        float r = radius + 0.6f, corner = r / Mth.cos(FACE / 2), dv = 64f / SIDES;
        for (int i = 0; i < SIDES; i++) {
            float a0 = (i - 0.5f) * FACE, a1 = a0 + FACE, ny = Mth.sin(i * FACE), nz = Mth.cos(i * FACE), v0 = 160 + i * dv, v1 = v0 + dv;
            float y0 = y + Mth.sin(a0) * corner, z0 = radius + Mth.cos(a0) * corner, y1 = y + Mth.sin(a1) * corner, z1 = radius + Mth.cos(a1) * corner;
            v(ps, vc, x - 6, y0, z0, 0, v0, ny, nz, light); v(ps, vc, x + 6, y0, z0, 12, v0, ny, nz, light);
            v(ps, vc, x + 6, y1, z1, 12, v1, ny, nz, light); v(ps, vc, x - 6, y1, z1, 0, v1, ny, nz, light);
        }
        float z = radius + r + 0.8f;
        v(ps, vc, x - 14, y + 6, z, 16, 160, 0, 1, light); v(ps, vc, x - 14, y - 14, z, 16, 180, 0, 1, light);
        v(ps, vc, x + 14, y - 14, z, 44, 180, 0, 1, light); v(ps, vc, x + 14, y + 6, z, 44, 160, 0, 1, light);
    }

    private static void v(PoseStack ps, VertexConsumer vc, float x, float y, float z, float u, float v, float ny, float nz, int light) {
        vc.addVertex(ps.last(), x, y, z).setColor(-1).setUv(u / 256, v / 256).setOverlay(OverlayTexture.NO_OVERLAY).setLight(light).setNormal(ps.last(), 0, ny, nz);
    }

    // cada linha aparece quando o rolo passa por ela; texto comprido demais encolhe ate caber
    private static void text(PoseStack ps, MultiBufferSource buf, Font font, float open, int light) {
        float scale = TEXT_SCALE;
        List<FormattedCharSequence> lines = font.split(page, (int) (TEXT_W / scale));
        while (lines.size() * font.lineHeight * scale > TEXT_H && scale > 0.3f) { scale -= 0.05f; lines = font.split(page, (int) (TEXT_W / scale)); }
        ps.pushPose();
        ps.translate(TEXT_LEFT - W / 2, -TEXT_TOP, 0.15f);
        ps.scale(scale, -scale, scale);
        for (int i = 0; i < lines.size(); i++)
            if (TEXT_TOP + (i + 1) * font.lineHeight * scale < open)
                font.drawInBatch(lines.get(i), 0, i * font.lineHeight, 0xFF4A2A1E, false, ps.last().pose(), buf, Font.DisplayMode.POLYGON_OFFSET, 0, light);
        ps.popPose();
    }
}
