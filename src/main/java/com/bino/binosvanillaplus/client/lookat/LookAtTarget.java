package com.bino.binosvanillaplus.client.lookat;

import com.bino.binosvanillaplus.BinosVanillaMod;
import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.blaze3d.vertex.VertexConsumer;
import com.mojang.blaze3d.vertex.VertexFormat;
import com.mojang.blaze3d.vertex.DefaultVertexFormat;
import net.minecraft.client.Camera;
import net.minecraft.client.Minecraft;
import net.minecraft.client.renderer.RenderType;
import net.minecraft.core.BlockPos;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.Vec3;
import net.minecraft.world.phys.shapes.CollisionContext;
import net.minecraft.world.phys.shapes.VoxelShape;
import net.neoforged.api.distmarker.Dist;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.fml.common.EventBusSubscriber;
import net.neoforged.neoforge.client.event.RenderHighlightEvent;
import net.neoforged.neoforge.client.event.RenderLevelStageEvent;
import org.joml.Matrix4f;
import org.joml.Vector4f;

import java.util.OptionalDouble;

// Alvo do painel "olhando para" (01/12, modelo do Bino):
//  - CONTORNO BRANCO no que se esta olhando enquanto o painel aparece: bloco = as bordas em branco, mais grossas que
//    as pretas do jogo; mob/item/entidade = a silhueta brilhando em branco (o brilho do jogo, MinecraftGlowMixin);
//  - onde o alvo esta na tela (retangulo), para o cartao ficar logo a direita dele.
@EventBusSubscriber(modid = BinosVanillaMod.MOD_ID, value = Dist.CLIENT)
public final class LookAtTarget {
    private LookAtTarget() {}

    private static final Matrix4f PROJ = new Matrix4f(), VIEW = new Matrix4f();
    private static Vec3 camPos = Vec3.ZERO;
    private static boolean haveMats;
    private static AABB box;
    /** a entidade que brilha em branco agora (null = nenhuma) */
    public static Entity glow;

    static void set(AABB b, Entity e) { box = b; glow = e; }
    static void clear() { box = null; glow = null; }

    @SubscribeEvent
    public static void onStage(RenderLevelStageEvent e) {
        if (e.getStage() != RenderLevelStageEvent.Stage.AFTER_ENTITIES) return;
        PROJ.set(e.getProjectionMatrix());
        VIEW.set(e.getModelViewMatrix());
        camPos = e.getCamera().getPosition();
        haveMats = true;
    }

    /** retangulo do alvo na tela (gui): {x0, y0, x1, y1}, ou null */
    static float[] rect(int gw, int gh) {
        if (box == null || !haveMats) return null;
        float x0 = 1e9f, y0 = 1e9f, x1 = -1e9f, y1 = -1e9f;
        Matrix4f m = new Matrix4f(PROJ).mul(VIEW);
        for (int i = 0; i < 8; i++) {
            double x = (i & 1) == 0 ? box.minX : box.maxX, y = (i & 2) == 0 ? box.minY : box.maxY, z = (i & 4) == 0 ? box.minZ : box.maxZ;
            Vector4f v = m.transform(new Vector4f((float) (x - camPos.x), (float) (y - camPos.y), (float) (z - camPos.z), 1f));
            if (v.w <= 0.05f) return null;   // atras da camera
            float sx = (v.x / v.w * 0.5f + 0.5f) * gw, sy = (1f - (v.y / v.w * 0.5f + 0.5f)) * gh;
            x0 = Math.min(x0, sx); y0 = Math.min(y0, sy); x1 = Math.max(x1, sx); y1 = Math.max(y1, sy);
        }
        return new float[]{x0, y0, x1, y1};
    }

    // ---- bloco: bordas brancas e grossas no lugar das pretas
    @SubscribeEvent
    public static void onHighlight(RenderHighlightEvent.Block e) {
        Minecraft mc = Minecraft.getInstance();
        if (box == null || glow != null || mc.level == null || !LookAtHud.visibleNow()) return;
        BlockPos pos = e.getTarget().getBlockPos();
        BlockState state = mc.level.getBlockState(pos);
        if (state.isAir()) return;
        Camera cam = e.getCamera();
        VoxelShape shape = state.getShape(mc.level, pos, CollisionContext.of(cam.getEntity()));
        Vec3 c = cam.getPosition();
        PoseStack.Pose last = e.getPoseStack().last();
        VertexConsumer vc = e.getMultiBufferSource().getBuffer(Lines.THICK);
        double ox = pos.getX() - c.x, oy = pos.getY() - c.y, oz = pos.getZ() - c.z;
        shape.forAllEdges((ax, ay, az, bx, by, bz) -> {
            float nx = (float) (bx - ax), ny = (float) (by - ay), nz = (float) (bz - az);
            float l = (float) Math.sqrt(nx * nx + ny * ny + nz * nz);
            if (l < 1e-5f) return;
            nx /= l; ny /= l; nz /= l;
            vc.addVertex(last, (float) (ax + ox), (float) (ay + oy), (float) (az + oz)).setColor(1f, 1f, 1f, 0.95f).setNormal(last, nx, ny, nz);
            vc.addVertex(last, (float) (bx + ox), (float) (by + oy), (float) (bz + oz)).setColor(1f, 1f, 1f, 0.95f).setNormal(last, nx, ny, nz);
        });
        e.setCanceled(true);
    }

    /** linhas como as do contorno do jogo, so que mais grossas (acesso as partes protegidas do RenderType) */
    static final class Lines extends RenderType {
        private Lines(String n, VertexFormat f, VertexFormat.Mode m, int s, boolean a, boolean b, Runnable c, Runnable d) { super(n, f, m, s, a, b, c, d); }

        static final RenderType THICK = create("binosvanillaplus_lookat_lines", DefaultVertexFormat.POSITION_COLOR_NORMAL,
                VertexFormat.Mode.LINES, 1536, false, false,
                RenderType.CompositeState.builder()
                        .setShaderState(RENDERTYPE_LINES_SHADER)
                        .setLineState(new LineStateShard(OptionalDouble.of(3.5)))
                        .setLayeringState(VIEW_OFFSET_Z_LAYERING)
                        .setTransparencyState(TRANSLUCENT_TRANSPARENCY)
                        .setOutputState(ITEM_ENTITY_TARGET)
                        .setWriteMaskState(COLOR_DEPTH_WRITE)
                        .setCullState(NO_CULL)
                        .createCompositeState(false));
    }
}
