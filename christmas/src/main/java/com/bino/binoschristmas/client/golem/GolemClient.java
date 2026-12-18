package com.bino.binoschristmas.client.golem;

import com.bino.binoschristmas.BinosChristmas;
import com.bino.binoschristmas.golem.GolemDuck;
import com.bino.binoschristmas.golem.GolemEvents;
import com.mojang.blaze3d.vertex.PoseStack;
import net.minecraft.client.animation.AnimationDefinition;
import net.minecraft.client.animation.KeyframeAnimations;
import org.joml.Vector3f;
import it.unimi.dsi.fastutil.ints.Int2ObjectOpenHashMap;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.Font;
import net.minecraft.core.particles.ParticleTypes;
import net.minecraft.util.Mth;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.animal.SnowGolem;
import net.neoforged.api.distmarker.Dist;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.fml.common.EventBusSubscriber;
import net.neoforged.neoforge.client.event.ClientPlayerNetworkEvent;
import net.neoforged.neoforge.client.event.RenderLivingEvent;
import net.neoforged.neoforge.event.tick.EntityTickEvent;

// Animacoes do Golem de Neve: as do Blockbench (SnowGolemAnimations). Por baixo toca idle ou sleep (misturados em 1 s ao
// dormir/acordar); por cima, a reacao curta que o servidor manda (o numero 90..99), entrando e saindo em 3 ticks.
@EventBusSubscriber(modid = BinosChristmas.MOD_ID, value = Dist.CLIENT)
public final class GolemClient {
    private GolemClient() {}

    static final byte FALL_ASLEEP = -1;   // tocada aqui mesmo quando ele comeca a dormir
    private static final int FADE = 3;    // ticks para entrar/sair uma reacao

    private record Anim(byte id, float start) {}
    private static final Int2ObjectOpenHashMap<Anim> ANIMS = new Int2ObjectOpenHashMap<>();
    private static final Int2ObjectOpenHashMap<float[]> SLEEP = new Int2ObjectOpenHashMap<>();   // {0..1 suavizado, ultima idade, dormindo antes}
    private static final Vector3f CACHE = new Vector3f();

    public static void anim(SnowGolem g, byte id) { ANIMS.put(g.getId(), new Anim(id, g.tickCount)); }

    private static AnimationDefinition def(byte id) {
        return switch (id) {
            case GolemEvents.ANIM_HAPPY -> SnowGolemAnimations.HAPPY; case GolemEvents.ANIM_HURT -> SnowGolemAnimations.HURT;
            case GolemEvents.ANIM_GREET -> SnowGolemAnimations.GREET; case GolemEvents.ANIM_CURIOUS -> SnowGolemAnimations.CURIOUS;
            case GolemEvents.ANIM_THROW -> SnowGolemAnimations.THROW; case GolemEvents.ANIM_LAUGH -> SnowGolemAnimations.LAUGH;
            case GolemEvents.ANIM_WAKE -> SnowGolemAnimations.WAKE; case GolemEvents.ANIM_HOP -> SnowGolemAnimations.HOP;
            case GolemEvents.ANIM_BUILD -> SnowGolemAnimations.BUILD; case GolemEvents.ANIM_SHIVER -> SnowGolemAnimations.SHIVER;
            case FALL_ASLEEP -> SnowGolemAnimations.FALL_ASLEEP;
            default -> null;
        };
    }

    private static float sleep(Entity g, float age) {
        float[] s = SLEEP.computeIfAbsent(g.getId(), k -> new float[]{0f, age, 0f});
        boolean sleeping = GolemDuck.has(g, GolemDuck.SLEEPING);
        if (sleeping && s[2] == 0f && !ANIMS.containsKey(g.getId())) ANIMS.put(g.getId(), new Anim(FALL_ASLEEP, age));
        s[2] = sleeping ? 1f : 0f;
        float dt = Mth.clamp(age - s[1], 0f, 5f);
        s[1] = age;
        s[0] = Mth.clamp(s[0] + (sleeping ? dt : -dt) / 20f, 0f, 1f);   // 1 s para dormir/acordar
        return s[0];
    }

    private static void play(SnowGolemModel m, AnimationDefinition d, float ticks, float weight) {
        if (weight > 0.001f) KeyframeAnimations.animate(m, d, (long) (ticks * 50f), weight, CACHE);
    }

    /** toca as animacoes no modelo; devolve quanto ele esta acordado (0..1), para o olhar */
    static float animate(SnowGolemModel m, Entity g, float age) {
        float sl = sleep(g, age);
        float e = sl * sl * (3 - 2 * sl);
        Anim a = ANIMS.get(g.getId());
        AnimationDefinition r = a == null ? null : def(a.id);
        float t = a == null ? 0 : age - a.start, w = 0;
        if (r != null) {
            float len = r.lengthInSeconds() * 20f;
            if (t > len) { ANIMS.remove(g.getId()); r = null; }
            else w = (a.id == GolemEvents.ANIM_WAKE ? 1f : Mth.clamp(t / FADE, 0f, 1f)) * Mth.clamp((len - t) / FADE, 0f, 1f);   // o wake ja comeca na pose do sono
        }
        play(m, SnowGolemAnimations.IDLE, age, (1 - e) * (1 - w));
        play(m, SnowGolemAnimations.SLEEP, age, e * (1 - w));
        if (r != null) play(m, r, t, w);
        return 1 - e;
    }

    @SubscribeEvent
    public static void post(RenderLivingEvent.Post<?, ?> e) {
        if (!(e.getEntity() instanceof SnowGolem g)) return;
        if (!GolemDuck.has(g, GolemDuck.SLEEPING)) return;
        // "z" subindo da cabeca
        float age = g.tickCount + e.getPartialTick();
        Minecraft mc = Minecraft.getInstance();
        Font font = mc.font;
        PoseStack ps = e.getPoseStack();
        for (int i = 0; i < 2; i++) {
            float k = ((age + i * 30) % 60) / 60f;
            ps.pushPose();
            ps.translate(0.15 + k * 0.3, g.getBbHeight() + 0.1 + k * 0.6, 0);
            ps.mulPose(mc.getEntityRenderDispatcher().cameraOrientation());
            float s = 0.018f + 0.01f * k;
            ps.scale(s, -s, s);
            int a = (int) (255 * Mth.sin((float) Math.PI * k));
            if (a > 8) {
                String z = i == 0 ? "z" : "Z";
                font.drawInBatch(z, -font.width(z) / 2f, 0, (a << 24) | 0xFFFFFF, false, ps.last().pose(), e.getMultiBufferSource(),
                        Font.DisplayMode.NORMAL, 0, e.getPackedLight());
            }
            ps.popPose();
        }
    }

    // respiracao gelada enquanto dorme
    @SubscribeEvent
    public static void tick(EntityTickEvent.Post e) {
        if (!(e.getEntity() instanceof SnowGolem g) || !g.level().isClientSide) return;
        if (GolemDuck.has(g, GolemDuck.SLEEPING) && g.tickCount % 40 == 0) {
            var look = g.getLookAngle();
            g.level().addParticle(ParticleTypes.SNOWFLAKE, g.getX() + look.x * 0.3, g.getEyeY() - 0.1, g.getZ() + look.z * 0.3, look.x * 0.02, 0.01, look.z * 0.02);
        }
        if (!g.isAlive()) { ANIMS.remove(g.getId()); SLEEP.remove(g.getId()); }
    }

    @SubscribeEvent
    public static void logout(ClientPlayerNetworkEvent.LoggingOut e) { ANIMS.clear(); SLEEP.clear(); }

}
