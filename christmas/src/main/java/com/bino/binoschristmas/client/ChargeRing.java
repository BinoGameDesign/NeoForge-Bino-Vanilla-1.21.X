package com.bino.binoschristmas.client;

import com.bino.binoschristmas.BinosChristmas;
import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.blaze3d.vertex.VertexConsumer;
import net.minecraft.client.Minecraft;
import net.minecraft.client.renderer.LightTexture;
import net.minecraft.client.renderer.MultiBufferSource;
import net.minecraft.client.renderer.RenderType;
import net.minecraft.client.renderer.texture.OverlayTexture;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.util.Mth;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.phys.Vec3;
import net.neoforged.api.distmarker.Dist;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.fml.common.EventBusSubscriber;
import net.neoforged.neoforge.client.event.ClientTickEvent;
import net.neoforged.neoforge.client.event.RenderLevelStageEvent;
import org.joml.Quaternionf;
import org.joml.Vector3f;

import java.util.ArrayList;
import java.util.Iterator;
import java.util.List;
import java.util.Random;

// (07/12) Carregando o especial doce (arte do Bino):
//  - ANEL (particle/candy_charge_ring.png, 120x120 = 9 quadros de 40x40 lidos linha por linha): pulsa em volta da bola
//    e gira devagar no proprio eixo, sempre virado para a camera; cresce com a carga
//  - RISQUINHOS (particle/candy_charge.png, 27x27 = 3x3 pedacos de 9x9; o lado claro e o de fora): vem de fora e sao
//    puxados para o anel, acabando nele (nao chegam no doce). Cada um usa o desenho da direcao de onde vem.
// Numeros para ajustar no topo. Vale para quem carrega (eu e os outros jogadores).
@EventBusSubscriber(modid = BinosChristmas.MOD_ID, value = Dist.CLIENT)
public final class ChargeRing {
    private ChargeRing() {}

    static final ResourceLocation RING = BinosChristmas.id("textures/particle/candy_charge_ring.png");
    static final ResourceLocation STREAK = BinosChristmas.id("textures/particle/candy_charge.png");
    static final float RING_SIZE = 0.7f;          // largura do quadro do anel (blocos), com carga cheia
    static final float RING_FPS = 12f;            // quadros por segundo do pulso
    static final float RING_SPIN = 35f;           // graus por segundo (devagar)
    static final float START_R = 0.85f;           // risquinhos nascem a esta distancia do centro
    static final float END_R = 0.27f;             // e acabam aqui (no anel)
    static final float STREAK_SPEED = 1.6f;       // blocos por segundo
    static final float STREAK_SIZE = 0.16f;       // tamanho do pedaco 9x9
    static final int PER_TICK = 2;                // quantos nascem por tick

    // pedaco da textura por direcao (angulo na tela: 0 = direita, 1 = 45 graus para cima e a direita...)
    // (coluna, linha) de cada direcao, conferido pelo lado claro de cada desenho
    static final int[][] CELL = {{0, 0}, {0, 2}, {0, 1}, {1, 2}, {1, 0}, {2, 1}, {2, 0}, {1, 1}};

    record Streak(int owner, int dir, float jitter, float born) {}
    private static final List<Streak> STREAKS = new ArrayList<>();
    private static final Random R = new Random();
    private static float time;

    @SubscribeEvent
    public static void onTick(ClientTickEvent.Post e) {
        Minecraft mc = Minecraft.getInstance();
        if (mc.level == null || mc.isPaused()) return;
        time += 0.05f;
        for (Player p : mc.level.players()) {
            if (CaneClient.raise(p) <= 0f && !(p == mc.player && CaneClient.aiming())) continue;
            for (int i = 0; i < PER_TICK; i++) STREAKS.add(new Streak(p.getId(), R.nextInt(8), (R.nextFloat() - 0.5f) * 0.25f, time));
        }
        float life = (START_R - END_R) / STREAK_SPEED;
        STREAKS.removeIf(s -> time - s.born > life || !(mc.level.getEntity(s.owner) instanceof Player p) || (CaneClient.raise(p) <= 0f && !(p == mc.player && CaneClient.aiming())));
    }

