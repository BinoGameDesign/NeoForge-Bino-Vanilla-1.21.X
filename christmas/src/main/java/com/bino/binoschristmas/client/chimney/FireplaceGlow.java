package com.bino.binoschristmas.client.chimney;

import com.bino.binoschristmas.BinosChristmas;
import com.bino.binoschristmas.chimney.FireplaceBlock;
import com.bino.binoschristmas.chimney.FireplaceBlockEntity;
import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.blaze3d.vertex.VertexConsumer;
import net.minecraft.client.Minecraft;
import net.minecraft.client.renderer.MultiBufferSource;
import net.minecraft.client.renderer.RenderType;
import net.minecraft.client.renderer.texture.OverlayTexture;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.util.Mth;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.level.LightLayer;
import net.minecraft.world.level.block.entity.BlockEntity;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.chunk.LevelChunk;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.Vec3;
import net.neoforged.api.distmarker.Dist;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.fml.common.EventBusSubscriber;
import net.neoforged.neoforge.client.event.ClientPlayerNetworkEvent;
import net.neoforged.neoforge.client.event.ClientTickEvent;
import net.neoforged.neoforge.client.event.RenderLevelStageEvent;

import java.util.ArrayList;
import java.util.List;

// Luz da lareira acesa (15/12, pedido do Bino): parece fogo de verdade, com ou sem shader.
//  - Brilho laranja somado (aditivo) no chao em frente a lareira e nas paredes da frente e dos lados, mais forte perto,
//    sumindo nas bordas, tremendo no ritmo do fogo. De dia ao ar livre quase nao aparece; a noite/dentro de casa, sim.
//  - Sombras longas: criaturas e jogadores a ate 7 blocos da boca deixam uma sombra esticada no chao, para o lado
//    contrario ao fogo; quanto mais perto do fogo, mais comprida. O tamanho e o angulo balancam com as chamas.
//  - Leve: as lareiras acesas sao procuradas 1x por segundo em 5x5 chunks; as paredes sao achadas na mesma hora.
//    Por quadro sao so alguns desenhos planos por lareira na tela. Sombra de blocos/moveis nao (precisaria de raios).
@EventBusSubscriber(modid = BinosChristmas.MOD_ID, value = Dist.CLIENT)
public final class FireplaceGlow {
    private FireplaceGlow() {}

    static final int R = 255, G = 136, B = 56;         // cor do fogo
    static final float FLOOR_RADIUS = 4.2f, WALL_RADIUS = 2.6f, SHADOW_RANGE = 7f;
    static final ResourceLocation WHITE = BinosChristmas.id("textures/misc/white.png");

    record Wall(Vec3 at, Direction face, float dist) {}
    record Fire(BlockPos pos, Direction facing, Vec3 mouth, List<Wall> walls, int seed) {}
    private static List<Fire> fires = new ArrayList<>();

    @SubscribeEvent
    public static void tick(ClientTickEvent.Post e) {
        Minecraft mc = Minecraft.getInstance();
        if (mc.level == null || mc.player == null || mc.level.getGameTime() % 20 != 0) return;
        List<Fire> out = new ArrayList<>();
        int cx = mc.player.chunkPosition().x, cz = mc.player.chunkPosition().z;
        for (int x = cx - 2; x <= cx + 2; x++) for (int z = cz - 2; z <= cz + 2; z++) {
            LevelChunk ch = mc.level.getChunkSource().getChunk(x, z, false);
            if (ch == null) continue;
            for (BlockEntity be : ch.getBlockEntities().values()) {
                if (!(be instanceof FireplaceBlockEntity)) continue;
                BlockState s = be.getBlockState();
                if (!s.hasProperty(FireplaceBlock.LIT) || !s.getValue(FireplaceBlock.LIT)) continue;
                BlockPos p = be.getBlockPos();
                Direction f = s.getValue(FireplaceBlock.FACING);
                Vec3 mouth = Vec3.atBottomCenterOf(p).add(f.getStepX() * 0.55, 0.35, f.getStepZ() * 0.55);
                out.add(new Fire(p.immutable(), f, mouth, walls(mc, p, f, mouth), (int) p.asLong()));
                if (out.size() >= 16) break;
            }
        }
        fires = out;
    }

