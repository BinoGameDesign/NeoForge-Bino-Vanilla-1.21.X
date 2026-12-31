package com.bino.binosmovement.client.anim;

import com.bino.binosmovement.BinosMovement;
import com.bino.binosmovement.client.MovementHooks;
import com.mojang.blaze3d.vertex.PoseStack;
import net.minecraft.client.Minecraft;
import net.minecraft.client.model.HumanoidModel;
import net.minecraft.client.model.geom.ModelPart;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.util.Mth;
import net.minecraft.world.entity.HumanoidArm;
import net.minecraft.world.entity.player.Player;
import net.neoforged.api.distmarker.Dist;
import net.neoforged.bus.api.EventPriority;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.fml.common.EventBusSubscriber;
import net.neoforged.neoforge.client.event.RenderPlayerEvent;

import java.util.HashMap;
import java.util.HashSet;
import java.util.Map;
import java.util.Set;

// Animacoes do dia a dia feitas no Blockbench (assets/binosmovement/movement_anims/player.json, vindas de
// tools/blockbench/movimento.bbmodel). Cada jogador tem pesos que mudam suave entre elas (sem estalo).
//  - passada (andar, correr, para tras, de lado, agachado): uma fase so, que segue a distancia andada (STRIDE); as
//    animacoes tem os pes na mesma fase, entao andar + de lado misturados viram a diagonal e o pe nao desliza
//  - pulo / pulo_correndo: tocam uma vez ao sair do chao; queda e queda_longa: caindo
//  - uma vez so, por cima (Shot): aterrissar, aterrissar_pesado (4 blocos ou mais), freada, parado_olhar, espreguicar
//  - boiar, nadar, escada, flutuar (voo do criativo)
//  - em cima de tudo, pelas contas: o corpo inclina ao arrancar, ao parar e nas curvas
// Animacao que ainda nao existe no arquivo: fica a vida procedural (PlayerLife). Elytra, montado, dormindo ou
// rastejando: fica o jogo.
// Bracos: so quando estao livres (mao vazia ou segurando um item parado); usando item, batendo, escudo, arco: o jogo.
@EventBusSubscriber(modid = BinosMovement.MOD_ID, value = Dist.CLIENT)
public final class Locomotion {
    private Locomotion() {}

    private static final ResourceLocation FILE = ResourceLocation.fromNamespaceAndPath(BinosMovement.MOD_ID, "movement_anims/player.json");
    private static final String[] LOOPS = {"parado", "andar", "correr", "agachado", "andar_agachado", "queda", "pulo",
            "andar_tras", "andar_lado_d", "andar_lado_e", "girar", "queda_longa", "pulo_correndo", "boiar", "nadar", "escada", "flutuar"};
    private static final int IDLE = 0, WALK = 1, RUN = 2, CROUCH = 3, CROUCH_WALK = 4, FALL = 5, JUMP = 6, BACK = 7, SIDE_R = 8,
            SIDE_L = 9, TURN = 10, LONG_FALL = 11, RUN_JUMP = 12, FLOAT = 13, SWIM = 14, CLIMB = 15, HOVER = 16;
    // blocos por passada completa (os mesmos de STRIDE em tools/blockbench/gen_movimento.py)
    private static final float STRIDE_WALK = 2.0f, STRIDE_RUN = 2.75f, STRIDE_CROUCH = 1.15f;
    private static final float STRIDE_SWIM = 3.0f, STRIDE_CLIMB = 1.15f, TURN_STEP = 70f;   // TURN_STEP: graus por dois passinhos
    private static final float JUMP_TIME = 0.6f;
    private static final float CAMERA_SHARE = 0.5f;             // quanto do balanco do corpo vai para a camera

