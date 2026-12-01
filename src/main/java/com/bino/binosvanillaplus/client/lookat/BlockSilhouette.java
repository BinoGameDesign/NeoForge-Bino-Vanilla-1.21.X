package com.bino.binosvanillaplus.client.lookat;

import com.bino.binosvanillaplus.BinosVanillaMod;
import com.mojang.blaze3d.pipeline.RenderTarget;
import com.mojang.blaze3d.pipeline.TextureTarget;
import com.mojang.blaze3d.systems.RenderSystem;
import com.mojang.blaze3d.vertex.BufferBuilder;
import com.mojang.blaze3d.vertex.DefaultVertexFormat;
import com.mojang.blaze3d.vertex.MeshData;
import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.blaze3d.vertex.Tesselator;
import com.mojang.blaze3d.vertex.VertexBuffer;
import com.mojang.blaze3d.vertex.VertexFormat;
import com.mojang.blaze3d.vertex.VertexSorting;
import net.minecraft.client.Minecraft;
import net.minecraft.client.renderer.LightTexture;
import net.minecraft.client.renderer.MultiBufferSource;
import net.minecraft.client.renderer.ShaderInstance;
import net.minecraft.client.renderer.texture.OverlayTexture;
import net.minecraft.core.BlockPos;
import net.minecraft.world.level.block.RenderShape;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.phys.Vec3;
import net.neoforged.neoforge.client.model.data.ModelData;
import org.joml.Matrix4f;
import org.joml.Matrix4fStack;
import org.lwjgl.opengl.GL11;

// Silhueta de verdade do bloco olhado (01/12, pedido do Bino: "a grama ficou quadrada"). O modelo do bloco e' desenhado
// sozinho numa mascara do tamanho da tela (com os buracos da textura: grama, flores, folhas...) e um shader
// (lookat_edge) pinta de branco so a faixa logo FORA dela. Fica por cima de tudo (como o contorno antigo).
// Blocos sem modelo (bau, placa...) voltam para o contorno da caixa (LookAtHud.outline).
public final class BlockSilhouette {
    private BlockSilhouette() {}

    public static ShaderInstance edge;   // registrado em MapClientEvents
    private static TextureTarget mask;
    private static VertexBuffer quad;
    private static boolean failed;

    /** desenha; false = nao deu (use o contorno da caixa) */
    static boolean draw(Minecraft mc) {
        BlockState state = LookAtTarget.blockState;
        BlockPos pos = LookAtTarget.blockPos;
        if (failed || edge == null || state == null || pos == null || state.getRenderShape() != RenderShape.MODEL) return false;
        RenderTarget main = mc.getMainRenderTarget();
        Matrix4f oldProj = new Matrix4f(RenderSystem.getProjectionMatrix());
        VertexSorting oldSort = RenderSystem.getVertexSorting();
        Matrix4fStack mv = RenderSystem.getModelViewStack();
        boolean pushed = false;
        try {
            int w = main.width, h = main.height;
            if (mask == null) mask = new TextureTarget(w, h, true, Minecraft.ON_OSX);
            else if (mask.width != w || mask.height != h) mask.resize(w, h, Minecraft.ON_OSX);
            mask.setClearColor(0f, 0f, 0f, 0f);
            mask.clear(Minecraft.ON_OSX);
            mask.bindWrite(true);
            // ---- o bloco sozinho na mascara, com a camera do mundo
            RenderSystem.setProjectionMatrix(new Matrix4f(LookAtTarget.proj()), VertexSorting.DISTANCE_TO_ORIGIN);
            mv.pushMatrix();
            pushed = true;
            mv.identity();
            RenderSystem.applyModelViewMatrix();
            Vec3 c = LookAtTarget.cam();
            PoseStack ps = new PoseStack();
            ps.mulPose(LookAtTarget.view());
            ps.translate(pos.getX() - c.x, pos.getY() - c.y, pos.getZ() - c.z);
            MultiBufferSource.BufferSource src = mc.renderBuffers().bufferSource();
            src.endBatch();
            mc.getBlockRenderer().renderSingleBlock(state, ps, src, LightTexture.FULL_BRIGHT, OverlayTexture.NO_OVERLAY,
                    ModelData.EMPTY, null);
            src.endBatch();
            mv.popMatrix();
            pushed = false;
            RenderSystem.applyModelViewMatrix();
            RenderSystem.setProjectionMatrix(oldProj, oldSort);
            main.bindWrite(true);
            // ---- a faixa de fora, por cima da tela
            if (quad == null) {
                BufferBuilder bb = Tesselator.getInstance().begin(VertexFormat.Mode.QUADS, DefaultVertexFormat.POSITION);
                bb.addVertex(-1f, -1f, 0f); bb.addVertex(1f, -1f, 0f); bb.addVertex(1f, 1f, 0f); bb.addVertex(-1f, 1f, 0f);
                MeshData md = bb.build();
                quad = new VertexBuffer(VertexBuffer.Usage.STATIC);
                quad.bind();
                if (md != null) quad.upload(md);
                VertexBuffer.unbind();
            }
            double gs = mc.getWindow().getGuiScale();
            RenderSystem.disableDepthTest();
            RenderSystem.depthMask(false);
            RenderSystem.enableBlend();
            RenderSystem.defaultBlendFunc();
            edge.setSampler("Mask", mask.getColorTextureId());
            edge.safeGetUniform("Px").set(1f / w, 1f / h);
            edge.safeGetUniform("Radius").set((float) Math.max(2.0, gs * 1.2));   // (01/12) meio-termo entre a 1a e a 2a versao
            quad.bind();
            quad.drawWithShader(new Matrix4f(), new Matrix4f(), edge);
            VertexBuffer.unbind();
            RenderSystem.depthMask(true);
            RenderSystem.enableDepthTest();
            return true;
        } catch (Throwable t) {
            failed = true;
            BinosVanillaMod.LOGGER.error("Silhueta do bloco olhado falhou; usando o contorno da caixa", t);
            if (pushed) { mv.popMatrix(); RenderSystem.applyModelViewMatrix(); }
            RenderSystem.setProjectionMatrix(oldProj, oldSort);
            main.bindWrite(true);
            return false;
        }
    }
}
