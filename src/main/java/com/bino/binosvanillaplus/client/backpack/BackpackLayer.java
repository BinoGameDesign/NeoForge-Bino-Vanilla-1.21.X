package com.bino.binosvanillaplus.client.backpack;

import com.bino.binosvanillaplus.backpack.BackpackItem;
import com.bino.binosvanillaplus.inventory.BackSlot;
import com.bino.binosvanillaplus.item.ModItems;
import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.math.Axis;
import net.minecraft.client.Minecraft;
import net.minecraft.client.model.PlayerModel;
import net.minecraft.client.player.AbstractClientPlayer;
import net.minecraft.client.renderer.MultiBufferSource;
import net.minecraft.client.renderer.entity.ItemRenderer;
import net.minecraft.client.renderer.entity.RenderLayerParent;
import net.minecraft.client.renderer.entity.layers.RenderLayer;
import net.minecraft.client.renderer.texture.OverlayTexture;
import net.minecraft.core.component.DataComponents;
import net.minecraft.world.entity.EquipmentSlot;
import net.minecraft.world.item.ItemDisplayContext;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.item.TieredItem;
import net.minecraft.world.item.component.ItemContainerContents;

// A mochila nas costas do jogador (o mesmo modelo 3D do item/bloco, na cor tingida) com o saco de dormir enrolado em
// cima. Penduradas do lado de fora, AUTOMATICO pelo que esta dentro: lampiao/lanterna no lado direito, a primeira
// ferramenta/arma no esquerdo e a corda (ou laco) embaixo.
public class BackpackLayer extends RenderLayer<AbstractClientPlayer, PlayerModel<AbstractClientPlayer>> {
    public BackpackLayer(RenderLayerParent<AbstractClientPlayer, PlayerModel<AbstractClientPlayer>> parent) { super(parent); }

    @Override
    public void render(PoseStack ps, MultiBufferSource buf, int light, AbstractClientPlayer player, float limbSwing, float limbSwingAmount,
                       float partialTick, float ageInTicks, float netHeadYaw, float headPitch) {
        ItemStack pack = BackSlot.back(player);
        if (!(pack.getItem() instanceof BackpackItem) || player.isInvisible()) return;
        ItemRenderer ir = Minecraft.getInstance().getItemRenderer();
        boolean chest = !player.getItemBySlot(EquipmentSlot.CHEST).isEmpty();
        float out = chest ? 1.2f / 16f : 0f;   // com peitoral, um pouco mais para tras

        ps.pushPose();
        getParentModel().body.translateAndRotate(ps);
        // ---- a mochila: centro do modelo ~ meio das costas
        ps.pushPose();
        // (03/12) modelo novo do Bino: subiu 4 px no bloco (para nao afundar no chao); aqui desce de volta
        ps.translate(0, (7.5f + 4f * 0.85f) / 16f, (2f + 3.2f) / 16f + out);
        ps.scale(0.85f, 0.85f, 0.85f);
        ps.mulPose(Axis.XP.rotationDegrees(180f));   // modelo de bloco (Y para cima, bolso para o norte) -> costas
        ir.renderStatic(pack, ItemDisplayContext.NONE, light, OverlayTexture.NO_OVERLAY, ps, buf, player.level(), player.getId());
        ps.popPose();

        // ---- penduradas
        ItemStack lamp = ItemStack.EMPTY, tool = ItemStack.EMPTY, rope = ItemStack.EMPTY;
        for (ItemStack s : pack.getOrDefault(DataComponents.CONTAINER, ItemContainerContents.EMPTY).nonEmptyItems()) {
            if (lamp.isEmpty() && (s.is(Items.LANTERN) || s.is(Items.SOUL_LANTERN) || s.is(ModItems.FLASHLIGHT.get()))) lamp = s;
            else if (tool.isEmpty() && s.getItem() instanceof TieredItem) tool = s;
            else if (rope.isEmpty() && (s.is(ModItems.ROPE.get()) || s.is(Items.LEAD))) rope = s;
        }
        float sway = net.minecraft.util.Mth.sin(limbSwing * 0.6662f) * limbSwingAmount * 12f;   // balanca ao andar
        float back = (2f + 3.2f) / 16f + out;
        if (!lamp.isEmpty()) hang(ps, buf, ir, player, light, lamp, -5.6f / 16f, 4f / 16f, back, sway, 0f, 0.32f);
        if (!tool.isEmpty()) hang(ps, buf, ir, player, light, tool, 5.6f / 16f, 6.5f / 16f, back, -sway, 35f, 0.42f);
        if (!rope.isEmpty()) hang(ps, buf, ir, player, light, rope, 0f, 13.2f / 16f, back + 1f / 16f, sway * 0.4f, 0f, 0.34f);
        ps.popPose();
    }

    private static void hang(PoseStack ps, MultiBufferSource buf, ItemRenderer ir, AbstractClientPlayer player, int light, ItemStack s,
                             float x, float y, float z, float swing, float tilt, float scale) {
        ps.pushPose();
        ps.translate(x, y, z);
        ps.mulPose(Axis.XP.rotationDegrees(swing * 0.5f));            // pendurado: balanca para frente e para tras
        ps.mulPose(Axis.ZP.rotationDegrees(180f + tilt));             // de cabeca para cima (o espaco do corpo tem Y para baixo)
        ps.mulPose(Axis.YP.rotationDegrees(90f));                     // de lado, encostado na mochila
        ps.scale(scale, scale, scale);
        ir.renderStatic(s, ItemDisplayContext.FIXED, light, OverlayTexture.NO_OVERLAY, ps, buf, player.level(), player.getId());
        ps.popPose();
    }
}