    private static final class State {
        final float[] w = new float[LOOPS.length];
        boolean ground = true;
        float air, jumpT = 99f, peakY = Float.NaN, vy;
        float gait, turn, swim, climb;          // fases (em voltas)
        float vf, vr, yawRate, lean, roll;      // velocidade para a frente/direita do corpo (blocos/s), giro (graus/s), inclinacoes
        float sprintT = 99f;                    // segundos desde que estava correndo a toda
        boolean leap, leapMirror;
        String shot; float shotT, shotK; boolean shotMirror;
        float idleT, nextIdle = 10f, idleTotal;
        float lastAge = -1;
        float exertion;          // cansaco (0..1): sobe correndo/pulando, desce parado -> respiracao mais rapida e funda
        float breath;            // fase da respiracao (radianos)
        final float seed;        // cada jogador com os proprios movimentos involuntarios
        State(int id) { seed = (id * 0.6180339f) % 1f * 100f; }
    }

    private static final Map<Integer, State> STATES = new HashMap<>();
    private static final Set<Integer> PUSHED = new HashSet<>();

    static Map<String, BbAnims.Anim> anims() { return BbAnims.load(FILE); }

    private static boolean skip(Player p) {
        return p.isSleeping() || p.isPassenger() || p.isFallFlying() || p.isSpectator() || p.isAutoSpinAttack()
                || (p.isVisuallySwimming() && !p.isInWater());
    }

    // pose do dia a dia agora (null = sem animacao do Blockbench para o estado atual)
    public static BbAnims.Sample sample(Player p, float pt) {
        Map<String, BbAnims.Anim> an = anims();
        if (an.isEmpty() || skip(p)) return null;
        State s = STATES.computeIfAbsent(p.getId(), State::new);
        // relogio: sempre o do quadro. O retrato do visor desenha com outro pt e fazia o tempo das animacoes andar a mais
        float frame = Minecraft.getInstance().getTimer().getGameTimeDeltaPartialTick(false);
        float age = p.tickCount + frame;
        float dt = s.lastAge < 0 ? 0f : Mth.clamp((age - s.lastAge) / 20f, 0f, 0.25f);
        s.lastAge = age;
        if (dt > 0f) step(p, s, dt, an);

        BbAnims.Sample out = null;
        float total = 0f;
        for (int i = 0; i < LOOPS.length; i++) {
            if (s.w[i] < 0.002f) continue;
            BbAnims.Anim a = an.get(LOOPS[i]);
            if (a == null) continue;
            BbAnims.Sample si = switch (i) {
                case WALK, RUN, BACK, SIDE_R, SIDE_L, CROUCH_WALK -> BbAnims.loop(a, s.gait * a.length());
                case TURN -> BbAnims.loop(a, s.turn * a.length());
                case SWIM -> BbAnims.loop(a, s.swim * a.length());
                case CLIMB -> BbAnims.loop(a, s.climb * a.length());
                case JUMP -> BbAnims.at(a, Math.min(s.jumpT, a.length()));
                case RUN_JUMP -> { BbAnims.Sample j = BbAnims.at(a, Math.min(s.jumpT, a.length())); yield s.leapMirror ? BbAnims.mirror(j) : j; }
                default -> BbAnims.loop(a, age / 20f + s.seed);
            };
            total += s.w[i];
            out = out == null ? si : BbAnims.mix(out, si, s.w[i] / total);
        }
        if (out == null) return null;
        // uma vez so, por cima (some no fim)
        BbAnims.Anim a = s.shot == null ? null : an.get(s.shot);
        if (a != null) {
            boolean land = s.shot.startsWith("aterrissar");
            float in = land ? 0.03f : 0.14f, fade = 0.15f;
            float k = s.shotK * Mth.clamp(s.shotT / in, 0f, 1f) * Mth.clamp((a.length() - s.shotT) / fade, 0f, 1f);
            BbAnims.Sample top = BbAnims.at(a, s.shotT);
            // aterrissou andando: o corpo afunda, mas as pernas continuam a passada (antes elas travavam e o boneco deslizava)
            float legs = land ? 1f - 0.85f * moving(s) : 1f;
            out = BbAnims.mix(out, s.shotMirror ? BbAnims.mirror(top) : top, k, k * legs);
        }
        float free = 1f - s.w[SWIM];   // nadando, quem deita o corpo e' o jogo
        // voando (criativo) e boiando: o corpo deita um pouco para onde vai
        float glide = s.w[HOVER] * Mth.clamp(s.vf * 1.1f, -8f, 20f) + s.w[FLOAT] * Mth.clamp(s.vf * 6f, -8f, 20f);
        return BbAnims.tilt(out, (s.lean - glide) * free, (p.getMainArm() == HumanoidArm.RIGHT ? s.roll : -s.roll) * free);
    }

