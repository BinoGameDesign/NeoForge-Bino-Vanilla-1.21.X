package com.bino.binosmovement.client.anim;

import com.bino.binosmovement.BinosMovement;
import com.bino.binosmovement.client.FirstPersonBody;
import com.bino.binosmovement.client.MovementHooks;
import com.mojang.blaze3d.platform.InputConstants;
import net.minecraft.client.KeyMapping;
import net.minecraft.client.Minecraft;
import net.minecraft.client.model.HumanoidModel;
import net.minecraft.client.model.geom.ModelPart;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.util.Mth;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.effect.MobEffects;
import net.minecraft.world.entity.HumanoidArm;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.*;
import net.minecraft.world.level.block.LanternBlock;
import net.minecraft.world.level.block.TorchBlock;
import net.neoforged.api.distmarker.Dist;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.fml.common.EventBusSubscriber;
import net.neoforged.neoforge.client.event.ClientTickEvent;
import net.neoforged.neoforge.client.event.RegisterKeyMappingsEvent;
import net.neoforged.neoforge.client.settings.KeyConflictContext;
import net.minecraft.world.phys.HitResult;
import org.joml.Quaternionf;
import org.joml.Vector3f;
import org.lwjgl.glfw.GLFW;

import java.util.HashMap;
import java.util.Map;

// Acoes dos bracos e do tronco POR CIMA da locomocao (as pernas continuam andando): bater, minerar, colocar, arremessar,
// comer, beber, arco, besta, tridente, escudo, luneta, vara de pesca, sacar e inspecionar o item, tomar dano, e os
// estados do corpo (pegando fogo, com frio, tonto, ferido, cansado, com tocha na mao, em cima da cerca).
// Tudo sai do que o cliente ja sabe do jogador, entao vale tambem para os outros jogadores.
// As animacoes sao feitas para a mao direita; na outra mao saem espelhadas. Item de outro mod com pose propria: fica a dele.
@EventBusSubscriber(modid = BinosMovement.MOD_ID, value = Dist.CLIENT)
public final class Actions {
    private Actions() {}

    public static final KeyMapping INSPECT = new KeyMapping("key.binosmovement.inspect", KeyConflictContext.IN_GAME,
            InputConstants.Type.KEYSYM, GLFW.GLFW_KEY_I, "key.categories.misc");
    private static final ResourceLocation HANDS = ResourceLocation.fromNamespaceAndPath(BinosMovement.MOD_ID, "movement_anims/hands.json");

    // uma animacao tocando. at >= 0: o tempo vem de fora (a puxada do arco); once: toca uma vez e some
    private static final class Slot {
        final String name; final boolean once; final HumanoidArm side;
        float t, w, at = -1;
        Slot(String name, HumanoidArm side, boolean once) { this.name = name; this.side = side; this.once = once; }
        BbAnims.Sample sample(BbAnims.Anim a) { return at >= 0f ? BbAnims.at(a, Math.min(at, a.length())) : once ? BbAnims.at(a, Math.min(t, a.length())) : BbAnims.loop(a, t); }
    }

    private static final class State {
        Slot cur, old, hurt;
        int swing = -2, quick, combo, hurtTime, useTicks;
        float sinceSwing = 99f, sinceHit = 99f, digging, sinceItem = 99f;
        UseAnim use = UseAnim.NONE; HumanoidArm useSide = HumanoidArm.RIGHT; boolean charged;
        ItemStack item, before = ItemStack.EMPTY;
    }

    private static final Map<Integer, State> STATES = new HashMap<>();

    // ------------------------------------------------------------------ o que o jogador esta fazendo (uma vez por quadro)

