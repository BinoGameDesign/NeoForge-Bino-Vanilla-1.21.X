package com.bino.binoschristmas.client;

import com.bino.binoschristmas.BinosChristmas;
import com.bino.binoschristmas.cane.CandyCaneItem;
import com.bino.binoschristmas.cane.ChristmasPayloads.CaneThrow;
import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.blaze3d.vertex.VertexConsumer;
import com.mojang.math.Axis;
import net.minecraft.client.Minecraft;
import net.minecraft.client.player.LocalPlayer;
import net.minecraft.client.renderer.LightTexture;
import net.minecraft.client.renderer.MultiBufferSource;
import net.minecraft.client.renderer.RenderType;
import net.minecraft.client.renderer.texture.OverlayTexture;
import net.minecraft.core.BlockPos;
import net.minecraft.core.particles.ParticleTypes;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.sounds.SoundSource;
import net.minecraft.util.Mth;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.item.ItemDisplayContext;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.phys.BlockHitResult;
import net.minecraft.world.phys.HitResult;
import net.minecraft.world.phys.Vec3;
import net.minecraft.world.phys.shapes.VoxelShape;
import net.minecraft.core.Direction;
import net.neoforged.api.distmarker.Dist;
import net.neoforged.bus.api.EventPriority;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.fml.common.EventBusSubscriber;
import net.neoforged.neoforge.client.event.ClientPlayerNetworkEvent;
import net.neoforged.neoforge.client.event.ClientTickEvent;
import net.neoforged.neoforge.client.event.InputEvent;
import net.neoforged.neoforge.client.event.RenderLevelStageEvent;
import net.neoforged.neoforge.network.PacketDistributor;
import org.lwjgl.glfw.GLFW;

// Bengala doce no cliente:
//   F (a tecla de "trocar de mao"): comeca a carregar a bola de biscoito. Aparece o circulo branco no chao onde ela vai cair
//   clique esquerdo: joga. Clique direito (ou F de novo): cancela
//   clique direito olhando para um cabo de pisca-pisca: tirolesa (ZiplineClient)
// Os cliques sao pegos antes do Bino's Combat (prioridade mais alta), para nao sair golpe junto.
@EventBusSubscriber(modid = BinosChristmas.MOD_ID, value = Dist.CLIENT)
public final class CaneClient {
    private CaneClient() {}

    static final ResourceLocation RING = BinosChristmas.id("textures/misc/aim_ring.png");
    static final int CHARGE_TICKS = 12;   // a bola cresce em 0,6 s (so pode jogar depois de cheia)

    private static boolean aiming;
    private static int charge;
    private static Vec3 target;

    public static boolean aiming() { return aiming; }

    // desenhando o HUD agora? (o busto do jogador no visor do Vanilla+ nao faz a pose de arremesso)
    private static boolean inGui;
    public static boolean inGui() { return inGui; }
    @SubscribeEvent
    public static void onGuiPre(net.neoforged.neoforge.client.event.RenderGuiEvent.Pre e) { inGui = true; }
    @SubscribeEvent
    public static void onGuiPost(net.neoforged.neoforge.client.event.RenderGuiEvent.Post e) { inGui = false; }
    public static float chargeLevel() { return Math.min(1f, charge / (float) CHARGE_TICKS); }

    static boolean holdingCane(LocalPlayer p) { return p != null && p.getMainHandItem().getItem() instanceof CandyCaneItem; }

    // ------------------------------------------------------------------ teclas

    @SubscribeEvent
    public static void onKey(InputEvent.Key e) {
        Minecraft mc = Minecraft.getInstance();
        LocalPlayer p = mc.player;
        if (e.getAction() != GLFW.GLFW_PRESS || mc.screen != null || !holdingCane(p)) return;
        if (!mc.options.keySwapOffhand.matches(e.getKey(), e.getScanCode())) return;
        if (aiming) { cancel(p); return; }
        if (ZiplineClient.active()) return;
        if (p.getCooldowns().isOnCooldown(p.getMainHandItem().getItem())) {
            p.displayClientMessage(Component.translatable("message.binoschristmas.cane_cooldown"), true);
            return;
        }
        aiming = true;
        charge = 0;
        p.displayClientMessage(Component.translatable("message.binoschristmas.cane_aim"), true);
        p.level().playLocalSound(p.getX(), p.getY(), p.getZ(), SoundEvents.POWDER_SNOW_STEP, SoundSource.PLAYERS, 0.8f, 1.3f, false);
    }