    private static float moving(State s) { return Mth.clamp((Mth.sqrt(s.vf * s.vf + s.vr * s.vr) - 0.15f) / 1.0f, 0f, 1f); }

    private static void play(State s, String name, boolean mirror) { s.shot = name; s.shotT = 0f; s.shotK = 1f; s.shotMirror = mirror; }

    // fases, pesos de cada animacao (seguem o estado com suavidade) e os gatilhos (pulo, aterrissagem, freada, parado)
    private static void step(Player p, State s, float dt, Map<String, BbAnims.Anim> an) {
        boolean ground = p.onGround(), sprint = p.isSprinting() && ground, crouch = p.isCrouching();
        double y = p.getY();
        // velocidades pela posicao (vale tambem para os outros jogadores, que o cliente so ve andar)
        s.vy = (float) Mth.clamp(y - p.yo, -4, 4);   // blocos por tick
        float dx = (float) (p.getX() - p.xo) * 20f, dz = (float) (p.getZ() - p.zo) * 20f;
        float raw = Mth.sqrt(dx * dx + dz * dz);
        if (raw > 40f) { dx = dz = raw = 0f; }        // teleporte
        float sin = Mth.sin(p.yBodyRot * Mth.DEG_TO_RAD), cos = Mth.cos(p.yBodyRot * Mth.DEG_TO_RAD);
        float f = -dx * sin + dz * cos, r = -dx * cos - dz * sin;
        // o corpo inclina na arrancada (frente), na parada (tras) e para dentro da curva
        float yaw = Mth.wrapDegrees(p.yBodyRot - p.yBodyRotO) * 20f;
        float ease = 1f - (float) Math.exp(-dt * 9f);
        s.yawRate += (yaw - s.yawRate) * ease;
        s.lean += (Mth.clamp((s.vf - f) * 2.2f, -11f, 11f) - s.lean) * ease;
        s.roll += (Mth.clamp(-s.yawRate * Math.max(0f, s.vf) * 0.011f, -11f, 11f) - s.roll) * ease;
        s.vf += (f - s.vf) * ease;
        s.vr += (r - s.vr) * ease;
        float speed = Mth.sqrt(s.vf * s.vf + s.vr * s.vr), moving = moving(s);

        if (ground && !s.ground) {   // tocou o chao: a altura da queda escolhe a aterrissagem
            float fall = Float.isNaN(s.peakY) ? 0f : (float) (s.peakY - y);
            boolean soft = p.isInWater() || p.onClimbable() || p.getAbilities().flying;
            if (!soft && fall >= 1.2f) play(s, fall >= 4f ? "aterrissar_pesado" : "aterrissar", false);
            if (!soft && fall >= 1.2f) s.exertion = Math.min(1f, s.exertion + (fall >= 4f ? 0.15f : 0.04f));
        }
        if (!ground && s.ground && s.vy > 0.05f) {   // saiu do chao subindo: pulo
            s.jumpT = 0f;
            s.leapMirror = s.gait % 1f > 0.45f;      // o pe esquerdo estava no chao: a perna direita vai na frente
            s.leap = speed > 4.6f && s.vf > 3f;
        }
        boolean wet = p.isInWater() || p.isInLava();
        if (ground || wet || p.onClimbable() || p.getAbilities().flying) s.peakY = Float.NaN;
        else s.peakY = Float.isNaN(s.peakY) ? (float) y : Math.max(s.peakY, (float) y);
        s.ground = ground;
        s.air = ground ? 0f : s.air + dt;
        s.jumpT += dt;

        // freada: estava correndo a toda e parou
        s.sprintT = sprint && raw > 4.8f ? 0f : s.sprintT + dt;
        if (ground && !crouch && s.sprintT > 0f && s.sprintT < 0.3f && raw < 2.5f) { play(s, "freada", s.gait % 1f > 0.45f); s.sprintT = 99f; }

        // parado ha um tempo: olha em volta; ha muito tempo: as vezes se espreguica
        boolean still = ground && !crouch && !wet && raw < 0.1f && Math.abs(yaw) < 5f && !p.swinging && !p.isUsingItem();
        s.idleT = still && s.shot == null ? s.idleT + dt : 0f;
        s.idleTotal = still ? s.idleTotal + dt : 0f;
        if (s.idleT > s.nextIdle) {
            boolean stretch = s.idleTotal > 40f && p.getRandom().nextFloat() < 0.4f;
            play(s, stretch ? "espreguicar" : "parado_olhar", p.getRandom().nextBoolean());
            s.nextIdle = 9f + 11f * p.getRandom().nextFloat();
        }
        if (s.shot != null) {
            boolean keep = switch (s.shot) {
                case "freada" -> ground && !crouch && raw < 3.2f;
                case "parado_olhar", "espreguicar" -> still;
                default -> ground;
            };
            s.shotT += dt;
            s.shotK += ((keep ? 1f : 0f) - s.shotK) * (1f - (float) Math.exp(-dt * 14f));
            BbAnims.Anim a = an.get(s.shot);
            if (a == null || s.shotT >= a.length() || (!keep && s.shotK < 0.02f)) s.shot = null;
        }

        // cansaco e respiracao
        s.exertion = Mth.clamp(s.exertion + (sprint ? 0.22f * dt : -0.06f * dt), 0f, 1f);
        float rate = 0.26f + 0.55f * s.exertion;   // respiracoes por segundo (parado ~16 por minuto; cansado ~48)
        s.breath = (s.breath + dt * rate * Mth.TWO_PI) % (Mth.TWO_PI * 1000f);

        // fases
        float stride = crouch ? STRIDE_CROUCH : Mth.lerp(s.w[RUN], STRIDE_WALK, STRIDE_RUN);
        stride *= Mth.sqrt(Math.max(1f, speed / 6f));   // muito rapido (pocao): passada maior em vez de pernas voando
        if (ground) s.gait = (s.gait + speed * dt / stride) % 1f;
        s.turn = (s.turn + Math.abs(s.yawRate) * dt / TURN_STEP) % 1f;
        s.swim = (s.swim + Math.max(Mth.sqrt(raw * raw + s.vy * s.vy * 400f) / STRIDE_SWIM, 0.35f) * dt) % 1f;
        s.climb = Mth.positiveModulo(s.climb + s.vy * 20f * dt / STRIDE_CLIMB, 1f);

        float[] target = new float[LOOPS.length];
        if (p.isVisuallySwimming()) target[SWIM] = 1f;
        else if (p.getAbilities().flying) target[HOVER] = 1f;
        else if (!ground && p.onClimbable()) target[CLIMB] = 1f;
        else if (!ground && wet) target[FLOAT] = 1f;
        else if (ground || (s.jumpT > JUMP_TIME && s.air < 0.15f)) {   // (descer um degrau ainda e' andar)
            float still1 = 1f - moving;
            if (crouch) { target[CROUCH] = still1; target[CROUCH_WALK] = moving; }
            else {
                float turn = still1 * Mth.clamp((Math.abs(s.yawRate) - 30f) / 90f, 0f, 1f);
                target[IDLE] = still1 - turn;
                target[TURN] = turn;
                float sum = Math.max(1e-3f, Math.abs(s.vf) + Math.abs(s.vr)), side = moving * Math.abs(s.vr) / sum, along = moving - side;
                target[s.vf < 0f ? BACK : p.isSprinting() ? RUN : WALK] = along;
                boolean right = (s.vr > 0f) == (p.getMainArm() == HumanoidArm.RIGHT);   // canhoto: as animacoes saem espelhadas
                target[right ? SIDE_R : SIDE_L] = side;
            }
        } else if (s.jumpT < JUMP_TIME || s.vy > -0.3f) target[s.leap && s.jumpT < 5f ? RUN_JUMP : JUMP] = 1f;
        else {
            float drop = Mth.clamp((s.air - 1.1f) / 0.4f, 0f, 1f);
            target[FALL] = 1f - drop;
            target[LONG_FALL] = drop;
        }
        float k = 1f - (float) Math.exp(-dt * (s.jumpT < 0.15f ? 30f : 12f));   // o pulo entra na hora
        for (int i = 0; i < target.length; i++) s.w[i] += (target[i] - s.w[i]) * k;
    }

