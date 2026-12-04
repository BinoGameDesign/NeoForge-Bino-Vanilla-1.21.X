package com.bino.binoschristmas.client;

import com.bino.binoschristmas.BinosChristmas;
import com.bino.binoschristmas.cane.ChristmasPayloads.CableClick;
import com.bino.binoschristmas.lights.Catenary;
import com.bino.binoschristmas.lights.LightsKnotEntity;
import com.bino.binoschristmas.lights.LightsServer;
import net.minecraft.client.Minecraft;
import net.minecraft.client.player.LocalPlayer;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.phys.HitResult;
import net.minecraft.world.phys.Vec3;
import net.neoforged.api.distmarker.Dist;
import net.neoforged.bus.api.EventPriority;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.fml.common.EventBusSubscriber;
import net.neoforged.neoforge.client.event.InputEvent;
import net.neoforged.neoforge.network.PacketDistributor;

// Clique direito olhando para o FIO do pisca-pisca (nao precisa acertar o no, que e pequeno):
//   com corante: pinta aquele cabo (preto volta ao colorido)
//   agachado e com a mao vazia: troca o jeito de piscar
@EventBusSubscriber(modid = BinosChristmas.MOD_ID, value = Dist.CLIENT)
public final class LightsClient {
    private LightsClient() {}

    static final double REACH = 5.0;

    @SubscribeEvent(priority = EventPriority.HIGH)
    public static void onClick(InputEvent.InteractionKeyMappingTriggered e) {
        Minecraft mc = Minecraft.getInstance();
        LocalPlayer p = mc.player;
        if (p == null || !e.isUseItem() || e.getHand() != InteractionHand.MAIN_HAND) return;
        boolean paint = LightsServer.dyeColor(p.getMainHandItem()) >= 0;
        boolean cycle = p.getMainHandItem().isEmpty() && p.isShiftKeyDown();
        if (!paint && !cycle) return;
        if (mc.hitResult != null && mc.hitResult.getType() == HitResult.Type.ENTITY) return;   // mirando o no: o proprio no cuida
        Vec3 eye = p.getEyePosition(), dir = p.getLookAngle();
        double limit = mc.hitResult != null && mc.hitResult.getType() == HitResult.Type.BLOCK ? mc.hitResult.getLocation().distanceTo(eye) + 0.3 : REACH;
        LightsKnotEntity best = null;
        int bestLink = -1;
        double bestD = 0.4;
        for (LightsKnotEntity k : p.level().getEntitiesOfClass(LightsKnotEntity.class, p.getBoundingBox().inflate(LightsKnotEntity.MAX_LENGTH + 4))) {
            for (int i = 0; i < k.curves().size(); i++) {
                Catenary c = k.curves().get(i);
                double[] r = c.closestToRay(eye, dir, Math.min(limit, REACH));
                if (r != null && r[0] < bestD) { bestD = r[0]; best = k; bestLink = i; }
            }
        }
        if (best == null) return;
        PacketDistributor.sendToServer(new CableClick(best.getId(), bestLink, paint));
        e.setCanceled(true);
        e.setSwingHand(true);
    }
}