    // o F nao troca de mao enquanto a bengala estiver na mao (a troca agora e no H)
    @SubscribeEvent
    public static void onTickPre(ClientTickEvent.Pre e) {
        Minecraft mc = Minecraft.getInstance();
        LocalPlayer p = mc.player;
        if (p == null) return;
        if (holdingCane(p)) while (mc.options.keySwapOffhand.consumeClick()) { }
        if (aiming && (!holdingCane(p) || !p.isAlive())) aiming = false;
        // (04/12) brilho doce carregando na ponta da bengala: particula do Snowstorm (snowstorm/candy_charge.particle.json)
        if (aiming && (charging == null || !charging.alive())) {
            charging = com.bino.binoschristmas.client.snowstorm.Snowstorm.spawn("candy_charge", ballPoint(p, 1f));
            if (charging != null) charging.follow(() -> aiming && Minecraft.getInstance().player != null ? ballPoint(Minecraft.getInstance().player, 1f) : null);
        }
        if (aiming != sentAim) { sentAim = aiming; PacketDistributor.sendToServer(new com.bino.binoschristmas.cane.ChristmasPayloads.CaneAim(aiming)); }
        if (!aiming) { if (charging != null) { charging.stop(); charging = null; } return; }
        if (aiming) {
            if (charge < CHARGE_TICKS && ++charge == CHARGE_TICKS)
                p.level().playLocalSound(p.getX(), p.getY(), p.getZ(), SoundEvents.AMETHYST_BLOCK_CHIME, SoundSource.PLAYERS, 0.7f, 1.8f, false);
        }
    }

    private static com.bino.binoschristmas.client.snowstorm.Snowstorm.Emitter charging;

    // 1a pessoa: na tirolesa a bengala esta no cabo (some da mao). Carregando, a mao fica como esta (pedido do Bino);
    // nas outras cameras e para os outros jogadores o braco sobe (HumanoidModelZiplineMixin)
    @SubscribeEvent
    public static void onHand(net.neoforged.neoforge.client.event.RenderHandEvent e) {
        if (ZiplineClient.active()) e.setCanceled(true);
    }

    // outros jogadores carregando a bola (para o braco erguido)
    private static final java.util.Set<Integer> AIMING_OTHERS = new java.util.HashSet<>();
    static void aimSeen(int id, boolean on) { if (on) AIMING_OTHERS.add(id); else AIMING_OTHERS.remove(id); }
    private static boolean sentAim;

    // braco erguido deste jogador (0 = nada, 1 = todo erguido)
    public static float raise(net.minecraft.world.entity.player.Player p) {
        if (p == Minecraft.getInstance().player) return aiming ? chargeLevel() : 0f;
        return AIMING_OTHERS.contains(p.getId()) ? 1f : 0f;
    }

    @SubscribeEvent
    public static void onTickPost(ClientTickEvent.Post e) { ZiplineClient.tick(Minecraft.getInstance()); }

    // cliques: jogar / cancelar / agarrar o cabo. Prioridade alta: o Combat nao ve o clique cancelado
    @SubscribeEvent(priority = EventPriority.HIGHEST)
    public static void onClick(InputEvent.InteractionKeyMappingTriggered e) {
        Minecraft mc = Minecraft.getInstance();
        LocalPlayer p = mc.player;
        if (p == null || e.getHand() != InteractionHand.MAIN_HAND && !aiming) return;
        if (aiming) {
            e.setCanceled(true);
            e.setSwingHand(false);
            if (e.isAttack()) throwBall(p);
            else if (e.isUseItem()) cancel(p);
            return;
        }
        if (ZiplineClient.active()) {   // pendurado: nada de golpes nem de usar itens
            e.setCanceled(true);
            e.setSwingHand(false);
            return;
        }
        if (e.isUseItem() && holdingCane(p) && ZiplineClient.tryGrab(p)) {
            e.setCanceled(true);
            e.setSwingHand(true);
        }
    }

    private static void throwBall(LocalPlayer p) {
        if (charge < CHARGE_TICKS || target == null) return;   // ainda carregando
        PacketDistributor.sendToServer(new CaneThrow(target.x, target.y, target.z));
        aiming = false;
        p.swing(InteractionHand.MAIN_HAND);
    }

    private static void cancel(LocalPlayer p) {
        aiming = false;
        p.displayClientMessage(Component.empty(), true);
        p.level().playLocalSound(p.getX(), p.getY(), p.getZ(), SoundEvents.SNOW_BREAK, SoundSource.PLAYERS, 0.5f, 1.5f, false);
    }

    @SubscribeEvent
    public static void onLogout(ClientPlayerNetworkEvent.LoggingOut e) { aiming = false; sentAim = false; AIMING_OTHERS.clear(); ZiplineClient.reset(); }

    // ------------------------------------------------------------------ mira

