package com.bino.binoschristmas.winter.client;

import com.bino.binoschristmas.winter.Winter;
import com.bino.binoschristmas.winter.WinterGate;
import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.blaze3d.vertex.VertexConsumer;
import net.minecraft.client.Minecraft;
import net.minecraft.client.renderer.LevelRenderer;
import net.minecraft.client.renderer.MultiBufferSource;
import net.minecraft.client.renderer.RenderType;
import net.minecraft.client.renderer.texture.OverlayTexture;
import net.minecraft.core.BlockPos;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.tags.BlockTags;
import net.minecraft.util.Mth;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.entity.monster.Monster;
import net.minecraft.world.entity.npc.AbstractVillager;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.phys.Vec3;
import net.minecraft.world.phys.shapes.VoxelShape;
import net.neoforged.api.distmarker.Dist;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.fml.common.EventBusSubscriber;
import net.neoforged.neoforge.client.event.ClientPlayerNetworkEvent;
import net.neoforged.neoforge.client.event.ClientTickEvent;
import net.neoforged.neoforge.client.event.RenderLevelStageEvent;

import java.util.ArrayDeque;
import java.util.HashMap;
import java.util.Iterator;
import java.util.Map;

// Pegadas na neve: quem anda em cima de neve deixa marcas no formato do pe dele (14/12): bota (gente e monstros de
// duas pernas), casco fendido (vaca, ovelha, porco, cabra, rena...), casco redondo (cavalo, burro, lhama), pata
// (gato, raposa, coelho), pata grande (lobo, urso), passaro (galinha), pe de pato do sapo (os dois juntos),
// pezinhos (aranha, creeper), mancha (slime, golem). Gente: sola quadrada de 4x4 px, como a perna do Minecraft.
// Bichos de 4 patas deixam par de tras tambem. O treno deixa o rastro continuo dos dois patins.
// Alternando pe esquerdo e direito. Somem em ~40 s (mais rapido com neve caindo). So no cliente.
@EventBusSubscriber(modid = WinterGate.MODID, value = Dist.CLIENT)
public final class Footprints {
    private Footprints() {}

    enum Kind {
        BOOT(0.125f, 1f, 0.125f, false), CLOVEN(0.16f, 0.6f, 0.18f, true), ROUND_HOOF(0.2f, 0.85f, 0.22f, true),
        PAW(0.14f, 0.9f, 0.12f, true), BIG_PAW(0.24f, 0.9f, 0.22f, true), BIRD(0.16f, 0.9f, 0.08f, false),
        DOTS(0.18f, 1f, 0.3f, false), BLOB(0.3f, 1f, 0f, false), FROG(0.13f, 1f, 0.12f, false), RUNNER(0.12f, 1f, 0f, false);
        final float size, aspect, side; final boolean fourLegs; final ResourceLocation tex;
        Kind(float size, float aspect, float side, boolean fourLegs) {
            this.size = size; this.aspect = aspect; this.side = side; this.fourLegs = fourLegs;
            String n = name().toLowerCase(java.util.Locale.ROOT);
            this.tex = Winter.id("textures/winter/footprint_" + (n.equals("cloven") ? "hoof" : n) + ".png");
        }
    }
    static final int MAX = 900;

    // len > 0: faixa comprida (rastro do treno) com esse comprimento em blocos
    record Print(Vec3 pos, float yaw, Kind kind, float size, float len, long born) {}
    private static final ArrayDeque<Print> PRINTS = new ArrayDeque<>();
    record Walk(Vec3 last, boolean left) {}
    private static final Map<Integer, Walk> WALK = new HashMap<>();