    // paredes na frente e dos lados (ate 6 blocos), onde o brilho bate
    private static List<Wall> walls(Minecraft mc, BlockPos p, Direction f, Vec3 mouth) {
        List<Wall> out = new ArrayList<>();
        Vec3 from = mouth.add(0, 0.6, 0);
        for (Direction d : new Direction[]{f, f.getClockWise(), f.getCounterClockWise()}) {
            Vec3 start = d == f ? from : from.add(f.getStepX() * 1.2, 0, f.getStepZ() * 1.2);
            BlockPos.MutableBlockPos m = new BlockPos.MutableBlockPos();
            for (int i = 1; i <= 6; i++) {
                Vec3 at = start.add(d.getStepX() * i, 0, d.getStepZ() * i);
                m.set(at.x, at.y, at.z);
                if (mc.level.getBlockState(m).isSolidRender(mc.level, m)) {
                    // face da parede virada para a lareira (um tiquinho para fora, para nao piscar)
                    double fx = d.getStepX() > 0 ? m.getX() - 0.01 : d.getStepX() < 0 ? m.getX() + 1.01 : at.x;
                    double fz = d.getStepZ() > 0 ? m.getZ() - 0.01 : d.getStepZ() < 0 ? m.getZ() + 1.01 : at.z;
                    Vec3 face = new Vec3(fx, at.y, fz);
                    out.add(new Wall(face, d.getOpposite(), (float) face.distanceTo(from)));
                    break;
                }
            }
        }
        return out;
    }

    // tremor do fogo (0,55..1,05): somas de senos em ritmos diferentes + um "estalo" de vez em quando
    static float flicker(float t, int seed) {
        float s = (seed & 255) * 0.1f;
        float f = 0.8f + 0.11f * Mth.sin(t * 0.83f + s) + 0.07f * Mth.sin(t * 2.17f + s * 1.7f) + 0.05f * Mth.sin(t * 5.3f + s * 0.3f);
        if (Mth.sin(t * 0.37f + s) > 0.96f) f += 0.08f;
        return Mth.clamp(f, 0.55f, 1.05f);
    }

    @SubscribeEvent
    public static void render(RenderLevelStageEvent e) {
        if (e.getStage() != RenderLevelStageEvent.Stage.AFTER_TRANSLUCENT_BLOCKS || fires.isEmpty()) return;
        Minecraft mc = Minecraft.getInstance();
        if (mc.level == null) return;
        float pt = e.getPartialTick().getGameTimeDeltaPartialTick(false);
        float t = mc.level.getGameTime() + pt;
        Vec3 cam = e.getCamera().getPosition();
        PoseStack ps = e.getPoseStack();
        ps.pushPose();
        ps.translate(-cam.x, -cam.y, -cam.z);
        PoseStack.Pose pose = ps.last();
        MultiBufferSource.BufferSource buf = mc.renderBuffers().bufferSource();
        // de dia, ao ar livre, quase some (a luz do sol ganha)
        float day = Mth.clamp((mc.level.getSkyDarken(pt) - 0.2f) / 0.8f, 0f, 1f);
        // sombras primeiro (escurecem), brilho depois (soma luz)
        RenderType shadowType = RenderType.entityTranslucent(WHITE);
        VertexConsumer sv = buf.getBuffer(shadowType);
        for (Fire f : fires) {
            if (f.mouth.distanceToSqr(cam) > 48 * 48) continue;
            float fl = flicker(t, f.seed);
            float dim = dim(mc, f.pos, day);
            for (LivingEntity le : mc.level.getEntitiesOfClass(LivingEntity.class, new AABB(f.mouth, f.mouth).inflate(SHADOW_RANGE, 3, SHADOW_RANGE),
                    x -> x.isAlive() && !x.isInvisible() && x.onGround())) {
                shadow(sv, pose, f, le, le.getPosition(pt), fl, t, dim);
            }
        }
        buf.endBatch(shadowType);
        RenderType glowType = RenderType.lightning();   // aditivo, so cor
        VertexConsumer gv = buf.getBuffer(glowType);
        for (Fire f : fires) {
            if (f.mouth.distanceToSqr(cam) > 48 * 48) continue;
            float fl = flicker(t, f.seed);
            float dim = dim(mc, f.pos, day);
            float a = 0.42f * fl * dim;
            if (a < 0.02f) continue;
            // chao: centro um pouco a frente da boca
            Vec3 c = new Vec3(f.mouth.x + f.facing.getStepX() * 1.4, f.pos.getY() + 0.02, f.mouth.z + f.facing.getStepZ() * 1.4);
            disc(gv, pose, c, new Vec3(1, 0, 0), new Vec3(0, 0, 1), FLOOR_RADIUS * (0.92f + 0.08f * fl), a);
            for (Wall w : f.walls) {
                float wa = a * Mth.clamp(1.2f - w.dist / 6f, 0f, 1f);
                if (wa < 0.02f) continue;
                Vec3 right = new Vec3(-w.face.getStepZ(), 0, w.face.getStepX());
                disc(gv, pose, w.at, right, new Vec3(0, 1, 0), WALL_RADIUS * (0.9f + 0.1f * fl), wa);
            }
        }
        buf.endBatch(glowType);
        ps.popPose();
    }

