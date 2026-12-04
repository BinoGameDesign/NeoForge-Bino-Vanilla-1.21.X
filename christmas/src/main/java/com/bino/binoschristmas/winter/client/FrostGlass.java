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
import net.minecraft.core.Direction;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.IronBarsBlock;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.phys.Vec3;
import net.neoforged.api.distmarker.Dist;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.fml.common.EventBusSubscriber;
import net.neoforged.neoforge.client.event.RenderLevelStageEvent;
import net.neoforged.neoforge.common.Tags;

import java.util.ArrayList;
import java.util.List;

// Gelo nos cantos do vidro: no frio (e mais com neve) os vidros e paineis de vidro por perto juntam gelo nos cantos,
// devagar; no calor derrete devagar. A textura (textures/winter/frost_glass.png) e desenhada nas duas faces do vidro.
@EventBusSubscriber(modid = WinterGate.MODID, value = Dist.CLIENT)
public final class FrostGlass {
    private FrostGlass() {}

    static final ResourceLocation TEX = Winter.id("textures/winter/frost_glass.png");
    static final int RADIUS = 12, MAX = 900;

    record Face(Vec3 center, Direction dir, double half, BlockPos light) {}
    private static List<Face> faces = new ArrayList<>();
    private static long scanned;
    private static BlockPos scannedAt = BlockPos.ZERO;

    private static void scan(Level level, BlockPos c) {
        List<Face> out = new ArrayList<>();
        for (BlockPos p : BlockPos.betweenClosed(c.offset(-RADIUS, -6, -RADIUS), c.offset(RADIUS, 6, RADIUS))) {
            BlockState s = level.getBlockState(p);
            boolean block = s.is(Tags.Blocks.GLASS_BLOCKS), pane = !block && s.is(Tags.Blocks.GLASS_PANES);
            if (!block && !pane) continue;
            if (!level.getBiome(p).value().coldEnoughToSnow(p) && WinterClient.airColdAt(level, p) < 0.6f) continue;
            for (Direction d : Direction.values()) {
                if (d.getAxis() == Direction.Axis.Y) continue;
                if (pane) {
                    if (!(s.getBlock() instanceof IronBarsBlock)) continue;
                    // painel: so a placa do meio. Ligado no leste/oeste = placa virada para norte/sul (e vice-versa)
                    boolean alongX = s.getValue(IronBarsBlock.EAST) || s.getValue(IronBarsBlock.WEST);
                    boolean alongZ = s.getValue(IronBarsBlock.NORTH) || s.getValue(IronBarsBlock.SOUTH);
                    boolean facesZ = alongX || !alongZ, facesX = alongZ || !alongX;
                    if (d.getAxis() == Direction.Axis.Z ? !facesZ : !facesX) continue;
                    Vec3 cc = Vec3.atCenterOf(p).add(d.getStepX() * 0.07, 0, d.getStepZ() * 0.07);
                    out.add(new Face(cc, d, 0.5, p.relative(d)));
                } else {
                    BlockState n = level.getBlockState(p.relative(d));
                    if (n.is(Tags.Blocks.GLASS_BLOCKS) || n.isSolidRender(level, p.relative(d))) continue;
                    out.add(new Face(Vec3.atCenterOf(p).add(d.getStepX() * 0.503, 0, d.getStepZ() * 0.503), d, 0.5, p.relative(d)));
                }
                if (out.size() >= MAX) break;
            }
            if (out.size() >= MAX) break;
        }
        faces = out;
    }

    @SubscribeEvent
    public static void onRender(RenderLevelStageEvent e) {
        if (e.getStage() != RenderLevelStageEvent.Stage.AFTER_TRANSLUCENT_BLOCKS || !WinterGate.active()) return;
        Minecraft mc = Minecraft.getInstance();
        if (mc.level == null || mc.player == null) return;
        float frost = WinterClient.frost;
        if (frost < 0.03f) { faces = List.of(); return; }
        long now = mc.level.getGameTime();
        if (now - scanned > 40 || mc.player.blockPosition().distManhattan(scannedAt) > 4) {
            scanned = now;
            scannedAt = mc.player.blockPosition();
            scan(mc.level, scannedAt);
        }
        if (faces.isEmpty()) return;
        Vec3 cam = e.getCamera().getPosition();
        PoseStack ps = e.getPoseStack();
        ps.pushPose();
        ps.translate(-cam.x, -cam.y, -cam.z);
        MultiBufferSource.BufferSource buf = mc.renderBuffers().bufferSource();
        RenderType rt = RenderType.entityTranslucent(TEX);
        VertexConsumer vc = buf.getBuffer(rt);
        PoseStack.Pose pose = ps.last();
        int a = (int) (235 * Math.min(1f, frost));
        for (Face f : faces) {
            int light = LevelRenderer.getLightColor(mc.level, f.light);
            Vec3 right = new Vec3(-f.dir.getStepZ(), 0, f.dir.getStepX()).scale(f.half);
            Vec3 up = new Vec3(0, f.half, 0);
            Vec3 c = f.center;
            // as duas faces (de dentro e de fora)
            quad(vc, pose, c.subtract(right).subtract(up), c.add(right).subtract(up), c.add(right).add(up), c.subtract(right).add(up), a, light, f.dir);
            quad(vc, pose, c.add(right).subtract(up), c.subtract(right).subtract(up), c.subtract(right).add(up), c.add(right).add(up), a, light, f.dir.getOpposite());
        }
        buf.endBatch(rt);
        ps.popPose();
    }

    private static void quad(VertexConsumer vc, PoseStack.Pose pose, Vec3 a, Vec3 b, Vec3 c, Vec3 d, int alpha, int light, Direction n) {
        v(vc, pose, a, 0, 1, alpha, light, n); v(vc, pose, b, 1, 1, alpha, light, n);
        v(vc, pose, c, 1, 0, alpha, light, n); v(vc, pose, d, 0, 0, alpha, light, n);
    }

    private static void v(VertexConsumer vc, PoseStack.Pose pose, Vec3 p, float u, float v, int a, int light, Direction n) {
        vc.addVertex(pose, (float) p.x, (float) p.y, (float) p.z).setColor(255, 255, 255, a).setUv(u, v)
                .setOverlay(OverlayTexture.NO_OVERLAY).setLight(light).setNormal(pose, n.getStepX(), n.getStepY(), n.getStepZ());
    }
}
