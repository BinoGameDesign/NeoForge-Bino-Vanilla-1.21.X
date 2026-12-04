package com.bino.binoschristmas.winter.client;

import com.bino.binoschristmas.winter.Winter;
import com.bino.binoschristmas.winter.WinterGate;
import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.blaze3d.vertex.VertexConsumer;
import net.minecraft.client.Minecraft;
import net.minecraft.client.renderer.LevelRenderer;
import net.minecraft.client.renderer.MultiBufferSource;
import net.minecraft.client.renderer.RenderType;
import net.minecraft.client.renderer.texture.OverlayTexture;
import net.minecraft.core.BlockPos;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.tags.BlockTags;
import net.minecraft.util.Mth;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.entity.monster.Monster;
import net.minecraft.world.entity.npc.AbstractVillager;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.phys.Vec3;
import net.minecraft.world.phys.shapes.VoxelShape;
import net.neoforged.api.distmarker.Dist;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.fml.common.EventBusSubscriber;
import net.neoforged.neoforge.client.event.ClientPlayerNetworkEvent;
import net.neoforged.neoforge.client.event.ClientTickEvent;
import net.neoforged.neoforge.client.event.RenderLevelStageEvent;

import java.util.ArrayDeque;
import java.util.HashMap;
import java.util.Iterator;
import java.util.Map;

// Pegadas na neve: quem anda em cima de neve deixa marcas (bota para gente e monstros de duas pernas, casco para os
// bichos), alternando pe esquerdo e direito. Somem em ~40 s (mais rapido com neve caindo). So no cliente.
@EventBusSubscriber(modid = WinterGate.MODID, value = Dist.CLIENT)
public final class Footprints {
    private Footprints() {}

    static final ResourceLocation BOOT = Winter.id("textures/winter/footprint_boot.png");
    static final ResourceLocation HOOF = Winter.id("textures/winter/footprint_hoof.png");
    static final int MAX = 700;

    record Print(Vec3 pos, float yaw, boolean hoof, float size, long born) {}
    private static final ArrayDeque<Print> PRINTS = new ArrayDeque<>();
    record Walk(Vec3 last, boolean left) {}
    private static final Map<Integer, Walk> WALK = new HashMap<>();

    @SubscribeEvent
    public static void onTick(ClientTickEvent.Post e) {
        Minecraft mc = Minecraft.getInstance();
        if (!WinterGate.active() || mc.level == null || mc.player == null || mc.isPaused()) return;
        Level level = mc.level;
        long now = level.getGameTime();
        for (LivingEntity le : level.getEntitiesOfClass(LivingEntity.class, mc.player.getBoundingBox().inflate(32), x -> x.onGround() && !x.isPassenger())) {
            Vec3 at = le.position();
            Walk w = WALK.get(le.getId());
            if (w == null) { WALK.put(le.getId(), new Walk(at, false)); continue; }
            double step = humanoid(le) ? 0.55 : 0.7;
            if (at.distanceToSqr(w.last) < step * step * le.getScale()) continue;
            Double top = snowTop(level, at);
            WALK.put(le.getId(), new Walk(at, !w.left));
            if (top == null) continue;
            float yaw = le.yBodyRot;
            boolean hoof = !humanoid(le);
            double side = (w.left ? 1 : -1) * (hoof ? 0.18 : 0.13) * le.getScale();
            Vec3 off = new Vec3(side, 0, 0).yRot(-yaw * Mth.DEG_TO_RAD);
            PRINTS.addLast(new Print(new Vec3(at.x + off.x, top + 0.004, at.z + off.z), yaw, hoof, le.getScale() * (le.isBaby() ? 0.6f : 1f), now));
            if (PRINTS.size() > MAX) PRINTS.removeFirst();
        }
        if (WALK.size() > 200) WALK.clear();
    }

    static boolean humanoid(LivingEntity e) { return e instanceof Player || e instanceof AbstractVillager || e instanceof Monster; }

    // altura da superficie de neve nos pes (null = nao e neve)
    static Double snowTop(Level level, Vec3 at) {
        BlockPos p = BlockPos.containing(at.x, at.y + 0.01, at.z);
        BlockState s = level.getBlockState(p);
        if (s.is(Blocks.SNOW)) { VoxelShape v = s.getShape(level, p); return p.getY() + (v.isEmpty() ? 0.125 : v.max(net.minecraft.core.Direction.Axis.Y)); }
        BlockState below = level.getBlockState(p.below());
        if (below.is(BlockTags.SNOW) && !below.is(Blocks.SNOW)) return (double) p.getY();
        return null;
    }

    @SubscribeEvent
    public static void onLogout(ClientPlayerNetworkEvent.LoggingOut e) { PRINTS.clear(); WALK.clear(); FrostGlass.clear(); com.bino.binoschristmas.winter.ColdSnap.clientReset(); }

    @SubscribeEvent
    public static void onRender(RenderLevelStageEvent e) {
        if (e.getStage() != RenderLevelStageEvent.Stage.AFTER_TRANSLUCENT_BLOCKS || PRINTS.isEmpty() || !WinterGate.active()) return;
        Minecraft mc = Minecraft.getInstance();
        if (mc.level == null) return;
        long now = mc.level.getGameTime();
        float life = WinterClient.snow > 0.3f ? 500f : 800f;   // com neve caindo, cobre mais rapido
        Vec3 cam = e.getCamera().getPosition();
        PoseStack ps = e.getPoseStack();
        ps.pushPose();
        ps.translate(-cam.x, -cam.y, -cam.z);
        MultiBufferSource.BufferSource buf = mc.renderBuffers().bufferSource();
        for (boolean hoof : new boolean[]{false, true}) {
            RenderType rt = RenderType.entityTranslucent(hoof ? HOOF : BOOT);
            VertexConsumer vc = buf.getBuffer(rt);
            for (Iterator<Print> it = PRINTS.iterator(); it.hasNext(); ) {
                Print p = it.next();
                float age = (now - p.born) / life;
                if (age >= 1) { it.remove(); continue; }
                if (p.hoof != hoof || p.pos.distanceToSqr(cam) > 48 * 48) continue;
                int alpha = (int) (200 * (age < 0.6f ? 1 : 1 - (age - 0.6f) / 0.4f));
                int light = LevelRenderer.getLightColor(mc.level, BlockPos.containing(p.pos.add(0, 0.1, 0)));
                float s = (hoof ? 0.16f : 0.22f) * p.size;
                Vec3 f = new Vec3(0, 0, s).yRot(-p.yaw * Mth.DEG_TO_RAD), r = new Vec3(s * 0.6, 0, 0).yRot(-p.yaw * Mth.DEG_TO_RAD);
                PoseStack.Pose pose = ps.last();
                v(vc, pose, p.pos.subtract(r).subtract(f), 0, 1, alpha, light);
                v(vc, pose, p.pos.add(r).subtract(f), 1, 1, alpha, light);
                v(vc, pose, p.pos.add(r).add(f), 1, 0, alpha, light);
                v(vc, pose, p.pos.subtract(r).add(f), 0, 0, alpha, light);
            }
            buf.endBatch(rt);
        }
        ps.popPose();
    }

    private static void v(VertexConsumer vc, PoseStack.Pose pose, Vec3 p, float u, float v, int a, int light) {
        vc.addVertex(pose, (float) p.x, (float) p.y, (float) p.z).setColor(255, 255, 255, a).setUv(u, v)
                .setOverlay(OverlayTexture.NO_OVERLAY).setLight(light).setNormal(pose, 0, 1, 0);
    }
}
