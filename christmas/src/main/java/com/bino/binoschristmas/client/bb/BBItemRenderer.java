package com.bino.binoschristmas.client.bb;

import com.mojang.blaze3d.vertex.PoseStack;
import net.minecraft.client.Minecraft;
import net.minecraft.client.renderer.BlockEntityWithoutLevelRenderer;
import net.minecraft.client.renderer.MultiBufferSource;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.world.item.ItemDisplayContext;
import net.minecraft.world.item.ItemStack;

// Desenha o modelo 3D de um item direto do .bbmodel (bbmodel/<nome do item>_3d.bbmodel). A posicao na mao, no chao etc.
// vem do "display" do models/item/<nome>_3d.json (parent builtin/entity), que o tools/blockbench/christmas/sync_bbmodels.py
// copia do proprio .bbmodel (no formato Java Block o Bino ajusta isso na aba Display do Blockbench).
public class BBItemRenderer extends BlockEntityWithoutLevelRenderer {
    public BBItemRenderer() {
        super(Minecraft.getInstance().getBlockEntityRenderDispatcher(), Minecraft.getInstance().getEntityModels());
    }

    @Override
    public void renderByItem(ItemStack stack, ItemDisplayContext ctx, PoseStack ps, MultiBufferSource buf, int light, int overlay) {
        String name = BuiltInRegistries.ITEM.getKey(stack.getItem()).getPath() + "_3d";
        BBModel m = null;
        // (16/12) bengala forjada: skin do nivel (+4/+7/+10), se o modelo existir
        if (stack.getItem() instanceof com.bino.binoschristmas.cane.CandyCaneItem) {
            String sk = com.bino.binoschristmas.client.CaneSkins.skin(stack);
            if (!sk.isEmpty()) m = BBModel.get(name + sk);
        }
        if (m == null) m = BBModel.get(name);
        if (m == null) return;
        ps.pushPose();
        ps.scale(1 / 16f, 1 / 16f, 1 / 16f);
        m.render(ps, buf, light, overlay);
        ps.popPose();
    }
}
