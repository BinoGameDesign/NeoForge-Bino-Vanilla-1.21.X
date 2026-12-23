package com.bino.binoschristmas.client.krampus;

import com.bino.binoschristmas.krampus.KrampusSnowball;
import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.math.Axis;
import net.minecraft.client.renderer.MultiBufferSource;
import net.minecraft.client.renderer.block.BlockRenderDispatcher;
import net.minecraft.client.renderer.entity.EntityRenderer;
import net.minecraft.client.renderer.entity.EntityRendererProvider;
import net.minecraft.client.renderer.texture.OverlayTexture;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.inventory.InventoryMenu;
import net.minecraft.world.level.block.Blocks;

// Bola de neve gigante: tres blocos de neve cruzados, rolando no ar.
public class KrampusSnowballRenderer extends EntityRenderer<KrampusSnowball> {
    private final BlockRenderDispatcher blocks;
    public KrampusSnowballRenderer(EntityRendererProvider.Context ctx) { super(ctx); blocks = ctx.getBlockRenderDispatcher(); }

    @Override
    public void render(KrampusSnowball e, float yaw, float pt, PoseStack ps, MultiBufferSource buf, int light) {
        float t = e.tickCount + pt;
        ps.pushPose();
        ps.translate(0, 0.55, 0);
        ps.mulPose(Axis.YP.rotationDegrees(t * 9));
        ps.mulPose(Axis.XP.rotationDegrees(t * 21));
        for (int i = 0; i < 3; i++) {
            ps.pushPose();
            if (i == 1) ps.mulPose(Axis.XP.rotationDegrees(45));
            if (i == 2) ps.mulPose(Axis.ZP.rotationDegrees(45));
            ps.scale(0.85f, 0.85f, 0.85f);
            ps.translate(-0.5, -0.5, -0.5);
            blocks.renderSingleBlock(Blocks.SNOW_BLOCK.defaultBlockState(), ps, buf, light, OverlayTexture.NO_OVERLAY);
            ps.popPose();
        }
        ps.popPose();
        super.render(e, yaw, pt, ps, buf, light);
    }

    @Override public ResourceLocation getTextureLocation(KrampusSnowball e) { return InventoryMenu.BLOCK_ATLAS; }
}
