package com.bino.binoschristmas.client;

import com.bino.binoschristmas.BinosChristmas;
import com.bino.binoschristmas.ChristmasRegistry;
import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.math.Axis;
import net.minecraft.client.Minecraft;
import net.minecraft.client.renderer.entity.LivingEntityRenderer;
import net.minecraft.core.particles.ParticleTypes;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.util.Mth;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.LivingEntity;
import net.neoforged.api.distmarker.Dist;
import net.neoforged.bus.api.EventPriority;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.fml.common.EventBusSubscriber;
import net.neoforged.neoforge.client.event.ClientPlayerNetworkEvent;
import net.neoforged.neoforge.client.event.ClientTickEvent;
import net.neoforged.neoforge.client.event.RenderHandEvent;
import net.neoforged.neoforge.client.event.RenderLivingEvent;
import net.neoforged.neoforge.client.event.ScreenEvent;

import java.util.HashMap;
import java.util.Map;

// Desenha quem virou biscoito de gengibre: o mob some e no lugar aparece o biscoito (GingerbreadModel) do tamanho dele,
// animado (parado, correndo de bracos para cima, pulando, caindo).
//  - (04/12) no visor do Vanilla+ (o busto 3D do jogador) aparece o biscoito; na tela do inventario o jogador fica normal
//  - em 1a pessoa as maos e o item da mao somem (biscoito nao usa itens; o bloqueio de verdade fica no GingerServer)
@EventBusSubscriber(modid = BinosChristmas.MOD_ID, value = Dist.CLIENT)
public final class GingerClient {
    private GingerClient() {}

    public static final ResourceLocation TEX = BinosChristmas.id("textures/entity/gingerbread.png");
    private static final Map<Integer, Long> UNTIL = new HashMap<>();   // id da entidade -> ate quando (tempo do mundo)
    private static final Map<Integer, GingerbreadModel.Anim> ANIMS = new HashMap<>();
    private static GingerbreadModel model;
    private static boolean inScreen;   // desenhando uma tela (inventario etc.)

    static void sync(int id, int ticks) {
        Minecraft mc = Minecraft.getInstance();
        if (mc.level == null) return;
        if (ticks <= 0) { UNTIL.remove(id); ANIMS.remove(id); }
        else UNTIL.put(id, mc.level.getGameTime() + ticks);
        Entity e = mc.level.getEntity(id);
        if (e != null) for (int i = 0; i < 8; i++)
            mc.level.addParticle(ParticleTypes.SNOWFLAKE, e.getRandomX(0.6), e.getRandomY(), e.getRandomZ(0.6), 0, 0.03, 0);
    }

    public static boolean is(Entity e) {
        if (e instanceof com.bino.binoschristmas.cookie.GingerbreadManEntity) return true;   // o mob biscoito (ovo)
        Long t = UNTIL.get(e.getId());
        if (t == null) return false;
        if (t < e.level().getGameTime()) { UNTIL.remove(e.getId()); ANIMS.remove(e.getId()); return false; }
        return true;
    }

    @SubscribeEvent
    public static void onLogout(ClientPlayerNetworkEvent.LoggingOut e) { UNTIL.clear(); ANIMS.clear(); }

