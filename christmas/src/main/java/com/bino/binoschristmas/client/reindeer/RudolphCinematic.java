package com.bino.binoschristmas.client.reindeer;

import com.bino.binoschristmas.BinosChristmas;
import com.bino.binoschristmas.ChristmasRegistry;
import com.bino.binoschristmas.reindeer.ReindeerEntity;
import com.google.gson.Gson;
import com.mojang.logging.LogUtils;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.model.geom.ModelPart;
import net.minecraft.client.model.geom.PartPose;
import net.minecraft.client.player.LocalPlayer;
import net.minecraft.core.particles.BlockParticleOption;
import net.minecraft.core.particles.DustParticleOptions;
import net.minecraft.core.particles.ParticleTypes;
import net.minecraft.network.chat.Component;
import net.minecraft.sounds.SoundEvent;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.sounds.SoundSource;
import net.minecraft.util.Mth;
import net.minecraft.util.RandomSource;
import net.minecraft.world.level.ClipContext;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.phys.BlockHitResult;
import net.minecraft.world.phys.HitResult;
import net.minecraft.world.phys.Vec3;
import net.neoforged.api.distmarker.Dist;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.fml.common.EventBusSubscriber;
import net.neoforged.neoforge.client.event.ClientTickEvent;
import net.neoforged.neoforge.client.event.MovementInputUpdateEvent;
import net.neoforged.neoforge.client.event.RenderFrameEvent;
import net.neoforged.neoforge.client.event.RenderGuiEvent;
import net.neoforged.neoforge.client.event.RenderGuiLayerEvent;
import net.neoforged.neoforge.client.event.RenderHandEvent;
import net.neoforged.neoforge.client.event.RenderHighlightEvent;
import net.neoforged.neoforge.client.event.ViewportEvent;
import org.jetbrains.annotations.Nullable;
import org.joml.Vector3f;

import java.util.List;
import java.util.Map;

// Primeira vez que voce ve um Rudolph. (23/12) A cena e feita no Blender (tools/blender/rudolph_cena.blend): ossos, camera,
// brilho do nariz e eventos vem prontos em cinematics/rudolph.json e tocam aqui, no mundo de verdade. O arquivo e lido a
// cada cena, entao da para trocar por um resource pack e apertar F3+T, sem compilar.
@EventBusSubscriber(modid = BinosChristmas.MOD_ID, value = Dist.CLIENT)
public final class RudolphCinematic {
    private RudolphCinematic() {}

    static final int EASE = 22, BLEND = 8;
    // jingle: {tick, nota (0-24 como no bloco musical), 0 = sino / 1 = carrilhao}
    static final int[][] JINGLE = {{0, 6, 0}, {4, 10, 0}, {8, 13, 0}, {12, 18, 1}, {20, 15, 0}, {24, 18, 0}, {28, 22, 0}, {36, 18, 1}, {37, 22, 1}, {38, 25 - 1, 1}};

    // o arquivo do Blender. bones: por quadro, giro (graus) e posicao (px) somados ao osso parado, nos eixos do Blockbench.
    // camera: por quadro, plano, direita/frente/cima (blocos), yaw/pitch/roll em relacao a quem o plano esta preso, lente (graus)
    static final class Clip {
        float fps; int ticks;
        String[] shots;
        Map<String, float[][]> bones;
        float[][] camera;
        float[] nose;
        List<Cue> events;
    }
    static final class Cue { int tick; String name; }
    public record Pose(Vec3 pos, float yaw, float pitch, float roll) {}

    @Nullable private static Clip clip;
    @Nullable private static ReindeerEntity deer;
    private static int t, jingleAt, titleAt;
    private static float yaw, yawFrom;          // Rudolph vira o corpo para quem o achou
    private static boolean[] mirror, skip;      // por plano: camera do outro lado (parede) ou sem espaco nenhum

    public static void start(int entityId) {
        Minecraft mc = Minecraft.getInstance();
        if (mc.level == null || mc.player == null || !(mc.level.getEntity(entityId) instanceof ReindeerEntity r)) return;
        try (var in = mc.getResourceManager().openAsReader(BinosChristmas.id("cinematics/rudolph.json"))) {
            clip = new Gson().fromJson(in, Clip.class);
        } catch (Exception e) {
            LogUtils.getLogger().error("Cena do Rudolph: rudolph.json nao abriu", e);
            return;
        }
        stop();
        deer = r;
        t = 0; jingleAt = titleAt = Integer.MAX_VALUE;
        Vec3 to = mc.player.position().subtract(r.position());
        yaw = (float) (Mth.atan2(to.z, to.x) * Mth.RAD_TO_DEG) - 90f;
        yawFrom = r.yBodyRot;
        chooseSides();
    }

    private static void stop() {
        if (deer != null) deer.sceneGlow = -1;
        deer = null;
    }

