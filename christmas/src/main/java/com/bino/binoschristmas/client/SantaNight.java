package com.bino.binoschristmas.client;

import com.bino.binoschristmas.BinosChristmas;
import com.bino.binoschristmas.ChristmasRegistry;
import com.bino.binoschristmas.missions.Missions;
import com.bino.binoschristmas.reindeer.ReindeerEntity;
import com.bino.binoschristmas.sleigh.SleighEntity;
import com.mojang.blaze3d.vertex.PoseStack;
import net.minecraft.client.Minecraft;
import net.minecraft.client.renderer.MultiBufferSource;
import net.minecraft.client.renderer.entity.EntityRenderDispatcher;
import net.minecraft.core.BlockPos;
import net.minecraft.core.particles.ParticleTypes;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.sounds.SoundSource;
import net.minecraft.util.Mth;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.phys.Vec3;
import net.neoforged.api.distmarker.Dist;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.fml.common.EventBusSubscriber;
import net.neoforged.neoforge.client.event.ClientTickEvent;
import net.neoforged.neoforge.client.event.RenderGuiLayerEvent;
import net.neoforged.neoforge.client.event.RenderLevelStageEvent;
import net.neoforged.neoforge.client.event.ViewportEvent;

import java.util.ArrayList;
import java.util.List;

// Cena da noite de Natal (16/12; o Bino quer refazer no Blender depois): dormindo, a camera olha para o ceu e o treno
// passa voando de um lado para o outro, puxado por 4 renas velhas em dupla e o Rudolph (adulto, nariz vermelho) na
// frente, com rastro de brilhos e guizos. Entidades de mentira, so desenhadas (nao existem no mundo). ~10 s.
@EventBusSubscriber(modid = BinosChristmas.MOD_ID, value = Dist.CLIENT)
public final class SantaNight {
    private SantaNight() {}

    private static int age = -1;
    private static float yaw;
    private static Vec3 center, dir;
    private static SleighEntity sleigh;
    private static final List<ReindeerEntity> DEER = new ArrayList<>();
    // posicao de cada rena atras do Rudolph: (blocos para tras, lado)
    private static final float[][] SLOTS = {{0, 0}, {2.6f, -0.75f}, {2.6f, 0.75f}, {5.0f, -0.75f}, {5.0f, 0.75f}};

    public static boolean active() { return age >= 0; }

    public static void start(BlockPos fire) {
        Minecraft mc = Minecraft.getInstance();
        if (mc.player == null || mc.level == null) return;
        age = 0;
        yaw = mc.player.getYRot();
        float r = yaw * Mth.DEG_TO_RAD;
        Vec3 fwd = new Vec3(-Mth.sin(r), 0, Mth.cos(r));
        dir = new Vec3(-fwd.z, 0, fwd.x);   // passa de lado na frente da camera
        center = mc.player.getEyePosition().add(fwd.scale(14)).add(0, 20, 0);
        sleigh = new SleighEntity(ChristmasRegistry.SLEIGH.get(), mc.level);
        DEER.clear();
        for (int i = 0; i < 5; i++) {
            ReindeerEntity d = new ReindeerEntity(ChristmasRegistry.REINDEER.get(), mc.level);
            d.setRudolph(i == 0);
            d.setAgeDays(i == 0 ? 1 : 6);   // Rudolph adulto; as outras velhas
            d.hitchRunning = true;
            DEER.add(d);
        }
    }

