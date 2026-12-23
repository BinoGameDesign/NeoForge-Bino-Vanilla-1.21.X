package com.bino.binoschristmas.client.golem;

import com.bino.binoschristmas.BinosChristmas;
import com.mojang.blaze3d.vertex.PoseStack;
import net.minecraft.client.model.HierarchicalModel;
import net.minecraft.client.model.geom.ModelLayerLocation;
import net.minecraft.client.model.geom.ModelPart;
import net.minecraft.util.Mth;
import net.minecraft.world.entity.animal.SnowGolem;

// Modelo do Golem de Neve feito pelo Bino (tools/blockbench/christmas/golem/snow_golem.bbmodel -> SnowGolemModelData).
// As animacoes sao as do Blockbench (SnowGolemAnimations), tocadas pelo GolemClient.
// No Blockbench a frente dele ficou para +Z; o renderer gira o modelo inteiro 180 graus, entao aqui "olhar para baixo" e xRot negativo.
public class SnowGolemModel extends HierarchicalModel<SnowGolem> {
    public static final ModelLayerLocation LAYER = new ModelLayerLocation(BinosChristmas.id("snow_golem"), "main");
    static final float DEG = Mth.DEG_TO_RAD;
    /** quanto o chapeu sobe quando tem abobora (fica em cima dela) */
    static final float HAT_ON_PUMPKIN = 3.2f;   // abobora do tamanho do jogo (10x10x10)

    private final ModelPart root;
    final ModelPart all, superior, head, head3, hat, nose, eyeL, eyeR, scarfTail;

    public SnowGolemModel(ModelPart root) {
        this.root = root;
        all = root.getChild("all");
        superior = all.getChild("superior");
        head = superior.getChild("head");
        head3 = head.getChild("head_3_r");
        hat = head.getChild("hat");
        nose = head.getChild("nose");
        eyeL = head.getChild("eye_left_r");
        eyeR = head.getChild("eye_right_r");
        scarfTail = superior.getChild("scarf").getChild("scarf_tail_r");
    }

    @Override public ModelPart root() { return root; }

    @Override
    public void setupAnim(SnowGolem g, float limbSwing, float limbAmount, float age, float yaw, float pitch) {
        root.getAllParts().forEach(ModelPart::resetPose);
        float awake = GolemClient.animate(this, g, age);
        // olhar: o corpo de cima acompanha um pouco (com os bracos), a cabeca faz o resto; dormindo nao olha
        superior.yRot += yaw * DEG * 0.25f * awake;
        head.yRot += yaw * DEG * 0.75f * awake;
        head.xRot += -pitch * DEG * awake;
        // com abobora: ela cobre a cabeca inteira (olhos, nariz e os cubos da cabeca somem) e o chapeu sobe para cima dela
        boolean pumpkin = g.hasPumpkin();
        nose.visible = eyeL.visible = eyeR.visible = head3.visible = !pumpkin;
        head.skipDraw = pumpkin;
        if (pumpkin) hat.y -= HAT_ON_PUMPKIN;
        // ponta do cachecol balanca com o vento e ao andar
        scarfTail.xRot += Mth.sin(age * 0.09f + g.getId()) * 0.06f + Math.min(0.35f, limbAmount * 0.5f);
        scarfTail.zRot += Mth.sin(age * 0.13f) * 0.04f;
    }

    /** (23/12) invocacao do Krampus: o golem parado e sem a cabeca (no lugar vai o cranio do Rudolph) */
    public void renderHeadless(PoseStack ps, net.minecraft.client.renderer.MultiBufferSource buf, int light) {
        root.getAllParts().forEach(ModelPart::resetPose);
        head.visible = false;
        renderToBuffer(ps, buf.getBuffer(renderType(SnowGolemRenderer.TEX)), light, net.minecraft.client.renderer.texture.OverlayTexture.NO_OVERLAY);
        head.visible = true;
    }

    /** leva o PoseStack ate a cabeca (passando pelos ossos de cima), para a abobora ir junto */
    public void toHead(PoseStack ps) {
        root.translateAndRotate(ps);
        all.translateAndRotate(ps);
        superior.translateAndRotate(ps);
        head.translateAndRotate(ps);
    }
}
