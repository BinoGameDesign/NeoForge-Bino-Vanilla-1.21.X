package com.bino.binoschristmas.client;

import com.bino.binoschristmas.BinosChristmas;
import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.blaze3d.vertex.VertexConsumer;
import net.minecraft.client.model.EntityModel;
import net.minecraft.client.model.geom.ModelLayerLocation;
import net.minecraft.client.model.geom.ModelPart;
import net.minecraft.client.renderer.RenderType;
import net.minecraft.util.Mth;
import net.minecraft.world.entity.LivingEntity;

// Biscoito de gengibre. O formato vem do Blockbench: tools/blockbench/christmas/gingerbread.bbmodel
//   -> python3 tools/blockbench/bbmodel_to_java.py tools/blockbench/christmas/gingerbread.bbmodel com.bino.binoschristmas.client Gingerbread christmas/src/main/java/com/bino/binoschristmas/client
// Ossos usados aqui: root > body > head, arm_l, arm_r; root > leg_l, leg_r (se renomear no Blockbench, mude aqui)
public class GingerbreadModel extends EntityModel<LivingEntity> {
    public static final ModelLayerLocation LAYER = new ModelLayerLocation(BinosChristmas.id("gingerbread"), "main");

    private final ModelPart root, body, head, armL, armR, legL, legR;

    public GingerbreadModel(ModelPart mesh) {
        super(RenderType::entityCutoutNoCull);
        root = mesh.getChild("root");
        body = root.getChild("body");
        head = body.getChild("head");
        armL = body.getChild("arm_l");
        armR = body.getChild("arm_r");
        legL = root.getChild("leg_l");
        legR = root.getChild("leg_r");
    }

    @Override
    public void setupAnim(LivingEntity e, float swing, float amount, float age, float headYaw, float headPitch) {
        root.getAllParts().forEach(ModelPart::resetPose);
        // perninhas curtas correndo
        float w = Mth.cos(swing * 0.9f) * 0.9f * amount;
        legL.xRot += w;
        legR.xRot -= w;
        // bracinhos balancando em panico
        float p = Mth.sin(age * 0.45f) * 0.35f;
        armL.zRot += p;
        armR.zRot -= p;
        // corpo balanca de um lado para o outro (biscoito duro anda assim)
        body.zRot += Mth.sin(swing * 0.9f) * 0.12f * amount;
        head.zRot += Mth.sin(age * 0.3f) * 0.05f;
    }

    @Override
    public void renderToBuffer(PoseStack ps, VertexConsumer vc, int light, int overlay, int color) {
        root.render(ps, vc, light, overlay, color);
    }
}
