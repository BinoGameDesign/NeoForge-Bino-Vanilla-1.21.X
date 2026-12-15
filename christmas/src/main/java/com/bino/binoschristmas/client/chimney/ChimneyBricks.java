package com.bino.binoschristmas.client.chimney;

import com.bino.binoschristmas.BinosChristmas;
import com.bino.binoschristmas.chimney.ChimneyBuild;
import com.bino.binoschristmas.client.bb.BBModel;
import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.math.Axis;
import java.util.ArrayList;
import java.util.List;
import net.minecraft.client.Minecraft;
import net.minecraft.client.renderer.LevelRenderer;
import net.minecraft.client.renderer.MultiBufferSource;
import net.minecraft.client.renderer.texture.OverlayTexture;
import net.minecraft.core.BlockPos;
import net.minecraft.core.particles.ParticleTypes;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.util.Mth;
import net.minecraft.world.phys.Vec3;
import net.neoforged.api.distmarker.Dist;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.fml.common.EventBusSubscriber;
import net.neoforged.neoforge.client.event.RenderLevelStageEvent;

// (15/12, pedido do Bino) Montagem da chamine: tijolinhos (bbmodel/chimney_brick.bbmodel, do Bino editar) voam do
// jogador ate o lugar de cada fileira da peca, girando num arco, um logo depois do outro. Quando o ultimo chega, o
// servidor poe o bloco de verdade (ChimneyBuild, PIECE_TICKS depois). So desenho, no cliente.
@EventBusSubscriber(modid = BinosChristmas.MOD_ID, value = Dist.CLIENT)
public final class ChimneyBricks {
    private ChimneyBricks() {}

    static final ResourceLocation TEX = BinosChristmas.id("textures/entity/chimney_brick.png");
    static final int FLY = 10;   // ticks de voo de cada tijolo

    // tijolo: lugar final (dentro do bloco, em pixels) e giro em Y (0 = comprido em X)
    record Slot(float x, float y, float z, float yaw) {}
    record Piece(BlockPos pos, Vec3 from, List<Slot> slots, long start, float seed) {}
    private static final List<Piece> PIECES = new ArrayList<>();

    public static void start(ChimneyBuild.PieceAnim m) {
        var mc = Minecraft.getInstance();
        if (mc.level == null) return;
        PIECES.add(new Piece(m.pos(), new Vec3(m.fx(), m.fy(), m.fz()), slots(m.top()), mc.level.getGameTime(), mc.level.random.nextFloat() * 100));
    }

    // fileiras: 2 tijolos por fileira, cada fileira num lado (norte, leste, sul, oeste...), como o tubo de verdade
    static List<Slot> slots(boolean top) {
        List<Slot> out = new ArrayList<>();
        int courses = top ? 6 : 8;
        for (int k = 0; k < courses; k++) ring(out, 0.25f + 2 * k, 3f, k);
        if (top) { ring(out, 10.5f, 3.5f, 0); ring(out, 10.5f, 3.5f, 2); ring(out, 12f, 4.2f, 1); ring(out, 12f, 4.2f, 3); }
        return out;
    }

    private static void ring(List<Slot> out, float y, float r, int side) {
        for (int s = -1; s <= 1; s += 2) {
            switch (side % 4) {
                case 0 -> out.add(new Slot(8 + s * 2f, y, 8 - r, 0));
                case 1 -> out.add(new Slot(8 + r, y, 8 + s * 2f, 90));
                case 2 -> out.add(new Slot(8 + s * 2f, y, 8 + r, 0));
                default -> out.add(new Slot(8 - r, y, 8 + s * 2f, 90));
            }
        }
    }

    @SubscribeEvent
    public static void onRender(RenderLevelStageEvent e) {
        if (PIECES.isEmpty() || e.getStage() != RenderLevelStageEvent.Stage.AFTER_ENTITIES) return;
        var mc = Minecraft.getInstance();
        if (mc.level == null) { PIECES.clear(); return; }
        BBModel model = BBModel.get("chimney_brick");
        float pt = e.getPartialTick().getGameTimeDeltaPartialTick(false);
        double now = mc.level.getGameTime() + pt;
        Vec3 cam = e.getCamera().getPosition();
        PoseStack ps = e.getPoseStack();
        MultiBufferSource.BufferSource buf = mc.renderBuffers().bufferSource();
        PIECES.removeIf(p -> now > p.start + ChimneyBuild.PIECE_TICKS + 3);
        for (Piece p : PIECES) {
            int n = p.slots.size();
            float stagger = (ChimneyBuild.PIECE_TICKS - FLY - 2) / (float) Math.max(1, n - 1);
            for (int i = 0; i < n; i++) {
                double t = (now - p.start - i * stagger) / FLY;
                if (t < 0) continue;
                boolean landed = t >= 1;
                t = Math.min(1, t);
                Slot sl = p.slots.get(i);
                Vec3 to = new Vec3(p.pos.getX() + sl.x / 16.0, p.pos.getY() + sl.y / 16.0, p.pos.getZ() + sl.z / 16.0);
                double e1 = 1 - (1 - t) * (1 - t);   // chega devagarinho
                Vec3 at = p.from.lerp(to, e1).add(0, Math.sin(t * Math.PI) * (1.0 + 0.15 * (i % 3)), 0);
                if (landed && t == 1 && now - p.start - i * stagger < FLY + 1 && mc.level.random.nextInt(3) == 0)
                    mc.level.addParticle(ParticleTypes.POOF, to.x, to.y + 0.05, to.z, 0, 0.01, 0);
                if (model == null) continue;
                int light = LevelRenderer.getLightColor(mc.level, BlockPos.containing(at));
                ps.pushPose();
                ps.translate(at.x - cam.x, at.y - cam.y, at.z - cam.z);
                ps.mulPose(Axis.YP.rotationDegrees(sl.yaw));
                float spin = (float) ((1 - t) * (1 - t)) * 540f;   // gira no ar e assenta reto
                ps.mulPose(Axis.XP.rotationDegrees(spin + p.seed * i % 360 * (float) (1 - t)));
                ps.mulPose(Axis.ZP.rotationDegrees(spin * 0.6f));
                ps.scale(1 / 16f, 1 / 16f, 1 / 16f);
                ps.translate(-8, 0, -8);   // o BBModel desenha entidades no meio do bloco (8, 0, 8)
                model.renderAs(ps, buf, light, OverlayTexture.NO_OVERLAY, TEX, 0xFFFFFFFF, null);
                ps.popPose();
            }
        }
        buf.endBatch();
    }
}