    // onde a bola vai cair: o ponto do chao na mira (ate RANGE blocos); mirando no ar, cai no chao embaixo do fim da mira
    static Vec3 aimPoint(LocalPlayer p, float pt) {
        HitResult hit = p.pick(CandyCaneItem.RANGE, pt, false);
        Vec3 at = hit.getLocation();
        if (hit instanceof BlockHitResult bh && hit.getType() == HitResult.Type.BLOCK) {
            if (bh.getDirection() == Direction.UP) return at;
            at = at.add(Vec3.atLowerCornerOf(bh.getDirection().getNormal()).scale(0.3));
        }
        return ground(p.level(), at, 40);
    }

    // primeiro chao abaixo do ponto
    static Vec3 ground(Level level, Vec3 from, int max) {
        BlockPos.MutableBlockPos bp = BlockPos.containing(from).mutable();
        for (int i = 0; i < max; i++) {
            BlockState s = level.getBlockState(bp);
            // (07/12) neve em camada nao tem colisao: usa o desenho dela (senao o circulo ficava escondido embaixo da neve)
            VoxelShape shape = s.is(net.minecraft.world.level.block.Blocks.SNOW) ? s.getShape(level, bp) : s.getCollisionShape(level, bp);
            if (!shape.isEmpty()) {
                double top = bp.getY() + shape.max(Direction.Axis.Y);
                if (top <= from.y + 0.01 || i > 0) return new Vec3(from.x, top, from.z);
            }
            bp.move(Direction.DOWN);
        }
        return new Vec3(from.x, from.y - max, from.z);
    }

    // altura do chao perto de y0 (para o circulo acompanhar degraus)
    private static double groundNear(Level level, double x, double y0, double z) {
        return ground(level, new Vec3(x, y0 + 1.2, z), 4).y;
    }

    // ponta da bengala (onde a bola fica enquanto carrega)
    // (07/12) onde a bola fica carregando: em 1a pessoa um pouco a frente da mao; nas outras cameras (e para os outros
    // jogadores) em cima da ponta da bengala, que aponta para cima com o braco erguido
    public static Vec3 ballPoint(net.minecraft.world.entity.player.Player p, float pt) {
        Minecraft mc = Minecraft.getInstance();
        if (p == mc.player && mc.options.getCameraType().isFirstPerson()) {
            Vec3 look = p.getViewVector(pt);
            Vec3 side = new Vec3(-look.z, 0, look.x).normalize().scale(0.34);
            return p.getEyePosition(pt).add(look.scale(1.05)).add(side).add(0, -0.08, 0);
        }
        float yaw = Mth.rotLerp(pt, p.yBodyRotO, p.yBodyRot) * Mth.DEG_TO_RAD;
        // +x = esquerda no espaco do corpo: a mao direita fica em -x, um pouco para tras da cabeca
        // (07/12) mao direita para a frente e a bengala em pe: a ponta fica ~0,85 bloco acima da mao
        return p.getPosition(pt).add(new Vec3(-0.34, 2.35, 0.62).yRot(-yaw));
    }

    static Vec3 handPoint(LocalPlayer p, float pt) {
        Vec3 look = p.getViewVector(pt);
        Vec3 side = new Vec3(-look.z, 0, look.x).normalize().scale(0.38);
        return p.getEyePosition(pt).add(look.scale(0.75)).add(side).add(0, -0.12, 0);
    }

    @SubscribeEvent
    public static void onWorld(RenderLevelStageEvent e) {
        if (e.getStage() != RenderLevelStageEvent.Stage.AFTER_PARTICLES || !aiming) return;
        Minecraft mc = Minecraft.getInstance();
        LocalPlayer p = mc.player;
        if (p == null) return;
        float pt = e.getPartialTick().getGameTimeDeltaPartialTick(false);
        target = aimPoint(p, pt);
        Vec3 cam = e.getCamera().getPosition();
        PoseStack ps = e.getPoseStack();
        ps.pushPose();
        ps.translate(-cam.x, -cam.y, -cam.z);
        MultiBufferSource.BufferSource buf = mc.renderBuffers().bufferSource();

        // circulo branco no chao (segue o relevo)
        float time = p.tickCount + pt;
        float k = Math.min(1f, (charge + pt) / CHARGE_TICKS);
        float pulse = 0.85f + 0.15f * Mth.sin(time * 0.3f);
        RenderType rt = RenderType.entityTranslucentEmissive(RING);
        VertexConsumer vc = buf.getBuffer(rt);
        PoseStack.Pose pose = ps.last();
        int seg = 48;
        double r = CandyCaneItem.RADIUS * (0.6 + 0.4 * k), w = 0.16;
        int alpha = (int) (200 * pulse * (0.4f + 0.6f * k));
        double[] ys = new double[seg + 1];
        for (int i = 0; i <= seg; i++) {
            double a = i * Math.PI * 2 / seg;
            ys[i] = groundNear(p.level(), target.x + Math.cos(a) * r, target.y, target.z + Math.sin(a) * r) + 0.03;
        }
        for (int i = 0; i < seg; i++) {
            double a0 = i * Math.PI * 2 / seg, a1 = (i + 1) * Math.PI * 2 / seg;
            ringQuad(vc, pose, target, a0, a1, r - w, r + w, ys[i], ys[i + 1], alpha);
        }
        // pontinho no meio
        double cy = target.y + 0.03;
        ringQuad(vc, pose, target, 0, Math.PI * 2, 0, 0.18, cy, cy, alpha);
        buf.endBatch(rt);

        // (07/12) a bola doce do Bino (bbmodel/candy_ball) na ponta da bengala, crescendo e girando enquanto carrega
        drawBall(ps, buf, ballPoint(p, pt), k, time);
        buf.endBatch();
        ps.popPose();
    }

