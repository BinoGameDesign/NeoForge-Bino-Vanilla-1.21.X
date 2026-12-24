package com.bino.binoschristmas.client.sleigh;

import com.bino.binoschristmas.sleigh.SleighEntity;
import com.bino.binoschristmas.mixin.client.LivingEntityRendererAccessor;
import com.mojang.blaze3d.vertex.PoseStack;
import net.minecraft.client.Minecraft;
import net.minecraft.client.animation.AnimationDefinition;
import net.minecraft.client.model.HumanoidModel;
import net.minecraft.client.model.PlayerModel;
import net.minecraft.client.model.geom.ModelPart;
import net.minecraft.client.player.AbstractClientPlayer;
import net.minecraft.client.renderer.MultiBufferSource;
import net.minecraft.client.renderer.RenderType;
import net.minecraft.client.renderer.entity.layers.HumanoidArmorLayer;
import net.minecraft.client.renderer.entity.layers.RenderLayer;
import net.minecraft.client.renderer.entity.player.PlayerRenderer;
import net.minecraft.client.renderer.texture.OverlayTexture;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.util.Mth;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.entity.player.PlayerModelPart;
import net.minecraft.world.phys.Vec3;
import org.jetbrains.annotations.Nullable;
import org.joml.Matrix4f;
import org.joml.Quaternionf;
import org.joml.Vector3f;

import java.util.Map;
import java.util.function.Function;

// (24/12, do zero) Jogador no treno. UMA conta so para tudo: as animacoes do player_sleigh.bbmodel viram a pose
// (compute) e o giro do corpo no mundo (tilt), e dai saem o corpo em 3a pessoa, a camera, os bracos em 1a pessoa e a
// ponta das redeas. Antes cada um tinha a sua conta, e as redeas acabavam no ar, longe das maos.
public final class SleighRider {
    private SleighRider() {}

    static final float HIP = 0.6f;              // quadril: blocos acima do pe (o ponto de montaria); o corpo gira aqui
    static final float MODEL = 0.9375f;         // o jogo desenha o jogador um pouco menor
    // mergulhando, o tronco so acompanha parte da inclinacao do treno; pernas e bracos vao com o treno (senao a camera
    // ficava atras da cabeca, olhando para dentro do pescoco)
    static final float TORSO_PITCH = 0.35f, TORSO_ROLL = 0.6f;
    static final float FP_LIFT = 22f;           // 1a pessoa olhando reto: maos mais altas, para aparecerem na tela

    private static final ModelPart ROOT = BoneAnim.dummy(), HEAD = BoneAnim.dummy(), RA = BoneAnim.dummy(), LA = BoneAnim.dummy(),
            RL = BoneAnim.dummy(), LL = BoneAnim.dummy();
    private static final ModelPart[] ALL = {ROOT, HEAD, RA, LA, RL, LL};
    private static final Map<String, ModelPart> PARTS = Map.of("root", ROOT, "head", HEAD, "right_arm", RA, "left_arm", LA, "right_leg", RL, "left_leg", LL);
    private static final Map<String, String> MIRROR = Map.of("root", "root", "head", "head", "right_arm", "left_arm", "left_arm", "right_arm",
            "right_leg", "left_leg", "left_leg", "right_leg");
    private static final Function<String, ModelPart> PLAIN = PARTS::get, MIRRORED = n -> PARTS.get(MIRROR.get(n));

    /** 1a pessoa de verdade (a camera na cabeca deste jogador) */
    public static boolean firstPerson(Player p) {
        Minecraft mc = Minecraft.getInstance();
        return p == mc.player && mc.getCameraEntity() == p && mc.options.getCameraType().isFirstPerson() && !mc.gameRenderer.getMainCamera().isDetached();
    }

    // toca uma animacao; mirror = para o outro lado (troca braco e perna, y e z mudam de sinal)
    private static void play(AnimationDefinition def, float sec, float weight, boolean mirror) {
        if (mirror) flip();
        BoneAnim.apply(def, sec, mirror ? MIRRORED : PLAIN, weight);
        if (mirror) flip();
    }
    private static void flip() { for (ModelPart q : ALL) { q.x = -q.x; q.yRot = -q.yRot; q.zRot = -q.zRot; } }

