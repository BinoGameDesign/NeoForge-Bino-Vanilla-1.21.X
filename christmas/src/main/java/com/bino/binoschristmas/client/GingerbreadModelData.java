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
        PartDefinition leg_l = root.addOrReplaceChild("leg_l", CubeListBuilder.create().texOffs(18, 10).addBox(-2.0F, -1.0F, -1.0F, 4.0F, 9.0F, 2.0F, new CubeDeformation(0.0F)).texOffs(0, 30).addBox(-2.0F, 7.0F, -1.0F, 4.0F, 2.0F, 2.0F, new CubeDeformation(-0.2F)), PartPose.offsetAndRotation(-2.0F, -8.0F, 0.0F, 0.0F, 0.0F, 10.0F * DEG));
        PartDefinition leg_r = root.addOrReplaceChild("leg_r", CubeListBuilder.create().texOffs(0, 19).addBox(-2.0F, -1.0F, -1.0F, 4.0F, 9.0F, 2.0F, new CubeDeformation(0.0F)).texOffs(30, 10).addBox(-2.0F, 7.0F, -1.0F, 4.0F, 2.0F, 2.0F, new CubeDeformation(-0.2F)), PartPose.offsetAndRotation(2.0F, -8.0F, 0.0F, 0.0F, 0.0F, -10.0F * DEG));
        PartDefinition body = root.addOrReplaceChild("body", CubeListBuilder.create().texOffs(0, 0).addBox(-4.0F, -8.0F, -1.0F, 8.0F, 8.0F, 2.0F, new CubeDeformation(0.1F)), PartPose.offset(0.0F, -8.0F, 0.0F));
        body.addOrReplaceChild("button_r", CubeListBuilder.create().texOffs(6, 38).addBox(-1.5F, -1.5F, -0.25F, 3.0F, 3.0F, 0.5F, new CubeDeformation(-0.8F)), PartPose.offsetAndRotation(0.0F, -3.8F, -0.95F, 0.0F, 0.0F, -50.0F * DEG));
        body.addOrReplaceChild("button_1_r", CubeListBuilder.create().texOffs(34, 19).addBox(-1.5F, -1.5F, -0.25F, 3.0F, 3.0F, 0.5F, new CubeDeformation(-0.8F)), PartPose.offsetAndRotation(0.0F, -6.3F, -0.95F, 0.0F, 0.0F, -35.0F * DEG));
        PartDefinition head = body.addOrReplaceChild("head", CubeListBuilder.create().texOffs(0, 10).addBox(-3.5F, -8.0F, -1.0F, 7.0F, 7.0F, 2.0F, new CubeDeformation(0.1F)).texOffs(26, 21).addBox(2.5F, -8.0F, -1.0F, 2.0F, 7.0F, 2.0F, new CubeDeformation(-0.3F)).texOffs(12, 27).addBox(-4.7F, -8.0F, -1.0F, 2.0F, 7.0F, 2.0F, new CubeDeformation(-0.3F)).texOffs(43, 35).addBox(-3.3F, -6.5F, -1.2F, 3.0F, 3.0F, 0.5F, new CubeDeformation(-0.8F)).texOffs(44, 28).addBox(0.2F, -6.5F, -1.2F, 3.0F, 3.0F, 0.5F, new CubeDeformation(-0.8F)).texOffs(12, 21).addBox(-2.5F, -8.95F, -1.0F, 5.0F, 1.0F, 2.0F, new CubeDeformation(0.0F)).texOffs(12, 24).addBox(-2.5F, -1.35F, -1.0F, 5.0F, 1.0F, 2.0F, new CubeDeformation(0.0F)), PartPose.offset(0.0F, -7.6F, 0.0F));
        PartDefinition eyebrow_r = head.addOrReplaceChild("eyebrow_r", CubeListBuilder.create(), PartPose.offset(0.0F, 0.0F, 0.0F));
        eyebrow_r.addOrReplaceChild("eyebrow_r_r", CubeListBuilder.create().texOffs(42, 41).addBox(-2.0F, -1.5F, -0.25F, 4.0F, 3.0F, 0.5F, new CubeDeformation(-1.1F)), PartPose.offsetAndRotation(-1.9F, -6.5F, -0.95F, 0.0F, 0.0F, -12.5F * DEG));
        PartDefinition eyebrow_l = head.addOrReplaceChild("eyebrow_l", CubeListBuilder.create(), PartPose.offset(0.0F, 0.0F, 0.0F));
        eyebrow_l.addOrReplaceChild("eyebrow_l_r", CubeListBuilder.create().texOffs(28, 41).addBox(-2.0F, -1.5F, -0.25F, 4.0F, 3.0F, 0.5F, new CubeDeformation(-1.1F)), PartPose.offsetAndRotation(1.7F, -6.5F, -0.95F, 0.0F, 0.0F, 10.0F * DEG));
        PartDefinition arm_l = body.addOrReplaceChild("arm_l", CubeListBuilder.create().texOffs(20, 5).addBox(-5.6258F, -1.0392F, -1.0F, 6.0F, 3.0F, 2.0F, new CubeDeformation(0.0F)).texOffs(20, 30).addBox(-6.4258F, -1.0392F, -1.0F, 2.0F, 3.0F, 2.0F, new CubeDeformation(-0.2F)), PartPose.offsetAndRotation(-4.0F, -7.0F, 0.0F, 0.0F, 0.0F, -25.0F * DEG));
        PartDefinition arm_r = body.addOrReplaceChild("arm_r", CubeListBuilder.create().texOffs(20, 0).addBox(-0.3742F, -1.0392F, -1.0F, 6.0F, 3.0F, 2.0F, new CubeDeformation(0.0F)).texOffs(30, 14).addBox(4.4258F, -1.0392F, -1.0F, 2.0F, 3.0F, 2.0F, new CubeDeformation(-0.2F)), PartPose.offsetAndRotation(4.0F, -7.0F, 0.0F, 0.0F, 0.0F, 25.0F * DEG));
        return LayerDefinition.create(mesh, 64, 64);
    }
}
