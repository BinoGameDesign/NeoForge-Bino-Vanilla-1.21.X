package com.bino.binoschristmas.client.bb;

import com.bino.binoschristmas.cane.CandyBallEntity;
import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.math.Axis;
import net.minecraft.client.renderer.MultiBufferSource;
import net.minecraft.client.renderer.entity.EntityRenderer;
import net.minecraft.client.renderer.entity.EntityRendererProvider;
import net.minecraft.client.renderer.texture.OverlayTexture;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.inventory.InventoryMenu;

// Bola doce da bengala (04/12): modelo do Bino em bbmodel/candy_ball.bbmodel (Java Block, centro em 8, 8, 8), girando
// no voo e sempre bem iluminada. Antes era o item bola de neve aumentado.
public class CandyBallRenderer extends EntityRenderer<CandyBallEntity> {
    static final float SCALE = 0.4f;   // 16 px do Blockbench = 0,4 bloco (07/12: era 1,1, grande demais)

    public CandyBallRenderer(EntityRendererProvider.Context ctx) { super(ctx); }

    @Override
    public void render(CandyBallEntity e, float yaw, float pt, PoseStack ps, MultiBufferSource buf, int light) {
        BBModel m = BBModel.get("candy_ball");
        if (m != null) {
            float t = e.tickCount + pt;
            ps.pushPose();
            ps.translate(0, 0.1, 0);
            ps.mulPose(Axis.YP.rotationDegrees(t * 17f));
            ps.mulPose(Axis.XP.rotationDegrees(t * 23f));
            float s = (e.getOwner() instanceof com.bino.binoschristmas.krampus.KrampusEntity ? 1.1f : SCALE) / 16f;   // (23/12) a do Krampus e enorme
            ps.scale(s, s, s);
            ps.translate(-8, -8, -8);
            m.render(ps, buf, 0xF000F0, OverlayTexture.NO_OVERLAY);
            ps.popPose();
        }
        super.render(e, yaw, pt, ps, buf, light);
    }

    @Override
    public ResourceLocation getTextureLocation(CandyBallEntity e) { return InventoryMenu.BLOCK_ATLAS; }
}
