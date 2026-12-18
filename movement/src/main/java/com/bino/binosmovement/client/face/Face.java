package com.bino.binosmovement.client.face;

import com.bino.binosmovement.BinosMovement;
import com.bino.binosmovement.MovementConfig;
import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.blaze3d.vertex.VertexConsumer;
import net.minecraft.client.Minecraft;
import net.minecraft.client.model.EntityModel;
import net.minecraft.client.model.HeadedModel;
import net.minecraft.client.renderer.MultiBufferSource;
import net.minecraft.client.renderer.RenderType;
import net.minecraft.client.renderer.entity.LivingEntityRenderer;
import net.minecraft.client.renderer.entity.RenderLayerParent;
import net.minecraft.client.renderer.entity.layers.RenderLayer;
import net.minecraft.client.resources.PlayerSkin;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.tags.FluidTags;
import net.minecraft.util.Mth;
import net.minecraft.world.effect.MobEffects;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.Mob;
import net.minecraft.world.entity.monster.Zombie;
import net.minecraft.world.entity.npc.AbstractVillager;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.UseAnim;
import net.neoforged.api.distmarker.Dist;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.fml.common.EventBusSubscriber;
import net.neoforged.neoforge.client.event.EntityRenderersEvent;

import java.util.Map;
import java.util.Random;
import java.util.WeakHashMap;
import java.util.function.Predicate;

// Rosto vivo (30/11, refeito no estilo do video do Punchy! que o Bino mandou): o rosto e' redesenhado por cima com
// pecas que se movem suave (nao trocando pixel): a palpebra desce do alto do olho ate fechar (com uma linha de cilio),
// a pupila desliza dentro do branco do olho, a sobrancelha e' um retangulo que sobe/desce e inclina (brava: ponta de
// dentro para baixo; preocupada: para cima), a boca abre crescendo para baixo e as bochechas coram. Tudo com as
// cores da propria skin (pele, branco do olho, pupila, sobrancelha, boca) e do mesmo tamanho dos olhos dela. Vale para
// jogadores (mundo, F5 e o busto do HUD), zumbis/afogados/husks/zumbi-aldeao e aldeoes/illagers/bruxa.
// Onde fica cada parte: FaceMap (automatico). Opcao "Rosto vivo" (faceAnimations) desliga.
//
// Expressoes:
//  - piscar sozinho (2 a 7 s; as vezes duas vezes); olhos fechados dormindo e morrendo; zumbis nao piscam;
//  - olhos: para o lado que a cabeca vira e para quem esta perto (jogador primeiro); tonto (nausea): olhos de um
//    lado para o outro;
//  - sobrancelhas: franzidas atacando/defendendo/mob bravo; levantadas com pouca vida, caindo de altura ou assustado;
//  - boca: abre ao levar dano (e fecha os olhos com forca), mastiga comendo/bebendo, ofega cansado (estamina, do
//    Combat), bate os dentes congelando, "fala" negociando (aldeao), rosna atacando (zumbi);
//  - debaixo d'agua prendendo o ar: olhos meio fechados e boca fechada.
@EventBusSubscriber(modid = BinosMovement.MOD_ID, value = Dist.CLIENT)
public final class Face {
    private Face() {}

    /** cansado (o Combat liga a estamina aqui) */
    public static Predicate<LivingEntity> tiredFn = e -> false;
    /** em guarda/defendendo (o Combat liga aqui) */
    public static Predicate<LivingEntity> guardFn = e -> false;

    /** indices do vetor de alvos que o Combat pode mudar (golpes, carga, parry, atordoado...) */
    public static final int OPEN = 0, BROW_Y = 1, TILT = 2, MOUTH = 3;
    /** o Combat liga aqui as reacoes dos golpes: recebe os alvos ja calculados e muda o que quiser */
    public interface Mod { void apply(LivingEntity e, float age, float[] targets); }
    public static Mod combatMod = null;