    private static void compute(Player p, SleighEntity s, float pt) {
        for (ModelPart q : ALL) BoneAnim.zero(q);
        float b = s.boarding(p, pt);
        boolean swap = s.swapping(p), mirror = s.boardSide(p) < 0;
        if (b < 1 && !swap) {
            play(PlayerSleighAnimations.BOARD, b * PlayerSleighAnimations.BOARD.lengthInSeconds(), 1, mirror);
            // comeca virado para onde o corpo ja estava e gira para o treno nos primeiros passos (yRot do modelo = sentido do yaw)
            float k = SleighEntity.smooth(b / 0.22f);
            float y = ROOT.yRot * Mth.RAD_TO_DEG;
            ROOT.yRot = (y + Mth.wrapDegrees(s.boardYaw(p) - y) * (1 - k)) * Mth.DEG_TO_RAD;
            return;
        }
        float t = s.gripSec(pt);
        boolean grip = t >= 0 && s.getControllingPassenger() == p;
        if (b < 1) play(PlayerSleighAnimations.SWAP, b * PlayerSleighAnimations.SWAP.lengthInSeconds(), 1, mirror);
        else {
            play(PlayerSleighAnimations.SIT, 0, 1, false);
            if (grip) reins(p, s, pt, t);
        }
        // pernas e bracos nas redeas ficam no angulo do treno, mesmo com o tronco mais em pe ou balancando
        float extra = (1 - TORSO_PITCH) * s.pitch(pt) * Mth.DEG_TO_RAD;
        float legs = extra - (b < 1 ? 0 : ROOT.xRot);
        RL.xRot += legs; LL.xRot += legs;
        if (grip) { RA.xRot += extra; LA.xRot += extra; }
    }

    private static void reins(Player p, SleighEntity s, float pt, float t) {
        float grab = PlayerSleighAnimations.REINS_GRAB.lengthInSeconds();
        if (t < grab) play(PlayerSleighAnimations.REINS_GRAB, t, 1, false);
        else {
            float in = Math.min(1, (t - grab) / 0.4f), age = (s.tickCount + pt) / 20f, fly = s.flyK();
            play(PlayerSleighAnimations.REINS_HOLD, 0, 1, false);
            play(PlayerSleighAnimations.REINS_IDLE, age, in, false);
            play(PlayerSleighAnimations.REINS_TROT, age, in * (1 - fly) * (float) Math.min(1, s.visualSpeed() * 5), false);
            play(PlayerSleighAnimations.REINS_FLY, age, in * fly, false);
            float snap = s.flickSec(pt);
            if (snap >= 0 && snap < PlayerSleighAnimations.REINS_SNAP.lengthInSeconds()) play(PlayerSleighAnimations.REINS_SNAP, snap, in, false);
            play(PlayerSleighAnimations.REINS_PULL, 0, in * s.pull(pt), false);
            float steer = s.steer(pt);
            play(PlayerSleighAnimations.REINS_TURN, 0, in * Math.abs(steer), steer < 0);
        }
        if (firstPerson(p)) {   // olhando para baixo as maos voltam para a altura normal
            float up = FP_LIFT * Mth.DEG_TO_RAD * SleighEntity.smooth(t / grab) * (1 - Mth.clamp(p.getViewXRot(pt) / 40f, 0, 1));
            RA.xRot -= up; LA.xRot -= up;
        }
    }

    // ---------------------------------------------------------------- corpo
    /** pose do modelo (chamado no fim do setupAnim do jogo) */
    public static void poseModel(HumanoidModel<?> m, Player p, SleighEntity s, float pt) {
        compute(p, s, pt);
        float b = s.boarding(p, pt);
        copy(RL, m.rightLeg); copy(LL, m.leftLeg);
        boolean grip = s.gripping(p);
        if (b < 1 || grip) {
            copy(RA, m.rightArm); copy(LA, m.leftArm);
            m.body.xRot = m.body.yRot = m.body.zRot = 0;
        }
        if (b < 1 && !s.swapping(p)) {   // a cabeca olha onde pisa; volta a seguir o olhar quando ja esta sentando
            float look = SleighEntity.smooth((b - 0.8f) / 0.2f);
            m.head.xRot = HEAD.xRot + m.head.xRot * look;
            m.head.yRot = HEAD.yRot + m.head.yRot * look;
            m.head.zRot = 0;
        }
        m.head.yRot = Mth.clamp(m.head.yRot, -1.4f, 1.4f);   // quem dirige fica de frente: a cabeca nao da a volta
        m.hat.copyFrom(m.head);
    }
    private static void copy(ModelPart from, ModelPart to) { to.xRot = from.xRot; to.yRot = from.yRot; to.zRot = from.zRot; }

    /** giro do corpo inteiro no mundo, em volta do quadril, a partir do pe do jogador */
    public static Matrix4f tilt(Player p, SleighEntity s, float pt) {
        compute(p, s, pt);
        float frame = (180f - Mth.rotLerp(pt, s.yRotO, s.getYRot())) * Mth.DEG_TO_RAD;
        float pitch = s.pitch(pt) * TORSO_PITCH + s.shakePitch(pt), roll = s.bank(pt) * TORSO_ROLL + s.shakeRoll(pt);
        float px = MODEL / 16f;
        // o espaco aqui (frente = -Z, direita = +X) e o do Blockbench; ROOT esta no do modelo do jogo (x e y trocados)
        return new Matrix4f().translate(0, HIP, 0).rotateY(frame)
                .rotateX(-pitch * Mth.DEG_TO_RAD).rotateZ(-roll * Mth.DEG_TO_RAD)
                .translate(-ROOT.x * px, -ROOT.y * px, ROOT.z * px)
                .rotateZ(ROOT.zRot).rotateY(-ROOT.yRot).rotateX(-ROOT.xRot)
                .rotateY(-frame).translate(0, -HIP, 0);
    }

