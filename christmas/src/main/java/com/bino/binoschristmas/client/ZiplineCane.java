package com.bino.binoschristmas.client;

import com.bino.binoschristmas.BinosChristmas;
import com.bino.binoschristmas.cane.CandyCaneItem;
import com.bino.binoschristmas.client.bb.BBModel;
import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.math.Axis;
import net.minecraft.client.Minecraft;
import net.minecraft.client.renderer.LevelRenderer;
import net.minecraft.client.renderer.MultiBufferSource;
import net.minecraft.client.renderer.texture.OverlayTexture;
import net.minecraft.core.BlockPos;
import net.minecraft.util.Mth;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.phys.Vec3;
import net.neoforged.api.distmarker.Dist;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.fml.common.EventBusSubscriber;
import net.neoforged.neoforge.client.event.RenderLevelStageEvent;

// (07/12) Tirolesa: a bengala doce fica pendurada no fio do pisca-pisca pelo gancho, e o jogador segura a parte de
// baixo com os bracos erguidos. Balanca um pouco com a velocidade. Vale para todo mundo (e aparece em 1a pessoa).
// O modelo e o mesmo da mao (bbmodel/candy_cane_3d): o gancho de dentro fica em x 3,8 / y 16,5 / z 8 do Blockbench.
@EventBusSubscriber(modid = BinosChristmas.MOD_ID, value = Dist.CLIENT)
public final class ZiplineCane {
    private ZiplineCane() {}

    static final float SCALE = 0.85f;                        // tamanho da bengala (1 = o do Blockbench)
    // ponto do modelo que fica no fio. (07/12) x 5,8 (entre o gancho e a haste, antes 3,8): a haste fica quase em cima da
    // cabeca e as maos alcancam (antes ela ficava 0,19 bloco para a esquerda)
    static final float HOOK_X = 5.8f, HOOK_Y = 16.5f, HOOK_Z = 8f;

    // (07/12) brilhinho do especial doce (snowstorm/candy_trail) saindo do gancho enquanto desce
    private static final java.util.Map<Integer, com.bino.binoschristmas.client.snowstorm.Snowstorm.Emitter> TRAILS = new java.util.HashMap<>();

    @SubscribeEvent
    public static void onTick(net.neoforged.neoforge.client.event.ClientTickEvent.Post e) {
        Minecraft mc = Minecraft.getInstance();
        if (mc.level == null) { TRAILS.clear(); return; }
        for (Player p : mc.level.players()) {
            if (!ZiplineClient.riding(p) || !(p.getMainHandItem().getItem() instanceof CandyCaneItem) || TRAILS.containsKey(p.getId())) continue;
            var em = com.bino.binoschristmas.client.snowstorm.Snowstorm.spawn("candy_trail", p.position().add(0, ZiplineClient.HANG, 0));
            if (em == null) continue;
            int id = p.getId();
            em.follow(() -> {
                var l = Minecraft.getInstance().level;
                if (l != null && l.getEntity(id) instanceof Player q && ZiplineClient.riding(q)) return q.position().add(0, ZiplineClient.HANG, 0);
                TRAILS.remove(id);
                return null;
            });
            TRAILS.put(id, em);
        }
    }

    @SubscribeEvent
    public static void onRender(RenderLevelStageEvent e) {
        if (e.getStage() != RenderLevelStageEvent.Stage.AFTER_ENTITIES) return;
        Minecraft mc = Minecraft.getInstance();
        if (mc.level == null) return;
        BBModel cane = BBModel.get("candy_cane_3d");
        if (cane == null) return;
        float pt = e.getPartialTick().getGameTimeDeltaPartialTick(false);
        Vec3 cam = e.getCamera().getPosition();
        PoseStack ps = e.getPoseStack();
        MultiBufferSource.BufferSource buf = mc.renderBuffers().bufferSource();
        for (Player p : mc.level.players()) {
            if (!ZiplineClient.riding(p) || !(p.getMainHandItem().getItem() instanceof CandyCaneItem)) continue;
            Vec3 hook = p.getPosition(pt).add(0, ZiplineClient.HANG, 0);
            if (hook.distanceToSqr(cam) > 96 * 96) continue;
            float yaw = Mth.rotLerp(pt, p.yBodyRotO, p.yBodyRot);
            double speed = p.getDeltaMovement().horizontalDistance();
            float sway = (float) Math.min(12, speed * 15) + Mth.sin((p.tickCount + pt) * 0.4f) * 2f;   // um pouco para tras com a velocidade
            ps.pushPose();
            ps.translate(hook.x - cam.x, hook.y - cam.y, hook.z - cam.z);
            ps.mulPose(Axis.YP.rotationDegrees(-yaw));
            ps.mulPose(Axis.XP.rotationDegrees(-sway));
            ps.scale(SCALE / 16f, SCALE / 16f, SCALE / 16f);
            ps.translate(-HOOK_X, -HOOK_Y, -HOOK_Z);
            cane.render(ps, buf, LevelRenderer.getLightColor(mc.level, BlockPos.containing(hook)), OverlayTexture.NO_OVERLAY);
            ps.popPose();
        }
        buf.endBatch();
    }
}