    @SubscribeEvent
    public static void onTick(ClientTickEvent.Post e) {
        Minecraft mc = Minecraft.getInstance();
        if (!WinterGate.active() || mc.level == null || mc.player == null || mc.isPaused()) return;
        Level level = mc.level;
        long now = level.getGameTime();
        // (15/12) pegada cuja neve sumiu (bloco quebrado, neve derretida) vai embora junto; nao fica flutuando
        if (now % 10 == 0) PRINTS.removeIf(p -> {
            Double t = snowTop(level, p.pos());
            return t == null || Math.abs(p.pos().y - t) > 0.03;
        });
        for (LivingEntity le : level.getEntitiesOfClass(LivingEntity.class, mc.player.getBoundingBox().inflate(32), x -> x.onGround() && !x.isPassenger())) {
            Vec3 at = le.position();
            Walk w = WALK.get(le.getId());
            if (w == null) { WALK.put(le.getId(), new Walk(at, false)); continue; }
            Kind kind = kind(le);
            if (kind == null) continue;   // sem pe (golem de neve desliza)
            float body = Math.max(0.5f, le.getBbWidth() / 0.9f);   // tamanho do bicho (vaca = 1)
            if (kind == Kind.BOOT) body = 1f;
            double step = (kind == Kind.BOOT ? 0.55 : kind == Kind.BLOB ? 1.2 : 0.7) * body;
            if (at.distanceToSqr(w.last) < step * step * le.getScale() * le.getScale()) continue;
            Double top = snowTop(level, at);
            WALK.put(le.getId(), new Walk(at, !w.left));
            if (top == null) continue;
            float yaw = le.yBodyRot;
            float sc = le.getScale() * (le.isBaby() ? 0.6f : 1f) * (kind == Kind.BOOT ? 1f : body);
            double side = (w.left ? 1 : -1) * kind.side * sc;
            add(new Vec3(side, 0, 0), at, top, yaw, kind, sc, now);
            if (kind == Kind.FROG) add(new Vec3(-side, 0, 0), at, top, yaw, kind, sc, now);   // sapo: os dois pes juntos
            // 4 patas: o par de tras, um pouco atras do corpo e do outro lado
            if (kind.fourLegs) add(new Vec3(-side, 0, -le.getBbWidth() * 0.75), at, top, yaw, kind, sc, now);
        }
        if (WALK.size() > 200) WALK.clear();
        // [treno] (so no Christmas+) rastro dos dois patins, em faixas que seguem o caminho
        for (com.bino.binoschristmas.sleigh.SleighEntity sl : level.getEntitiesOfClass(com.bino.binoschristmas.sleigh.SleighEntity.class, mc.player.getBoundingBox().inflate(48))) {
            Vec3 at = sl.position();
            Walk w = WALK.get(sl.getId());
            if (w == null || !sl.onGround()) { WALK.put(sl.getId(), new Walk(at, false)); continue; }
            double d = at.distanceTo(w.last);
            if (d < 0.35) continue;
            WALK.put(sl.getId(), new Walk(at, false));
            if (d > 3) continue;   // pulou/teleportou
            Vec3 mid = at.add(w.last).scale(0.5), dir = at.subtract(w.last);
            float yaw = (float) Math.toDegrees(Math.atan2(-dir.x, dir.z));
            double half = 7.0 / 16 * com.bino.binoschristmas.sleigh.SleighEntity.SCALE * com.bino.binoschristmas.sleigh.SleighEntity.WIDE;
            for (int sd = -1; sd <= 1; sd += 2) {
                Vec3 off = new Vec3(sd * half, 0, 0).yRot(-yaw * Mth.DEG_TO_RAD);
                Double top = snowTop(level, mid.add(off));
                if (top == null) continue;
                PRINTS.addLast(new Print(new Vec3(mid.x + off.x, top + 0.005, mid.z + off.z), yaw, Kind.RUNNER, 1f, (float) d + 0.04f, now));
            }
            while (PRINTS.size() > MAX) PRINTS.removeFirst();
        }
        // [/treno]
    }

    private static void add(Vec3 local, Vec3 at, double top, float yaw, Kind kind, float sc, long now) {
        Vec3 off = local.yRot(-yaw * Mth.DEG_TO_RAD);
        PRINTS.addLast(new Print(new Vec3(at.x + off.x, top + 0.004, at.z + off.z), yaw, kind, sc, 0f, now));
        if (PRINTS.size() > MAX) PRINTS.removeFirst();
    }

    // formato do pe de cada bicho
    static Kind kind(LivingEntity e) {
        if (e instanceof net.minecraft.world.entity.animal.SnowGolem) return null;   // nao tem pe: so a trilha de neve dele
        if (e instanceof Player || e instanceof AbstractVillager || e instanceof net.minecraft.world.entity.monster.AbstractIllager
                || e instanceof net.minecraft.world.entity.monster.Witch) return Kind.BOOT;
        if (e instanceof net.minecraft.world.entity.animal.IronGolem || e instanceof net.minecraft.world.entity.monster.Slime) return Kind.BLOB;
        if (e instanceof net.minecraft.world.entity.monster.Spider || e instanceof net.minecraft.world.entity.monster.Creeper) return Kind.DOTS;
        if (e instanceof net.minecraft.world.entity.animal.horse.AbstractHorse || e instanceof net.minecraft.world.entity.animal.camel.Camel) return Kind.ROUND_HOOF;
        if (e instanceof net.minecraft.world.entity.animal.Wolf || e instanceof net.minecraft.world.entity.animal.PolarBear
                || e instanceof net.minecraft.world.entity.animal.Panda) return Kind.BIG_PAW;
        if (e instanceof net.minecraft.world.entity.animal.Cat || e instanceof net.minecraft.world.entity.animal.Ocelot
                || e instanceof net.minecraft.world.entity.animal.Fox || e instanceof net.minecraft.world.entity.animal.Rabbit) return Kind.PAW;
        if (e instanceof net.minecraft.world.entity.animal.frog.Frog) return Kind.FROG;   // pe de pato, os dois juntos a cada pulo
        if (e instanceof net.minecraft.world.entity.animal.Chicken) return Kind.BIRD;
        if (e instanceof Monster) return Kind.BOOT;   // zumbis, esqueletos, piglins...
        return Kind.CLOVEN;   // vaca, ovelha, porco, cabra, rena e o resto dos bichos
    }