    // escolhe a animacao de cada biscoito: no chao parado/correndo; no ar pulo (subindo) e depois caindo
    @SubscribeEvent
    public static void onTick(ClientTickEvent.Post e) {
        Minecraft mc = Minecraft.getInstance();
        if (mc.level == null || mc.isPaused() || mc.player == null) return;
        java.util.Set<Integer> ids = new java.util.HashSet<>(UNTIL.keySet());
        for (var m : mc.level.getEntitiesOfClass(com.bino.binoschristmas.cookie.GingerbreadManEntity.class, mc.player.getBoundingBox().inflate(64))) ids.add(m.getId());
        if (ids.isEmpty()) return;
        for (Integer id : ids) {
            if (!(mc.level.getEntity(id) instanceof LivingEntity le) || !is(le)) continue;
            GingerbreadModel.Anim a = ANIMS.computeIfAbsent(id, k -> new GingerbreadModel.Anim());
            int t = le.tickCount;
            double vy = le.getY() - le.yo;
            double hs = Math.sqrt(Math.pow(le.getX() - le.xo, 2) + Math.pow(le.getZ() - le.zo, 2));
            boolean ground = le.onGround() || le.isPassenger() || le.isInWater();
            if (!ground) {
                a.idle.stop(); a.run.stop();
                // levou dano e foi arremessado: nao e pulo (sem som nem animacao de pulo, vai direto pra queda)
                if (a.air == 0) a.knocked = le.hurtTime > 0;
                if (vy > 0.05 && !a.knocked && !a.jump.isStarted() && !a.fall.isStarted()) { a.jump.start(t); a.jumpEnd = t + 9; say(le, ChristmasRegistry.COOKIE_JUMP.get(), 0.8f); }
                if ((!a.jump.isStarted() || t >= a.jumpEnd) && vy <= 0.05) { a.jump.stop(); a.fall.startIfStopped(t); }
                // caindo de verdade (nao so o fim do pulo): grita uma vez
                if (a.fall.isStarted() && vy < -0.55 && !a.screamed) { a.screamed = true; say(le, ChristmasRegistry.COOKIE_FALL.get(), 1f); }
                a.air++;
            } else {
                if (a.air > 3) say(le, ChristmasRegistry.COOKIE_LAND.get(), 0.8f);   // pousou
                a.air = 0; a.screamed = false; a.knocked = false;
                a.jump.stop(); a.fall.stop();
                boolean moving = hs > 0.02 || le.walkAnimation.speed() > 0.15f;
                if (moving) {
                    a.idle.stop(); a.run.startIfStopped(t); a.runSpeed = Mth.clamp((float) hs * 7f, 0.7f, 1.6f);
                    if (--a.stepIn <= 0) { a.stepIn = Math.round(5 / a.runSpeed); say(le, ChristmasRegistry.COOKIE_STEP.get(), 0.45f); }
                    // reveza as falas correndo, uma de cada vez, sem repetir a mesma em seguida
                    if (--a.talkIn <= 0) { a.talkIn = 90 + le.getRandom().nextInt(70); say(le, (a.talk++ & 1) == 0 ? ChristmasRegistry.COOKIE_PANIC.get() : ChristmasRegistry.COOKIE_PANIC_2.get(), 1f); }
                } else {
                    a.run.stop(); a.idle.startIfStopped(t);
                    if (--a.talkIn <= 0) { a.talkIn = 120 + le.getRandom().nextInt(160); say(le, ChristmasRegistry.COOKIE_IDLE.get(), 0.9f); }
                }
            }
        }
        if (ANIMS.size() > ids.size() + 16) ANIMS.keySet().retainAll(ids);
    }

    // fala/barulho do biscoito, so para este cliente (cada um calcula para os biscoitos que ve)
    private static void say(LivingEntity le, net.minecraft.sounds.SoundEvent s, float vol) {
        le.level().playLocalSound(le.getX(), le.getY(), le.getZ(), s, net.minecraft.sounds.SoundSource.NEUTRAL, vol, 0.97f + le.getRandom().nextFloat() * 0.06f, false);
    }

    // os sons do proprio mob somem no cliente tambem (gemido de dano e morte tocam aqui)
    @SubscribeEvent
    public static void onOwnSound(net.neoforged.neoforge.event.PlayLevelSoundEvent.AtPosition e) {
        if (!e.getLevel().isClientSide || e.getSound() == null || e.getSound().value().getLocation().getNamespace().equals(BinosChristmas.MOD_ID) || UNTIL.isEmpty()) return;
        net.minecraft.world.phys.Vec3 at = e.getPosition();
        if (!e.getLevel().getEntitiesOfClass(LivingEntity.class, net.minecraft.world.phys.AABB.ofSize(at, 0.05, 0.05, 0.05), GingerClient::is).isEmpty())
            e.setCanceled(true);
    }

