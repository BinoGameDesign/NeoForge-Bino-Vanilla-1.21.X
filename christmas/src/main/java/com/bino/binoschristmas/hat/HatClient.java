package com.bino.binoschristmas.hat;

import com.bino.binoschristmas.BinosChristmas;
import com.mojang.blaze3d.vertex.PoseStack;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.Font;
import net.minecraft.client.player.LocalPlayer;
import net.minecraft.client.renderer.LightTexture;
import net.minecraft.client.renderer.MultiBufferSource;
import net.minecraft.core.particles.ParticleTypes;
import net.minecraft.network.chat.Component;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.sounds.SoundSource;
import net.minecraft.world.entity.npc.AbstractVillager;
import net.minecraft.world.phys.Vec3;
import net.neoforged.api.distmarker.Dist;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.fml.common.EventBusSubscriber;
import net.neoforged.neoforge.client.event.ClientTickEvent;
import net.neoforged.neoforge.client.event.RenderLevelStageEvent;
import org.joml.Matrix4f;

import java.util.HashMap;
import java.util.Map;

// Toca de Natal no cliente: villagers por perto desejam feliz Natal (um balaozinho de texto em cima da cabeca,
// som de comemoracao e particulas). Cada villager fala de novo so depois de ~2 minutos.
@EventBusSubscriber(modid = BinosChristmas.MOD_ID, value = Dist.CLIENT)
public final class HatClient {
    private HatClient() {}

    static final int LINES = 5, SHOW = 70, COOLDOWN = 2400;
    record Greet(long until, int line) {}
    private static final Map<Integer, Greet> SAYING = new HashMap<>();
    private static final Map<Integer, Long> NEXT = new HashMap<>();

    @SubscribeEvent
    public static void onTick(ClientTickEvent.Post e) {
        Minecraft mc = Minecraft.getInstance();
        LocalPlayer p = mc.player;
        if (p == null || mc.level == null || p.tickCount % 10 != 0) return;
        long now = mc.level.getGameTime();
        SAYING.values().removeIf(g -> g.until < now);
        if (!SantaHatItem.wearing(p)) return;
        for (AbstractVillager v : mc.level.getEntitiesOfClass(AbstractVillager.class, p.getBoundingBox().inflate(8))) {
            if (v.isBaby() && v.getRandom().nextBoolean() || v.isSleeping() || !v.hasLineOfSight(p)) continue;
            if (NEXT.getOrDefault(v.getId(), 0L) > now || v.getRandom().nextInt(4) != 0) continue;
            NEXT.put(v.getId(), now + COOLDOWN + v.getRandom().nextInt(1200));
            SAYING.put(v.getId(), new Greet(now + SHOW, v.getRandom().nextInt(LINES)));
            mc.level.playLocalSound(v.getX(), v.getEyeY(), v.getZ(), SoundEvents.VILLAGER_CELEBRATE, SoundSource.NEUTRAL, 0.8f, 1f, false);
            for (int i = 0; i < 6; i++) mc.level.addParticle(ParticleTypes.HAPPY_VILLAGER, v.getRandomX(0.6), v.getEyeY() + 0.4, v.getRandomZ(0.6), 0, 0.05, 0);
        }
        if (NEXT.size() > 200) NEXT.clear();
    }

    @SubscribeEvent
    public static void onWorld(RenderLevelStageEvent e) {
        if (e.getStage() != RenderLevelStageEvent.Stage.AFTER_PARTICLES || SAYING.isEmpty()) return;
        Minecraft mc = Minecraft.getInstance();
        if (mc.level == null) return;
        float pt = e.getPartialTick().getGameTimeDeltaPartialTick(false);
        Vec3 cam = e.getCamera().getPosition();
        PoseStack ps = e.getPoseStack();
        MultiBufferSource.BufferSource buf = mc.renderBuffers().bufferSource();
        Font font = mc.font;
        long now = mc.level.getGameTime();
        for (Map.Entry<Integer, Greet> en : SAYING.entrySet()) {
            if (!(mc.level.getEntity(en.getKey()) instanceof AbstractVillager v)) continue;
            float age = (now - (en.getValue().until - SHOW)) + pt;
            float rise = Math.min(1f, age / 8f);
            Vec3 at = v.getPosition(pt).add(0, v.getBbHeight() + 0.55 + rise * 0.2, 0);
            ps.pushPose();
            ps.translate(at.x - cam.x, at.y - cam.y, at.z - cam.z);
            ps.mulPose(e.getCamera().rotation());
            ps.scale(0.028f, -0.028f, 0.028f);
            Component text = Component.translatable("greeting.binoschristmas." + en.getValue().line);
            Matrix4f m = ps.last().pose();
            float x = -font.width(text) / 2f;
            int alpha = (int) (255 * Math.min(1f, Math.min(age / 5f, (en.getValue().until - now - pt) / 10f)));
            if (alpha > 8) font.drawInBatch(text, x, 0, (alpha << 24) | 0xFFFFFF, false, m, buf, Font.DisplayMode.SEE_THROUGH,
                    (int) (alpha * 0.4f) << 24, LightTexture.FULL_BRIGHT);
            ps.popPose();
        }
        buf.endBatch();
    }
}