    // pose no modelo (chamado no fim do setupAnim); false = nada do Blockbench agora (fica a vida procedural)
    public static boolean pose(HumanoidModel<?> m, Player p, float ageInTicks) {
        if (MovementHooks.stance(p)) return false;   // guarda de combate: fica a vida procedural (PlayerLife)
        float pt = Mth.clamp(ageInTicks - p.tickCount, 0f, 1f);
        BbAnims.Sample a = sample(p, pt);
        if (a == null) return false;
        boolean right = p.getMainArm() == HumanoidArm.RIGHT;
        boolean mir = !right;
        m.body.zRot = 0f;
        BbAnims.part(m.body, a, "body", 1f, mir, 0, 0, 0, false);
        BbAnims.part(m.head, a, "head", 1f, mir, 0, 0, 0, true);
        BbAnims.part(right ? m.rightLeg : m.leftLeg, a, "right_leg", 1f, mir, right ? -1.9f : 1.9f, 12, 0, false);
        BbAnims.part(right ? m.leftLeg : m.rightLeg, a, "left_leg", 1f, mir, right ? 1.9f : -1.9f, 12, 0, false);
        State s = STATES.get(p.getId());
        // segurando item: braco mais quieto e um pouco erguido, como no jogo; mas nadando, escalando e no ar ele se mexe inteiro
        float held = s == null ? 1f : 1f - Mth.clamp(s.w[SWIM] + s.w[CLIMB] + s.w[FLOAT] + s.w[FALL] + s.w[LONG_FALL], 0f, 1f);
        boolean swinging = m.attackTime > 0f || p.isUsingItem();
        boolean mainFree = arm(m, a, right ? m.rightArm : m.leftArm, "right_arm", right ? m.rightArmPose : m.leftArmPose, mir, right ? -5 : 5, swinging, held);
        boolean offFree = arm(m, a, right ? m.leftArm : m.rightArm, "left_arm", right ? m.leftArmPose : m.rightArmPose, mir, right ? 5 : -5, swinging, held);
        if (m.crouching) crouchFix(m);
        if (MovementHooks.bodyBusy(p)) {   // golpe do Combat: ele soma a altura dele a partir do lugar padrao
            m.body.y = 0f; m.head.y = 0f; m.rightArm.y = 2f; m.leftArm.y = 2f; m.rightLeg.y = 12f; m.leftLeg.y = 12f;
        }
        if (s != null) {
            alive(m, p, s, ageInTicks / 20f, right ? mainFree : offFree, right ? offFree : mainFree);
        }
        return true;
    }