    public static boolean active() { return deer != null; }
    // sem andar, sem HUD e sem mao: vale para esta cena e para as do Krampus
    private static boolean locked() { return active() || com.bino.binoschristmas.client.krampus.KrampusCinematic.active(); }

    // ---------------------------------------------------------------- leitura dos quadros
    private static float[] row(float[][] rows, float time) {   // time em ticks
        float f = Mth.clamp(time / 20f * clip.fps, 0, rows.length - 1);
        int i = (int) f, j = Math.min(i + 1, rows.length - 1);
        float[] a = rows[i], b = rows[j];
        if (rows == clip.camera && a[0] != b[0]) return a;   // corte: nao mistura dois planos
        float[] out = new float[a.length];
        for (int k = 0; k < a.length; k++) out[k] = rows == clip.camera && k == 4 ? Mth.rotLerp(f - i, a[k], b[k]) : Mth.lerp(f - i, a[k], b[k]);
        return out;
    }

    private static float smooth(float x) { x = Mth.clamp(x, 0, 1); return x * x * (3 - 2 * x); }
    private static float bars(float pt) { return smooth(Math.min((t + pt) / EASE, (clip.ticks - t - pt) / EASE)); }

    // ---------------------------------------------------------------- Rudolph (chamado por ReindeerModel.setupAnim)
    static void pose(ReindeerEntity e, ReindeerModel model, float pt) {
        if (e != deer) return;
        float w = smooth(Math.min((t + pt) / BLEND, (clip.ticks - t - pt) / BLEND));
        clip.bones.forEach((name, rows) -> model.getAnyDescendantWithName(name).ifPresent(p -> {
            float[] v = row(rows, t + pt);
            PartPose rest = p.getInitialPose();   // sinais trocados: os eixos do jogo sao os do Blockbench girados 180 graus em Z
            p.xRot = Mth.lerp(w, p.xRot, rest.xRot - v[0] * Mth.DEG_TO_RAD);
            p.yRot = Mth.lerp(w, p.yRot, rest.yRot - v[1] * Mth.DEG_TO_RAD);
            p.zRot = Mth.lerp(w, p.zRot, rest.zRot + v[2] * Mth.DEG_TO_RAD);
            p.x = Mth.lerp(w, p.x, rest.x - v[3]);
            p.y = Mth.lerp(w, p.y, rest.y - v[4]);
            p.z = Mth.lerp(w, p.z, rest.z + v[5]);
        }));
    }

    private static float size() { return deer.getScale() * deer.size(); }
    // ponto preso ao Rudolph (direita, frente, cima em blocos do modelo) -> mundo
    private static Vec3 at(float right, float fwd, float up, float pt) {
        float r = yaw * Mth.DEG_TO_RAD, s = size();
        return deer.getPosition(pt).add((-Mth.sin(r) * fwd - Mth.cos(r) * right) * s, up * s, (Mth.cos(r) * fwd - Mth.sin(r) * right) * s);
    }

    // ---------------------------------------------------------------- camera (chamado por CameraSleighSceneMixin)
    private static boolean onDeer(int shot) { return clip.shots[shot].equals("rudolph"); }

    private static BlockHitResult wall(Vec3 from, Vec3 to) {
        return deer.level().clip(new ClipContext(from, to, ClipContext.Block.VISUAL, ClipContext.Fluid.NONE, deer));
    }

    // antes da cena: em cada plano, testa a camera dos dois lados do Rudolph e fica com o que tem menos arvore e parede no
    // caminho. Se mais da metade do plano ficaria tapada dos dois lados, ele vira a visao do jogador.
    private static void chooseSides() {
        int n = clip.shots.length;
        int[][] blocked = new int[n][2];
        int[] total = new int[n];
        for (int f = 0; f < clip.camera.length; f += 5) {
            float[] c = clip.camera[f];
            int shot = (int) c[0];
            if (!onDeer(shot)) continue;
            total[shot]++;
            for (int m = 0; m < 2; m++)
                if (wall(at(0, 0, 1.3f, 1), at(m == 1 ? -c[1] : c[1], c[2], c[3], 1)).getType() != HitResult.Type.MISS) blocked[shot][m]++;
        }
        mirror = new boolean[n]; skip = new boolean[n];
        for (int i = 0; i < n; i++) {
            mirror[i] = blocked[i][1] < blocked[i][0];
            skip[i] = Math.min(blocked[i][0], blocked[i][1]) * 2 > total[i];
        }
    }