    // calm = no chao ou parado no ar, sem nadar/escalar/montar: os estados do corpo podem aparecer
    static void step(Player p, float dt, Map<String, BbAnims.Anim> an, boolean calm, boolean onEdge) {
        State s = STATES.computeIfAbsent(p.getId(), i -> new State());
        if (MovementHooks.bodyBusy(p)) { s.cur = s.old = null; s.swing = p.swinging ? p.swingTime : -2; return; }   // golpe do Combat
        Slot shot = event(p, s, dt);
        Slot hold = shot != null ? null : holding(p, s, calm, onEdge);
        boolean busy = hold != null && (p.isUsingItem() || mining(s));
        if (shot != null) change(s, shot);
        else if (s.cur != null && s.cur.once && !busy && an.containsKey(s.cur.name) && s.cur.t < an.get(s.cur.name).length()) hold = null;   // termina o gesto
        else if (hold == null) { if (s.cur != null) change(s, null); }
        else if (s.cur == null || !s.cur.name.equals(hold.name) || s.cur.side != hold.side) change(s, hold);
        else s.cur.at = hold.at;

        if (s.cur != null) {
            s.cur.t += dt;
            BbAnims.Anim a = an.get(s.cur.name);
            boolean leaving = s.cur.once && a != null && s.cur.t > a.length() - 0.12f;
            s.cur.w += ((leaving ? 0f : 1f) - s.cur.w) * (1f - (float) Math.exp(-dt * (leaving ? 18f : s.cur.once ? 38f : 13f)));
        }
        if (s.old != null) {
            s.old.t += dt;
            s.old.w -= s.old.w * (1f - (float) Math.exp(-dt * 13f));
            if (s.old.w < 0.01f) s.old = null;
        }
        if (p.hurtTime > s.hurtTime) {   // hurtDir: de onde veio, em graus (90 = da frente)
            s.hurt = new Slot(Mth.sin(p.getHurtDir() * Mth.DEG_TO_RAD) >= 0f ? "dano_frente" : "dano_tras", HumanoidArm.RIGHT, true);
            s.hurt.w = 1f;
        }
        s.hurtTime = p.hurtTime;
        if (s.hurt != null) { s.hurt.t += dt; if (s.hurt.t > 0.5f) s.hurt = null; }
    }

    private static void change(State s, Slot next) {
        if (s.cur != null) s.old = s.cur;
        s.cur = next;
    }

    private static HumanoidArm side(Player p, InteractionHand hand) { return hand == InteractionHand.OFF_HAND ? p.getMainArm().getOpposite() : p.getMainArm(); }

    private static boolean local(Player p) { return p == Minecraft.getInstance().player; }

    private static boolean mining(State s) { return s.digging > 0f; }

    // coisas que acontecem uma vez: devolve o gesto que comeca agora (null = nada novo)
    private static Slot event(Player p, State s, float dt) {
        s.sinceSwing += dt; s.sinceHit += dt; s.sinceItem += dt; s.digging -= dt;
        Slot out = null;
        ItemStack main = p.getMainHandItem();
        if (s.item == null) s.item = main.copy();
        boolean charged = main.getItem() instanceof CrossbowItem && CrossbowItem.isCharged(main);
        if (!ItemStack.isSameItem(s.item, main)) {
            s.before = s.item; s.item = main.copy(); s.sinceItem = 0f;
            if (!main.isEmpty()) out = new Slot("equipar", p.getMainArm(), true);
        } else if (s.charged && !charged) out = new Slot("besta_atirar", p.getMainArm(), true);
        s.charged = charged;

        // soltou o arco ou o tridente
        if (p.isUsingItem()) {
            s.use = p.getUseItem().getUseAnimation(); s.useTicks = p.getTicksUsingItem(); s.useSide = side(p, p.getUsedItemHand());
        } else {
            if (s.use == UseAnim.BOW && s.useTicks >= 3) out = new Slot("arco_soltar", s.useSide, true);
            else if (s.use == UseAnim.SPEAR && s.useTicks >= 10 && !p.isAutoSpinAttack()) out = new Slot("tridente_lancar", s.useSide, true);
            s.use = UseAnim.NONE;
        }

        // o jogo recomeca swingTime a cada gesto da mao; varios seguidos = quebrando bloco
        int now = p.swinging ? p.swingTime : -2;
        boolean swung = p.swinging && (s.swing == -2 || now < s.swing);
        s.swing = now;
        Minecraft mc = Minecraft.getInstance();
        if (local(p)) {
            if (mc.gameMode != null && mc.gameMode.isDestroying()
                    || p.swinging && mc.options.keyAttack.isDown() && mc.hitResult != null && mc.hitResult.getType() == HitResult.Type.BLOCK) s.digging = 0.3f;
        }
        if (swung) {
            s.quick = s.sinceSwing < 0.25f ? s.quick + 1 : 0;
            if (!local(p) && s.quick >= 2) s.digging = 0.35f;
            s.sinceSwing = 0f;
            if (!mining(s)) out = swing(p, s);
        }
        return out;
    }