    /** pisca agora (o Combat chama no instante do impacto de um golpe) */
    public static void blinkNow(LivingEntity e) {
        State s = STATES.get(e);
        if (s != null && s.lastAge >= 0 && s.lastAge - s.blinkAt > 4f) s.blinkAt = s.lastAge;
    }

    @SubscribeEvent
    @SuppressWarnings({"rawtypes", "unchecked"})
    public static void addLayers(EntityRenderersEvent.AddLayers e) {
        FaceMap.clear();
        for (PlayerSkin.Model m : e.getSkins()) {
            if (e.getSkin(m) instanceof LivingEntityRenderer r) r.addLayer(new FaceLayer(r, 8, true));
        }
        add(e, EntityType.ZOMBIE, 8); add(e, EntityType.HUSK, 8); add(e, EntityType.DROWNED, 8);
        add(e, EntityType.ZOMBIE_VILLAGER, 10);
        add(e, EntityType.VILLAGER, 10); add(e, EntityType.WANDERING_TRADER, 10); add(e, EntityType.WITCH, 10);
        add(e, EntityType.PILLAGER, 10); add(e, EntityType.VINDICATOR, 10); add(e, EntityType.EVOKER, 10); add(e, EntityType.ILLUSIONER, 10);
    }

    @SuppressWarnings({"rawtypes", "unchecked"})
    private static void add(EntityRenderersEvent.AddLayers e, EntityType<?> type, int faceH) {
        try {
            if (e.getRenderer((EntityType) type) instanceof LivingEntityRenderer r && r.getModel() instanceof HeadedModel)
                r.addLayer(new FaceLayer(r, faceH, false));
        } catch (Throwable ignored) { }
    }

    // ---------------------------------------------------------------- estado de cada um (valores suaves)
    private static final class State {
        final Random rnd;
        float nextBlink, blinkAt = -100, lastAge = -1;
        float open = 1, look, browY, tilt, mouth, blush;
        int lookD, pendingLook = 9;    // olhar "em degraus" (-1/0/1); a troca acontece no meio de uma piscada
        float pendingAt, lastLookChange = -100;
        State(int id) { rnd = new Random(id * 31L + 7); nextBlink = 20 + rnd.nextInt(60); }
    }
    // (17/12) uma entrada por criatura, que some sozinha quando ela sai do mundo. Antes o mapa era zerado a cada 6000
    // desenhos: numa vila, a cada poucos segundos, e todo mundo piscava junto e os olhos voltavam para o meio
    private static final Map<LivingEntity, State> STATES = new WeakHashMap<>();

    private static State state(LivingEntity e) {
        return STATES.computeIfAbsent(e, k -> new State(k.getId()));
    }

    private static float approach(float v, float target, float speed, float dt) {
        return v + (target - v) * (1f - (float) Math.exp(-speed * dt));
    }

