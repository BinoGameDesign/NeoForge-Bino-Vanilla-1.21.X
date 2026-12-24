package com.bino.binoschristmas.hat;

import com.bino.binoschristmas.BinosChristmas;
import com.mojang.blaze3d.vertex.PoseStack;
import net.minecraft.client.Minecraft;
import net.minecraft.client.model.EntityModel;
import net.minecraft.client.model.HeadedModel;
import net.minecraft.client.model.geom.ModelPart;
import net.minecraft.client.renderer.MultiBufferSource;
import net.minecraft.client.renderer.RenderType;
import net.minecraft.client.renderer.entity.LivingEntityRenderer;
import net.minecraft.client.renderer.entity.RenderLayerParent;
import net.minecraft.client.renderer.entity.layers.RenderLayer;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.LivingEntity;
import net.neoforged.api.distmarker.Dist;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.fml.common.EventBusSubscriber;
import net.neoforged.neoforge.client.event.ClientPlayerNetworkEvent;
import net.neoforged.neoforge.client.event.EntityRenderersEvent;

import java.util.HashMap;
import java.util.List;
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

    // camada do proprio desenho do aldeao: ja vem na posicao certa (dormindo na cama, morrendo, filhote)
    @SubscribeEvent
    @SuppressWarnings({"unchecked", "rawtypes"})
    public static void add(EntityRenderersEvent.AddLayers e) {
        for (EntityType<?> type : List.of(EntityType.VILLAGER, EntityType.WANDERING_TRADER))
            if (e.getRenderer((EntityType) type) instanceof LivingEntityRenderer lr && lr.getModel() instanceof HeadedModel)
                lr.addLayer(new Layer(lr));
    }

    private static final class Layer<T extends LivingEntity, M extends EntityModel<T> & HeadedModel> extends RenderLayer<T, M> {
        Layer(RenderLayerParent<T, M> parent) { super(parent); }

        @Override
        public void render(PoseStack ps, MultiBufferSource buf, int light, T le, float limbSwing, float limbAmount,
                           float partial, float age, float headYaw, float headPitch) {
            Long until = UNTIL.get(le.getId());
            if (until == null) return;
            if (until < le.level().getGameTime()) { UNTIL.remove(le.getId()); return; }
            if (le.isInvisible()) return;
            if (hat == null) hat = Minecraft.getInstance().getEntityModels().bakeLayer(SantaHatModel.HAT);
            ps.pushPose();
            getParentModel().getHead().translateAndRotate(ps);
            ps.translate(0f, -2f / 16f, 0f);   // a cabeca do aldeao e 2 px mais alta que a do jogador
            HatSpring.apply(hat, le, partial);
            hat.render(ps, buf.getBuffer(RenderType.entityCutoutNoCull(SantaHatItem.TEXTURE)), light,
                    LivingEntityRenderer.getOverlayCoords(le, 0f));
            ps.popPose();
        }
    }
}