    // o agachar das animacoes ja abaixa o corpo inteiro (root): o abaixamento do jogo sai, senao abaixava duas vezes
    private static void crouchFix(HumanoidModel<?> m) {
        m.body.y -= 3.2f; m.head.y -= 4.2f;
        m.rightArm.y -= 3.2f; m.leftArm.y -= 3.2f;
        m.rightLeg.y -= 0.2f; m.leftLeg.y -= 0.2f;
    }

    // ===== vida por cima das animacoes: respiracao (mais rapida e funda quando cansado) e movimentos involuntarios
    // (a cabeca vagueia, o tronco balanca, os bracos soltos oscilam) que nunca se repetem igual
    private static final float BREATH_CHEST = 0.025f, BREATH_CHEST_TIRED = 0.045f;   // peito enchendo (escala)
    private static final float BREATH_SHOULDER = 0.25f, BREATH_SHOULDER_TIRED = 0.45f; // ombros subindo (pixels)

    private static void alive(HumanoidModel<?> m, Player p, State s, float t, boolean rightFree, boolean leftFree) {
        float ex = s.exertion;
        // inspira mais rapido que expira (curva assimetrica), 0..1
        float b = 0.5f - 0.5f * Mth.cos(s.breath);
        b = b * b * (3 - 2 * b);
        float chest = (BREATH_CHEST + (BREATH_CHEST_TIRED - BREATH_CHEST) * ex) * b;
        m.body.zScale *= 1f + chest;
        m.body.yScale *= 1f + chest * 0.25f;
        float sh = (BREATH_SHOULDER + (BREATH_SHOULDER_TIRED - BREATH_SHOULDER) * ex) * b;
        m.rightArm.y -= sh; m.leftArm.y -= sh;
        m.head.y -= sh * 0.5f;
        m.head.xRot -= (0.6f + 1.4f * ex) * b * Mth.DEG_TO_RAD;
        // involuntarios: mais fortes parado, quase nada andando/correndo
        float idle = Mth.clamp(s.w[IDLE] + s.w[CROUCH], 0f, 1f);
        float still = 0.25f + 0.75f * idle;
        float q = s.seed;
        float n1 = wander(t, q, 0.071f, 0.163f, 0.297f), n2 = wander(t, q + 7f, 0.089f, 0.211f, 0.383f);
        float n3 = wander(t, q + 13f, 0.053f, 0.137f, 0.241f), n4 = wander(t, q + 21f, 0.11f, 0.29f, 0.47f);
        m.head.yRot += 2.4f * still * n1 * Mth.DEG_TO_RAD;
        m.head.xRot += 1.1f * still * n2 * Mth.DEG_TO_RAD;
        m.body.zRot += 0.5f * still * n3 * Mth.DEG_TO_RAD;
        m.body.yRot += 0.7f * still * n1 * Mth.DEG_TO_RAD;
        if (rightFree) { m.rightArm.zRot += 0.9f * still * (n4 + ex * 0.6f * b) * Mth.DEG_TO_RAD; m.rightArm.xRot += 0.6f * still * n2 * Mth.DEG_TO_RAD; }
        if (leftFree) { m.leftArm.zRot -= 0.9f * still * (n3 + ex * 0.6f * b) * Mth.DEG_TO_RAD; m.leftArm.xRot += 0.6f * still * n1 * Mth.DEG_TO_RAD; }
    }