    public static Pose camera(Vec3 live, float liveYaw, float livePitch, float pt) {
        float[] c = row(clip.camera, t + pt);
        int shot = (int) c[0];
        if (!onDeer(shot) || skip[shot]) {   // visao do jogador
            if (onDeer(shot)) c = new float[c.length];   // plano sem espaco: so os olhos dele, sem os numeros do plano
            Minecraft mc = Minecraft.getInstance();
            if (!mc.options.getCameraType().isFirstPerson()) {   // F5: a camera entra nos olhos dele, e no fim volta para onde estava
                float k = bars(pt);
                live = live.lerp(mc.player.getEyePosition(pt), k);
                liveYaw = Mth.rotLerp(k, liveYaw, mc.player.getViewYRot(pt));
                livePitch = Mth.lerp(k, livePitch, mc.player.getViewXRot(pt));
            }
            float r = liveYaw * Mth.DEG_TO_RAD;
            return new Pose(live.add(-Mth.sin(r) * c[2] - Mth.cos(r) * c[1], c[3], Mth.cos(r) * c[2] - Mth.sin(r) * c[1]),
                    liveYaw + c[4], livePitch + c[5], c[6]);
        }
        int side = mirror[shot] ? -1 : 1;
        Vec3 focus = at(0, 0, 1.3f, pt), pos = at(side * c[1], c[2], c[3], pt);
        BlockHitResult hit = wall(focus, pos);
        if (hit.getType() != HitResult.Type.MISS) {   // algo no caminho: a camera chega mais perto
            Vec3 d = hit.getLocation().subtract(focus);
            pos = focus.add(d.scale(Math.max(0, 1 - 0.25 / Math.max(0.25, d.length()))));
        }
        return new Pose(pos, yaw + side * c[4], c[5], side * c[6]);
    }

    @SubscribeEvent
    public static void onFov(ViewportEvent.ComputeFov e) {
        if (!active() || !e.usedConfiguredFov()) return;
        float[] c = row(clip.camera, t + (float) e.getPartialTick());
        if (onDeer((int) c[0])) { if (!skip[(int) c[0]]) e.setFOV(c[7]); }
        else {   // visao do jogador: 70 no Blender = o campo de visao que ele usa
            double k = Math.tan(Math.toRadians(c[7] / 2)) / Math.tan(Math.toRadians(35));
            e.setFOV(2 * Math.toDegrees(Math.atan(Math.tan(Math.toRadians(e.getFOV() / 2)) * k)));
        }
    }

    // ---------------------------------------------------------------- tempo, sons e particulas
    @SubscribeEvent
    public static void onTick(ClientTickEvent.Post e) {
        if (!active()) return;
        Minecraft mc = Minecraft.getInstance();
        // acaba antes se ele sumir, se o servidor soltar ele (assustou, apanhou) ou se o jogador levar dano
        if (mc.player == null || mc.level != deer.level() || deer.isRemoved() || mc.player.hurtTime > 0
                || t > 10 && deer.state() != ReindeerEntity.DISCOVERY) { stop(); return; }
        if (mc.isPaused()) return;
        for (Cue c : clip.events) if (c.tick == t) event(c.name);
        for (int[] n : JINGLE) if (n[0] == t - jingleAt) {
            float pitch = (float) Math.pow(2, (n[1] - 12) / 12.0);
            mc.player.playSound(n[2] == 0 ? SoundEvents.NOTE_BLOCK_BELL.value() : SoundEvents.NOTE_BLOCK_CHIME.value(), 0.9f, pitch);
        }
        if (++t >= clip.ticks) stop();
    }

    // marcadores "evt:nome" da linha do tempo do Blender
    private static void event(String name) {
        var level = deer.level();
        RandomSource rnd = deer.getRandom();
        Vec3 nose = at(0, 0.95f, 1.45f, 1), fwd = at(0, 1, 0, 1).subtract(at(0, 0, 0, 1)).normalize();
        switch (name) {
            case "bufa" -> {
                sound(ChristmasRegistry.REINDEER_SNORT.get(), 1f, 0.9f);
                for (int i = 0; i < 14; i++) {
                    double v = 0.05 + rnd.nextDouble() * 0.09;
                    level.addParticle(ParticleTypes.CLOUD, nose.x, nose.y, nose.z, fwd.x * v + rnd.nextGaussian() * 0.015, -0.03 - rnd.nextDouble() * 0.03, fwd.z * v + rnd.nextGaussian() * 0.015);
                }
            }
            case "brilho" -> {
                sound(ChristmasRegistry.RUDOLPH_CHIME.get(), 0.7f, 1.2f);
                for (int i = 0; i < 10; i++)
                    level.addParticle(new DustParticleOptions(new Vector3f(1f, 0.12f, 0.1f), 0.5f), nose.x + rnd.nextGaussian() * 0.15, nose.y + rnd.nextGaussian() * 0.15, nose.z + rnd.nextGaussian() * 0.15, 0, 0.02, 0);
            }
            case "empina" -> { sound(ChristmasRegistry.REINDEER_RUT.get(), 1f, 1.1f); jingleAt = t; }
            case "casco" -> {
                BlockState ground = deer.getBlockStateOn();
                sound(ground.getSoundType().getFallSound(), 1.2f, 0.7f);
                Vec3 p = at(0, 0.4f, 0.05f, 1);
                if (!ground.isAir()) for (int i = 0; i < 30; i++)
                    level.addParticle(new BlockParticleOption(ParticleTypes.BLOCK, ground), p.x + rnd.nextGaussian() * 0.3, p.y, p.z + rnd.nextGaussian() * 0.3, rnd.nextGaussian() * 0.12, 0.12 + rnd.nextDouble() * 0.15, rnd.nextGaussian() * 0.12);
            }
            case "titulo" -> titleAt = t;
            default -> LogUtils.getLogger().warn("Cena do Rudolph: evento desconhecido no Blender: {}", name);
        }
    }