    @SubscribeEvent
    public static void onScreenPre(ScreenEvent.Render.Pre e) { inScreen = true; }

    @SubscribeEvent
    public static void onScreenPost(ScreenEvent.Render.Post e) { inScreen = false; }

    // biscoito nao segura nada: em 1a pessoa as maos somem
    @SubscribeEvent
    public static void onHand(RenderHandEvent e) {
        var p = Minecraft.getInstance().player;
        if (p != null && is(p)) e.setCanceled(true);
    }

    // (07/12) prioridade MAXIMA: o biscoito cancela o desenho do mob ANTES dos outros mods mexerem. Antes era LOW, e o
    // CombatFx (Combat) ja tinha feito pushPose esperando o RenderLivingEvent.Post, que nao vem quando cancela ->
    // "Pose stack not empty" (crash)
    @SubscribeEvent(priority = EventPriority.HIGHEST)
    public static void onRender(RenderLivingEvent.Pre<?, ?> e) {
        LivingEntity le = e.getEntity();
        if (!is(le) || inScreen) return;   // na tela do inventario o jogador aparece normal
        e.setCanceled(true);
        draw(le, e.getPoseStack(), e.getMultiBufferSource(), e.getPackedLight(), e.getPartialTick());
    }

    // o mob biscoito (ovo) usa o mesmo desenho
    public static final class MobRenderer extends net.minecraft.client.renderer.entity.EntityRenderer<com.bino.binoschristmas.cookie.GingerbreadManEntity> {
        public MobRenderer(net.minecraft.client.renderer.entity.EntityRendererProvider.Context ctx) { super(ctx); shadowRadius = 0.35f; }

        @Override
        public void render(com.bino.binoschristmas.cookie.GingerbreadManEntity e, float yaw, float pt, PoseStack ps, net.minecraft.client.renderer.MultiBufferSource buf, int light) {
            draw(e, ps, buf, light, pt);
            super.render(e, yaw, pt, ps, buf, light);
        }

        @Override
        public ResourceLocation getTextureLocation(com.bino.binoschristmas.cookie.GingerbreadManEntity e) { return TEX; }
    }

    static void draw(LivingEntity le, PoseStack ps, net.minecraft.client.renderer.MultiBufferSource buf, int light, float pt) {
        if (model == null) model = new GingerbreadModel(Minecraft.getInstance().getEntityModels().bakeLayer(GingerbreadModel.LAYER));
        ps.pushPose();
        float body = Mth.rotLerp(pt, le.yBodyRotO, le.yBodyRot);
        ps.mulPose(Axis.YP.rotationDegrees(180f - body));
        float s = 0.75f;   // (07/12) sempre do mesmo tamanho, qualquer mob (o modelo tem 1,5 bloco; aqui fica ~1,1)
        ps.scale(s, s, s);
        ps.scale(-1f, -1f, 1f);
        ps.translate(0f, -1.501f, 0f);
        GingerbreadModel.Anim a = ANIMS.computeIfAbsent(le.getId(), k -> new GingerbreadModel.Anim());
        if (!a.idle.isStarted() && !a.run.isStarted() && !a.jump.isStarted() && !a.fall.isStarted()) a.idle.start(le.tickCount);
        float headYaw = Mth.wrapDegrees(Mth.rotLerp(pt, le.yHeadRotO, le.yHeadRot) - body);
        model.pose(a, le.tickCount + pt, headYaw, le.getViewXRot(pt));
        model.renderToBuffer(ps, buf.getBuffer(model.renderType(TEX)), light,
                LivingEntityRenderer.getOverlayCoords(le, 0f), -1);
        ps.popPose();
    }
}