    @SubscribeEvent
    public static void tick(ClientTickEvent.Post e) {
        if (age < 0) return;
        Minecraft mc = Minecraft.getInstance();
        if (mc.level == null || ++age > Missions.SCENE_TICKS) { age = -1; sleigh = null; DEER.clear(); return; }
        float f = progress(1f);
        Vec3 head = path(f);
        float y = (float) Math.toDegrees(Math.atan2(-dir.x, dir.z));
        for (int i = 0; i < DEER.size(); i++) {
            ReindeerEntity d = DEER.get(i);
            Vec3 p = place(head, SLOTS[i][0], SLOTS[i][1]);
            d.setOldPosAndRot();
            d.setPos(p.x, p.y + Mth.sin((age + i * 3) * 0.35f) * 0.15f, p.z);
            d.setYRot(y); d.yBodyRot = y; d.yHeadRot = y; d.yBodyRotO = y; d.yHeadRotO = y;
            d.tickCount++;
            d.walkAnimation.update(1.2f, 0.4f);
        }
        Vec3 sp = place(head, 9f, 0);
        sleigh.setOldPosAndRot();
        sleigh.setPos(sp.x, sp.y, sp.z);
        sleigh.setYRot(y);
        sleigh.tickCount++;
        // rastro de brilhos e guizos
        if (f > 0 && f < 1) {
            mc.level.addParticle(ParticleTypes.END_ROD, sp.x, sp.y + 0.3, sp.z, (mc.level.random.nextDouble() - 0.5) * 0.02, -0.02, (mc.level.random.nextDouble() - 0.5) * 0.02);
            mc.level.addParticle(ParticleTypes.FIREWORK, sp.x - dir.x, sp.y + 0.2, sp.z - dir.z, 0, -0.03, 0);
            if (age % 4 == 0) mc.level.playLocalSound(sp.x, sp.y, sp.z, SoundEvents.NOTE_BLOCK_BELL.value(), SoundSource.AMBIENT,
                    1.6f, 1.4f + mc.level.random.nextFloat() * 0.6f, false);
        }
    }

    // 0..1 do caminho (comeca depois de 1 s e acaba 1 s antes do fim)
    static float progress(float pt) { return Mth.clamp((age + pt - 20) / (Missions.SCENE_TICKS - 40f), 0f, 1f); }
    static Vec3 path(float f) { return center.add(dir.scale((f - 0.5) * 90)).add(0, Mth.sin(f * Mth.PI) * 4, 0); }
    static Vec3 place(Vec3 head, float back, float side) { Vec3 s = new Vec3(-dir.z, 0, dir.x); return head.subtract(dir.scale(back)).add(s.scale(side)); }

    @SubscribeEvent
    public static void render(RenderLevelStageEvent e) {
        if (age < 0 || e.getStage() != RenderLevelStageEvent.Stage.AFTER_ENTITIES || sleigh == null) return;
        Minecraft mc = Minecraft.getInstance();
        float pt = e.getPartialTick().getGameTimeDeltaPartialTick(false);
        Vec3 cam = e.getCamera().getPosition();
        EntityRenderDispatcher erd = mc.getEntityRenderDispatcher();
        MultiBufferSource.BufferSource buf = mc.renderBuffers().bufferSource();
        PoseStack ps = e.getPoseStack();
        for (Entity en : DEER) draw(erd, en, cam, pt, ps, buf);
        draw(erd, sleigh, cam, pt, ps, buf);
        buf.endBatch();
    }

    static void draw(EntityRenderDispatcher erd, Entity en, Vec3 cam, float pt, PoseStack ps, MultiBufferSource buf) {
        double x = Mth.lerp(pt, en.xo, en.getX()) - cam.x, y = Mth.lerp(pt, en.yo, en.getY()) - cam.y, z = Mth.lerp(pt, en.zo, en.getZ()) - cam.z;
        try {
            erd.render(en, x, y, z, en.getYRot(), pt, ps, buf, 0xF000F0);
        } catch (Exception ignored) {}
    }

    // camera olhando para o ceu, acompanhando o treno de leve
    @SubscribeEvent
    public static void camera(ViewportEvent.ComputeCameraAngles e) {
        if (age < 0) return;
        float pt = (float) e.getPartialTick();
        float in = Mth.clamp((age + pt) / 20f, 0, 1), out = Mth.clamp((Missions.SCENE_TICKS - age - pt) / 20f, 0, 1), k = Math.min(in, out);
        k = k * k * (3 - 2 * k);
        float follow = (progress(pt) - 0.5f) * 50f;   // vira a cabeca seguindo o treno
        e.setPitch(Mth.lerp(k, e.getPitch(), -48f));
        e.setYaw(Mth.lerp(k, e.getYaw(), yaw + follow));
        e.setRoll(Mth.lerp(k, e.getRoll(), 0));
    }

    @SubscribeEvent
    public static void hideHud(RenderGuiLayerEvent.Pre e) {
        if (age >= 0) e.setCanceled(true);
    }
}
