package com.bino.binosmovement.client;

import com.bino.binosmovement.BinosMovement;
import com.bino.binosmovement.MovementConfig;
import com.bino.binosmovement.client.anim.Locomotion;
import com.mojang.blaze3d.vertex.PoseStack;
import net.minecraft.client.Minecraft;
import net.minecraft.client.model.PlayerModel;
import net.minecraft.util.Mth;
import net.minecraft.world.entity.player.Player;
import net.neoforged.api.distmarker.Dist;
import net.neoforged.bus.api.EventPriority;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.fml.common.EventBusSubscriber;
import net.neoforged.neoforge.client.event.RenderPlayerEvent;

// O proprio corpo em primeira pessoa: olhando para baixo voce ve o tronco e as pernas (andando, pulando, no golpe).
// A cabeca e o chapeu nao aparecem (a camera fica dentro da cabeca); os itens nas maos sao os da primeira pessoa. O corpo vai um pouco para tras quando voce olha para baixo, para a camera nao
// entrar no peito.
// Quem faz o jogo desenhar o jogador em primeira pessoa: LevelRendererBodyMixin. Capacete e itens: os mixins
// HumanoidArmorLayerBodyMixin e ItemInHandLayerBodyMixin olham para rendering().
@EventBusSubscriber(modid = BinosMovement.MOD_ID, value = Dist.CLIENT)
public final class FirstPersonBody {
    private FirstPersonBody() {}

    private static boolean rendering;
    /** >0 enquanto o jogador e' desenhado numa tela/visor (retrato do HUD, menus): ai ele aparece inteiro */
    public static int gui;
    private static boolean pushed;
    // Modelo: o First-person Model (tr7zw). O corpo inteiro aparece (tronco, bracos, pernas, armadura), menos a cabeca;
    // recua um pouco para a camera nao ficar dentro do peito; maos vazias sao os bracos do proprio corpo (nada de
    // maozinha do jogo), e a mao com item continua a do jogo (itens, minerar, comer, arco), sem braco duplicado.
    private static final float BACK = 0.16f, BACK_LOOKING_DOWN = 0.22f, BACK_CROUCH = 0.20f;   // blocos para tras

    // quanto o corpo recua (blocos), para longe de onde voce olha: a camera nunca fica dentro do peito
    public static float back(Player p, float pt) {
        float pitch = Mth.clamp(p.getViewXRot(pt) / 90f, 0f, 1f);
        return BACK + BACK_LOOKING_DOWN * pitch
                + (Locomotion.active(p) && !MovementHooks.bodyBusy(p) ? Locomotion.neckForward(p, pt) : p.isCrouching() ? BACK_CROUCH : 0f);
    }

    // o tronco sempre aparece (como no First-person Model)
    public static boolean torsoHidden(Player p, float pt) { return false; }
    public static boolean hidingTorso() { return false; }

    // (30/11) olhando bem para baixo (mais de 55 graus; volta abaixo de 45): os bracos do corpo aparecem com os itens
    // na mao (como em terceira pessoa) e a mao de item do jogo sai - antes o braco com item sumia ao olhar para baixo.
    // Comendo/usando arco/escudo continua a mao do jogo.
    private static boolean down;
    /** maos ocupadas por outro mod (golpe do Combat desenhando as maos dele): ai fica como antes */
    public static java.util.function.Predicate<Player> handsBusyFn = p -> false;
    /** outro mod desenha os dois bracos em primeira pessoa (redeas do treno do Christmas+, que liga por reflexao): os do corpo somem */
    public static java.util.function.Predicate<Player> armsElsewhereFn = p -> false;
    private static long actionAt = -100000;
    public static boolean lookingDown(Player p) {
        if (armsElsewhereFn.test(p)) return false;
        float pitch = p.getXRot();
        down = down ? pitch > 45f : pitch > 55f;
        // (30/11) usando as maos (quebrando/atacando/colocando bloco, comendo, bebendo, arco, escudo): fica a mao do jogo,
        // e so volta para o braco do corpo meio segundo depois de parar
        Minecraft mc = Minecraft.getInstance();
        long now = System.currentTimeMillis();
        if (p.swinging || p.isUsingItem() || mc.options.keyAttack.isDown() || mc.options.keyUse.isDown()
                || (mc.gameMode != null && mc.gameMode.isDestroying())) actionAt = now;
        return down && now - actionAt > 500 && !handsBusyFn.test(p);
    }

    // a mao deste lado e' desenhada pelo jogo (tem item)? entao o braco do corpo nao aparece (sem braco duplicado)
    public static boolean vanillaHand(Player p, net.minecraft.world.entity.HumanoidArm side) {
        if (armsElsewhereFn.test(p)) return true;
        if (lookingDown(p)) return false;
        boolean main = side == p.getMainArm();
        return !(main ? p.getMainHandItem() : p.getOffhandItem()).isEmpty();
    }