    // bola doce pequena (no maximo 0,25 bloco), crescendo e girando
    static void drawBall(PoseStack ps, MultiBufferSource buf, Vec3 at, float k, float time) {
        var ball = com.bino.binoschristmas.client.bb.BBModel.get("candy_ball");
        if (ball == null) return;
        ps.pushPose();
        ps.translate(at.x, at.y, at.z);
        ps.mulPose(Axis.YP.rotationDegrees(time * 9f));
        float sc = (0.08f + 0.17f * k) / 16f;
        ps.scale(sc, sc, sc);
        ps.translate(-8, -8, -8);
        ball.render(ps, buf, LightTexture.FULL_BRIGHT, OverlayTexture.NO_OVERLAY);
        ps.popPose();
    }

    // outros jogadores carregando: a bola em cima da bengala deles
    @SubscribeEvent
    public static void onWorldOthers(RenderLevelStageEvent e) {
        if (e.getStage() != RenderLevelStageEvent.Stage.AFTER_PARTICLES || AIMING_OTHERS.isEmpty()) return;
        Minecraft mc = Minecraft.getInstance();
        if (mc.level == null) return;
        float pt = e.getPartialTick().getGameTimeDeltaPartialTick(false);
        Vec3 cam = e.getCamera().getPosition();
        PoseStack ps = e.getPoseStack();
        ps.pushPose();
        ps.translate(-cam.x, -cam.y, -cam.z);
        MultiBufferSource.BufferSource buf = mc.renderBuffers().bufferSource();
        for (Integer id : AIMING_OTHERS) {
            if (mc.level.getEntity(id) instanceof net.minecraft.world.entity.player.Player o)
                drawBall(ps, buf, ballPoint(o, pt), 1f, o.tickCount + pt);
        }
        buf.endBatch();
        ps.popPose();
    }

    // pedaco do anel entre os angulos a0 e a1 (raio de dentro r0, de fora r1)
    private static void ringQuad(VertexConsumer vc, PoseStack.Pose pose, Vec3 c, double a0, double a1, double r0, double r1, double y0, double y1, int alpha) {
        if (a1 - a0 > 3) {   // disco do meio: 8 fatias
            for (int i = 0; i < 8; i++) ringQuad(vc, pose, c, i * Math.PI / 4, (i + 1) * Math.PI / 4, r0, r1, y0, y0, alpha);
            return;
        }
        float u0 = 0, u1 = 1;
        vtx(vc, pose, c.x + Math.cos(a0) * r0, y0, c.z + Math.sin(a0) * r0, u0, 0, alpha);
        vtx(vc, pose, c.x + Math.cos(a0) * r1, y0, c.z + Math.sin(a0) * r1, u1, 0, alpha);
        vtx(vc, pose, c.x + Math.cos(a1) * r1, y1, c.z + Math.sin(a1) * r1, u1, 1, alpha);
        vtx(vc, pose, c.x + Math.cos(a1) * r0, y1, c.z + Math.sin(a1) * r0, u0, 1, alpha);
    }

    private static void vtx(VertexConsumer vc, PoseStack.Pose pose, double x, double y, double z, float u, float v, int alpha) {
        vc.addVertex(pose, (float) x, (float) y, (float) z).setColor(255, 255, 255, alpha).setUv(u, v)
                .setOverlay(OverlayTexture.NO_OVERLAY).setLight(LightTexture.FULL_BRIGHT).setNormal(pose, 0, 1, 0);
    }
}
