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
        PartDefinition root = meshRoot.addOrReplaceChild("root", CubeListBuilder.create(), PartPose.offset(0.0F, 22.3F, 0.0F));
        PartDefinition body = root.addOrReplaceChild("body", CubeListBuilder.create().texOffs(0, 0).addBox(-4.5F, -4.5F, -9.0F, 9.0F, 9.0F, 18.0F, new CubeDeformation(0.0F)).texOffs(0, 66).addBox(-4.0F, -5.5F, -8.0F, 8.0F, 1.0F, 7.0F, new CubeDeformation(0.0F)), PartPose.offset(0.0F, -16.0F, 0.0F));
        body.addOrReplaceChild("belly_r", CubeListBuilder.create().texOffs(54, 0).addBox(-4.5F, -5.3F, -8.0F, 9.0F, 9.0F, 16.0F, new CubeDeformation(-0.7F)), PartPose.offsetAndRotation(0.0F, 1.6F, -1.0F, -2.5F * DEG, 0.0F, 0.0F));
        body.addOrReplaceChild("mane_r", CubeListBuilder.create().texOffs(46, 41).addBox(-3.5F, -3.5F, -2.0F, 7.0F, 8.0F, 4.0F, new CubeDeformation(0.0F)), PartPose.offsetAndRotation(0.0F, 1.0F, -9.25F, 5.0F * DEG, 0.0F, 0.0F));
        PartDefinition tail = body.addOrReplaceChild("tail", CubeListBuilder.create().texOffs(12, 74).addBox(-1.5F, -0.5F, 0.0F, 3.0F, 3.0F, 2.0F, new CubeDeformation(0.0F)), PartPose.offsetAndRotation(0.0F, -4.0F, 9.0F, -25.0F * DEG, 0.0F, 0.0F));
        tail.addOrReplaceChild("tail_r", CubeListBuilder.create().texOffs(74, 66).addBox(-1.5F, -2.9108F, 1.118F, 3.0F, 4.0F, 2.0F, new CubeDeformation(-0.1F)), PartPose.offsetAndRotation(0.0F, 0.0F, 0.0F, -30.0F * DEG, 0.0F, 0.0F));
        PartDefinition harness = body.addOrReplaceChild("harness", CubeListBuilder.create().texOffs(120, 74).addBox(-1.0F, 2.95F, -4.75F, 2.0F, 2.0F, 2.0F, new CubeDeformation(0.05F)).texOffs(36, 80).addBox(-1.0F, 4.2F, -4.75F, 2.0F, 1.0F, 2.0F, new CubeDeformation(0.5F)).texOffs(44, 80).addBox(-0.45F, 4.1F, -4.2F, 1.0F, 2.0F, 1.0F, new CubeDeformation(-0.3F)).texOffs(48, 80).addBox(-0.45F, 5.9F, -4.2F, 1.0F, 1.0F, 1.0F, new CubeDeformation(-0.1F)), PartPose.offset(0.0F, 0.0F, -8.0F));
        harness.addOrReplaceChild("collar_r", CubeListBuilder.create().texOffs(0, 27).addBox(-5.0F, -6.3F, -2.25F, 10.0F, 11.0F, 3.0F, new CubeDeformation(0.0F)), PartPose.offsetAndRotation(0.0F, 0.0F, 0.0F, -27.5F * DEG, 0.0F, 0.0F));
        harness.addOrReplaceChild("strap_r", CubeListBuilder.create().texOffs(52, 27).addBox(-5.0F, -5.0F, -1.5F, 10.0F, 10.0F, 3.0F, new CubeDeformation(0.0F)), PartPose.offsetAndRotation(0.0F, 0.0F, 8.3F, -7.5F * DEG, 0.0F, 0.0F));
        harness.addOrReplaceChild("strap_r2", CubeListBuilder.create().texOffs(26, 27).addBox(-5.0F, -5.0F, -1.5F, 10.0F, 10.0F, 3.0F, new CubeDeformation(-0.1F)), PartPose.offsetAndRotation(0.0F, -0.5221F, 4.3342F, 72.5F * DEG, 0.0F, 0.0F));
        harness.addOrReplaceChild("bell_l_r", CubeListBuilder.create().texOffs(0, 80).addBox(-1.0F, -1.0F, -1.0F, 2.0F, 2.0F, 2.0F, new CubeDeformation(-0.25F)), PartPose.offsetAndRotation(-2.75F, 3.75F, -3.45F, 0.0F, 0.0F, -7.5F * DEG));
        harness.addOrReplaceChild("bell_r_r", CubeListBuilder.create().texOffs(8, 80).addBox(-1.0F, -1.0F, -1.0F, 2.0F, 2.0F, 2.0F, new CubeDeformation(-0.25F)), PartPose.offsetAndRotation(2.75F, 3.75F, -3.45F, -5.0F * DEG, 0.0F, 7.5F * DEG));
        PartDefinition neck = body.addOrReplaceChild("neck", CubeListBuilder.create().texOffs(104, 0).addBox(-2.5F, -9.0F, -2.1F, 5.0F, 10.0F, 5.0F, new CubeDeformation(0.0F)), PartPose.offsetAndRotation(0.0F, -2.0F, -8.0F, 40.0F * DEG, 0.0F, 0.0F));
        PartDefinition head = neck.addOrReplaceChild("head", CubeListBuilder.create().texOffs(68, 41).addBox(-3.0F, -3.5F, -3.0F, 6.0F, 6.0F, 6.0F, new CubeDeformation(-0.2F)), PartPose.offsetAndRotation(0.0F, -8.5F, 0.0F, -40.0F * DEG, 0.0F, 0.0F));
        head.addOrReplaceChild("snout_r", CubeListBuilder.create().texOffs(92, 54).addBox(-2.0F, -1.4614F, -1.3126F, 4.0F, 4.0F, 5.0F, new CubeDeformation(-0.3F)), PartPose.offsetAndRotation(0.0F, 0.85F, -5.15F, 20.0F * DEG, 0.0F, 0.0F));
        head.addOrReplaceChild("snout_r2", CubeListBuilder.create().texOffs(58, 66).addBox(-1.5F, 1.0886F, -1.3126F, 3.0F, 1.0F, 5.0F, new CubeDeformation(-0.2F)), PartPose.offsetAndRotation(0.0F, 1.25F, -4.35F, 20.0F * DEG, 0.0F, 0.0F));
        PartDefinition nose = head.addOrReplaceChild("nose", CubeListBuilder.create(), PartPose.offset(0.0F, -1.0F, -7.5F));
        nose.addOrReplaceChild("nose_r", CubeListBuilder.create().texOffs(22, 74).addBox(-1.0F, -0.5669F, 0.2298F, 2.0F, 2.0F, 3.0F, new CubeDeformation(-0.2F)), PartPose.offsetAndRotation(0.0F, 1.7F, 0.3F, 15.0F * DEG, 0.0F, 0.0F));
        PartDefinition ear_l = head.addOrReplaceChild("ear_l", CubeListBuilder.create(), PartPose.offsetAndRotation(-3.0F, -2.5F, 1.5F, 0.0F, 0.0F, -30.0F * DEG));
        ear_l.addOrReplaceChild("ear_l_r", CubeListBuilder.create().texOffs(26, 80).addBox(-1.6F, -1.7F, -1.0F, 4.0F, 2.0F, 1.0F, new CubeDeformation(-0.2F)), PartPose.offsetAndRotation(-1.75F, -0.5F, 0.0F, 0.0F, 0.0F, 55.0F * DEG));
        PartDefinition ear_r = head.addOrReplaceChild("ear_r", CubeListBuilder.create(), PartPose.offsetAndRotation(3.0F, -2.5F, 1.5F, 0.0F, 0.0F, 30.0F * DEG));
        ear_r.addOrReplaceChild("ear_r_r", CubeListBuilder.create().texOffs(16, 80).addBox(-2.4F, -1.7F, -1.0F, 4.0F, 2.0F, 1.0F, new CubeDeformation(-0.2F)), PartPose.offsetAndRotation(1.75F, -0.5F, 0.0F, 0.0F, 0.0F, -55.0F * DEG));
        PartDefinition antler_r = head.addOrReplaceChild("antler_r", CubeListBuilder.create(), PartPose.offsetAndRotation(2.0F, -3.5F, 1.4F, -15.9733F * DEG, -4.6506F * DEG, 29.6155F * DEG));
        antler_r.addOrReplaceChild("beam_r_r", CubeListBuilder.create().texOffs(32, 74).addBox(-0.5F, -2.7F, -0.5F, 1.0F, 4.0F, 1.0F, new CubeDeformation(0.2F)), PartPose.offsetAndRotation(0.0F, 0.0F, 0.0F, -17.5F * DEG, 0.0F, 0.0F));
        antler_r.addOrReplaceChild("beam_r_r2", CubeListBuilder.create().texOffs(88, 74).addBox(1.7733F, -2.2927F, -0.8827F, 1.0F, 4.0F, 1.0F, new CubeDeformation(0.0F)), PartPose.offsetAndRotation(-2.63F, 0.0875F, -1.5642F, 50.2161F * DEG, 8.1012F * DEG, -20.6499F * DEG));
        antler_r.addOrReplaceChild("beam_r_r3", CubeListBuilder.create().texOffs(50, 66).addBox(-0.2584F, -3.33F, -0.4478F, 1.0F, 6.0F, 1.0F, new CubeDeformation(0.1F)), PartPose.offsetAndRotation(1.4936F, -4.5303F, 1.966F, -26.8765F * DEG, 12.4584F * DEG, 32.763F * DEG));
        antler_r.addOrReplaceChild("beam_r_r4", CubeListBuilder.create().texOffs(48, 74).addBox(-0.5F, -1.0F, -0.5F, 1.0F, 4.0F, 1.0F, new CubeDeformation(0.0F)), PartPose.offsetAndRotation(3.6617F, -9.2909F, 4.7137F, -30.1752F * DEG, -12.8027F * DEG, 12.5091F * DEG));
        antler_r.addOrReplaceChild("beam_r_r5", CubeListBuilder.create().texOffs(56, 74).addBox(-0.2948F, -2.7853F, -0.1243F, 1.0F, 4.0F, 1.0F, new CubeDeformation(0.0F)), PartPose.offsetAndRotation(1.952F, -6.0642F, 3.5942F, -60.4301F * DEG, -21.0222F * DEG, -3.6613F * DEG));
        antler_r.addOrReplaceChild("beam_r_r6", CubeListBuilder.create().texOffs(52, 74).addBox(-1.1305F, -1.9863F, -0.452F, 1.0F, 4.0F, 1.0F, new CubeDeformation(0.0F)), PartPose.offsetAndRotation(-0.2149F, -4.3823F, 1.717F, -22.5233F * DEG, -27.3484F * DEG, -6.571F * DEG));
        PartDefinition antler_l = head.addOrReplaceChild("antler_l", CubeListBuilder.create(), PartPose.offsetAndRotation(-2.0F, -3.5F, 1.4F, -15.9733F * DEG, 4.6506F * DEG, -29.6155F * DEG));
        antler_l.addOrReplaceChild("beam_l_r", CubeListBuilder.create().texOffs(60, 74).addBox(-0.7052F, -2.7853F, -0.1243F, 1.0F, 4.0F, 1.0F, new CubeDeformation(0.0F)), PartPose.offsetAndRotation(-1.952F, -6.0642F, 3.5942F, -60.4301F * DEG, 21.0222F * DEG, 3.6613F * DEG));
        antler_l.addOrReplaceChild("beam_l_r2", CubeListBuilder.create().texOffs(64, 74).addBox(-0.5F, -2.7F, -0.5F, 1.0F, 4.0F, 1.0F, new CubeDeformation(0.2F)), PartPose.offsetAndRotation(0.0F, 0.0F, 0.0F, -17.5F * DEG, 0.0F, 0.0F));
        antler_l.addOrReplaceChild("beam_l_r3", CubeListBuilder.create().texOffs(54, 66).addBox(-0.7416F, -3.33F, -0.4478F, 1.0F, 6.0F, 1.0F, new CubeDeformation(0.1F)), PartPose.offsetAndRotation(-1.4936F, -4.5303F, 1.966F, -26.8765F * DEG, -12.4584F * DEG, -32.763F * DEG));
        antler_l.addOrReplaceChild("beam_l_r4", CubeListBuilder.create().texOffs(68, 74).addBox(-0.5F, -1.0F, -0.5F, 1.0F, 4.0F, 1.0F, new CubeDeformation(0.0F)), PartPose.offsetAndRotation(-3.6617F, -9.2909F, 4.7137F, -30.1752F * DEG, 12.8027F * DEG, -12.5091F * DEG));
        antler_l.addOrReplaceChild("beam_l_r5", CubeListBuilder.create().texOffs(72, 74).addBox(0.1305F, -1.9863F, -0.452F, 1.0F, 4.0F, 1.0F, new CubeDeformation(0.0F)), PartPose.offsetAndRotation(0.2149F, -4.3823F, 1.717F, -22.5233F * DEG, 27.3484F * DEG, 6.571F * DEG));
        antler_l.addOrReplaceChild("beam_l_r6", CubeListBuilder.create().texOffs(92, 74).addBox(-2.7733F, -2.2927F, -0.8827F, 1.0F, 4.0F, 1.0F, new CubeDeformation(0.0F)), PartPose.offsetAndRotation(2.63F, 0.0875F, -1.5642F, 50.2161F * DEG, -8.1012F * DEG, 20.6499F * DEG));
        PartDefinition leg_fl = body.addOrReplaceChild("leg_fl", CubeListBuilder.create(), PartPose.offset(-2.8F, 2.5F, -6.0F));
        leg_fl.addOrReplaceChild("upper_fl_r", CubeListBuilder.create().texOffs(104, 41).addBox(-1.5F, -5.5F, -1.5F, 3.0F, 9.0F, 3.0F, new CubeDeformation(-0.2F)), PartPose.offsetAndRotation(-0.5F, 3.0F, 0.0F, 5.0F * DEG, 0.0F, -5.5F * DEG));
        PartDefinition shin_fl = leg_fl.addOrReplaceChild("shin_fl", CubeListBuilder.create().texOffs(56, 54).addBox(-1.37F, 0.43F, -1.84F, 3.0F, 8.0F, 3.0F, new CubeDeformation(-0.2F)).texOffs(76, 74).addBox(-1.37F, 6.43F, -1.94F, 3.0F, 2.0F, 3.0F, new CubeDeformation(-0.2F)), PartPose.offset(-0.13F, 6.87F, 0.34F));
        shin_fl.addOrReplaceChild("knee_fl_r", CubeListBuilder.create().texOffs(96, 66).addBox(-1.5F, -1.5F, -1.6F, 3.0F, 3.0F, 3.0F, new CubeDeformation(0.1F)), PartPose.offsetAndRotation(0.0024F, -0.0027F, -0.0001F, 0.0F, 0.0F, -2.5F * DEG));
        PartDefinition leg_fr = body.addOrReplaceChild("leg_fr", CubeListBuilder.create(), PartPose.offset(2.8F, 2.5F, -6.0F));
        leg_fr.addOrReplaceChild("upper_fr_r", CubeListBuilder.create().texOffs(92, 41).addBox(-1.5F, -5.5F, -1.5F, 3.0F, 9.0F, 3.0F, new CubeDeformation(-0.2F)), PartPose.offsetAndRotation(0.5F, 3.0F, 0.0F, 5.0F * DEG, 0.0F, 5.5F * DEG));
        PartDefinition shin_fr = leg_fr.addOrReplaceChild("shin_fr", CubeListBuilder.create().texOffs(44, 54).addBox(-1.63F, 0.43F, -1.84F, 3.0F, 8.0F, 3.0F, new CubeDeformation(-0.2F)).texOffs(36, 74).addBox(-1.63F, 6.43F, -1.94F, 3.0F, 2.0F, 3.0F, new CubeDeformation(-0.2F)), PartPose.offset(0.13F, 6.87F, 0.34F));
        shin_fr.addOrReplaceChild("knee_fr_r", CubeListBuilder.create().texOffs(84, 66).addBox(-1.5F, -1.5F, -1.6F, 3.0F, 3.0F, 3.0F, new CubeDeformation(0.1F)), PartPose.offsetAndRotation(-0.0024F, -0.0027F, -0.0001F, 0.0F, 0.0F, 2.5F * DEG));
        PartDefinition leg_bl = body.addOrReplaceChild("leg_bl", CubeListBuilder.create(), PartPose.offset(-3.4F, 2.0F, 6.5F));
        leg_bl.addOrReplaceChild("upper_bl_r", CubeListBuilder.create().texOffs(78, 27).addBox(-2.0F, -3.4F, -4.3F, 4.0F, 6.0F, 7.0F, new CubeDeformation(0.0F)), PartPose.offsetAndRotation(0.0F, -1.2F, 0.0F, 5.0F * DEG, 0.0F, 0.0F));
        leg_bl.addOrReplaceChild("upper_bl_r2", CubeListBuilder.create().texOffs(100, 27).addBox(-3.1F, 0.6F, -4.3F, 5.0F, 6.0F, 7.0F, new CubeDeformation(-0.9F)), PartPose.offsetAndRotation(0.0F, -1.2F, 0.0F, 15.0F * DEG, 0.0F, 0.0F));
        leg_bl.addOrReplaceChild("upper_bl_r3", CubeListBuilder.create().texOffs(0, 54).addBox(-2.5F, -3.0F, -2.3F, 5.0F, 6.0F, 6.0F, new CubeDeformation(-1.1F)), PartPose.offsetAndRotation(-0.6F, 5.2528F, 1.4184F, 32.5F * DEG, 0.0F, 0.0F));
        PartDefinition shin_bl = leg_bl.addOrReplaceChild("shin_bl", CubeListBuilder.create(), PartPose.offset(-0.4F, 5.9F, 3.9F));
        shin_bl.addOrReplaceChild("lower_bl_r", CubeListBuilder.create().texOffs(68, 54).addBox(-1.9F, -0.5F, 2.2F, 3.0F, 7.0F, 3.0F, new CubeDeformation(-0.1F)), PartPose.offsetAndRotation(0.3651F, 0.9985F, -3.9F, -7.5F * DEG, 0.0F, 0.0F));
        shin_bl.addOrReplaceChild("lower_bl_r2", CubeListBuilder.create().texOffs(30, 66).addBox(-1.5F, -3.0F, -1.0F, 3.0F, 6.0F, 2.0F, new CubeDeformation(-0.3F)), PartPose.offsetAndRotation(-0.0349F, 6.3069F, -1.1191F, -17.5F * DEG, 0.0F, 0.0F));
        shin_bl.addOrReplaceChild("hoof_bl_r", CubeListBuilder.create().texOffs(96, 74).addBox(-1.5F, -1.0F, -2.4F, 3.0F, 2.0F, 3.0F, new CubeDeformation(-0.1F)), PartPose.offsetAndRotation(0.0651F, 9.2985F, -1.3F, 0.0F, 0.0F, -3.5F * DEG));
        shin_bl.addOrReplaceChild("knee_bl_r", CubeListBuilder.create().texOffs(108, 66).addBox(-1.9F, -2.5F, 2.45F, 3.0F, 3.0F, 3.0F, new CubeDeformation(0.0F)), PartPose.offsetAndRotation(0.3651F, 0.9985F, -3.9F, -7.4929F * DEG, -0.3262F * DEG, -2.4786F * DEG));
        PartDefinition leg_br = body.addOrReplaceChild("leg_br", CubeListBuilder.create(), PartPose.offset(3.4F, 2.0F, 6.5F));
        leg_br.addOrReplaceChild("upper_br_r", CubeListBuilder.create().texOffs(0, 41).addBox(-1.9F, 0.6F, -4.3F, 5.0F, 6.0F, 7.0F, new CubeDeformation(-0.9F)), PartPose.offsetAndRotation(0.0F, -1.2F, 0.0F, 15.0F * DEG, 0.0F, 0.0F));
        leg_br.addOrReplaceChild("upper_br_r2", CubeListBuilder.create().texOffs(24, 41).addBox(-2.0F, -3.4F, -4.3F, 4.0F, 6.0F, 7.0F, new CubeDeformation(0.0F)), PartPose.offsetAndRotation(0.0F, -1.2F, 0.0F, 5.0F * DEG, 0.0F, 0.0F));
        leg_br.addOrReplaceChild("upper_br_r3", CubeListBuilder.create().texOffs(22, 54).addBox(-2.5F, -3.0F, -2.3F, 5.0F, 6.0F, 6.0F, new CubeDeformation(-1.1F)), PartPose.offsetAndRotation(0.6F, 5.2528F, 1.4184F, 32.5F * DEG, 0.0F, 0.0F));
        PartDefinition shin_br = leg_br.addOrReplaceChild("shin_br", CubeListBuilder.create(), PartPose.offsetAndRotation(0.4F, 5.9F, 3.9F, 0.0F, 0.0F, -5.0F * DEG));
        shin_br.addOrReplaceChild("lower_br_r", CubeListBuilder.create().texOffs(80, 54).addBox(-1.1F, -0.5F, 2.2F, 3.0F, 7.0F, 3.0F, new CubeDeformation(-0.1F)), PartPose.offsetAndRotation(-0.3651F, 0.9985F, -3.9F, -7.5F * DEG, 0.0F, 0.0F));
        shin_br.addOrReplaceChild("lower_br_r2", CubeListBuilder.create().texOffs(40, 66).addBox(-1.5F, -3.0F, -1.0F, 3.0F, 6.0F, 2.0F, new CubeDeformation(-0.3F)), PartPose.offsetAndRotation(0.0349F, 6.3069F, -1.1191F, -17.5F * DEG, 0.0F, 0.0F));
        shin_br.addOrReplaceChild("hoof_br_r", CubeListBuilder.create().texOffs(108, 74).addBox(-1.5F, -1.0F, -2.4F, 3.0F, 2.0F, 3.0F, new CubeDeformation(-0.1F)), PartPose.offsetAndRotation(-0.0651F, 9.2985F, -1.3F, 0.0F, 0.0F, 3.5F * DEG));
        shin_br.addOrReplaceChild("knee_br_r", CubeListBuilder.create().texOffs(0, 74).addBox(-1.1F, -2.5F, 2.45F, 3.0F, 3.0F, 3.0F, new CubeDeformation(0.0F)), PartPose.offsetAndRotation(-0.3651F, 0.9985F, -3.9F, -7.4929F * DEG, 0.3262F * DEG, 2.4786F * DEG));
        return LayerDefinition.create(mesh, 128, 128);
    }
}
