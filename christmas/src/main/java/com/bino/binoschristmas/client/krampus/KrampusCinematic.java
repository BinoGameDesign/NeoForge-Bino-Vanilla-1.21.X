package com.bino.binoschristmas.client.krampus;

import com.bino.binoschristmas.BinosChristmas;
import com.bino.binoschristmas.client.reindeer.RudolphCinematic;
import com.bino.binoschristmas.krampus.KrampusEntity;
import com.bino.binoschristmas.krampus.KrampusEntity.Act;
import com.bino.binoschristmas.krampus.KrampusEvents;
import com.google.gson.Gson;
import com.mojang.logging.LogUtils;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.network.chat.Component;
import net.minecraft.util.Mth;
import net.minecraft.world.level.ClipContext;
import net.minecraft.world.phys.HitResult;
import net.minecraft.world.phys.Vec3;
import net.neoforged.api.distmarker.Dist;
import net.neoforged.bus.api.EventPriority;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.fml.common.EventBusSubscriber;
import net.neoforged.neoforge.client.event.ClientTickEvent;
import net.neoforged.neoforge.client.event.MovementInputUpdateEvent;
import net.neoforged.neoforge.client.event.RenderGuiEvent;
import net.neoforged.neoforge.client.event.ViewportEvent;
import net.neoforged.neoforge.network.PacketDistributor;
import org.jetbrains.annotations.Nullable;

import java.util.List;

// (23/12) Cenas do Krampus: chegada (9 s) e morte (8 s). O que ele faz e a propria animacao dele no mundo; aqui so mora a
// camera, lida de cinematics/krampus_arrival.json e krampus_death.json a cada cena (editar + F3+T). O tempo e o da animacao dele,
// entao camera e movimento nunca se desencontram. Pular = tecla de pulo. Andar, HUD e mao ficam presos pelo RudolphCinematic.
@EventBusSubscriber(modid = BinosChristmas.MOD_ID, value = Dist.CLIENT)
public final class KrampusCinematic {
    private KrampusCinematic() {}

    static final int EASE = 20, BACK = 14;   // sai dos olhos do jogador e volta para eles
    static final class Key { int tick; float[] pos, look; float fov, shake; boolean cut; }
    static final class Shots { int ticks, title = -1; int[] white; List<Key> keys; }

    @Nullable private static KrampusEntity boss;
    @Nullable private static Shots shots;
    private static Act scene = Act.NONE;
    private static int waiting = -1, patience;
    private static boolean jumpFree;   // so pula depois de soltar a tecla (quem entrou na cena pulando nao perde ela)

    // a mensagem pode chegar antes do Krampus ou da acao dele: espera ate 2 s
    public static void start(int id) { waiting = id; patience = 40; }

    private static void begin(Minecraft mc) {
        if (--patience < 0) { waiting = -1; return; }
        if (!(mc.level.getEntity(waiting) instanceof KrampusEntity k) || k.act != Act.ARRIVAL && k.act != Act.DEATH) return;
        waiting = -1;
        Act a = k.act;
        try (var in = mc.getResourceManager().openAsReader(BinosChristmas.id("cinematics/krampus_" + a.anim + ".json"))) { shots = new Gson().fromJson(in, Shots.class); }
        catch (Exception e) { LogUtils.getLogger().error("Cena do Krampus: krampus_{}.json nao abriu", a.anim, e); return; }
        boss = k; scene = a; jumpFree = false;
    }

    public static boolean active() { return boss != null; }
    private static float time(float pt) { return boss.actAge + pt; }
    private static float smooth(float x) { x = Mth.clamp(x, 0, 1); return x * x * (3 - 2 * x); }
    /** 0 = visao do jogador, 1 = camera da cena */
    private static float weight(float t) { return smooth(Math.min(t / EASE, (shots.ticks - t) / BACK)); }

