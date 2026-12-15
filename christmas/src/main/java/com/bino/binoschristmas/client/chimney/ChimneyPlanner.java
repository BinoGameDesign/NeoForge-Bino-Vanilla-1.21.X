package com.bino.binoschristmas.client.chimney;

import com.bino.binoschristmas.BinosChristmas;
import com.bino.binoschristmas.ChristmasRegistry;
import com.bino.binoschristmas.chimney.ChimneyBuild;
import com.bino.binoschristmas.chimney.FireplaceBlock;
import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.blaze3d.vertex.VertexConsumer;
import net.minecraft.client.Minecraft;
import net.minecraft.client.renderer.MultiBufferSource;
import net.minecraft.client.renderer.RenderType;
import net.minecraft.client.renderer.texture.OverlayTexture;
import net.minecraft.client.resources.model.BakedModel;
import net.minecraft.core.BlockPos;
import net.minecraft.network.chat.Component;
import net.minecraft.util.RandomSource;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.phys.BlockHitResult;
import net.minecraft.world.phys.HitResult;
import net.minecraft.world.phys.Vec3;
import net.neoforged.api.distmarker.Dist;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.fml.common.EventBusSubscriber;
import net.neoforged.neoforge.client.event.ClientTickEvent;
import net.neoforged.neoforge.client.event.InputEvent;
import net.neoforged.neoforge.client.event.RenderLevelStageEvent;
import net.neoforged.neoforge.client.model.data.ModelData;
import net.neoforged.neoforge.network.PacketDistributor;

// (15/12, pedido do Bino) Projeto da chamine: depois de colocar a lareira (ou agachado + mao vazia nela), aparece em
// cima o "schematic" azul dos tubos e do topo. Rodinha do mouse sobe/desce a altura; clique direito na lareira monta;
// agachar ou se afastar cancela. Peca que bateria em algum bloco aparece vermelha (e nao deixa montar).
@EventBusSubscriber(modid = BinosChristmas.MOD_ID, value = Dist.CLIENT)
public final class ChimneyPlanner {
    private ChimneyPlanner() {}

    private static BlockPos fireplace;
    private static int height = ChimneyBuild.DEFAULT;
    private static boolean wasSneaking;

    public static void start(BlockPos pos) {
        fireplace = pos.immutable();
        var p = Minecraft.getInstance().player;
        wasSneaking = p != null && p.isShiftKeyDown();
        hint();
    }

    public static void stop() { fireplace = null; }

    private static boolean blocked() {
        var level = Minecraft.getInstance().level;
        for (int i = 1; i <= height + 1; i++) if (!ChimneyBuild.free(level, fireplace.above(i))) return true;
        return false;
    }

    private static void hint() {
        var p = Minecraft.getInstance().player;
        if (p != null && fireplace != null)
            p.displayClientMessage(Component.translatable(blocked() ? "chimney.binoschristmas.plan.blocked" : "chimney.binoschristmas.plan", height), true);
    }

    @SubscribeEvent
    public static void onTick(ClientTickEvent.Post e) {
        var mc = Minecraft.getInstance();
        if (fireplace == null) return;
        if (mc.player == null || mc.level == null || !(mc.level.getBlockState(fireplace).getBlock() instanceof FireplaceBlock)
                || ChimneyBuild.hasChimney(mc.level, fireplace) || mc.player.distanceToSqr(fireplace.getCenter()) > 16 * 16) { stop(); return; }
        boolean sneak = mc.player.isShiftKeyDown();
        if (sneak && !wasSneaking) {   // agachou: cancela
            stop();
            mc.player.displayClientMessage(Component.translatable("chimney.binoschristmas.plan.cancel"), true);
            return;
        }
        wasSneaking = sneak;
        if (mc.player.tickCount % 20 == 0) hint();
    }