    // ruido suave (-1..1): tres ondas que nao batem entre si, entao o movimento nunca repete igual
    private static float wander(float t, float seed, float f1, float f2, float f3) {
        return (Mth.sin((t * f1 + seed * 0.37f) * Mth.TWO_PI) * 0.55f
                + Mth.sin((t * f2 + seed * 0.71f) * Mth.TWO_PI) * 0.3f
                + Mth.sin((t * f3 + seed * 0.13f) * Mth.TWO_PI) * 0.15f);
    }

    // braco: o giro da animacao so entra quando ele esta livre; o ombro sempre acompanha o tronco (senao o braco descola)
    private static boolean arm(HumanoidModel<?> m, BbAnims.Sample a, ModelPart arm, String bone, HumanoidModel.ArmPose pose,
                               boolean mir, float dx, boolean swinging, float held) {
        boolean free = !swinging && (pose == HumanoidModel.ArmPose.EMPTY || pose == HumanoidModel.ArmPose.ITEM);
        float x = arm.xRot, y = arm.yRot, z = arm.zRot;
        BbAnims.part(arm, a, bone, 1f, mir, dx, 2, 0, false);
        if (!free) { arm.xRot = x; arm.yRot = y; arm.zRot = z; }
        else if (pose == HumanoidModel.ArmPose.ITEM) arm.xRot = Mth.lerp(held, arm.xRot, arm.xRot * 0.5f - Mth.PI / 10f);
        return free;
    }