    private static Slot swing(Player p, State s) {
        InteractionHand hand = p.swingingArm == null ? InteractionHand.MAIN_HAND : p.swingingArm;
        ItemStack stack = p.getItemInHand(hand);
        if (stack.isEmpty() && hand == InteractionHand.MAIN_HAND && s.sinceItem < 0.15f) stack = s.before;   // gastou o ultimo (bola de neve, bloco)
        Item item = stack.getItem();
        HumanoidArm side = side(p, hand);
        var o = Minecraft.getInstance().options;
        boolean using = local(p) && o.keyUse.isDown() && !o.keyAttack.isDown();
        if (item instanceof FishingRodItem) return new Slot(p.fishing != null ? "vara_puxar" : "vara_lancar", side, true);
        if (item instanceof EnderpearlItem || item instanceof ProjectileItem && !(item instanceof ArrowItem || item instanceof FireworkRocketItem
                || item instanceof FireChargeItem || item instanceof TridentItem)) return new Slot("arremessar", side, true);
        if (item instanceof BlockItem) return new Slot("colocar", side, true);
        boolean weapon = item instanceof SwordItem || item instanceof DiggerItem || item instanceof TridentItem || item instanceof MaceItem;
        if (using || !weapon && !stack.isEmpty()) return new Slot("usar", side, true);
        s.combo = s.sinceHit < 1.1f ? s.combo + 1 : 0;
        s.sinceHit = 0f;
        if (!weapon) return new Slot("soco", s.combo % 2 == 0 || !p.getOffhandItem().isEmpty() ? side : side.getOpposite(), true);   // um-dois
        boolean crit = p.fallDistance > 0f && !p.onGround() && !p.onClimbable() && !p.isInWater();
        return new Slot(crit || item instanceof MaceItem ? "golpe_3" : "golpe_" + (s.combo % 3 + 1), side, true);
    }

    // coisas que duram: usando um item, minerando, pescando, e os estados do corpo
    private static Slot holding(Player p, State s, boolean calm, boolean onEdge) {
        if (p.isUsingItem()) {
            ItemStack stack = p.getUseItem();
            float t = p.getTicksUsingItem() + Minecraft.getInstance().getTimer().getGameTimeDeltaPartialTick(false);
            String name = switch (stack.getUseAnimation()) {
                case EAT -> "comer"; case DRINK -> "beber"; case BLOCK -> "escudo"; case BOW -> "arco"; case CROSSBOW -> "besta_carregar";
                case SPEAR -> "tridente"; case SPYGLASS -> "luneta"; case TOOT_HORN -> "berrante"; case BRUSH -> "escovar"; default -> null;
            };
            if (name == null) return null;
            Slot u = new Slot(name, side(p, p.getUsedItemHand()), false);
            if (name.equals("arco") || name.equals("tridente")) u.at = t / 20f;
            if (name.equals("besta_carregar")) u.at = t / Math.max(1, CrossbowItem.getChargeDuration(stack, p));
            return u;
        }
        HumanoidArm main = p.getMainArm();
        Item item = p.getMainHandItem().getItem();
        if (mining(s)) return new Slot(item instanceof PickaxeItem ? "minerar_picareta" : item instanceof AxeItem ? "minerar_machado"
                : item instanceof ShovelItem || item instanceof HoeItem ? "minerar_pa" : "minerar_mao", main, false);
        if (s.charged) return new Slot("besta_mirar", main, false);
        if (p.fishing != null) return new Slot("pescar", item instanceof FishingRodItem ? main : main.getOpposite(), false);
        if (!calm) return null;
        if (p.isOnFire() && !p.getAbilities().invulnerable) return new Slot("apagar_fogo", main, false);
        if (onEdge) return new Slot("abrir_bracos", main, false);
        if (light(item)) return new Slot("segurar_luz", main, false);
        if (light(p.getOffhandItem().getItem())) return new Slot("segurar_luz", main.getOpposite(), false);
        if (p.getTicksFrozen() > 0) return new Slot("tremer", main, false);
        if (p.hasEffect(MobEffects.CONFUSION)) return new Slot("tonto", main, false);
        if (p.getHealth() <= 6f) return new Slot("ferido", main, false);
        if (p.getFoodData().getFoodLevel() <= 6 && !p.isSprinting()) return new Slot("cansado", main, false);   // (a fome so chega para o proprio jogador)
        return null;
    }

