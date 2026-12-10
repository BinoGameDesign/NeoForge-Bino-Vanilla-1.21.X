package com.bino.binoschristmas.hat;

import net.minecraft.client.model.geom.PartPose;
import net.minecraft.client.model.geom.builders.*;

// GERADO por tools/blockbench/bbmodel_to_java.py a partir de santa_hat.bbmodel -- nao edite a mao, edite no Blockbench e rode o script.
public final class SantaHatModelData {
    private SantaHatModelData() {}
    private static final float DEG = (float) (Math.PI / 180.0);

    public static LayerDefinition createBodyLayer() {
        MeshDefinition mesh = new MeshDefinition();
        PartDefinition meshRoot = mesh.getRoot();
        PartDefinition hat = meshRoot.addOrReplaceChild("hat", CubeListBuilder.create().texOffs(0, 0).addBox(-5.0F, -9.0F, -4.8F, 10.0F, 2.0F, 10.0F, new CubeDeformation(0.0F)).texOffs(0, 12).addBox(-4.0F, -12.75F, -3.7F, 8.0F, 4.0F, 8.0F, new CubeDeformation(0.0F)), PartPose.offset(0.0F, 0.0F, 0.0F));
        PartDefinition tip = hat.addOrReplaceChild("tip", CubeListBuilder.create(), PartPose.offsetAndRotation(0.0F, -12.0F, 0.5F, -32.0F * DEG, 0.0F, 0.0F));
        tip.addOrReplaceChild("tip_a_r", CubeListBuilder.create().texOffs(32, 12).addBox(-2.5F, -2.5808F, -1.3079F, 5.0F, 3.0F, 6.0F, new CubeDeformation(0.2F)), PartPose.offsetAndRotation(0.0F, 0.0F, 0.0F, 32.5F * DEG, 0.0F, 0.0F));
        PartDefinition tip2 = tip.addOrReplaceChild("tip2", CubeListBuilder.create().texOffs(0, 24).addBox(-1.5F, -3.8925F, 2.7166F, 3.0F, 3.0F, 3.0F, new CubeDeformation(0.0F)), PartPose.offsetAndRotation(0.0F, -3.5F, 0.0F, -38.0F * DEG, 0.0F, 0.0F));
        return LayerDefinition.create(mesh, 64, 64);
    }
}