    // corpo inteiro (root/tumble: sobe e desce, inclina) na hora de desenhar; golpes do Combat mandam por cima
    @SubscribeEvent(priority = EventPriority.HIGH)
    public static void onRenderPre(RenderPlayerEvent.Pre e) {
        Player p = e.getEntity();
        if (MovementHooks.bodyBusy(p) || MovementHooks.stance(p)) return;
        BbAnims.Sample a = sample(p, e.getPartialTick());
        if (a == null) return;
        PoseStack ps = e.getPoseStack();
        ps.pushPose();
        PUSHED.add(p.getId());
        if (p.isCrouching()) ps.translate(0, 0.125f, 0);   // desfaz o abaixar do jogo
        BbAnims.poseRoot(ps, a, 1f, p.getMainArm() == HumanoidArm.RIGHT, Mth.rotLerp(e.getPartialTick(), p.yBodyRotO, p.yBodyRot));
    }

    @SubscribeEvent(priority = EventPriority.LOW)
    public static void onRenderPost(RenderPlayerEvent.Post e) {
        if (PUSHED.remove(e.getEntity().getId())) e.getPoseStack().popPose();
    }

    // camera de primeira pessoa: metade do balanco do corpo (pulo, aterrissagem, passada), sem a cabeca da animacao.
    // Respeita a opcao do jogo "Movimento da visao".
    public static MovementHooks.BodyFrame bodyFrame(Player p, float pt) {
        if (!Minecraft.getInstance().options.bobView().get()) return null;
        BbAnims.Sample a = sample(p, pt);
        if (a == null) return null;
        return new MovementHooks.BodyFrame(a, CAMERA_SHARE, p.getMainArm() == HumanoidArm.RIGHT, 0f, 0.3f);
    }

    // quanto o pescoco esta a frente dos pes agora (blocos): o corpo da primeira pessoa recua isso, senao o peito
    // inclinado (corrida, agachado, aterrissagem) entraria na frente da camera
    public static float neckForward(Player p, float pt) {
        BbAnims.Sample a = sample(p, pt);
        if (a == null) return 0f;
        float[] n = a.pos("head");
        return Math.max(0f, -BbAnims.bodyMatrix(a, 0f).transformPosition(new org.joml.Vector3f(n[0], 24f + n[1], n[2])).z * BbAnims.px());
    }

    // respiracao agora (0 = expirou, 1 = peito cheio), mais funda com cansaco: para a camera e as maos da primeira pessoa
    public static float breath(Player p) {
        State s = STATES.get(p.getId());
        if (s == null) return 0f;
        float b = 0.5f - 0.5f * Mth.cos(s.breath);
        return b * b * (3 - 2 * b) * (1f + 1.2f * s.exertion);
    }

    // tem animacao do Blockbench para este jogador agora? (a vida procedural fica de fora)
    public static boolean active(Player p) { return !anims().isEmpty() && !skip(p) && !MovementHooks.stance(p); }
}
