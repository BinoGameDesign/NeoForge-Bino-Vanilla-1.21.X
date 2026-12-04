package com.bino.binoschristmas.client;

import com.bino.binoschristmas.BinosChristmas;
import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.math.Axis;
import net.minecraft.client.Minecraft;
import net.minecraft.client.renderer.entity.LivingEntityRenderer;
import net.minecraft.core.particles.ParticleTypes;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.util.Mth;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.LivingEntity;
import net.neoforged.api.distmarker.Dist;
import net.neoforged.bus.api.EventPriority;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.fml.common.EventBusSubscriber;
import net.neoforged.neoforge.client.event.ClientPlayerNetworkEvent;
import net.neoforged.neoforge.client.event.RenderLivingEvent;

import java.util.HashMap;
import java.util.Map;

// Desenha quem virou biscoito de gengibre: o mob some e no lugar aparece o biscoito (GingerbreadModel) do tamanho dele.
@EventBusSubscriber(modid = BinosChristmas.MOD_ID, value = Dist.CLIENT)
public final class GingerClient {
    private GingerClient() {}

    public static final ResourceLocation TEX = BinosChristmas.id("textures/entity/gingerbread.png");
    private static final Map<Integer, Long> UNTIL = new HashMap<>();   // id da entidade -> ate quando (tempo do mundo)
    private static GingerbreadModel model;

    static void sync(int id, int ticks) {
        Minecraft mc = Minecraft.getInstance();
        if (mc.level == null) return;
        if (ticks <= 0) UNTIL.remove(id);
        else UNTIL.put(id, mc.level.getGameTime() + ticks);
        Entity e = mc.level.getEntity(id);
        if (e != null) for (int i = 0; i < 8; i++)
            mc.level.addParticle(ParticleTypes.SNOWFLAKE, e.getRandomX(0.6), e.getRandomY(), e.getRandomZ(0.6), 0, 0.03, 0);
    }

    public static boolean is(Entity e) {
        Long t = UNTIL.get(e.getId());
        if (t == null) return false;
        if (t < e.level().getGameTime()) { UNTIL.remove(e.getId()); return false; }
        return true;
    }

    @SubscribeEvent
    public static void onLogout(ClientPlayerNetworkEvent.LoggingOut e) { UNTIL.clear(); }

    @SubscribeEvent(priority = EventPriority.LOW)
    public static void onRender(RenderLivingEvent.Pre<?, ?> e) {
        LivingEntity le = e.getEntity();
        if (!is(le)) return;
        e.setCanceled(true);
        if (model == null) model = new GingerbreadModel(Minecraft.getInstance().getEntityModels().bakeLayer(GingerbreadModel.LAYER));
        float pt = e.getPartialTick();
        PoseStack ps = e.getPoseStack();
        ps.pushPose();
        float yaw = Mth.rotLerp(pt, le.yBodyRotO, le.yBodyRot);
        ps.mulPose(Axis.YP.rotationDegrees(180f - yaw));
        float s = Math.max(0.55f, le.getBbHeight() / 1.5f);   // o biscoito tem 1,5 bloco de altura no modelo
        ps.scale(s, s, s);
        ps.scale(-1f, -1f, 1f);
        ps.translate(0f, -1.501f, 0f);
        float swing = le.walkAnimation.position(pt), amount = le.walkAnimation.speed(pt);
        model.setupAnim(le, swing, Math.min(1f, amount), le.tickCount + pt, 0f, 0f);
        model.renderToBuffer(ps, e.getMultiBufferSource().getBuffer(model.renderType(TEX)), e.getPackedLight(),
                LivingEntityRenderer.getOverlayCoords(le, 0f), -1);
        ps.popPose();
    }
}