    private static void sound(SoundEvent s, float volume, float pitch) {   // no jogador: a camera pode estar longe dele
        Minecraft.getInstance().player.playSound(s, volume, pitch);
    }

    // a visao do jogador vira para o Rudolph e o Rudolph para ele (o mouse fica preso durante a cena)
    @SubscribeEvent
    public static void onFrame(RenderFrameEvent.Pre e) {
        LocalPlayer p = Minecraft.getInstance().player;
        if (!active() || p == null) return;
        float pt = e.getPartialTick().getGameTimeDeltaPartialTick(false);
        deer.yBodyRot = deer.yBodyRotO = deer.yHeadRot = deer.yHeadRotO = Mth.rotLerp(smooth((t + pt) / 20f), yawFrom, yaw);
        deer.sceneGlow = clip.nose[Math.min(clip.nose.length - 1, (int) ((t + pt) / 20f * clip.fps))];
        Vec3 to = deer.getPosition(pt).add(0, deer.getBbHeight() * 0.8, 0).subtract(p.getEyePosition(pt));
        float toYaw = (float) (Mth.atan2(to.z, to.x) * Mth.RAD_TO_DEG) - 90f;
        float pitch = (float) -(Mth.atan2(to.y, to.horizontalDistance()) * Mth.RAD_TO_DEG);
        float f = Math.min(1f, (t + pt) / EASE) * 0.18f + (t > EASE ? 0.3f : 0f);   // primeiro devagar, depois "trava" nele
        float ny = Mth.rotLerp(f, p.getYRot(), toYaw), nx = Mth.lerp(f, p.getXRot(), pitch);
        p.setYRot(ny); p.setXRot(nx); p.yRotO = ny; p.xRotO = nx; p.setYHeadRot(ny);
    }

    @SubscribeEvent
    public static void onInput(MovementInputUpdateEvent e) {
        if (!locked()) return;
        var in = e.getInput();
        in.forwardImpulse = 0; in.leftImpulse = 0; in.up = in.down = in.left = in.right = false; in.jumping = false; in.shiftKeyDown = false;
    }

    @SubscribeEvent
    public static void onHud(RenderGuiLayerEvent.Pre e) { if (locked()) e.setCanceled(true); }

    @SubscribeEvent
    public static void onHand(RenderHandEvent e) { if (locked()) e.setCanceled(true); }

    @SubscribeEvent
    public static void onOutline(RenderHighlightEvent.Block e) { if (locked()) e.setCanceled(true); }

    // barras de cinema e o nome
    @SubscribeEvent
    public static void onGui(RenderGuiEvent.Post e) {
        if (!active()) return;
        GuiGraphics g = e.getGuiGraphics();
        float pt = e.getPartialTick().getGameTimeDeltaPartialTick(false);
        float k = bars(pt);
        int w = g.guiWidth(), h = g.guiHeight();
        int bar = (int) (h * 0.13f * k);
        g.fill(0, 0, w, bar, 0xFF000000);
        g.fill(0, h - bar, w, h, 0xFF000000);
        float textA = t < titleAt ? 0 : Mth.clamp((t + pt - titleAt) / 10f, 0, 1) * k;
        if (textA > 0.05f) {
            Minecraft mc = Minecraft.getInstance();
            int a = (int) (textA * 255) << 24;
            Component title = Component.translatable("cinematic.binoschristmas.rudolph.title");
            Component sub = Component.translatable("cinematic.binoschristmas.rudolph.subtitle");
            g.pose().pushPose();
            g.pose().translate(w / 2f, h - bar / 2f - 9, 0);
            g.pose().scale(1.6f, 1.6f, 1);
            g.drawCenteredString(mc.font, title, 0, 0, a | 0xFF3A30);
            g.pose().popPose();
            g.drawCenteredString(mc.font, sub, w / 2, h - bar / 2 + 7, a | 0xE8E2D4);
        }
    }
}
