package com.bino.binoschristmas.hat;

import com.bino.binoschristmas.BinosChristmas;
import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.math.Axis;
import net.minecraft.client.Minecraft;
import net.minecraft.client.model.HeadedModel;
import net.minecraft.client.model.geom.ModelPart;
import net.minecraft.client.renderer.RenderType;
import net.minecraft.client.renderer.entity.LivingEntityRenderer;
import net.minecraft.util.Mth;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.npc.AbstractVillager;
import net.neoforged.api.distmarker.Dist;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.fml.common.EventBusSubscriber;
import net.neoforged.neoforge.client.event.ClientPlayerNetworkEvent;
import net.neoforged.neoforge.client.event.RenderLivingEvent;

import java.util.HashMap;
import java.util.Map;

// Desenha a toca de Natal na cabeca dos aldeoes que desejaram feliz Natal (VillagerHats), enquanto durar.
@EventBusSubscriber(modid = BinosChristmas.MOD_ID, value = Dist.CLIENT)
public final class VillagerHatClient {
    private VillagerHatClient() {}

    private static final Map<Integer, Long> UNTIL = new HashMap<>();
    private static ModelPart hat;

    public static void set(int id, long until) { if (until <= 0) UNTIL.remove(id); else UNTIL.put(id, until); }

    @SubscribeEvent
    public static void onLogout(ClientPlayerNetworkEvent.LoggingOut e) { UNTIL.clear(); com.bino.binoschristmas.client.coat.SnowCoatLayer.clear(); }

    @SubscribeEvent
    public static void onRender(RenderLivingEvent.Post<?, ?> e) {
        LivingEntity le = e.getEntity();
        Long until = UNTIL.get(le.getId());
        if (until == null || !(le instanceof AbstractVillager)) return;
        if (until < le.level().getGameTime()) { UNTIL.remove(le.getId()); return; }
        if (!(e.getRenderer().getModel() instanceof HeadedModel headed) || le.isInvisible()) return;
        if (hat == null) hat = Minecraft.getInstance().getEntityModels().bakeLayer(SantaHatModel.HAT);
        float pt = e.getPartialTick();
        PoseStack ps = e.getPoseStack();
        ps.pushPose();
        // mesmo caminho do desenho do aldeao: corpo girado, tamanho (filhote menor), de cabeca para baixo como os modelos
        ps.mulPose(Axis.YP.rotationDegrees(180f - Mth.rotLerp(pt, le.yBodyRotO, le.yBodyRot)));
        float s = le.getScale() * 0.9375f * le.getAgeScale();
        ps.scale(s, s, s);
        ps.scale(-1f, -1f, 1f);
        ps.translate(0f, -1.501f, 0f);
        headed.getHead().translateAndRotate(ps);
        ps.translate(0f, -2f / 16f, 0f);   // a cabeca do aldeao e 2 px mais alta que a do jogador
        HatSpring.apply(hat, le, pt);
        hat.render(ps, e.getMultiBufferSource().getBuffer(RenderType.entityCutoutNoCull(SantaHatItem.TEXTURE)), e.getPackedLight(),
                LivingEntityRenderer.getOverlayCoords(le, 0f));
        ps.popPose();
    }
}
