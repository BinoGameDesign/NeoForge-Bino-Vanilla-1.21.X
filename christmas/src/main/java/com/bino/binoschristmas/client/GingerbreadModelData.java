package com.bino.binoschristmas.client;

import net.minecraft.client.model.geom.PartPose;
import net.minecraft.client.model.geom.builders.*;

// GERADO por tools/blockbench/bbmodel_to_java.py a partir de gingerbread.bbmodel -- nao edite a mao, edite no Blockbench e rode o script.
public final class GingerbreadModelData {
    private GingerbreadModelData() {}
    private static final float DEG = (float) (Math.PI / 180.0);

    public static LayerDefinition createBodyLayer() {
        MeshDefinition mesh = new MeshDefinition();
        PartDefinition meshRoot = mesh.getRoot();
        PartDefinition root = meshRoot.addOrReplaceChild("root", CubeListBuilder.create(), PartPose.offset(0.0F, 24.0F, 0.0F));
        PartDefinition leg_l = root.addOrReplaceChild("leg_l", CubeListBuilder.create().texOffs(0, 0).addBox(-1.5F, 0.0F, -1.0F, 3.0F, 8.0F, 2.0F, new CubeDeformation(0.0F)), PartPose.offsetAndRotation(-2.0F, -8.0F, 0.0F, 0.0F, 0.0F, 10.0F * DEG));
        PartDefinition leg_r = root.addOrReplaceChild("leg_r", CubeListBuilder.create().texOffs(10, 0).addBox(-1.5F, 0.0F, -1.0F, 3.0F, 8.0F, 2.0F, new CubeDeformation(0.0F)), PartPose.offsetAndRotation(2.0F, -8.0F, 0.0F, 0.0F, 0.0F, -10.0F * DEG));
        PartDefinition body = root.addOrReplaceChild("body", CubeListBuilder.create().texOffs(20, 0).addBox(-4.0F, -8.0F, -1.0F, 8.0F, 8.0F, 2.0F, new CubeDeformation(0.0F)).texOffs(46, 10).addBox(-0.5F, -6.5F, -1.5F, 1.0F, 1.0F, 0.5F, new CubeDeformation(0.0F)).texOffs(50, 10).addBox(-0.5F, -4.5F, -1.5F, 1.0F, 1.0F, 0.5F, new CubeDeformation(0.0F)).texOffs(54, 10).addBox(-0.5F, -2.5F, -1.5F, 1.0F, 1.0F, 0.5F, new CubeDeformation(0.0F)), PartPose.offset(0.0F, -8.0F, 0.0F));
        PartDefinition head = body.addOrReplaceChild("head", CubeListBuilder.create().texOffs(40, 0).addBox(-3.5F, -7.0F, -1.0F, 7.0F, 7.0F, 2.0F, new CubeDeformation(0.0F)).texOffs(32, 10).addBox(-2.5F, -8.0F, -1.0F, 5.0F, 1.0F, 2.0F, new CubeDeformation(0.0F)), PartPose.offset(0.0F, -8.0F, 0.0F));
        PartDefinition arm_l = body.addOrReplaceChild("arm_l", CubeListBuilder.create().texOffs(0, 10).addBox(-6.0F, -0.5F, -1.0F, 6.0F, 3.0F, 2.0F, new CubeDeformation(0.0F)), PartPose.offsetAndRotation(-4.0F, -7.0F, 0.0F, 0.0F, 0.0F, -25.0F * DEG));
        PartDefinition arm_r = body.addOrReplaceChild("arm_r", CubeListBuilder.create().texOffs(16, 10).addBox(0.0F, -0.5F, -1.0F, 6.0F, 3.0F, 2.0F, new CubeDeformation(0.0F)), PartPose.offsetAndRotation(4.0F, -7.0F, 0.0F, 0.0F, 0.0F, 25.0F * DEG));
        return LayerDefinition.create(mesh, 64, 32);
    }
}