    // rodinha do mouse: altura
    @SubscribeEvent
    public static void onScroll(InputEvent.MouseScrollingEvent e) {
        var mc = Minecraft.getInstance();
        if (fireplace == null || mc.screen != null || mc.player == null) return;
        int d = e.getScrollDeltaY() > 0 ? 1 : e.getScrollDeltaY() < 0 ? -1 : 0;
        if (d == 0) return;
        height = Math.max(ChimneyBuild.MIN, Math.min(ChimneyBuild.MAX, height + d));
        e.setCanceled(true);   // nao troca o item da mao
        hint();
    }

    // clique direito na lareira: monta
    @SubscribeEvent
    public static void onUse(InputEvent.InteractionKeyMappingTriggered e) {
        var mc = Minecraft.getInstance();
        if (fireplace == null || !e.isUseItem() || mc.hitResult == null || mc.hitResult.getType() != HitResult.Type.BLOCK) return;
        BlockPos hit = ((BlockHitResult) mc.hitResult).getBlockPos();
        if (!hit.equals(fireplace) && !(hit.getX() == fireplace.getX() && hit.getZ() == fireplace.getZ() && hit.getY() > fireplace.getY())) return;
        e.setCanceled(true);
        e.setSwingHand(true);
        if (blocked()) { hint(); return; }
        PacketDistributor.sendToServer(new ChimneyBuild.Build(fireplace, height));
        stop();
    }

    // desenho: tubos e topo em azul translucido (vermelho onde bate em bloco)
    @SubscribeEvent
    public static void onRender(RenderLevelStageEvent e) {
        if (fireplace == null || e.getStage() != RenderLevelStageEvent.Stage.AFTER_TRANSLUCENT_BLOCKS) return;
        var mc = Minecraft.getInstance();
        PoseStack ps = e.getPoseStack();
        Vec3 cam = e.getCamera().getPosition();
        MultiBufferSource.BufferSource buf = mc.renderBuffers().bufferSource();
        VertexConsumer base = buf.getBuffer(RenderType.translucent());
        float pulse = 0.38f + 0.1f * (float) Math.sin((mc.level.getGameTime() + e.getPartialTick().getGameTimeDeltaPartialTick(false)) * 0.15);
        for (int i = 1; i <= height + 1; i++) {
            BlockPos p = fireplace.above(i);
            BlockState st = (i <= height ? ChristmasRegistry.CHIMNEY_PIPE.get() : ChristmasRegistry.CHIMNEY_TOP.get()).defaultBlockState();
            boolean bad = !ChimneyBuild.free(mc.level, p);
            BakedModel model = mc.getBlockRenderer().getBlockModel(st);
            ps.pushPose();
            ps.translate(p.getX() - cam.x, p.getY() - cam.y, p.getZ() - cam.z);
            VertexConsumer vc = new Tint(base, bad ? 255 : 90, bad ? 70 : 170, bad ? 70 : 255, (int) (255 * pulse));
            mc.getBlockRenderer().getModelRenderer().renderModel(ps.last(), vc, st, model, 1f, 1f, 1f, 0xF000F0, OverlayTexture.NO_OVERLAY,
                    ModelData.EMPTY, RenderType.translucent());
            ps.popPose();
        }
        buf.endBatch(RenderType.translucent());
    }

    // pinta tudo de uma cor so, meio transparente (o "papel azul" do projeto)
    record Tint(VertexConsumer d, int r, int g, int b, int a) implements VertexConsumer {
        @Override public VertexConsumer addVertex(float x, float y, float z) { d.addVertex(x, y, z); return this; }
        @Override public VertexConsumer setColor(int r0, int g0, int b0, int a0) { d.setColor(r * r0 / 255, g * g0 / 255, b * b0 / 255, a); return this; }
        @Override public VertexConsumer setUv(float u, float v) { d.setUv(u, v); return this; }
        @Override public VertexConsumer setUv1(int u, int v) { d.setUv1(u, v); return this; }
        @Override public VertexConsumer setUv2(int u, int v) { d.setUv2(u, v); return this; }
        @Override public VertexConsumer setNormal(float x, float y, float z) { d.setNormal(x, y, z); return this; }
    }
}