    // ------------------------------------------------------------------ camera
    private static float ease(float a, float b, float c, float d, float u) {   // passa pelas chaves sem parar em cada uma
        return 0.5f * (2 * b + (c - a) * u + (2 * a - 5 * b + 4 * c - d) * u * u + (3 * b - a - 3 * c + d) * u * u * u);
    }
    private static float at(int i, float u, java.util.function.ToDoubleFunction<Key> v) {
        List<Key> k = shots.keys;
        int j = Math.min(i + 1, k.size() - 1);
        int before = i == 0 || k.get(i).cut ? i : i - 1, after = j + 1 >= k.size() || k.get(j + 1).cut ? j : j + 1;
        return ease((float) v.applyAsDouble(k.get(before)), (float) v.applyAsDouble(k.get(i)), (float) v.applyAsDouble(k.get(j)), (float) v.applyAsDouble(k.get(after)), u);
    }
    private static Key key(float t) {
        List<Key> k = shots.keys;
        int i = 0;
        while (i + 1 < k.size() && k.get(i + 1).tick <= t) i++;
        float u = i + 1 >= k.size() || k.get(i + 1).cut ? 0 : Mth.clamp((t - k.get(i).tick) / (k.get(i + 1).tick - k.get(i).tick), 0, 1);
        Key r = new Key();
        final int n = i;
        r.pos = new float[3]; r.look = new float[3];
        for (int c = 0; c < 3; c++) { final int x = c; r.pos[c] = at(n, u, q -> q.pos[x]); r.look[c] = at(n, u, q -> q.look[x]); }
        r.fov = at(n, u, q -> q.fov); r.shake = Math.max(0, at(n, u, q -> q.shake));
        return r;
    }
    private static Vec3 world(float[] p, float pt) {
        float r = Mth.rotLerp(pt, boss.yBodyRotO, boss.yBodyRot) * Mth.DEG_TO_RAD;
        return boss.getPosition(pt).add(-Mth.sin(r) * p[1] - Mth.cos(r) * p[0], p[2], Mth.cos(r) * p[1] - Mth.sin(r) * p[0]);
    }

    public static RudolphCinematic.Pose camera(Vec3 live, float liveYaw, float livePitch, float pt) {
        float t = time(pt), w = weight(t);
        Key k = key(t);
        Vec3 look = world(k.look, pt), pos = world(k.pos, pt);
        var hit = boss.level().clip(new ClipContext(look, pos, ClipContext.Block.VISUAL, ClipContext.Fluid.NONE, boss));
        if (hit.getType() != HitResult.Type.MISS && !hit.isInside()) {   // parede, arvore ou morro no caminho: chega mais perto
            Vec3 d = hit.getLocation().subtract(look);
            pos = look.add(d.scale(Math.max(0.3, 1 - 0.3 / Math.max(0.3, d.length()))));
        }
        pos = live.lerp(pos, w);
        Vec3 d = look.subtract(pos);
        float yaw = (float) (Mth.atan2(d.z, d.x) * Mth.RAD_TO_DEG) - 90f, pitch = (float) -(Mth.atan2(d.y, d.horizontalDistance()) * Mth.RAD_TO_DEG), s = k.shake * w;
        return new RudolphCinematic.Pose(pos, Mth.rotLerp(w, liveYaw, yaw) + s * 1.6f * Mth.sin(t * 5.1f), Mth.lerp(w, livePitch, pitch) + s * 1.6f * Mth.sin(t * 6.7f + 1), s * 1.2f * Mth.sin(t * 4.3f + 2), true);
    }

    @SubscribeEvent
    public static void onFov(ViewportEvent.ComputeFov e) {
        if (!active() || !e.usedConfiguredFov()) return;
        float t = time((float) e.getPartialTick());
        e.setFOV(Mth.lerp(weight(t), e.getFOV(), key(t).fov));
    }

    // ------------------------------------------------------------------ nevasca: com ele por perto a neblina fecha, e abre quando ele morre
    private static float storm, stormO;

    private static void storm(Minecraft mc) {
        stormO = storm;
        boolean on = false;
        if (mc.level != null && mc.player != null)
            for (KrampusEntity k : mc.level.getEntitiesOfClass(KrampusEntity.class, mc.player.getBoundingBox().inflate(40)))
                on |= k.act == Act.ARRIVAL ? k.actAge > 24 : k.act == Act.DEATH ? k.actAge < 84 : k.act != Act.LEAVE;
        storm = Mth.clamp(storm + (on ? 0.02f : -0.025f), 0, 1);
    }