    /** atualiza o rosto (alvos pelo que esta acontecendo, valores chegando suave) */
    static State express(LivingEntity e, float age, float netHeadYaw) {
        State s = state(e);
        // (30/11) o tempo voltou (renasceu, ou outra entidade com o mesmo id): comeca do zero - antes a piscada/olhar
        // marcados na vida anterior (tempo maior) deixavam os olhos fechados por um bom tempo depois de renascer
        if (s.lastAge >= 0 && age < s.lastAge - 1) { s = new State(e.getId()); STATES.put(e, s); }
        float dt = s.lastAge < 0 ? 0f : Mth.clamp((age - s.lastAge) / 20f, 0f, 0.25f);
        s.lastAge = age;
        boolean undead = e instanceof Zombie;
        int t = (int) age;
        float open = 1f, browY = 0f, tilt = 0f, mouth = 0f, blush = 0f;
        // piscar
        if (!undead) {
            float every = e.getTicksFrozen() > 0 ? 0.4f : 1f;
            if (age >= s.nextBlink) {
                s.blinkAt = age;
                boolean twice = s.rnd.nextFloat() < 0.2f;
                s.nextBlink = age + (twice ? 6 : (40 + s.rnd.nextInt(100)) * every);
            }
            if (age - s.blinkAt < 2.2f) open = 0f;
        }
        if (e.isSleeping() || e.deathTime > 0) open = 0f;
        // olhos: para o lado que a cabeca vira e para quem esta perto
        float want = Mth.clamp(-netHeadYaw / 25f, -1f, 1f);
        LivingEntity target = lookTarget(e);
        if (target != null) {
            double yaw = Math.toRadians(e.getYHeadRot());
            double rx = -Math.cos(yaw), rz = -Math.sin(yaw);   // direita do personagem
            double dx = target.getX() - e.getX(), dz = target.getZ() - e.getZ(), len = Math.sqrt(dx * dx + dz * dz);
            if (len > 0.01) want += (float) (-(dx * rx + dz * rz) / len) * 1.4f;
        }
        // (30/11) os olhos nao deslizam: mudam de lado de uma vez, escondidos por uma piscada (como um olhar de verdade);
        // trocas muito seguidas (menos de 0,6 s) so pulam. Tonto (nausea): vai e volta sem piscar.
        boolean dizzy = e.hasEffect(MobEffects.CONFUSION);
        int d = dizzy ? ((t / 5) % 2 == 0 ? -1 : 1)
                : want > (s.lookD == 1 ? 0.35f : 0.55f) ? 1 : want < (s.lookD == -1 ? -0.35f : -0.55f) ? -1 : 0;
        if (d != s.lookD && s.pendingLook == 9) {
            if (dizzy || undead || age - s.lastLookChange < 12 || age - s.blinkAt < 2.2f) { s.lookD = d; s.lastLookChange = age; }
            else { s.blinkAt = age; s.pendingLook = d; s.pendingAt = age + 1.1f; s.nextBlink = Math.max(s.nextBlink, age + 30); }
        }
        if (s.pendingLook != 9 && age >= s.pendingAt) { s.lookD = s.pendingLook; s.pendingLook = 9; s.lastLookChange = age; }
        if (age - s.blinkAt < 2.2f && !undead) open = 0f;
        // sobrancelhas e boca pelo que esta acontecendo
        boolean angry = (e instanceof Mob m && m.isAggressive()) || e.swinging || e.isBlocking() || guardFn.test(e);
        boolean scared = e.getHealth() < e.getMaxHealth() * 0.3f || e.fallDistance > 4f;
        if (angry) { tilt = 1f; browY = 0.3f; }
        else if (scared) { tilt = -0.6f; browY = -0.6f; }
        if (e.hurtTime > 0) { mouth = 1f; browY = -0.8f; tilt = -0.4f; if (e.hurtTime > 5) open = 0.1f; }
        else if (e.isUsingItem() && (e.getUseItem().getUseAnimation() == UseAnim.EAT || e.getUseItem().getUseAnimation() == UseAnim.DRINK)) {
            mouth = (t / 3) % 2 == 0 ? 0.9f : 0.1f; blush = 0.6f; open = Math.min(open, 0.6f);
        } else if (e.getTicksFrozen() > 0) {
            mouth = (t / 2) % 2 == 0 ? 0.4f : 0f; browY = -0.3f; tilt = -0.5f;
        } else if (e.isEyeInFluid(FluidTags.WATER) && e.getAirSupply() < e.getMaxAirSupply()) {
            open = Math.min(open, 0.45f); mouth = 0f; browY = 0.2f;
        } else if (tiredFn.test(e)) {
            mouth = 0.45f + 0.4f * (0.5f + 0.5f * Mth.sin(age * 0.5f)); open = Math.min(open, 0.55f); tilt = -0.5f;
        } else if (e instanceof AbstractVillager v && v.isTrading()) {
            mouth = ((t + s.rnd.nextInt(2)) / 4) % 3 == 0 ? 0f : 0.5f;
        } else if (undead && angry) {
            mouth = (t % 30) < 10 ? 1f : 0.5f;
        } else if (e.swinging && e.swingTime < 3 && e instanceof Player) {
            mouth = 0.5f;
        }
        // golpes do Combat (o dano ainda manda mais: com hurtTime alto fica a careta de dor)
        if (combatMod != null && e.hurtTime <= 5) {
            float[] tg = {open, browY, tilt, mouth};
            combatMod.apply(e, age, tg);
            open = tg[OPEN]; browY = tg[BROW_Y]; tilt = tg[TILT]; mouth = tg[MOUTH];
            if (age - s.blinkAt < 2.2f && !undead) open = 0f;   // a piscada continua valendo
        }
        if (e.isSleeping() || e.hasEffect(MobEffects.REGENERATION)) blush = Math.max(blush, 0.8f);
        // valores chegando suave (a palpebra e' rapida; o resto mais devagar)
        s.open = approach(s.open, open, open < s.open ? 45f : 22f, dt);
        s.look = s.lookD;
        s.browY = approach(s.browY, browY, 12f, dt);
        s.tilt = approach(s.tilt, tilt, 12f, dt);
        s.mouth = approach(s.mouth, mouth, 25f, dt);
        s.blush = approach(s.blush, blush, 4f, dt);
        return s;
    }

