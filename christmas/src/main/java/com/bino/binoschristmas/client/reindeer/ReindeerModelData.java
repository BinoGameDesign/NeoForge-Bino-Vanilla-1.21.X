package com.bino.binoschristmas.client.reindeer;

import net.minecraft.client.model.geom.PartPose;
import net.minecraft.client.model.geom.builders.*;

// GERADO por tools/blockbench/bbmodel_to_java.py a partir de reindeer.bbmodel -- nao edite a mao, edite no Blockbench e rode o script.
public final class ReindeerModelData {
    private ReindeerModelData() {}
    private static final float DEG = (float) (Math.PI / 180.0);

    public static LayerDefinition createBodyLayer() {
        MeshDefinition mesh = new MeshDefinition();
        PartDefinition meshRoot = mesh.getRoot();
        PartDefinition root = meshRoot.addOrReplaceChild("root", CubeListBuilder.create(), PartPose.offset(0.0F, 24.0F, 0.0F));
        PartDefinition body = root.addOrReplaceChild("body", CubeListBuilder.create().texOffs(0, 0).addBox(-4.5F, -4.5F, -9.0F, 9.0F, 9.0F, 18.0F, new CubeDeformation(0.0F)).texOffs(66, 39).addBox(-4.0F, -5.5F, -8.0F, 8.0F, 1.0F, 7.0F, new CubeDeformation(0.0F)).texOffs(16, 27).addBox(-3.5F, -2.5F, -11.0F, 7.0F, 7.0F, 3.5F, new CubeDeformation(0.0F)), PartPose.offset(0.0F, -16.0F, 0.0F));
        PartDefinition tail = body.addOrReplaceChild("tail", CubeListBuilder.create().texOffs(96, 39).addBox(-1.5F, -0.5F, 0.0F, 3.0F, 3.0F, 2.0F, new CubeDeformation(0.0F)), PartPose.offsetAndRotation(0.0F, -4.0F, 9.0F, -25.0F * DEG, 0.0F, 0.0F));
        PartDefinition harness = body.addOrReplaceChild("harness", CubeListBuilder.create().texOffs(38, 27).addBox(-5.0F, -4.0F, -2.0F, 10.0F, 7.5F, 2.5F, new CubeDeformation(0.0F)).texOffs(74, 0).addBox(-5.0F, -5.0F, 7.0F, 10.0F, 10.0F, 2.0F, new CubeDeformation(0.0F)).texOffs(28, 49).addBox(-0.75F, 3.5F, -2.5F, 1.5F, 1.5F, 1.5F, new CubeDeformation(0.0F)).texOffs(36, 49).addBox(-3.5F, 3.0F, -2.2F, 1.5F, 1.5F, 1.5F, new CubeDeformation(0.0F)).texOffs(44, 49).addBox(2.0F, 3.0F, -2.2F, 1.5F, 1.5F, 1.5F, new CubeDeformation(0.0F)), PartPose.offset(0.0F, 0.0F, -8.0F));
        PartDefinition neck = body.addOrReplaceChild("neck", CubeListBuilder.create().texOffs(54, 0).addBox(-2.5F, -9.0F, -2.5F, 5.0F, 10.0F, 5.0F, new CubeDeformation(0.0F)), PartPose.offsetAndRotation(0.0F, -2.0F, -8.0F, 40.0F * DEG, 0.0F, 0.0F));
        PartDefinition head = neck.addOrReplaceChild("head", CubeListBuilder.create().texOffs(64, 27).addBox(-3.0F, -3.5F, -3.0F, 6.0F, 5.0F, 6.0F, new CubeDeformation(0.0F)).texOffs(24, 39).addBox(-2.0F, -2.0F, -7.5F, 4.0F, 3.5F, 4.5F, new CubeDeformation(0.0F)), PartPose.offsetAndRotation(0.0F, -8.5F, 0.0F, -40.0F * DEG, 0.0F, 0.0F));
        PartDefinition nose = head.addOrReplaceChild("nose", CubeListBuilder.create().texOffs(12, 54).addBox(-1.0F, -1.0F, -1.0F, 2.0F, 2.0F, 1.0F, new CubeDeformation(0.0F)), PartPose.offset(0.0F, -1.0F, -7.5F));
        PartDefinition ear_l = head.addOrReplaceChild("ear_l", CubeListBuilder.create().texOffs(18, 54).addBox(-3.5F, -0.5F, -0.5F, 3.5F, 1.0F, 1.0F, new CubeDeformation(0.0F)), PartPose.offsetAndRotation(-3.0F, -2.5F, 1.5F, 0.0F, 0.0F, -30.0F * DEG));
        PartDefinition ear_r = head.addOrReplaceChild("ear_r", CubeListBuilder.create().texOffs(28, 54).addBox(0.0F, -0.5F, -0.5F, 3.5F, 1.0F, 1.0F, new CubeDeformation(0.0F)), PartPose.offsetAndRotation(3.0F, -2.5F, 1.5F, 0.0F, 0.0F, 30.0F * DEG));
        PartDefinition antler_l = head.addOrReplaceChild("antler_l", CubeListBuilder.create().texOffs(88, 27).addBox(-0.5F, -9.0F, -0.5F, 1.0F, 9.0F, 1.0F, new CubeDeformation(0.0F)).texOffs(106, 39).addBox(-0.5F, -1.5F, -4.0F, 1.0F, 1.0F, 3.5F, new CubeDeformation(0.0F)).texOffs(52, 49).addBox(-0.5F, -5.0F, -3.0F, 1.0F, 1.0F, 2.5F, new CubeDeformation(0.0F)).texOffs(60, 49).addBox(-0.5F, -7.0F, 0.5F, 1.0F, 1.0F, 2.5F, new CubeDeformation(0.0F)).texOffs(68, 49).addBox(-0.5F, -10.0F, -2.5F, 1.0F, 1.0F, 3.0F, new CubeDeformation(0.0F)).texOffs(76, 49).addBox(-0.5F, -11.5F, 0.5F, 1.0F, 2.5F, 1.0F, new CubeDeformation(0.0F)), PartPose.offsetAndRotation(-2.0F, -3.5F, 1.0F, 10.0F * DEG, 0.0F, -18.0F * DEG));
        PartDefinition antler_r = head.addOrReplaceChild("antler_r", CubeListBuilder.create().texOffs(92, 27).addBox(-0.5F, -9.0F, -0.5F, 1.0F, 9.0F, 1.0F, new CubeDeformation(0.0F)).texOffs(116, 39).addBox(-0.5F, -1.5F, -4.0F, 1.0F, 1.0F, 3.5F, new CubeDeformation(0.0F)).texOffs(80, 49).addBox(-0.5F, -5.0F, -3.0F, 1.0F, 1.0F, 2.5F, new CubeDeformation(0.0F)).texOffs(88, 49).addBox(-0.5F, -7.0F, 0.5F, 1.0F, 1.0F, 2.5F, new CubeDeformation(0.0F)).texOffs(96, 49).addBox(-0.5F, -10.0F, -2.5F, 1.0F, 1.0F, 3.0F, new CubeDeformation(0.0F)).texOffs(104, 49).addBox(-0.5F, -11.5F, 0.5F, 1.0F, 2.5F, 1.0F, new CubeDeformation(0.0F)), PartPose.offsetAndRotation(2.0F, -3.5F, 1.0F, 10.0F * DEG, 0.0F, 18.0F * DEG));
        PartDefinition leg_fl = body.addOrReplaceChild("leg_fl", CubeListBuilder.create().texOffs(96, 27).addBox(-1.5F, -0.5F, -1.5F, 3.0F, 7.0F, 3.0F, new CubeDeformation(0.0F)), PartPose.offset(-2.8F, 2.5F, -6.0F));
        PartDefinition shin_fl = leg_fl.addOrReplaceChild("shin_fl", CubeListBuilder.create().texOffs(42, 39).addBox(-1.25F, 0.0F, -1.25F, 2.5F, 6.0F, 2.5F, new CubeDeformation(0.0F)).texOffs(108, 49).addBox(-1.5F, 6.0F, -1.6F, 3.0F, 1.0F, 3.0F, new CubeDeformation(0.0F)), PartPose.offset(0.0F, 6.5F, 0.0F));
        PartDefinition leg_fr = body.addOrReplaceChild("leg_fr", CubeListBuilder.create().texOffs(108, 27).addBox(-1.5F, -0.5F, -1.5F, 3.0F, 7.0F, 3.0F, new CubeDeformation(0.0F)), PartPose.offset(2.8F, 2.5F, -6.0F));
        PartDefinition shin_fr = leg_fr.addOrReplaceChild("shin_fr", CubeListBuilder.create().texOffs(54, 39).addBox(-1.25F, 0.0F, -1.25F, 2.5F, 6.0F, 2.5F, new CubeDeformation(0.0F)).texOffs(0, 54).addBox(-1.5F, 6.0F, -1.6F, 3.0F, 1.0F, 3.0F, new CubeDeformation(0.0F)), PartPose.offset(0.0F, 6.5F, 0.0F));
        PartDefinition leg_bl = body.addOrReplaceChild("leg_bl", CubeListBuilder.create().texOffs(98, 0).addBox(-1.8F, -1.0F, -2.0F, 3.6F, 7.5F, 4.0F, new CubeDeformation(0.0F)), PartPose.offset(-2.8F, 2.0F, 6.5F));
        PartDefinition shin_bl = leg_bl.addOrReplaceChild("shin_bl", CubeListBuilder.create().texOffs(0, 39).addBox(-1.25F, 0.0F, -1.25F, 2.5F, 6.5F, 2.5F, new CubeDeformation(0.0F)).texOffs(0, 49).addBox(-1.5F, 6.5F, -1.6F, 3.0F, 1.0F, 3.2F, new CubeDeformation(0.0F)), PartPose.offset(0.0F, 6.5F, 0.0F));
        PartDefinition leg_br = body.addOrReplaceChild("leg_br", CubeListBuilder.create().texOffs(0, 27).addBox(-1.8F, -1.0F, -2.0F, 3.6F, 7.5F, 4.0F, new CubeDeformation(0.0F)), PartPose.offset(2.8F, 2.0F, 6.5F));
        PartDefinition shin_br = leg_br.addOrReplaceChild("shin_br", CubeListBuilder.create().texOffs(12, 39).addBox(-1.25F, 0.0F, -1.25F, 2.5F, 6.5F, 2.5F, new CubeDeformation(0.0F)).texOffs(14, 49).addBox(-1.5F, 6.5F, -1.6F, 3.0F, 1.0F, 3.2F, new CubeDeformation(0.0F)), PartPose.offset(0.0F, 6.5F, 0.0F));
        return LayerDefinition.create(mesh, 128, 64);
    }
}