    @SubscribeEvent
    public static void onFog(ViewportEvent.RenderFog e) {
        float k = smooth(Mth.lerp((float) e.getPartialTick(), stormO, storm));
        if (k <= 0 || e.getType() != net.minecraft.world.level.material.FogType.NONE) return;
        e.setNearPlaneDistance(Mth.lerp(k, e.getNearPlaneDistance(), 5));
        e.setFarPlaneDistance(Mth.lerp(k, e.getFarPlaneDistance(), Math.min(e.getFarPlaneDistance(), 52)));
        e.setCanceled(true);   // e assim que a NeoForge aplica os valores
    }

    @SubscribeEvent
    public static void onFogColor(ViewportEvent.ComputeFogColor e) {
        float k = smooth(Mth.lerp((float) e.getPartialTick(), stormO, storm)), l = 0.12f + 0.5f * Math.max(e.getRed(), Math.max(e.getGreen(), e.getBlue()));
        if (k <= 0) return;
        e.setRed(Mth.lerp(k, e.getRed(), l * 0.80f)); e.setGreen(Mth.lerp(k, e.getGreen(), l * 0.90f)); e.setBlue(Mth.lerp(k, e.getBlue(), l * 1.04f));
    }

    // ------------------------------------------------------------------ tempo e pular
    @SubscribeEvent
    public static void onTick(ClientTickEvent.Post e) {
        Minecraft mc = Minecraft.getInstance();
        storm(mc);
        if (mc.level != null && waiting >= 0) begin(mc);
        if (!active()) return;
        if (mc.player == null || !mc.player.isAlive() || mc.level != boss.level() || boss.isRemoved() || boss.act != scene || boss.actAge >= shots.ticks) boss = null;
    }

    @SubscribeEvent(priority = EventPriority.HIGHEST)   // antes de o RudolphCinematic zerar as teclas
    public static void onInput(MovementInputUpdateEvent e) {
        if (!active()) return;
        if (!e.getInput().jumping) jumpFree = true;
        else if (jumpFree) { PacketDistributor.sendToServer(new KrampusEvents.Skip(boss.getId())); boss = null; e.getInput().jumping = false; }
    }

    // ------------------------------------------------------------------ barras, clarao, nome
    @SubscribeEvent
    public static void onGui(RenderGuiEvent.Post e) {
        if (!active()) return;
        GuiGraphics g = e.getGuiGraphics();
        Minecraft mc = Minecraft.getInstance();
        float t = time(e.getPartialTick().getGameTimeDeltaPartialTick(false)), k = weight(t);
        int w = g.guiWidth(), h = g.guiHeight(), bar = (int) (h * 0.13f * k);
        if (shots.white != null) {   // a neve cobre a tela: sobe, fica e abre
            float a = Math.min(smooth((t - shots.white[0]) / (shots.white[1] - shots.white[0] - 4f)), 1 - smooth((t - shots.white[1]) / (shots.white[2] - shots.white[1])));
            if (a > 0.02f) g.fill(0, 0, w, h, (int) (a * 255) << 24 | 0xF4F8FF);
        }
        g.fill(0, 0, w, bar, 0xFF000000);
        g.fill(0, h - bar, w, h, 0xFF000000);
        if (k > 0.9f && t < 60) g.drawString(mc.font, Component.translatable("cinematic.binoschristmas.krampus.skip", mc.options.keyJump.getTranslatedKeyMessage()), 8, h - bar / 2 - 4, 0x90FFFFFF, false);
        float title = shots.title < 0 ? 0 : Mth.clamp((t - shots.title) / 5f, 0, 1) * k;
        if (title < 0.05f) return;
        int a = (int) (title * 255) << 24;
        float s = 1.9f + 0.8f * (1 - smooth((t - shots.title) / 8f));
        g.pose().pushPose();
        g.pose().translate(w / 2f, h - bar / 2f - 11, 0);
        g.pose().scale(s, s, 1);
        g.drawCenteredString(mc.font, Component.translatable("cinematic.binoschristmas.krampus.title"), 0, 0, a | 0x9FD8FF);
        g.pose().popPose();
        g.drawCenteredString(mc.font, Component.translatable("cinematic.binoschristmas.krampus.subtitle"), w / 2, h - bar / 2 + 8, a | 0xE8E2D4);
    }
}