    // quem esta perto para olhar (o alvo do mob, ou o jogador mais perto ate 8 blocos)
    private static LivingEntity lookTarget(LivingEntity e) {
        if (e.level() == null) return null;
        if (e instanceof Mob m && m.getTarget() != null) return m.getTarget();
        Player p = e.level().getNearestPlayer(e, 8);
        if (p != null && p != e) return p;
        return null;
    }

    // ---------------------------------------------------------------- desenho (pecas por cima do rosto)
    static final class FaceLayer<T extends LivingEntity, M extends EntityModel<T> & HeadedModel> extends RenderLayer<T, M> {
        private final int faceH;
        private final boolean hat;

        FaceLayer(RenderLayerParent<T, M> parent, int faceH, boolean hat) { super(parent); this.faceH = faceH; this.hat = hat; }

        @Override
        public void render(PoseStack ps, MultiBufferSource buf, int light, T e, float limbSwing, float limbAmount, float pt,
                           float age, float netHeadYaw, float headPitch) {
            if (!MovementConfig.faceAnimations() || e.isInvisible()) return;
            var head = getParentModel().getHead();
            if (!head.visible) return;   // primeira pessoa (a cabeca nao aparece)
            // (17/12) longe demais o rosto vira 1 ou 2 pixels de tela: nao calcula nem desenha
            if (e.distanceToSqr(Minecraft.getInstance().gameRenderer.getMainCamera().getPosition()) > FAR * FAR) return;
            ResourceLocation tex = getTextureLocation(e);
            FaceMap f = FaceMap.of(tex, faceH, hat);
            if (f == null) return;
            State st = express(e, age, netHeadYaw);
            ps.pushPose();
            // (30/11) filhote humanoide (zumbi bebe): o jogo desenha a cabeca menor (1,5/2) e mais baixa (16 px) que a
            // pose da cabeca; sem isso os olhos ficavam flutuando acima do zumbi bebe
            if (e.isBaby() && getParentModel() instanceof net.minecraft.client.model.HumanoidModel<?>) {
                ps.scale(0.75f, 0.75f, 0.75f);
                ps.translate(0f, 1f, 0f);
            }
            head.translateAndRotate(ps);
            VertexConsumer vc = buf.getBuffer(RenderType.entityCutoutNoCull(tex));
            int overlay = LivingEntityRenderer.getOverlayCoords(e, 0f);
            Quads q = new Quads(ps.last(), vc, light, overlay, faceH == 10 ? -10f : -8f, f);
            draw(q, f, st);
            ps.popPose();
        }
    }

    private static final double FAR = 48;

    // camadas (cada uma um pouco mais para fora do rosto, para nao brigar)
    private static final float Z_ERASE = 0.02f, Z_EYE = 0.03f, Z_PUPIL = 0.04f, Z_LID = 0.05f, Z_BROW = 0.06f, Z_MOUTH = 0.03f;

