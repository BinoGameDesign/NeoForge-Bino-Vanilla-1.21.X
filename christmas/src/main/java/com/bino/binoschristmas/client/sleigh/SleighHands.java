package com.bino.binoschristmas.client.sleigh;

import com.bino.binoschristmas.BinosChristmas;
import com.bino.binoschristmas.sleigh.SleighEntity;
import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.math.Axis;
import net.minecraft.client.Minecraft;
import net.minecraft.client.player.AbstractClientPlayer;
import net.minecraft.client.renderer.entity.player.PlayerRenderer;
import net.minecraft.world.InteractionHand;
import net.neoforged.api.distmarker.Dist;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.fml.common.EventBusSubscriber;
import net.neoforged.neoforge.client.event.RenderHandEvent;

// 1a pessoa dirigindo o treno: as duas maos aparecem na frente, segurando as redeas (balancam com o trote e
// sobem no estalo). Os itens da mao ficam escondidos enquanto dirige.
@EventBusSubscriber(modid = BinosChristmas.MOD_ID, value = Dist.CLIENT)
public final class SleighHands {
    private SleighHands() {}

    @SubscribeEvent
    public static void onHand(RenderHandEvent e) {
        Minecraft mc = Minecraft.getInstance();
        if (mc.player == null || !ReinPose.driving(mc.player)) return;
        e.setCanceled(true);
        if (e.getHand() != InteractionHand.MAIN_HAND) return;
        SleighEntity s = (SleighEntity) mc.player.getVehicle();
        float pt = e.getPartialTick();
        PlayerRenderer r = (PlayerRenderer) mc.getEntityRenderDispatcher().getRenderer(mc.player);
        for (int side = -1; side <= 1; side += 2) arm(e.getPoseStack(), e.getMultiBufferSource(), e.getPackedLight(), mc.player, r, side, ReinPose.lift(mc.player, s, side, pt));
    }

    // mesma conta do braco do jogo (sem balanco de golpe), mais perto do meio e inclinado para a frente
    private static void arm(PoseStack ps, net.minecraft.client.renderer.MultiBufferSource buf, int light, AbstractClientPlayer p, PlayerRenderer r,
                            int side, float lift) {
        float f = side < 0 ? 1f : -1f;   // 1 = braco direito
        ps.pushPose();
        ps.translate(f * 0.56f, -0.74f + lift * 0.22f, -1.05f);   // (24/12) mais longe da camera e mais abertos (estavam enormes e colados)
        ps.mulPose(Axis.XP.rotationDegrees(-10f - lift * 33f));
        ps.mulPose(Axis.YP.rotationDegrees(f * 30f));
        ps.translate(f * -1.0f, 3.6f, 3.5f);
        ps.mulPose(Axis.ZP.rotationDegrees(f * 120f));
        ps.mulPose(Axis.XP.rotationDegrees(200f));
        ps.mulPose(Axis.YP.rotationDegrees(f * -135f));
        ps.translate(f * 5.6f, 0f, 0f);
        if (f > 0) r.renderRightHand(ps, buf, light, p);
        else r.renderLeftHand(ps, buf, light, p);
        ps.popPose();
    }
}