    /** desenhando o corpo da primeira pessoa olhando para baixo (os itens vao nas maos do corpo) */
    public static boolean itemsOnBody() { return rendering && !rightHidden && !leftHidden; }
    private static boolean rightHidden, leftHidden;

    private static boolean rightShown, leftShown;
    // braco do corpo aparecendo agora (para a manga da armadura do peito)
    public static boolean armShown(boolean rightArm) { return rendering && (rightArm ? rightShown : leftShown); }

    // o jogo deve desenhar o jogador local agora, mesmo em primeira pessoa?
    public static boolean active() {
        Minecraft mc = Minecraft.getInstance();
        if (!MovementConfig.firstPersonBody() || mc.player == null || mc.getCameraEntity() != mc.player) return false;
        if (!mc.options.getCameraType().isFirstPerson()) return false;
        if (mc.gameRenderer.getMainCamera().isDetached()) return false;   // camera de cinema fora da cabeca: corpo inteiro
        Player p = mc.player;
        return !p.isSpectator() && !p.isInvisible() && !p.isSleeping() && !p.isFallFlying() && !p.isVisuallySwimming()
                && !MovementHooks.fpBodyElsewhereFn.test(p);
    }

    // desenhando o corpo da primeira pessoa neste instante (para esconder cabeca, capacete e itens)
    public static boolean rendering() { return rendering; }

    @SubscribeEvent(priority = EventPriority.LOWEST)
    public static void onPre(RenderPlayerEvent.Pre e) {
        Minecraft mc = Minecraft.getInstance();
        if (e.getEntity() != mc.player || gui > 0 || !active() || e.isCanceled()) return;
        // (07/12) sombra do shaderpack (Iris): o jogador inteiro, com cabeca e itens (antes a sombra saia sem cabeca)
        if (irisShadowPass()) return;
        // (01/12) a camera saiu da cabeca (cena do bau, bancada...): o corpo aparece inteiro, com cabeca
        if (mc.gameRenderer.getMainCamera().getPosition().distanceToSqr(mc.player.getEyePosition((float) e.getPartialTick())) > 0.6 * 0.6) return;
        rendering = true;
        PlayerModel<?> m = e.getRenderer().getModel();
        m.head.visible = false; m.hat.visible = false;
        Player p = e.getEntity();
        rightShown = !vanillaHand(p, net.minecraft.world.entity.HumanoidArm.RIGHT);
        leftShown = !vanillaHand(p, net.minecraft.world.entity.HumanoidArm.LEFT);
        rightHidden = !rightShown; leftHidden = !leftShown;
        if (!lookingDown(p)) { rightHidden = true; }   // so com os dois bracos do corpo (olhando para baixo) os itens vao neles
        if (!rightShown) { m.rightArm.visible = false; m.rightSleeve.visible = false; }
        if (!leftShown) { m.leftArm.visible = false; m.leftSleeve.visible = false; }
        float pt = e.getPartialTick();
        float back = back(p, pt);
        float yaw = p.getViewYRot(pt) * Mth.DEG_TO_RAD;
        PoseStack ps = e.getPoseStack();
        ps.pushPose();
        pushed = true;
        ps.translate(Mth.sin(yaw) * back, 0, -Mth.cos(yaw) * back);   // para tras de onde voce olha
    }

    // o Iris esta desenhando a sombra agora? (por reflexao: o Movement nao depende do Iris)
    private static java.lang.reflect.Method irisShadow;
    private static Object irisApi;
    private static boolean irisChecked;
    static boolean irisShadowPass() {
        if (!irisChecked) {
            irisChecked = true;
            try {
                Class<?> c = Class.forName("net.irisshaders.iris.api.v0.IrisApi");
                irisApi = c.getMethod("getInstance").invoke(null);
                irisShadow = c.getMethod("isRenderingShadowPass");
            } catch (Throwable t) { irisShadow = null; }
        }
        if (irisShadow == null) return false;
        try { return (boolean) irisShadow.invoke(irisApi); } catch (Throwable t) { return false; }
    }

    @SubscribeEvent(priority = EventPriority.HIGHEST)
    public static void onPost(RenderPlayerEvent.Post e) {
        if (e.getEntity() != Minecraft.getInstance().player) return;
        if (pushed) { e.getPoseStack().popPose(); pushed = false; }
        if (rendering) {
            rendering = false;
            PlayerModel<?> m = e.getRenderer().getModel();
            m.head.visible = true; m.hat.visible = true;
            m.body.visible = true; m.jacket.visible = true;
            m.rightArm.visible = true; m.leftArm.visible = true;
            m.rightSleeve.visible = true; m.leftSleeve.visible = true;
        }
    }
}
