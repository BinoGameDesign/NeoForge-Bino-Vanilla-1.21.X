package com.bino.binoschristmas.client.golem;

import com.bino.binoschristmas.BinosChristmas;
import com.bino.binoschristmas.golem.GolemDuck;
import com.bino.binoschristmas.golem.GolemEvents;
import com.mojang.blaze3d.vertex.PoseStack;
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

// Animacoes do Golem de Neve: reacoes curtas (o servidor manda o numero), dormir sentado e o "z" flutuando.
// Tudo por cima do modelo do jogo: so gira/move as partes que ja existem (cabeca, corpo, bracos).
@EventBusSubscriber(modid = BinosChristmas.MOD_ID, value = Dist.CLIENT)
public final class GolemClient {
    private GolemClient() {}

    private record Anim(byte id, int start) {}
    private static final Int2ObjectOpenHashMap<Anim> ANIMS = new Int2ObjectOpenHashMap<>();
    private static final Int2ObjectOpenHashMap<float[]> SLEEP = new Int2ObjectOpenHashMap<>();   // 0..1 suavizado

    public static void anim(SnowGolem g, byte id) { ANIMS.put(g.getId(), new Anim(id, g.tickCount)); }

    private static int dur(byte id) {
        return switch (id) {
            case GolemEvents.ANIM_HAPPY -> 24; case GolemEvents.ANIM_HURT -> 12; case GolemEvents.ANIM_GREET -> 30;
            case GolemEvents.ANIM_CURIOUS -> 40; case GolemEvents.ANIM_THROW -> 10; case GolemEvents.ANIM_LAUGH -> 24;
            case GolemEvents.ANIM_WAKE -> 30; case GolemEvents.ANIM_HOP -> 14; case GolemEvents.ANIM_BUILD -> 10;
            case GolemEvents.ANIM_SHIVER -> 20; default -> 20;
        };
    }

    /** tempo (ticks) da animacao atual, ou -1 */
    private static float time(Entity g, float age, byte[] out) {
        Anim a = ANIMS.get(g.getId());
        if (a == null) return -1;
        float t = age - a.start;
        if (t < 0 || t > dur(a.id)) { if (t > dur(a.id)) ANIMS.remove(g.getId()); return -1; }
        out[0] = a.id;
        return t;
    }

    private static float sleep(Entity g, float age) {
        float[] s = SLEEP.computeIfAbsent(g.getId(), k -> new float[]{0f, age});
        float target = GolemDuck.has(g, GolemDuck.SLEEPING) ? 1f : 0f;
        float dt = Mth.clamp(age - s[1], 0f, 5f);
        s[1] = age;
        s[0] = Mth.clamp(s[0] + Math.signum(target - s[0]) * dt / 20f, 0f, 1f);   // 1 s para sentar/levantar
        return s[0];
    }