    private static void draw(Quads q, FaceMap f, State s) {
        int er = f.eyeRow, k = f.s;   // medidas em pixels da textura (k = escala da skin HD)
        // (17/12) se qualquer pixel dos olhos vem da camada de cima (cilios desenhados no "chapeu"), tudo vai na frente
        // dela; antes valia so o primeiro pixel, e os cilios do chapeu ficavam por cima da palpebra fechada
        boolean hat = false;
        for (int[] eye : f.eyes) for (int c = eye[0]; c <= eye[1]; c++) for (int j = 0; j < eye[5]; j++) hat |= f.grid[c][er + j].hat();
        q.hat = hat;
        float lift = Mth.clamp(s.browY, -1f, 0.5f) * k;
        for (int side = 0; side < 2; side++) {
            int[] eye = f.eyes[side];
            int eh = eye[5];
            float x0 = eye[0], x1 = eye[1] + 1f, y0 = er, y1 = er + eh;
            // 1) apaga o olho original (pele) e redesenha o branco, linha por linha (cor de cada linha do olho)
            q.rect(x0, y0, x1, y1, f.lid[side], 1f, Z_ERASE, 0f);
            if (eye[2] < 0) {
                for (int c = eye[0]; c <= eye[1]; c++) for (int j = 0; j < eh; j++)
                    q.rect(c, er + j, c + 1, er + j + 1, f.grid[c][er + j], 1f, Z_EYE, 0f);   // olho sem pupila: fica como e'
            } else {
                for (int j = 0; j < eh; j++) q.rect(x0, er + j, x1, er + j + 1, f.grid[eye[4]][er + j], 1f, Z_EYE, 0f);
                // 2) pupila (do tamanho da da skin) encostada no lado para onde olha: -1 = coluna menor da textura
                int pw = eye[3] - eye[2] + 1;
                int px = s.look < 0 ? eye[0] : s.look > 0 ? eye[1] + 1 - pw : eye[2];
                for (int i = 0; i < pw; i++) for (int j = 0; j < eh; j++)
                    q.rect(px + i, er + j, px + i + 1, er + j + 1, f.grid[eye[2] + i][er + j], 1f, Z_PUPIL, 0f);
            }
            // 3) palpebra descendo do alto do olho (cor da pele de cima) + linha de cilio na borda
            float shut = 1f - Mth.clamp(s.open, 0f, 1f);
            if (shut > 0.02f) {
                float ly = y0 + eh * shut;   // (altura deste olho)
                q.rect(x0, y0, x1, ly, f.lid[side], 1f, Z_LID, 0f);
                FaceMap.Px lash = browPx(f, side);
                float lw = (0.22f + 0.15f * shut) * k;
                q.rect(x0, Math.max(y0, ly - lw), x1, ly, lash != null ? lash : f.lid[side], lash != null ? 1f : 0.45f, Z_LID + 0.005f, 0f);
            }
            // 4) sobrancelha: retangulo que sobe/desce e inclina (franzida: ponta de dentro para baixo)
            int[] bx = browSpan(f, side);
            if (bx != null) {
                int bt = f.browTop, bb = f.browBot;
                FaceMap.Px b = f.grid[bx[0]][bb - 1];
                q.rect(bx[0], bt, bx[1] + 1f, bb, f.lid[side], 1f, Z_ERASE, 0f);   // apaga a original
                float ang = (side == 0 ? 1f : -1f) * s.tilt * 0.38f;                     // ~22 graus no maximo
                q.rect(bx[0], bt + lift, bx[1] + 1f, bb + lift, b, 1f, Z_BROW, ang);
            }
        }
        // 5) boca: escurece e abre para baixo; sem boca na skin, aparece uma pequena no meio
        if (s.mouth > 0.04f) {
            float ml, mr, my;
            FaceMap.Px mp;
            if (f.mouthRow >= 0) { ml = f.mouthL; mr = f.mouthR + 1f; my = f.mouthRow; mp = f.grid[f.mouthL][f.mouthRow]; }
            else { ml = 3f * k; mr = 5f * k; my = Math.max(er + f.eyeH, Math.min(f.rows - 2 * k, er + f.eyeH + 2 * k)); mp = f.skin; }
            float h = (0.35f + 1.1f * s.mouth) * k;
            float w = (mr - ml) * (0.7f + 0.3f * s.mouth), cx = (ml + mr) / 2f;
            q.rect(cx - w / 2f, my + 0.3f * k, cx + w / 2f, Math.min(f.rows, my + 0.3f * k + h), mp, mp == f.skin ? 0.3f : 0.45f, Z_MOUTH, 0f);
        }
        // 6) bochechas coradas (pele avermelhada embaixo dos olhos)
        if (s.blush > 0.05f && er + f.eyeH < f.rows) {
            float y = er + f.eyeH + 0.15f * k, a = s.blush;
            for (int side = 0; side < 2; side++) {
                float c = side == 0 ? f.eyes[0][0] : f.eyes[1][1] + 1f - 1.4f * k;
                q.tint(c, y, c + 1.4f * k, y + 0.7f * k, f.skin, 1f, 1f - 0.35f * a, 1f - 0.35f * a, Z_MOUTH);
            }
        }
    }

