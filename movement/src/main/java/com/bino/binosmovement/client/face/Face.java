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

import java.util.HashMap;
import java.util.Map;
import java.util.Random;
import java.util.function.Predicate;

// Rosto vivo (30/11): o personagem pisca, os olhos acompanham, as sobrancelhas e a boca mexem - com os pixels da
// propria skin (a palpebra e' a cor da pele de cima do olho; a pupila anda para o outro pixel do olho). Vale para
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

    // ---------------------------------------------------------------- estado de cada um
    private static final class State {
        final Random rnd;
        float nextBlink, blinkAt = -100, look;
        State(int id) { rnd = new Random(id * 31L + 7); nextBlink = 20 + rnd.nextInt(60); }
    }
    private static final Map<Integer, State> STATES = new HashMap<>();
    private static int cleanTick;

    private static State state(LivingEntity e) {
        if (++cleanTick > 4000) { cleanTick = 0; STATES.clear(); }
        return STATES.computeIfAbsent(e.getId(), State::new);
    }

    /** o que o rosto esta fazendo agora */
    static final class Expr {
        boolean closed, half;      // olhos fechados / meio fechados
        int look;                  // -1 = para a direita do personagem, 1 = esquerda, 0 = normal
        int brows;                 // 1 = levantadas, -1 = franzidas, 0 = normal
        int mouth;                 // 0 fechada, 1 entreaberta, 2 aberta
    }

    static Expr express(LivingEntity e, float age, float netHeadYaw) {
        State s = state(e);
        Expr x = new Expr();
        boolean undead = e instanceof Zombie;
        int t = (int) age;
        // piscar
        if (!undead) {
            float every = e.getTicksFrozen() > 0 ? 0.4f : 1f;
            if (age >= s.nextBlink) {
                s.blinkAt = age;
                boolean twice = s.rnd.nextFloat() < 0.2f;
                s.nextBlink = age + (twice ? 5 : (40 + s.rnd.nextInt(100)) * every);
            }
            if (age - s.blinkAt < 2.5f) x.closed = true;
        }
        if (e.isSleeping() || e.deathTime > 0) x.closed = true;
        // olhos: para o lado que a cabeca vira e para quem esta perto
        float want = Mth.clamp(-netHeadYaw / 25f, -1f, 1f);
        LivingEntity target = lookTarget(e);
        if (target != null) {
            double yaw = Math.toRadians(e.getYHeadRot());
            double rx = -Math.cos(yaw), rz = -Math.sin(yaw);   // direita do personagem
            double dx = target.getX() - e.getX(), dz = target.getZ() - e.getZ(), len = Math.sqrt(dx * dx + dz * dz);
            if (len > 0.01) want += (float) (-(dx * rx + dz * rz) / len) * 1.4f;
        }
        s.look += (Mth.clamp(want, -1f, 1f) - s.look) * 0.25f;
        x.look = s.look > 0.4f ? 1 : s.look < -0.4f ? -1 : 0;
        if (e.hasEffect(MobEffects.CONFUSION)) x.look = (t / 5) % 2 == 0 ? -1 : 1;
        // sobrancelhas
        boolean angry = (e instanceof Mob m && m.isAggressive()) || e.swinging || e.isBlocking() || guardFn.test(e);
        boolean scared = e.getHealth() < e.getMaxHealth() * 0.3f || e.fallDistance > 4f;
        x.brows = angry ? -1 : scared ? 1 : 0;
        // boca e olhos por acao
        if (e.hurtTime > 0) { x.mouth = 2; x.closed = e.hurtTime > 5; x.brows = 1; }
        else if (e.isUsingItem() && (e.getUseItem().getUseAnimation() == UseAnim.EAT || e.getUseItem().getUseAnimation() == UseAnim.DRINK)) {
            x.mouth = (t / 3) % 2 == 0 ? 2 : 0;
        } else if (e.getTicksFrozen() > 0) {
            x.mouth = (t / 2) % 2 == 0 ? 1 : 0;
        } else if (e.isEyeInFluid(FluidTags.WATER) && e.getAirSupply() < e.getMaxAirSupply()) {
            x.half = true; x.mouth = 0;
        } else if (tiredFn.test(e)) {
            x.mouth = (t / 6) % 2 == 0 ? 2 : 1; x.half = true;
        } else if (e instanceof AbstractVillager v && v.isTrading()) {
            x.mouth = ((t + s.rnd.nextInt(2)) / 4) % 3 == 0 ? 0 : 1;
        } else if (undead && angry) {
            x.mouth = (t % 30) < 10 ? 2 : 1;
        } else if (e.swinging && e.swingTime < 3 && e instanceof Player) {
            x.mouth = 1;
        }
        return x;
    }

    // quem esta perto para olhar (jogador primeiro, ate 8 blocos, mais ou menos na frente)
    private static LivingEntity lookTarget(LivingEntity e) {
        if (e.level() == null) return null;
        if (e instanceof Mob m && m.getTarget() != null) return m.getTarget();
        Player p = e.level().getNearestPlayer(e, 8);
        if (p != null && p != e) return p;
        return null;
    }

    // ---------------------------------------------------------------- desenho (pixels por cima do rosto)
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
            ResourceLocation tex = getTextureLocation(e);
            FaceMap f = FaceMap.of(tex, faceH, hat);
            if (f == null) return;
            Expr x = express(e, age, netHeadYaw);
            if (!x.closed && !x.half && x.look == 0 && x.brows == 0 && x.mouth == 0) return;
            ps.pushPose();
            head.translateAndRotate(ps);
            VertexConsumer vc = buf.getBuffer(RenderType.entityCutoutNoCull(tex));
            int overlay = LivingEntityRenderer.getOverlayCoords(e, 0f);
            Quads q = new Quads(ps.last(), vc, light, overlay, faceH == 10 ? -10f : -8f, f.texH);
            draw(q, f, x);
            ps.popPose();
        }
    }

    private static void draw(Quads q, FaceMap f, Expr x) {
        int er = f.eyeRow;
        // olhos
        for (int side = 0; side < 2; side++) {
            int[] eye = f.eyes[side];
            if (x.closed || x.half) {
                for (int c = eye[0]; c <= eye[1]; c++) q.px(f.grid[c][er], f.lid[side], 0f, x.closed ? 1f : 0.5f, 1f);
                if (x.closed) {   // cilio: linha fina escura embaixo
                    for (int c = eye[0]; c <= eye[1]; c++) q.px(f.grid[c][er], f.lid[side], 0.8f, 1f, 0.55f);
                }
                continue;
            }
            if (x.look != 0 && eye[2] >= 0) {
                int p = x.look < 0 ? eye[0] : eye[1];   // -1: direita do personagem = coluna menor da textura
                for (int c = eye[0]; c <= eye[1]; c++) q.px(f.grid[c][er], f.grid[c == p ? eye[2] : eye[3]][er], 0f, 1f, 1f);
            }
            if (x.brows == -1) {   // franzida: a ponta de dentro da sobrancelha desce sobre o olho
                int inner = side == 0 ? eye[1] : eye[0];
                FaceMap.Px src = browColor(f, side);
                q.px(f.grid[inner][er], src, 0f, 0.45f, 1f);
            }
        }
        // sobrancelhas levantadas: sobem 1 pixel (o lugar delas vira pele)
        if (x.brows == 1 && er >= 2 && f.hasBrows()) {
            for (int c = 0; c < 8; c++) if (f.brow[c]) {
                q.px(f.grid[c][er - 1], f.skin, 0f, 1f, 1f);
                q.px(f.grid[c][er - 2], f.grid[c][er - 1], 0f, 1f, 1f);
            }
        }
        // boca
        if (x.mouth > 0 && f.mouthRow >= 0) {
            int mr = f.mouthRow;
            for (int c = f.mouthL; c <= f.mouthR; c++) {
                q.px(f.grid[c][mr], f.grid[c][mr], 0f, 1f, 0.55f);
                if (x.mouth == 2 && mr + 1 < f.faceH) q.px(f.grid[c][mr + 1], f.grid[c][mr], 0f, 1f, 0.4f);
            }
        }
    }

    private static FaceMap.Px browColor(FaceMap f, int side) {
        if (f.eyeRow > 0) for (int c = side * 4; c < side * 4 + 4; c++) if (f.brow[c]) return f.grid[c][f.eyeRow - 1];
        return f.grid[f.eyes[side][0]][f.eyeRow];   // sem sobrancelha: usa a cor do olho
    }

    /** desenha quadradinhos do tamanho de um pixel do rosto, com a cor de outro pixel da textura */
    private static final class Quads {
        final PoseStack.Pose pose; final VertexConsumer vc; final int light, overlay, texH; final float top;
        Quads(PoseStack.Pose pose, VertexConsumer vc, int light, int overlay, float top, int texH) {
            this.pose = pose; this.vc = vc; this.light = light; this.overlay = overlay; this.top = top; this.texH = texH;
        }

        /**
         * cobre o pixel 'at' (do rosto) com a cor do pixel 'from', da altura y0 a y1 dentro do pixel (0 = topo, 1 = base),
         * escurecida por 'shade'
         */
        void px(FaceMap.Px at, FaceMap.Px from, float y0, float y1, float shade) {
            int c = at.hat() ? at.u() - 40 : at.u() - 8, r = at.v() - 8;
            float size = at.hat() ? 1.125f : 1f, off = at.hat() ? -0.5f : 0f;
            float z = (at.hat() ? -4.5f : -4f) - 0.02f;
            float x0 = -4f + off + c * size, x1 = x0 + size;
            float ya = top + off + (r + y0) * size, yb = top + off + (r + y1) * size;
            float u = (from.u() + 0.5f) / 64f, v = (from.v() + 0.5f) / texH;
            int s = Math.round(255 * shade);
            vertex(x1, ya, z, u, v, s); vertex(x0, ya, z, u, v, s); vertex(x0, yb, z, u, v, s); vertex(x1, yb, z, u, v, s);
        }

        private void vertex(float x, float y, float z, float u, float v, int s) {
            vc.addVertex(pose, x / 16f, y / 16f, z / 16f).setColor(s, s, s, 255).setUv(u, v).setOverlay(overlay).setLight(light)
                    .setNormal(pose, 0f, 0f, -1f);
        }
    }
}