    /** quanto o olho sai do lugar com o corpo inclinado (a camera de 1a pessoa vai junto com a cabeca) */
    public static Vec3 eyeOffset(Player p, SleighEntity s, float pt) {
        float eye = p.getEyeHeight();
        Vector3f v = tilt(p, s, pt).transformPosition(new Vector3f(0, eye, 0));
        return new Vec3(v.x, v.y - eye, v.z);
    }

    // ---------------------------------------------------------------- bracos e maos
    @Nullable
    private static PlayerModel<AbstractClientPlayer> model(Player p) {
        return (Object) Minecraft.getInstance().getEntityRenderDispatcher().getRenderer(p) instanceof PlayerRenderer r ? r.getModel() : null;
    }
    // as mesmas contas do LivingEntityRenderer, do pe do jogador ate o espaco do modelo
    private static Matrix4f toModel(Player p, SleighEntity s, float pt) {
        return tilt(p, s, pt).rotateY((180f - Mth.rotLerp(pt, p.yBodyRotO, p.yBodyRot)) * Mth.DEG_TO_RAD)
                .scale(-MODEL, -MODEL, MODEL).translate(0, -1.501f, 0);
    }

    /** meio do punho no mundo. side = +1 mao esquerda, -1 direita (no espaco do treno +X e a esquerda) */
    public static Vec3 hand(Player p, SleighEntity s, int side, float pt) {
        PlayerModel<AbstractClientPlayer> m = model(p);
        if (m == null) return p.getPosition(pt).add(0, 1.2, 0);
        Matrix4f mat = toModel(p, s, pt);
        ModelPart arm = side > 0 ? LA : RA;
        var pivot = (side > 0 ? m.leftArm : m.rightArm).getInitialPose();
        Vector3f v = mat.translate(pivot.x / 16f, pivot.y / 16f, pivot.z / 16f)
                .rotate(new Quaternionf().rotationZYX(arm.zRot, arm.yRot, arm.xRot)).transformPosition(new Vector3f(side / 16f, 9 / 16f, 0));
        return p.getPosition(pt).add(v.x, v.y, v.z);
    }

    /** 1a pessoa dirigindo: os bracos de verdade, no lugar deles no mundo (o desenho comeca no pe do treno) */
    public static void drawArms(AbstractClientPlayer p, SleighEntity s, float pt, PoseStack ps, MultiBufferSource buf, int light) {
        PlayerModel<AbstractClientPlayer> m = model(p);
        if (m == null) return;
        Vec3 at = p.getPosition(pt).subtract(s.getPosition(pt));
        ResourceLocation skin = p.getSkin().texture();
        ps.pushPose();
        ps.translate(at.x, at.y, at.z);
        ps.mulPose(toModel(p, s, pt));
        for (int side = -1; side <= 1; side += 2) {
            ModelPart arm = side > 0 ? m.leftArm : m.rightArm, sleeve = side > 0 ? m.leftSleeve : m.rightSleeve;
            arm.resetPose();
            copy(side > 0 ? LA : RA, arm);
            sleeve.copyFrom(arm);
            arm.visible = true;
            sleeve.visible = p.isModelPartShown(side > 0 ? PlayerModelPart.LEFT_SLEEVE : PlayerModelPart.RIGHT_SLEEVE);
            arm.render(ps, buf.getBuffer(RenderType.entitySolid(skin)), light, OverlayTexture.NO_OVERLAY);
            sleeve.render(ps, buf.getBuffer(RenderType.entityTranslucent(skin)), light, OverlayTexture.NO_OVERLAY);
        }
        armor(p, m, pt, ps, buf, light);
        ps.popPose();
    }

    /** desenhando so as mangas da armadura (ArmorSnowMixin esconde o resto) */
    public static boolean armorArms;
    // a camada de armadura do proprio jogo, entao vale para enfeite, encantamento e armaduras 3D de outros mods
    @SuppressWarnings({"unchecked", "rawtypes"})
    private static void armor(AbstractClientPlayer p, PlayerModel<AbstractClientPlayer> m, float pt, PoseStack ps, MultiBufferSource buf, int light) {
        for (ModelPart arm : new ModelPart[]{m.rightArm, m.leftArm}) {   // de perto a manga fica mais justa, na medida da mao normal do Mining (HandArmor)
            arm.xScale = arm.zScale = 0.78f;
            arm.yScale = 0.84f;
        }
        armorArms = true;
        try {
            for (RenderLayer layer : ((LivingEntityRendererAccessor) Minecraft.getInstance().getEntityRenderDispatcher().getRenderer(p)).binoschristmas$layers())
                if (layer instanceof HumanoidArmorLayer) layer.render(ps, buf, light, p, 0, 0, pt, p.tickCount + pt, 0, 0);
        } finally {
            armorArms = false;
            m.rightArm.resetPose(); m.leftArm.resetPose();   // o jogo nao desfaz a escala sozinho
        }
    }
}