    // sobrancelha: colunas com sobrancelha neste lado (linha de cima dos olhos)
    private static int[] browSpan(FaceMap f, int side) {
        int a = -1, b = -1;
        int half = 4 * f.s;
        for (int c = side * half; c < side * half + half; c++) if (f.brow[c]) { if (a < 0) a = c; b = c; }
        return a < 0 ? null : new int[]{a, b};
    }

    private static FaceMap.Px browPx(FaceMap f, int side) {
        int[] b = browSpan(f, side);
        return b == null ? null : f.grid[b[0]][f.browBot - 1];
    }

    /** desenha retangulos em "pixels do rosto" (coluna, linha; podem ser fracionarios) com a cor de um pixel da textura */
    private static final class Quads {
        final PoseStack.Pose pose; final VertexConsumer vc; final int light, overlay, texW, texH, k; final float top;
        boolean hat;
        Quads(PoseStack.Pose pose, VertexConsumer vc, int light, int overlay, float top, FaceMap f) {
            this.pose = pose; this.vc = vc; this.light = light; this.overlay = overlay; this.top = top;
            this.texW = f.texW; this.texH = f.texH; this.k = f.s;
        }

        void rect(float c0, float r0, float c1, float r1, FaceMap.Px from, float shade, float zOut, float angle) {
            tint(c0, r0, c1, r1, from, shade, shade, shade, zOut, angle);
        }

        void tint(float c0, float r0, float c1, float r1, FaceMap.Px from, float r, float g, float b, float zOut) {
            tint(c0, r0, c1, r1, from, r, g, b, zOut, 0f);
        }

        void tint(float c0, float r0, float c1, float r1, FaceMap.Px from, float r, float g, float b, float zOut, float angle) {
            if (c1 <= c0 || r1 <= r0) return;
            float u = (from.u() + 0.5f) / texW, v = (from.v() + 0.5f) / texH;
            int cr = Math.round(255 * r), cg = Math.round(255 * g), cb = Math.round(255 * b);
            float cx = (c0 + c1) / 2f, cy = (r0 + r1) / 2f, cos = Mth.cos(angle), sin = Mth.sin(angle);
            float[][] pts = {{c1, r0}, {c0, r0}, {c0, r1}, {c1, r1}};
            float size = (hat ? 1.125f : 1f) / k, off = hat ? -0.5f : 0f;   // pixel da textura -> pixel do modelo
            for (float[] p : pts) {
                float dx = p[0] - cx, dy = p[1] - cy;
                float pc = cx + dx * cos - dy * sin, pr = cy + dx * sin + dy * cos;
                // camada de baixo: cubo de 8; chapeu: 9 de largura, meio pixel para fora
                float x = -4f + off + pc * size, y = top + off + pr * size, z = (hat ? -4.5f : -4f) - zOut;
                vc.addVertex(pose, x / 16f, y / 16f, z / 16f).setColor(cr, cg, cb, 255).setUv(u, v).setOverlay(overlay).setLight(light)
                        .setNormal(pose, 0f, 0f, -1f);
            }
        }
    }
}
