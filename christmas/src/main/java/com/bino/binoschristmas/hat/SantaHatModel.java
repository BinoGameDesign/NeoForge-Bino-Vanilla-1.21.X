package com.bino.binoschristmas.hat;

import com.bino.binoschristmas.BinosChristmas;
import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.blaze3d.vertex.VertexConsumer;
import net.minecraft.client.model.HumanoidModel;
import net.minecraft.client.model.geom.ModelLayerLocation;
import net.minecraft.client.model.geom.ModelPart;
import net.minecraft.client.model.geom.builders.CubeDeformation;
import net.minecraft.client.model.geom.builders.LayerDefinition;
import net.minecraft.world.entity.LivingEntity;

// Desenho 3D da toca no jogador (e em mobs com capacete). Usa o modelo do corpo so para saber onde a cabeca esta;
// desenha apenas a toca (SantaHatModelData, gerado do Blockbench) presa na cabeca.
public class SantaHatModel extends HumanoidModel<LivingEntity> {
    public static final ModelLayerLocation BODY = new ModelLayerLocation(BinosChristmas.id("santa_hat_body"), "main");
    public static final ModelLayerLocation HAT = new ModelLayerLocation(BinosChristmas.id("santa_hat"), "main");

    private final ModelPart hatPart;
    /** quem esta usando a toca neste desenho (posto pelo getHumanoidArmorModel) - para os pulinhos */
    public LivingEntity wearer;
    public float partialTick;

    public SantaHatModel(ModelPart body, ModelPart hat) {
        super(body);
        this.hatPart = hat;
    }

    public static LayerDefinition bodyLayer() { return LayerDefinition.create(HumanoidModel.createMesh(CubeDeformation.NONE, 0f), 64, 32); }

    @Override
    public void renderToBuffer(PoseStack ps, VertexConsumer vc, int light, int overlay, int color) {
        if (!head.visible) return;   // (13/12) primeira pessoa com o corpo do Movement: a camera fica dentro da cabeca
        ps.pushPose();
        if (young) { ps.scale(0.75f, 0.75f, 0.75f); ps.translate(0f, 1f, 0f); }
        head.translateAndRotate(ps);
        HatSpring.apply(hatPart, wearer, partialTick);
        hatPart.render(ps, vc, light, overlay, color);
        ps.popPose();
    }
}
