package com.bino.binoschristmas.client.golem;

import com.bino.binoschristmas.BinosChristmas;
import net.minecraft.client.model.HierarchicalModel;
import net.minecraft.client.model.geom.ModelLayerLocation;
import net.minecraft.client.model.geom.ModelPart;
import net.minecraft.util.Mth;
import net.minecraft.world.entity.animal.SnowGolem;

// Modelo do Golem de Neve feito pelo Bino (tools/blockbench/christmas/golem/snow_golem.bbmodel -> SnowGolemModelData).
// No Blockbench a frente dele ficou para +Z; o renderer gira o modelo inteiro 180 graus, entao aqui "olhar para baixo" e xRot negativo.
public class SnowGolemModel extends HierarchicalModel<SnowGolem> {
    public static final ModelLayerLocation LAYER = new ModelLayerLocation(BinosChristmas.id("snow_golem"), "main");
    static final float DEG = Mth.DEG_TO_RAD;
    /** quanto o chapeu sobe quando tem abobora (fica em cima dela) */
    static final float HAT_ON_PUMPKIN = 3.2f;   // abobora do tamanho do jogo (10x10x10)

    private final ModelPart root;
    final ModelPart head, hat, nose, eyeL, eyeR, upperBody, lowerBody, scarf, scarfTail;
    final ModelPart rightArm, leftArm, rightHand, leftHand, rightFingerTop, rightFingerBottom, leftFingerTop, leftFingerBottom;

    public SnowGolemModel(ModelPart root) {
        this.root = root;
        head = root.getChild("head");
        hat = head.getChild("hat");
        nose = head.getChild("nose");
        eyeL = head.getChild("eye_left_r");
        eyeR = head.getChild("eye_right_r");
        upperBody = root.getChild("upper_body");
        lowerBody = root.getChild("lower_body");
        scarf = root.getChild("scarf");
        scarfTail = scarf.getChild("scarf_tail_r");
        rightArm = root.getChild("right_arm");
        leftArm = root.getChild("left_arm");
        rightHand = rightArm.getChild("right_hand");
        leftHand = leftArm.getChild("left_hand");
        rightFingerTop = rightHand.getChild("right_finger_top");
        rightFingerBottom = rightHand.getChild("right_finger_bottom");
        leftFingerTop = leftHand.getChild("left_finger_top");
        leftFingerBottom = leftHand.getChild("left_finger_bottom");
    }

    @Override public ModelPart root() { return root; }

    @Override
    public void setupAnim(SnowGolem g, float limbSwing, float limbAmount, float age, float yaw, float pitch) {
        root.getAllParts().forEach(ModelPart::resetPose);
        head.yRot = yaw * DEG;
        head.xRot = -pitch * DEG;
        // o corpo de cima acompanha um pouco a cabeca, e os bracos vao junto (como no golem do jogo)
        float body = yaw * DEG * 0.25f;
        upperBody.yRot = body;
        turnAround(rightArm, body);
        turnAround(leftArm, body);
        // com abobora: sem olhos/nariz (ficam dentro dela) e o chapeu sobe para cima da abobora
        boolean pumpkin = g.hasPumpkin();
        nose.visible = eyeL.visible = eyeR.visible = !pumpkin;
        if (pumpkin) hat.y -= HAT_ON_PUMPKIN;
        // respiracao bem leve e dedinhos mexendo de vez em quando
        float breath = Mth.sin(age * 0.08f);
        upperBody.y += breath * 0.15f;
        head.y += breath * 0.2f;
        float twitch = Mth.sin(age * 0.05f + g.getId()) > 0.97f ? Mth.sin(age * 1.3f) * 0.25f : 0f;
        rightFingerTop.zRot += twitch; leftFingerTop.zRot -= twitch;
        GolemClient.pose(g, age, this);
        // cachecol vai junto com o corpo de cima (giro, respiracao, sono, risada) e a ponta balanca com o vento
        var ub = upperBody.getInitialPose();
        scarf.yRot = upperBody.yRot;
        scarf.zRot = upperBody.zRot * 0.6f;
        scarf.x += upperBody.x - ub.x;
        scarf.y += upperBody.y - ub.y;
        scarfTail.xRot += Mth.sin(age * 0.09f + g.getId()) * 0.06f + Math.min(0.35f, limbAmount * 0.5f);
        scarfTail.zRot += Mth.sin(age * 0.13f) * 0.04f;
    }

    // gira o ponto de encaixe do braco em volta do centro (eixo Y) e o braco junto
    private static void turnAround(ModelPart p, float a) {
        float x = p.x, z = p.z, c = Mth.cos(a), s = Mth.sin(a);
        p.x = x * c + z * s;
        p.z = -x * s + z * c;
        p.yRot += a;
    }
}