    @SubscribeEvent
    public static void onRender(RenderLevelStageEvent e) {
        if (e.getStage() != RenderLevelStageEvent.Stage.AFTER_PARTICLES) return;
        Minecraft mc = Minecraft.getInstance();
        if (mc.level == null) return;
        float pt = e.getPartialTick().getGameTimeDeltaPartialTick(false);
        float now = time + pt * 0.05f;
        Vec3 cam = e.getCamera().getPosition();
        Quaternionf rot = e.getCamera().rotation();
        Vector3f right = rot.transform(new Vector3f(1, 0, 0)), up = rot.transform(new Vector3f(0, 1, 0));
        Vector3f normal = e.getCamera().getLookVector().negate(new Vector3f());
        PoseStack ps = e.getPoseStack();
        ps.pushPose();
        ps.translate(-cam.x, -cam.y, -cam.z);
        PoseStack.Pose pose = ps.last();
        MultiBufferSource.BufferSource buf = mc.renderBuffers().bufferSource();
        boolean any = false;
        // anel
        VertexConsumer vc = buf.getBuffer(RenderType.entityTranslucent(RING));
        for (Player p : mc.level.players()) {
            float k = p == mc.player && CaneClient.aiming() ? CaneClient.chargeLevel() : CaneClient.raise(p);
            if (k <= 0f) continue;
            any = true;
            Vec3 c = CaneClient.ballPoint(p, pt);
            int frame = (int) (now * RING_FPS) % 9;
            float u0 = (frame % 3) / 3f, v0 = (frame / 3) / 3f;
            float half = RING_SIZE * (0.45f + 0.55f * k) / 2f;
            float a = now * RING_SPIN * Mth.DEG_TO_RAD;
            Vector3f r2 = new Vector3f(right).mul(Mth.cos(a)).add(new Vector3f(up).mul(Mth.sin(a))).mul(half);
            Vector3f u2 = new Vector3f(up).mul(Mth.cos(a)).sub(new Vector3f(right).mul(Mth.sin(a))).mul(half);
            quad(vc, pose, c, r2, u2, u0, v0, u0 + 1 / 3f, v0 + 1 / 3f, (int) (255 * Math.min(1f, 0.4f + k)), normal);
        }
        buf.endBatch(RenderType.entityTranslucent(RING));
        // risquinhos puxados para o anel (direcoes da tela: nao giram com o anel)
        if (any && !STREAKS.isEmpty()) {
            vc = buf.getBuffer(RenderType.entityTranslucent(STREAK));
            float half = STREAK_SIZE / 2f;
            Vector3f r2 = new Vector3f(right).mul(half), u2 = new Vector3f(up).mul(half);
            for (Streak s : STREAKS) {
                if (!(mc.level.getEntity(s.owner) instanceof Player p)) continue;
                float age = now - s.born;
                float dist = START_R - age * STREAK_SPEED;
                if (dist < END_R) continue;
                float ang = s.dir * Mth.PI / 4f + s.jitter;
                Vec3 c = CaneClient.ballPoint(p, pt);
                Vec3 at = c.add(right.x() * Mth.cos(ang) * dist + up.x() * Mth.sin(ang) * dist,
                        right.y() * Mth.cos(ang) * dist + up.y() * Mth.sin(ang) * dist,
                        right.z() * Mth.cos(ang) * dist + up.z() * Mth.sin(ang) * dist);
                int[] cell = CELL[s.dir];
                float u0 = cell[0] / 3f, v0 = cell[1] / 3f;
                float fade = Math.min(1f, (dist - END_R) / 0.12f) * Math.min(1f, age / 0.08f);   // aparece e some suave
                quad(vc, pose, at, r2, u2, u0, v0, u0 + 1 / 3f, v0 + 1 / 3f, (int) (255 * fade), normal);
            }
            buf.endBatch(RenderType.entityTranslucent(STREAK));
        }
        ps.popPose();
    }

    private static void quad(VertexConsumer vc, PoseStack.Pose pose, Vec3 c, Vector3f r, Vector3f u, float u0, float v0, float u1, float v1, int a, Vector3f n) {
        v(vc, pose, c, -r.x - u.x, -r.y - u.y, -r.z - u.z, u0, v1, a, n);
        v(vc, pose, c, r.x - u.x, r.y - u.y, r.z - u.z, u1, v1, a, n);
        v(vc, pose, c, r.x + u.x, r.y + u.y, r.z + u.z, u1, v0, a, n);
        v(vc, pose, c, -r.x + u.x, -r.y + u.y, -r.z + u.z, u0, v0, a, n);
    }

    private static void v(VertexConsumer vc, PoseStack.Pose pose, Vec3 c, float x, float y, float z, float u, float v, int a, Vector3f n) {
        vc.addVertex(pose, (float) c.x + x, (float) c.y + y, (float) c.z + z).setColor(255, 255, 255, a).setUv(u, v)
                .setOverlay(OverlayTexture.NO_OVERLAY).setLight(LightTexture.FULL_BRIGHT).setNormal(pose, n.x(), n.y(), n.z());
    }
}
