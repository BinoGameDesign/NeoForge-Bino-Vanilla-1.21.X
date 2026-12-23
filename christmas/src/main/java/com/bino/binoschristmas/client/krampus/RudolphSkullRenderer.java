package com.bino.binoschristmas.client.krampus;

import com.bino.binoschristmas.client.bb.BBModel;
import com.bino.binoschristmas.krampus.RudolphSkullBlock;
import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.math.Axis;
import net.minecraft.client.renderer.MultiBufferSource;
import net.minecraft.client.renderer.blockentity.BlockEntityRenderer;
import net.minecraft.client.renderer.blockentity.BlockEntityRendererProvider;

// O cranio do Rudolph no chao: o mesmo .bbmodel do item, virado para quem colocou.
public class RudolphSkullRenderer implements BlockEntityRenderer<RudolphSkullBlock.Entity> {
    public RudolphSkullRenderer(BlockEntityRendererProvider.Context ctx) {}

    @Override
    public void render(RudolphSkullBlock.Entity e, float pt, PoseStack ps, MultiBufferSource buf, int light, int overlay) {
        BBModel m = BBModel.get("rudolph_skull_3d");
        if (m == null) return;
        ps.pushPose();
        ps.translate(0.5, 0, 0.5);
        ps.mulPose(Axis.YP.rotationDegrees(-e.getBlockState().getValue(RudolphSkullBlock.ROTATION) * 22.5f));
        ps.scale(1 / 16f, 1 / 16f, 1 / 16f);
        ps.translate(-8, 0, -8);
        m.render(ps, buf, light, overlay, i -> -1, (g, p) -> { if (g.equals("olhos")) p.scale(0, 0, 0); });
        ps.popPose();
    }
}