    private static boolean light(Item i) { return i instanceof BlockItem b && (b.getBlock() instanceof TorchBlock || b.getBlock() instanceof LanternBlock); }

    static boolean idle(Player p) { State s = STATES.get(p.getId()); return s == null || s.cur == null; }

    // ------------------------------------------------------------------ no modelo

    // quanto os bracos seguem a mira (olhar para cima e bater: o golpe sobe junto)
    private static float aim(String name) {
        return switch (name) {
            case "arco", "arco_soltar", "besta_mirar", "besta_atirar", "luneta", "tridente", "escudo" -> 1f;
            case "comer", "beber", "berrante", "inspecionar" -> 0.35f;
            case "equipar", "segurar_luz", "pescar", "besta_carregar", "ferido", "tremer", "tonto", "cansado", "abrir_bracos", "apagar_fogo", "dano_frente", "dano_tras" -> 0f;
            default -> 0.75f;
        };
    }

    static void pose(HumanoidModel<?> m, Player p, Map<String, BbAnims.Anim> an, float headYaw, float headPitch) {
        State s = STATES.get(p.getId());
        if (s == null) return;
        for (Slot slot : new Slot[]{s.old, s.cur, s.hurt}) {
            BbAnims.Anim a = slot == null ? null : an.get(slot.name);
            if (a != null && slot.w > 0.01f) apply(m, a, slot, headYaw * Mth.DEG_TO_RAD, headPitch * Mth.DEG_TO_RAD);
        }
    }

    // tronco e cabeca somam na locomocao, com o quadril parado; os bracos da acao trocam os da locomocao
    private static void apply(HumanoidModel<?> m, BbAnims.Anim a, Slot slot, float yaw, float pitch) {
        BbAnims.Sample at = slot.sample(a);
        boolean mir = slot.side == HumanoidArm.LEFT;
        float flip = mir ? -1f : 1f, w = slot.w, rad = Mth.DEG_TO_RAD;
        // agachado o tronco ja esta dobrado; em primeira pessoa o peito nao pode entrar na camera
        float torso = w * (m.crouching ? 0.5f : 1f) * (FirstPersonBody.rendering() ? 0.3f : 1f);
        Vector3f neck = neck(m.body), right = shoulder(m.body, neck, -5f), left = shoulder(m.body, neck, 5f);
        float[] b = at.rot("body"), h = at.rot("head");
        m.body.xRot -= b[0] * rad * torso; m.body.yRot -= b[1] * rad * torso * flip; m.body.zRot += b[2] * rad * torso * flip;
        Joint.of(m.body).binosmovement$bend(Joint.of(m.body).binosmovement$bend() - at.rot("waist")[0] * rad * torso, Joint.KNEE);
        Vector3f to = neck(m.body);
        move(m.rightArm, shoulder(m.body, to, -5f).sub(right));
        move(m.leftArm, shoulder(m.body, to, 5f).sub(left));
        Vector3f d = new Vector3f(to).sub(neck);
        move(m.body, d); move(m.head, d);
        m.head.xRot -= h[0] * rad * w; m.head.yRot -= h[1] * rad * w * flip; m.head.zRot += h[2] * rad * w * flip;

        float aim = aim(slot.name);
        Quaternionf look = new Quaternionf().rotationY(yaw * aim).rotateX(pitch * aim);
        if (a.rot.containsKey("right_arm")) {
            ModelPart arm = mir ? m.leftArm : m.rightArm;
            arm(arm, at, "right_", look, w, flip);
            Joint j = Joint.of(arm);
            j.binosmovement$grip(Mth.lerp(w, j.binosmovement$grip(), -at.rot("item")[0] * rad));
        }
        if (a.rot.containsKey("left_arm")) arm(mir ? m.rightArm : m.leftArm, at, "left_", look, w, flip);
    }