    static boolean humanoid(LivingEntity e) { return e instanceof Player || e instanceof AbstractVillager || e instanceof Monster; }

    // altura da superficie de neve nos pes (null = nao e neve)
    static Double snowTop(Level level, Vec3 at) {
        BlockPos p = BlockPos.containing(at.x, at.y + 0.01, at.z);
        BlockState s = level.getBlockState(p);
        if (s.is(Blocks.SNOW)) { VoxelShape v = s.getShape(level, p); return p.getY() + (v.isEmpty() ? 0.125 : v.max(net.minecraft.core.Direction.Axis.Y)); }
        BlockState below = level.getBlockState(p.below());
        if (below.is(BlockTags.SNOW) && !below.is(Blocks.SNOW)) return (double) p.getY();
        return null;
    }

    @SubscribeEvent
    public static void onLogout(ClientPlayerNetworkEvent.LoggingOut e) { PRINTS.clear(); WALK.clear(); FrostGlass.clear(); com.bino.binoschristmas.winter.ColdSnap.clientReset(); }

    @SubscribeEvent
    public static void onRender(RenderLevelStageEvent e) {
        if (e.getStage() != RenderLevelStageEvent.Stage.AFTER_TRANSLUCENT_BLOCKS || PRINTS.isEmpty() || !WinterGate.active()) return;
        Minecraft mc = Minecraft.getInstance();
        if (mc.level == null) return;
        long now = mc.level.getGameTime();
        float life = WinterClient.snow > 0.3f ? 500f : 800f;   // com neve caindo, cobre mais rapido
        Vec3 cam = e.getCamera().getPosition();
        PoseStack ps = e.getPoseStack();
        ps.pushPose();
        ps.translate(-cam.x, -cam.y, -cam.z);
        MultiBufferSource.BufferSource buf = mc.renderBuffers().bufferSource();
        for (Kind kind : Kind.values()) {
            RenderType rt = RenderType.entityTranslucent(Imprints.of(kind.tex));   // (16/12) marca afundada em tons de neve
            VertexConsumer vc = null;
            for (Iterator<Print> it = PRINTS.iterator(); it.hasNext(); ) {
                Print p = it.next();
                float age = (now - p.born) / life;
                if (age >= 1) { it.remove(); continue; }
                if (p.kind != kind || p.pos.distanceToSqr(cam) > 48 * 48) continue;
                if (vc == null) vc = buf.getBuffer(rt);
                // (15/12) mais clara: menos opaca e com a luz do ar em cima da neve (a luz de dentro da camada de neve vinha escura)
                int alpha = (int) (255 * (age < 0.6f ? 1 : 1 - (age - 0.6f) / 0.4f));   // a textura ja tem a transparencia
                BlockPos lp = BlockPos.containing(p.pos.add(0, 0.1, 0));
                int l1 = LevelRenderer.getLightColor(mc.level, lp), l2 = LevelRenderer.getLightColor(mc.level, lp.above());
                int light = net.minecraft.client.renderer.LightTexture.pack(
                        Math.max(net.minecraft.client.renderer.LightTexture.block(l1), net.minecraft.client.renderer.LightTexture.block(l2)),
                        Math.max(net.minecraft.client.renderer.LightTexture.sky(l1), net.minecraft.client.renderer.LightTexture.sky(l2)));
                float s = kind.size * p.size;
                float fl = p.len > 0 ? p.len / 2 : s, rw = p.len > 0 ? s : s * kind.aspect;
                Vec3 f = new Vec3(0, 0, fl).yRot(-p.yaw * Mth.DEG_TO_RAD), r = new Vec3(rw, 0, 0).yRot(-p.yaw * Mth.DEG_TO_RAD);
                PoseStack.Pose pose = ps.last();
                v(vc, pose, p.pos.subtract(r).subtract(f), 0, 1, alpha, light);
                v(vc, pose, p.pos.add(r).subtract(f), 1, 1, alpha, light);
                v(vc, pose, p.pos.add(r).add(f), 1, 0, alpha, light);
                v(vc, pose, p.pos.subtract(r).add(f), 0, 0, alpha, light);
            }
            if (vc != null) buf.endBatch(rt);
        }
        ps.popPose();
    }

    private static void v(VertexConsumer vc, PoseStack.Pose pose, Vec3 p, float u, float v, int a, int light) {
        vc.addVertex(pose, (float) p.x, (float) p.y, (float) p.z).setColor(255, 255, 255, a).setUv(u, v)
                .setOverlay(OverlayTexture.NO_OVERLAY).setLight(light).setNormal(pose, 0, 1, 0);
    }
}
