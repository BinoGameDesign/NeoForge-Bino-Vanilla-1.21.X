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
        PartDefinition hat = meshRoot.addOrReplaceChild("hat", CubeListBuilder.create().texOffs(0, 0).addBox(-4.6F, -9.0F, -4.6F, 9.2F, 2.5F, 9.2F, new CubeDeformation(0.0F)).texOffs(0, 13).addBox(-3.8F, -12.5F, -3.6F, 7.6F, 3.5F, 7.8F, new CubeDeformation(0.0F)), PartPose.offset(0.0F, 0.0F, 0.0F));
        PartDefinition tip = hat.addOrReplaceChild("tip", CubeListBuilder.create().texOffs(32, 13).addBox(-2.6F, -3.5F, -2.3F, 5.2F, 3.0F, 4.8F, new CubeDeformation(0.0F)), PartPose.offsetAndRotation(0.0F, -12.0F, 0.5F, -32.0F * DEG, 0.0F, 0.0F));
        PartDefinition tip2 = tip.addOrReplaceChild("tip2", CubeListBuilder.create().texOffs(16, 25).addBox(-1.6F, -2.5F, -1.3F, 3.2F, 2.5F, 2.8F, new CubeDeformation(0.0F)).texOffs(0, 25).addBox(-2.0F, -6.0F, -1.7F, 4.0F, 3.5F, 3.6F, new CubeDeformation(0.0F)), PartPose.offsetAndRotation(0.0F, -3.5F, 0.0F, -38.0F * DEG, 0.0F, 0.0F));
        return LayerDefinition.create(mesh, 64, 64);
    }
}