    // menos forte com luz do dia entrando (luz do ceu no lugar x dia)
    private static float dim(Minecraft mc, BlockPos p, float day) {
        int sky = mc.level.getBrightness(LightLayer.SKY, p.above());
        return 1f - 0.85f * (sky / 15f) * day;
    }

    // disco de luz: claro no meio, sumindo na borda (aneis de quadradinhos, cor por vertice)
    private static void disc(VertexConsumer vc, PoseStack.Pose pose, Vec3 c, Vec3 u, Vec3 v, float r, float a) {
        int seg = 20, rings = 4;
        for (int ring = 0; ring < rings; ring++) {
            float r0 = r * ring / rings, r1 = r * (ring + 1) / rings;
            float a0 = a * falloff(ring / (float) rings), a1 = a * falloff((ring + 1) / (float) rings);
            for (int i = 0; i < seg; i++) {
                double t0 = Math.PI * 2 * i / seg, t1 = Math.PI * 2 * (i + 1) / seg;
                Vec3 d0 = u.scale(Math.cos(t0)).add(v.scale(Math.sin(t0))), d1 = u.scale(Math.cos(t1)).add(v.scale(Math.sin(t1)));
                put(vc, pose, c.add(d0.scale(r0)), a0);
                put(vc, pose, c.add(d0.scale(r1)), a1);
                put(vc, pose, c.add(d1.scale(r1)), a1);
                put(vc, pose, c.add(d1.scale(r0)), a0);
            }
        }
    }

    private static float falloff(float x) { float k = 1f - x; return k * k; }

    private static void put(VertexConsumer vc, PoseStack.Pose pose, Vec3 p, float a) {
        int al = (int) (Mth.clamp(a, 0f, 1f) * 255);
        vc.addVertex(pose, (float) p.x, (float) p.y, (float) p.z).setColor(R * al / 255, G * al / 255, B * al / 255, al);
    }

    // sombra esticada no chao, do pe da criatura para longe do fogo
    private static void shadow(VertexConsumer vc, PoseStack.Pose pose, Fire f, LivingEntity le, Vec3 at, float fl, float t, float dim) {
        Vec3 away = new Vec3(at.x - f.mouth.x, 0, at.z - f.mouth.z);
        double dist = away.length();
        if (dist < 0.4 || dist > SHADOW_RANGE) return;
        // so na frente da lareira (atras dela nao tem luz)
        if (away.x * f.facing.getStepX() + away.z * f.facing.getStepZ() < -0.2) return;
        away = away.scale(1 / dist);
        // balanca um pouquinho com as chamas
        float wob = 0.06f * Mth.sin(t * 0.9f + f.seed) + 0.04f * Mth.sin(t * 2.3f);
        double cs = Math.cos(wob), sn = Math.sin(wob);
        away = new Vec3(away.x * cs - away.z * sn, 0, away.x * sn + away.z * cs);
        float h = le.getBbHeight();
        float len = (float) Mth.clamp(h * (0.9 + 2.6 / dist) * fl, 0.6, 7.0);
        float w = le.getBbWidth() * 0.55f;
        float a = 0.42f * (1f - (float) dist / SHADOW_RANGE) * dim * Mth.clamp(fl, 0.7f, 1f);
        if (a < 0.02f) return;
        Vec3 side = new Vec3(-away.z, 0, away.x);
        Vec3 base = new Vec3(at.x, at.y + 0.015, at.z);
        Vec3 tip = base.add(away.scale(len));
        int a0 = (int) (a * 255), a1 = 0;
        // de perto (pe) bem marcada, na ponta some e alarga
        v(vc, pose, base.add(side.scale(w)), a0);
        v(vc, pose, base.subtract(side.scale(w)), a0);
        v(vc, pose, tip.subtract(side.scale(w * 1.6)), a1);
        v(vc, pose, tip.add(side.scale(w * 1.6)), a1);
    }

    private static void v(VertexConsumer vc, PoseStack.Pose pose, Vec3 p, int a) {
        vc.addVertex(pose, (float) p.x, (float) p.y, (float) p.z).setColor(12, 6, 4, a).setUv(0.5f, 0.5f)
                .setOverlay(OverlayTexture.NO_OVERLAY).setLight(0xF000F0).setNormal(pose, 0, 1, 0);
    }

    @SubscribeEvent
    public static void logout(ClientPlayerNetworkEvent.LoggingOut e) { fires = new ArrayList<>(); }
}