    // chamado no fim do setupAnim do modelo do golem (SnowGolemModel). Os bracos sao espelhados: o que soma num, subtrai no outro.
    // Modelo girado 180 graus: cabeca "para baixo" = xRot negativo.
    public static void pose(Entity g, float age, SnowGolemModel m) {
        float sl = sleep(g, age);
        if (sl > 0) {
            float e = sl * sl * (3 - 2 * sl);
            m.head.xRot = Mth.lerp(e, m.head.xRot, -0.5f);     // cabeca caida
            m.head.yRot *= 1 - e;
            m.head.y += 1.2f * e;
            m.head.zRot += 0.12f * e * Mth.sin(age * 0.05f);  // respira
            m.hat.xRot -= 0.25f * e;                          // chapeu escorrega para a frente
            m.hat.z += 0.6f * e;
            m.upperBody.y += 0.8f * e;
            m.rightArm.y += 0.8f * e; m.leftArm.y += 0.8f * e;
            m.rightArm.zRot += 0.35f * e; m.leftArm.zRot -= 0.35f * e;   // bracos relaxados
            curl(m, 0.5f * e);                                // dedos fechados
        }
        byte[] id = new byte[1];
        float t = time(g, age, id);
        if (t < 0) return;
        float d = dur(id[0]), env = Mth.sin((float) Math.PI * t / d), fade = 1 - t / d;
        switch (id[0]) {
            case GolemEvents.ANIM_HAPPY -> {   // bracos balancando, dedos mexendo, chapeu pulando
                float w = Mth.sin(t * 0.9f) * 0.35f;
                m.rightArm.zRot -= (0.5f + w) * env; m.leftArm.zRot += (0.5f - w) * env;
                wiggle(m, t, 0.4f * env, true, true);
                m.head.y -= Math.abs(Mth.sin(t * 0.5f)) * 1.2f * env;
                m.hat.y -= Math.abs(Mth.sin(t * 0.5f + 0.6f)) * 1.5f * env;
            }
            case GolemEvents.ANIM_HURT -> {   // balanca a cabeca, chapeu da um pulo torto
                m.head.zRot += Mth.sin(t * 1.7f) * 0.35f * fade;
                m.upperBody.zRot += Mth.sin(t * 1.7f + 1) * 0.08f * fade;
                m.hat.y -= 1.8f * env;
                m.hat.zRot += 0.3f * env;
                curl(m, 0.6f * env);
            }
            case GolemEvents.ANIM_GREET -> {   // tchauzinho com a mao direita, dedos abanando
                m.rightArm.zRot -= (0.6f + Mth.sin(t * 0.7f) * 0.35f) * env;
                m.rightHand.zRot += Mth.sin(t * 0.7f) * 0.4f * env;
                wiggle(m, t, 0.5f * env, true, false);
                m.head.zRot += 0.18f * env;
                m.hat.zRot += 0.1f * env;
            }
            case GolemEvents.ANIM_CURIOUS -> {   // cabeca de lado, nariz de cenoura fungando
                m.head.zRot += 0.38f * env;
                m.nose.yRot += Mth.sin(t * 1.1f) * 0.12f * env;
                m.hat.zRot -= 0.12f * env;
            }
            case GolemEvents.ANIM_THROW -> {
                m.rightArm.xRot += 1.0f * env; m.leftArm.xRot += 1.0f * env;
                curl(m, -0.4f * env);   // dedos abrem ao soltar a bola
            }
            case GolemEvents.ANIM_LAUGH -> {
                m.upperBody.zRot += Mth.sin(t * 1.3f) * 0.12f * fade;
                m.head.zRot += Mth.sin(t * 1.3f + 1.2f) * 0.22f * fade;
                m.head.xRot += 0.25f * env;
                m.hat.zRot += Mth.sin(t * 1.3f + 2f) * 0.25f * fade;
                m.hat.y -= Math.abs(Mth.sin(t * 1.3f)) * 0.8f * fade;
            }
            case GolemEvents.ANIM_WAKE -> {   // espreguica, chapeu volta para o lugar
                m.rightArm.zRot -= 0.45f * env; m.leftArm.zRot += 0.45f * env;
                curl(m, -0.5f * env);
                m.head.xRot += 0.35f * env;
                m.hat.y -= 0.8f * env;
            }
            case GolemEvents.ANIM_HOP -> {
                m.rightArm.zRot -= 0.25f * env; m.leftArm.zRot += 0.25f * env;
                m.hat.y -= 1.2f * Mth.sin((float) Math.PI * Math.min(1f, t / d * 1.3f));   // o chapeu sobe um pouquinho depois
            }
            case GolemEvents.ANIM_BUILD -> {
                m.rightArm.xRot += 0.7f * env; m.leftArm.xRot += 0.7f * env;
                curl(m, 0.5f * env);
                m.head.xRot -= 0.4f * env;
            }
            case GolemEvents.ANIM_SHIVER -> {   // derretendo: treme
                m.upperBody.x += Mth.sin(t * 3.1f) * 0.35f;
                m.head.x += Mth.sin(t * 3.1f + 0.7f) * 0.45f;
                m.hat.zRot += Mth.sin(t * 3.1f + 1.4f) * 0.08f;
                curl(m, 0.3f);
            }
            default -> {}
        }
    }

    // dedos: fecha (+) ou abre (-)
    private static void curl(SnowGolemModel m, float a) {
        m.rightFingerTop.zRot += a; m.rightFingerBottom.zRot -= a;
        m.leftFingerTop.zRot -= a;  m.leftFingerBottom.zRot += a;
    }

    private static void wiggle(SnowGolemModel m, float t, float a, boolean right, boolean left) {
        float w1 = Mth.sin(t * 1.4f) * a, w2 = Mth.sin(t * 1.4f + 1.5f) * a;
        if (right) { m.rightFingerTop.zRot += w1; m.rightFingerBottom.zRot += w2; }
        if (left) { m.leftFingerTop.zRot -= w1; m.leftFingerBottom.zRot -= w2; }
    }

    // ------------------------------------------------------------------ corpo inteiro: pulinho e "sentar" para dormir

    private static final java.util.Set<Integer> PUSHED = new java.util.HashSet<>();

    @SubscribeEvent
    public static void pre(RenderLivingEvent.Pre<?, ?> e) {
        if (!(e.getEntity() instanceof SnowGolem g)) return;
        float age = g.tickCount + e.getPartialTick();
        float sl = SLEEP.containsKey(g.getId()) ? SLEEP.get(g.getId())[0] : 0f;
        float hop = 0;
        byte[] id = new byte[1];
        float t = time(g, age, id);
        if (t >= 0) {
            float d = dur(id[0]);
            if (id[0] == GolemEvents.ANIM_HOP) hop = Mth.sin((float) Math.PI * t / d) * 0.35f;
            else if (id[0] == GolemEvents.ANIM_HAPPY) hop = Math.abs(Mth.sin((float) Math.PI * 2 * t / d)) * 0.18f;
        }
        if (sl <= 0 && hop <= 0) return;
        PoseStack ps = e.getPoseStack();
        ps.pushPose();
        PUSHED.add(g.getId());
        float e2 = sl * sl * (3 - 2 * sl);
        ps.translate(0, hop - 0.12f * e2, 0);
        ps.scale(1f + 0.04f * e2, 1f - 0.1f * e2, 1f + 0.04f * e2);   // afunda um pouco, como sentado
    }

    @SubscribeEvent
    public static void post(RenderLivingEvent.Post<?, ?> e) {
        if (!(e.getEntity() instanceof SnowGolem g)) return;
        if (PUSHED.remove(g.getId())) e.getPoseStack().popPose();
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
    public static void logout(ClientPlayerNetworkEvent.LoggingOut e) { ANIMS.clear(); SLEEP.clear(); PUSHED.clear(); }

}
