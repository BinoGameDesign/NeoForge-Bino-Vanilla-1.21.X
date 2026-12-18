package com.bino.binoschristmas.client.golem;

import net.minecraft.client.model.geom.PartPose;
import net.minecraft.client.model.geom.builders.*;

// GERADO por tools/blockbench/bbmodel_to_java.py a partir de snow_golem.bbmodel -- nao edite a mao, edite no Blockbench e rode o script.
public final class SnowGolemModelData {
    private SnowGolemModelData() {}
    private static final float DEG = (float) (Math.PI / 180.0);

    public static LayerDefinition createBodyLayer() {
        MeshDefinition mesh = new MeshDefinition();
        PartDefinition meshRoot = mesh.getRoot();
        PartDefinition all = meshRoot.addOrReplaceChild("all", CubeListBuilder.create(), PartPose.offset(0.0F, 4.0F, 0.0F));
        PartDefinition superior = all.addOrReplaceChild("superior", CubeListBuilder.create(), PartPose.offset(0.0F, 0.0F, 0.0F));
        PartDefinition head = superior.addOrReplaceChild("head", CubeListBuilder.create().texOffs(36, 75).addBox(-4.0F, -8.0F, -4.0F, 8.0F, 8.0F, 8.0F, new CubeDeformation(-0.5F)).texOffs(86, 52).addBox(-4.0F, -8.0F, -5.0F, 8.0F, 8.0F, 10.0F, new CubeDeformation(-1.1F)), PartPose.offset(0.0F, 0.0F, 0.0F));
        head.addOrReplaceChild("eye_left_r", CubeListBuilder.create().texOffs(74, 109).addBox(-1.0F, -1.3F, -0.9F, 2.0F, 2.0F, 2.0F, new CubeDeformation(-0.4F)), PartPose.offsetAndRotation(1.3F, -4.5F, 3.5F, 0.0F, 0.0F, 90.0F * DEG));
        head.addOrReplaceChild("head_3_r", CubeListBuilder.create().texOffs(0, 75).addBox(-4.0F, -8.0F, -5.0F, 8.0F, 8.0F, 10.0F, new CubeDeformation(-1.1F)), PartPose.offsetAndRotation(0.0F, 0.0F, 0.0F, 0.0F, -92.5F * DEG, 0.0F));
        head.addOrReplaceChild("eye_right_r", CubeListBuilder.create().texOffs(82, 109).addBox(-1.0F, -1.3F, -0.9F, 2.0F, 2.0F, 2.0F, new CubeDeformation(-0.4F)), PartPose.offsetAndRotation(-1.3F, -4.5F, 3.5F, 0.0F, 0.0F, -90.0F * DEG));
        PartDefinition nose = head.addOrReplaceChild("nose", CubeListBuilder.create(), PartPose.offset(0.0F, -3.0F, 4.3F));
        nose.addOrReplaceChild("nose_r", CubeListBuilder.create().texOffs(56, 109).addBox(-1.0F, -1.0F, -0.9F, 2.0F, 2.0F, 2.0F, new CubeDeformation(-0.2F)), PartPose.offsetAndRotation(0.0F, 0.0F, 0.0F, 0.0F, 0.0F, -90.0F * DEG));
        nose.addOrReplaceChild("nose_2_r", CubeListBuilder.create().texOffs(104, 93).addBox(-1.0F, -1.0F, -1.9F, 2.0F, 2.0F, 3.0F, new CubeDeformation(-0.3F)), PartPose.offsetAndRotation(0.0F, 0.1F, 1.3F, 0.0F, -7.5F * DEG, -90.0F * DEG));
        nose.addOrReplaceChild("nose_3_r", CubeListBuilder.create().texOffs(114, 93).addBox(-1.0F, -1.0F, -0.1F, 2.0F, 2.0F, 3.0F, new CubeDeformation(-0.5F)), PartPose.offsetAndRotation(0.0F, 0.1F, 1.3F, 0.0F, -17.5F * DEG, -90.0F * DEG));
        PartDefinition hat = head.addOrReplaceChild("hat", CubeListBuilder.create(), PartPose.offset(-0.3F, 0.0F, 0.0F));
        hat.addOrReplaceChild("hat_r", CubeListBuilder.create().texOffs(0, 93).addBox(-5.0F, -1.0F, -5.0F, 10.0F, 2.0F, 10.0F, new CubeDeformation(-0.9F)), PartPose.offsetAndRotation(0.0F, -7.6F, 0.0F, 0.0F, 0.0F, -2.5F * DEG));
        hat.addOrReplaceChild("hat_2_r", CubeListBuilder.create().texOffs(40, 93).addBox(-3.0F, 0.5F, -3.0F, 6.0F, 4.0F, 6.0F, new CubeDeformation(-0.8F)), PartPose.offsetAndRotation(0.0F, -11.1F, 0.0F, 0.0F, 0.0F, -5.0F * DEG));
        hat.addOrReplaceChild("hat_3_r", CubeListBuilder.create().texOffs(68, 75).addBox(-3.0F, -3.6F, -3.0F, 6.0F, 7.0F, 6.0F, new CubeDeformation(-0.9F)), PartPose.offsetAndRotation(0.0F, -11.1F, 0.0F, 0.0F, 0.0F, -5.0F * DEG));
        PartDefinition upper_body = superior.addOrReplaceChild("upper_body", CubeListBuilder.create().texOffs(46, 52).addBox(-5.0F, -10.0F, -5.0F, 10.0F, 10.0F, 10.0F, new CubeDeformation(-0.5F)).texOffs(48, 28).addBox(-5.0F, -10.0F, -6.5F, 10.0F, 10.0F, 13.0F, new CubeDeformation(-1.2F)), PartPose.offset(0.0F, 9.0F, 0.0F));
        upper_body.addOrReplaceChild("upper_body_3_r", CubeListBuilder.create().texOffs(0, 52).addBox(-5.0F, -5.0F, -6.5F, 10.0F, 10.0F, 13.0F, new CubeDeformation(-1.2F)), PartPose.offsetAndRotation(0.0F, -5.0F, 0.0F, 0.0F, 90.0F * DEG, 0.0F));
        upper_body.addOrReplaceChild("button_r", CubeListBuilder.create().texOffs(32, 109).addBox(-1.0F, -1.0F, -0.9F, 2.0F, 2.0F, 2.0F, new CubeDeformation(-0.4F)), PartPose.offsetAndRotation(0.0F, -7.0F, 5.0F, 0.0F, 0.0F, 45.0F * DEG));
        upper_body.addOrReplaceChild("button_2_r", CubeListBuilder.create().texOffs(40, 109).addBox(-1.0F, -1.0F, -0.9F, 2.0F, 2.0F, 2.0F, new CubeDeformation(-0.4F)), PartPose.offsetAndRotation(0.0F, -3.8F, 5.0F, 0.0F, 0.0F, 45.0F * DEG));
        PartDefinition scarf = superior.addOrReplaceChild("scarf", CubeListBuilder.create(), PartPose.offset(-2.362F, 0.6002F, 3.3138F));
        scarf.addOrReplaceChild("scarf_r", CubeListBuilder.create().texOffs(72, 93).addBox(-4.0F, -1.0F, -4.0F, 8.0F, 2.0F, 8.0F, new CubeDeformation(0.6F)), PartPose.offsetAndRotation(2.362F, -1.7002F, -3.3138F, 0.0F, 0.0F, -2.5F * DEG));
        scarf.addOrReplaceChild("scarf_tail_r", CubeListBuilder.create().texOffs(64, 93).addBox(0.7F, -5.0F, -0.3F, 3.0F, 10.0F, 1.0F, new CubeDeformation(0.1F)), PartPose.offsetAndRotation(-3.6358F, 3.0659F, 1.7862F, 6.9831F * DEG, 0.4871F * DEG, 8.5297F * DEG));
        scarf.addOrReplaceChild("scarf_knot_r", CubeListBuilder.create().texOffs(98, 109).addBox(-1.0F, -1.0F, -0.5F, 2.0F, 2.0F, 1.0F, new CubeDeformation(0.3F)), PartPose.offsetAndRotation(-0.9071F, -1.6682F, 1.3477F, 6.794F * DEG, 1.6895F * DEG, -1.3997F * DEG));
        PartDefinition right_arm = superior.addOrReplaceChild("right_arm", CubeListBuilder.create(), PartPose.offsetAndRotation(-5.0F, 2.0F, -1.0F, 0.0F, 180.0F * DEG, -57.2958F * DEG));
        right_arm.addOrReplaceChild("right_arm_r", CubeListBuilder.create().texOffs(0, 105).addBox(-2.7671F, -1.1346F, -2.3F, 10.0F, 2.0F, 2.0F, new CubeDeformation(-0.5F)), PartPose.offsetAndRotation(0.0F, 0.0F, 0.0F, 0.0F, 0.0F, -22.5F * DEG));
        right_arm.addOrReplaceChild("right_arm_2_r", CubeListBuilder.create().texOffs(24, 105).addBox(-5.0F, -1.0F, -1.0F, 6.0F, 2.0F, 2.0F, new CubeDeformation(-0.5F)), PartPose.offsetAndRotation(7.9739F, -5.1471F, -4.3815F, -20.4681F * DEG, 43.8533F * DEG, -50.8133F * DEG));
        right_arm.addOrReplaceChild("right_arm_detail_r", CubeListBuilder.create().texOffs(72, 105).addBox(-0.7F, -0.2F, -1.9F, 3.0F, 2.0F, 2.0F, new CubeDeformation(-0.8F)), PartPose.offsetAndRotation(4.7824F, -4.4119F, -0.8568F, 46.8147F * DEG, 9.1823F * DEG, 58.9819F * DEG));
        PartDefinition right_hand = right_arm.addOrReplaceChild("right_hand", CubeListBuilder.create(), PartPose.offset(8.3388F, -7.1016F, -5.5657F));
        right_hand.addOrReplaceChild("right_hand_r", CubeListBuilder.create().texOffs(40, 105).addBox(-2.7F, -2.7F, -1.0F, 4.0F, 2.0F, 2.0F, new CubeDeformation(-0.5F)), PartPose.offsetAndRotation(0.0F, 0.0F, 0.0F, -44.0685F * DEG, -19.9035F * DEG, -131.8763F * DEG));
        PartDefinition right_finger_top = right_hand.addOrReplaceChild("right_finger_top", CubeListBuilder.create(), PartPose.offset(-1.8417F, 0.7898F, 3.0749F));
        right_finger_top.addOrReplaceChild("right_upper_finger_r", CubeListBuilder.create().texOffs(52, 105).addBox(1.585F, -0.3979F, -1.6F, 3.0F, 2.0F, 2.0F, new CubeDeformation(-0.6F)), PartPose.offsetAndRotation(0.0F, 0.0F, 0.0F, -10.7305F * DEG, 46.5585F * DEG, -37.1277F * DEG));
        PartDefinition right_finger_bottom = right_hand.addOrReplaceChild("right_finger_bottom", CubeListBuilder.create(), PartPose.offset(0.9028F, 1.3644F, -0.1924F));
        right_finger_bottom.addOrReplaceChild("right_bottom_finger_r", CubeListBuilder.create().texOffs(62, 105).addBox(-1.5F, -1.0F, -1.2F, 3.0F, 2.0F, 2.0F, new CubeDeformation(-0.6F)), PartPose.offsetAndRotation(0.0F, 0.0F, 0.0F, -36.138F * DEG, 33.2233F * DEG, -75.6184F * DEG));
        PartDefinition snowball = right_hand.addOrReplaceChild("snowball", CubeListBuilder.create().texOffs(12, 28).addBox(-1.5F, -1.5F, -1.5F, 3.0F, 3.0F, 3.0F, new CubeDeformation(0.0F)), PartPose.offset(0.1812F, 0.6816F, -0.6343F));
        PartDefinition left_arm = superior.addOrReplaceChild("left_arm", CubeListBuilder.create(), PartPose.offsetAndRotation(5.0F, 2.0F, -1.0F, 0.0F, -180.0F * DEG, 57.2958F * DEG));
        left_arm.addOrReplaceChild("left_arm_r", CubeListBuilder.create().texOffs(82, 105).addBox(-7.2329F, -1.1346F, -2.3F, 10.0F, 2.0F, 2.0F, new CubeDeformation(-0.5F)), PartPose.offsetAndRotation(0.0F, 0.0F, 0.0F, 0.0F, 0.0F, 22.5F * DEG));
        left_arm.addOrReplaceChild("left_arm_2_r", CubeListBuilder.create().texOffs(106, 105).addBox(-1.0F, -1.0F, -1.0F, 6.0F, 2.0F, 2.0F, new CubeDeformation(-0.5F)), PartPose.offsetAndRotation(-7.9739F, -5.1471F, -4.3815F, -20.4681F * DEG, -43.8533F * DEG, 50.8133F * DEG));
        left_arm.addOrReplaceChild("left_arm_detail_r", CubeListBuilder.create().texOffs(64, 109).addBox(-1.5F, -1.0F, -1.0F, 3.0F, 2.0F, 2.0F, new CubeDeformation(-0.8F)), PartPose.offsetAndRotation(-7.5559F, -3.2698F, -2.88F, 45.235F * DEG, 16.3882F * DEG, -83.1337F * DEG));
        PartDefinition left_hand = left_arm.addOrReplaceChild("left_hand", CubeListBuilder.create(), PartPose.offset(-8.3388F, -7.1016F, -5.5657F));
        left_hand.addOrReplaceChild("left_hand_r", CubeListBuilder.create().texOffs(0, 109).addBox(-1.3F, -2.7F, -1.0F, 4.0F, 2.0F, 2.0F, new CubeDeformation(-0.5F)), PartPose.offsetAndRotation(0.0F, 0.0F, 0.0F, -44.0685F * DEG, 19.9035F * DEG, 131.8763F * DEG));
        PartDefinition left_finger_top = left_hand.addOrReplaceChild("left_finger_top", CubeListBuilder.create(), PartPose.offset(-0.3484F, 0.0656F, 0.857F));
        left_finger_top.addOrReplaceChild("left_upper_finger_r", CubeListBuilder.create().texOffs(12, 109).addBox(-4.585F, -0.3979F, -1.6F, 3.0F, 2.0F, 2.0F, new CubeDeformation(-0.6F)), PartPose.offsetAndRotation(1.5748F, 0.5903F, 2.7224F, -10.7305F * DEG, -46.5585F * DEG, 37.1277F * DEG));
        PartDefinition left_finger_bottom = left_hand.addOrReplaceChild("left_finger_bottom", CubeListBuilder.create(), PartPose.offset(-0.9028F, 1.3644F, -0.1924F));
        left_finger_bottom.addOrReplaceChild("left_bottom_finger_r", CubeListBuilder.create().texOffs(22, 109).addBox(-1.5F, -1.0F, -1.2F, 3.0F, 2.0F, 2.0F, new CubeDeformation(-0.6F)), PartPose.offsetAndRotation(0.0F, 0.0F, 0.0F, -36.138F * DEG, -33.2233F * DEG, 75.6184F * DEG));
        PartDefinition lower_body = all.addOrReplaceChild("lower_body", CubeListBuilder.create().texOffs(0, 28).addBox(-6.0F, -12.0F, -6.0F, 12.0F, 12.0F, 12.0F, new CubeDeformation(-0.5F)).texOffs(0, 0).addBox(-6.0F, -12.0F, -8.0F, 12.0F, 12.0F, 16.0F, new CubeDeformation(-1.5F)), PartPose.offset(0.0F, 20.0F, 0.0F));
        lower_body.addOrReplaceChild("button_3_r", CubeListBuilder.create().texOffs(90, 109).addBox(-1.0F, -1.0F, -0.9F, 2.0F, 2.0F, 2.0F, new CubeDeformation(-0.4F)), PartPose.offsetAndRotation(0.0F, -8.2F, 6.4F, 0.0F, 0.0F, 45.0F * DEG));
        lower_body.addOrReplaceChild("button_4_r", CubeListBuilder.create().texOffs(48, 109).addBox(-1.0F, -1.0F, -0.9F, 2.0F, 2.0F, 2.0F, new CubeDeformation(-0.4F)), PartPose.offsetAndRotation(0.0F, -5.1F, 6.4F, 0.0F, 0.0F, 45.0F * DEG));
        lower_body.addOrReplaceChild("lower_body_3_r", CubeListBuilder.create().texOffs(56, 0).addBox(-6.0F, -12.0F, -7.7F, 12.0F, 12.0F, 15.0F, new CubeDeformation(-1.5F)), PartPose.offsetAndRotation(0.0F, 0.0F, 0.0F, 0.0F, 92.5F * DEG, 0.0F));
        return LayerDefinition.create(mesh, 128, 128);
    }
}