    private static void arm(ModelPart p, BbAnims.Sample at, String side, Quaternionf look, float w, float flip) {
        float[] r = at.rot(side + "arm");
        float rad = Mth.DEG_TO_RAD;
        Quaternionf to = new Quaternionf(look).mul(new Quaternionf().rotationZYX(r[2] * rad * flip, -r[1] * rad * flip, -r[0] * rad));
        Vector3f e = new Quaternionf().rotationZYX(p.zRot, p.yRot, p.xRot).slerp(to, w).getEulerAnglesZYX(new Vector3f());
        p.xRot = e.x; p.yRot = e.y; p.zRot = e.z;
        Joint j = Joint.of(p);
        j.binosmovement$bend(Mth.lerp(w, j.binosmovement$bend(), -at.rot(side + "forearm")[0] * rad), Joint.ELBOW);
    }

    private static void move(ModelPart p, Vector3f d) { p.x += d.x; p.y += d.y; p.z += d.z; }

    // onde fica o pescoco (contando do quadril) com o tronco girado e a cintura dobrada
    private static Vector3f neck(ModelPart body) {
        Vector3f v = new Vector3f(0, 6, 0).rotateX(Joint.of(body).binosmovement$bend()).add(0, 6, 0);
        return new Quaternionf().rotationZYX(body.zRot, body.yRot, body.xRot).transform(v).negate();
    }

    private static Vector3f shoulder(ModelPart body, Vector3f neck, float x) {
        return new Quaternionf().rotationZYX(body.zRot, body.yRot, body.xRot).transform(new Vector3f(x, 2, 0)).add(neck);
    }

    // o braco do jogo (balancar a mao, mirar) sai: a acao do Movement cuida deste gesto
    static boolean covers(Player p) {
        State s = STATES.get(p.getId());
        return s != null && s.cur != null && !(p.isUsingItem() && s.cur.once);
    }

    // ------------------------------------------------------------------ mao com item em primeira pessoa (maos.bbmodel)

    // pose da mao deste lado: posicao (pixels) e giro (graus), osso "mao"; weight = quanto do gesto do jogo sai
    public record Hand(float[] pos, float[] rot, float weight, boolean equipping) {}

    public static Hand hand(Player p, HumanoidArm side) {
        State s = STATES.get(p.getId());
        if (s == null) return null;
        Map<String, BbAnims.Anim> an = BbAnims.load(HANDS);
        float[] pos = new float[3], rot = new float[3];
        float weight = 0f;
        for (Slot slot : new Slot[]{s.old, s.cur}) {
            BbAnims.Anim a = slot == null || slot.side != side ? null : an.get(slot.name);
            if (a == null) continue;
            BbAnims.Sample at = slot.sample(a);
            float[] o = at.pos("mao"), r = at.rot("mao");
            float w = slot.name.equals("equipar") && slot.t < 0.3f ? 1f : slot.w;   // o item novo ja nasce la embaixo, fora da tela
            for (int i = 0; i < 3; i++) { pos[i] = Mth.lerp(w, pos[i], o[i]); rot[i] = Mth.lerp(w, rot[i], r[i]); }
            weight = Math.max(weight * (1f - w), w);
        }
        if (weight < 0.01f) return null;
        return new Hand(pos, rot, weight, s.cur != null && s.cur.name.equals("equipar"));
    }

    // ------------------------------------------------------------------ tecla de inspecionar o item

    @SubscribeEvent
    public static void onKeys(RegisterKeyMappingsEvent e) { e.register(INSPECT); }

    @SubscribeEvent
    public static void onTick(ClientTickEvent.Post e) {
        Player p = Minecraft.getInstance().player;
        while (INSPECT.consumeClick()) {
            State s = p == null ? null : STATES.get(p.getId());
            if (s != null && !p.getMainHandItem().isEmpty() && !p.isUsingItem() && !mining(s) && (s.cur == null || !s.cur.once))
                change(s, new Slot("inspecionar", p.getMainArm(), true));
        }
    }
}
