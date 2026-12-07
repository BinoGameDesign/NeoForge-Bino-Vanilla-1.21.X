package com.bino.binoschristmas.client;

import com.bino.binoschristmas.cane.CandyCaneItem;
import com.bino.binoschristmas.cane.ChristmasPayloads.Zipline;
import com.bino.binoschristmas.lights.Catenary;
import com.bino.binoschristmas.lights.LightsKnotEntity;
import net.minecraft.client.Minecraft;
import net.minecraft.client.player.LocalPlayer;
import net.minecraft.core.BlockPos;
import net.minecraft.core.particles.ParticleTypes;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.sounds.SoundSource;
import net.minecraft.world.entity.Pose;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.Vec3;
import net.neoforged.neoforge.network.PacketDistributor;

import java.util.HashSet;
import java.util.Set;

// Tirolesa: com a bengala doce na mao, clique direito num cabo de pisca-pisca e voce desce pendurado pelo gancho.
// Passa por dentro de cercas e blocos no caminho (sem colisao enquanto desce; nao sufoca).
//   desce sozinho pela inclinacao do cabo; W puxa para onde voce olha (para sair do meio de um cabo barrigudo)
//   pulo: solta com impulso; agachar: solta. No fim do cabo, se outro cabo continuar no mesmo no, segue por ele.
public final class ZiplineClient {
    private ZiplineClient() {}

    static final double REACH = 4.5;      // distancia para agarrar o cabo
    static final double HANG = 2.85;      // dos pes ate o cabo (braco erguido + a bengala pendurada: ZiplineCane). Antes 2,35
    static final double GRAV = 0.055;     // quanto a inclinacao acelera
    static final double MAX_SPEED = 1.3;  // blocos por tick

    private static Catenary cur;
    private static double s, v;
    private static boolean jumpWas;
    private static int soundTick;
    private static final Set<Integer> OTHERS = new HashSet<>();   // outros jogadores descendo (pose)

    public static boolean active() { return cur != null; }

    public static boolean riding(Player p) {
        Minecraft mc = Minecraft.getInstance();
        return p == mc.player ? cur != null : OTHERS.contains(p.getId());
    }

    static void seen(int id, boolean on) { if (on) OTHERS.add(id); else OTHERS.remove(id); }

    // procura um cabo na frente da mira. true = agarrou
    static boolean tryGrab(LocalPlayer p) {
        if (cur != null || p.isPassenger() || p.isFallFlying()) return false;
        Vec3 eye = p.getEyePosition(), dir = p.getLookAngle();
        Catenary best = null;
        double bestD = 0.75, bestS = 0;
        for (LightsKnotEntity k : p.level().getEntitiesOfClass(LightsKnotEntity.class, p.getBoundingBox().inflate(LightsKnotEntity.MAX_LENGTH + 4))) {
            for (Catenary c : k.curves()) {
                double[] r = c.closestToRay(eye, dir, REACH);
                if (r != null && r[0] < bestD) { bestD = r[0]; bestS = r[1]; best = c; }
            }
        }
        if (best == null) return false;
        cur = best;
        s = bestS;
        Vec3 t = best.tangent(s);
        v = p.getDeltaMovement().dot(t);
        if (Math.abs(v) < 0.06) v = t.y <= 0 ? 0.06 : -0.06;   // comeca descendo
        jumpWas = true;
        PacketDistributor.sendToServer(new Zipline(true));
        p.level().playLocalSound(p.getX(), p.getY() + HANG, p.getZ(), SoundEvents.CHAIN_HIT, SoundSource.PLAYERS, 0.8f, 1.4f, false);
        return true;
    }

    private static boolean fits(LocalPlayer p, Vec3 feet) {
        AABB box = p.getDimensions(Pose.STANDING).makeBoundingBox(feet).deflate(0.08);
        return p.level().noCollision(p, box);
    }

    static void stop(LocalPlayer p, boolean jump) {
        if (cur == null) return;
        double sc = Math.max(0, Math.min(cur.total, s));
        Vec3 t = cur.tangent(sc);
        Vec3 vel = t.scale(v);
        if (jump) vel = vel.add(0, 0.42, 0);
        // (04/12) nunca termina dentro do chao: procura um lugar livre com chao na frente (para onde ia) ou atras do fim
        Vec3 dir = t.multiply(1, 0, 1).scale(Math.signum(v == 0 ? 1 : v));
        dir = dir.lengthSqr() < 1e-6 ? new Vec3(0, 0, 1) : dir.normalize();
        Vec3 spot = freeSpot(p, cur.at(sc), dir);
        if (spot != null) p.setPos(spot.x, spot.y, spot.z);
        p.setDeltaMovement(vel);
        p.noPhysics = false;
        cur = null;
        PacketDistributor.sendToServer(new Zipline(false));
    }

    // lugar para soltar o jogador: em pe, sem bloco no corpo. Tenta onde esta, depois na frente e atras, e sobe se precisar
    static Vec3 freeSpot(LocalPlayer p, Vec3 cable, Vec3 dir) {
        double[] ks = {0, 1.0, 1.6, 2.2, -1.0, -1.6, -2.2};
        for (double k : ks) {
            Vec3 c = cable.add(dir.scale(k));
            double ground = groundBelow(p.level(), c.x, c.y + 0.5, c.z, HANG + 3);
            double feet = Math.max(ground, c.y - HANG);
            Vec3 at = new Vec3(c.x, feet, c.z);
            if (fits(p, at)) return at;
            if (fits(p, at.add(0, 1, 0)) && ground > c.y - HANG - 0.01) return at.add(0, 1, 0);
        }
        for (double dy = 0; dy <= 4; dy += 0.25) {
            Vec3 at = p.position().add(0, dy, 0);
            if (fits(p, at)) return at;
        }
        return null;
    }

    // topo do primeiro bloco com colisao abaixo de (x, fromY, z), descendo ate "depth" blocos (sem achar: muito embaixo)
    static double groundBelow(net.minecraft.world.level.Level level, double x, double fromY, double z, double depth) {
        BlockPos.MutableBlockPos bp = BlockPos.containing(x, fromY, z).mutable();
        for (int i = 0; i <= depth + 1; i++) {
            var shape = level.getBlockState(bp).getCollisionShape(level, bp);
            if (!shape.isEmpty()) {
                double top = bp.getY() + shape.max(net.minecraft.core.Direction.Axis.Y);
                if (top <= fromY) return top;
            }
            bp.move(net.minecraft.core.Direction.DOWN);
        }
        return -1e9;
    }

    // topo do bloco CHEIO mais alto entre o cabo e o pe (cercas, muros e grades nao contam: atravessa)
    static double solidFloor(net.minecraft.world.level.Level level, Vec3 cable, double feet) {
        BlockPos.MutableBlockPos bp = BlockPos.containing(cable.x, cable.y - 0.3, cable.z).mutable();
        for (int y = bp.getY(); y >= Math.floor(feet) - 1; y--) {
            bp.setY(y);
            if (level.getBlockState(bp).isCollisionShapeFullBlock(level, bp)) return y + 1;
        }
        return -1e9;
    }

    // chamado no fim do tick do cliente (depois do movimento normal do jogador, que e desfeito aqui)
    static void tick(Minecraft mc) {
        LocalPlayer p = mc.player;
        if (cur == null || p == null) return;
        boolean jump = mc.options.keyJump.isDown();
        boolean jumpPressed = jump && !jumpWas;
        jumpWas = jump;
        if (!p.isAlive() || !(p.getMainHandItem().getItem() instanceof CandyCaneItem) || p.isPassenger() || mc.screen != null && mc.screen.isPauseScreen()) { stop(p, false); return; }
        if (jumpPressed) { stop(p, true); return; }
        if (p.isShiftKeyDown()) { stop(p, false); return; }

        Vec3 t = cur.tangent(s);
        v += -GRAV * t.y;
        if (mc.options.keyUp.isDown()) v += 0.012 * Math.signum(p.getLookAngle().dot(t));
        v *= 0.993;
        v = Math.max(-MAX_SPEED, Math.min(MAX_SPEED, v));
        s += v;
        if (s < 0 || s > cur.total) {
            if (!next(p)) { s = Math.max(0, Math.min(cur.total, s)); stop(p, false); return; }
        }
        // atravessa cercas, postes e grades (o cabo manda), mas NUNCA o chao: com bloco cheio embaixo do cabo,
        // o jogador fica em cima dele; se o cabo descer demais perto do chao, solta
        Vec3 cp = cur.at(s);
        double feet = cp.y - HANG;
        double floor = solidFloor(p.level(), cp, feet);
        if (floor > feet) {
            if (cp.y - floor < 1.2) { stop(p, false); return; }
            feet = floor;
        }
        Vec3 hang = new Vec3(cp.x, feet, cp.z);
        p.noPhysics = true;
        p.setPos(hang.x, hang.y, hang.z);
        p.setDeltaMovement(cur.tangent(s).scale(v));
        p.fallDistance = 0;
        p.setOnGround(false);

        double speed = Math.abs(v);
        if (speed > 0.25 && p.tickCount % 2 == 0) {
            Vec3 c = cur.at(s);
            p.level().addParticle(ParticleTypes.ELECTRIC_SPARK, c.x, c.y, c.z, 0, -0.05, 0);
        }
        if (speed > 0.08 && ++soundTick >= Math.max(3, (int) (9 - speed * 6))) {
            soundTick = 0;
            p.level().playLocalSound(p.getX(), p.getY() + HANG, p.getZ(), SoundEvents.CHAIN_STEP, SoundSource.PLAYERS,
                    0.35f + (float) speed * 0.3f, 0.8f + (float) speed * 0.6f, false);
        }
    }

    // no fim do cabo: segue para outro cabo preso no mesmo no, se ele continuar mais ou menos na mesma direcao
    private static boolean next(LocalPlayer p) {
        boolean forward = s > cur.total;
        Vec3 end = forward ? cur.b : cur.a;
        Vec3 dirOut = cur.tangent(forward ? cur.total : 0).scale(forward ? 1 : -1);
        double extra = forward ? s - cur.total : -s;
        Catenary best = null;
        boolean bestFromStart = true;
        double bestDot = 0.3;
        for (LightsKnotEntity k : p.level().getEntitiesOfClass(LightsKnotEntity.class, new AABB(end, end).inflate(LightsKnotEntity.MAX_LENGTH + 1))) {
            for (Catenary c : k.curves()) {
                if (c == cur) continue;
                if (c.a.distanceToSqr(end) < 0.01) {
                    double d = c.tangent(0).dot(dirOut);
                    if (d > bestDot) { bestDot = d; best = c; bestFromStart = true; }
                }
                if (c.b.distanceToSqr(end) < 0.01) {
                    double d = -c.tangent(c.total).dot(dirOut);
                    if (d > bestDot) { bestDot = d; best = c; bestFromStart = false; }
                }
            }
        }
        if (best == null) return false;
        double speed = Math.abs(v);
        cur = best;
        if (bestFromStart) { s = Math.min(extra, best.total); v = speed; }
        else { s = Math.max(0, best.total - extra); v = -speed; }
        return true;
    }

    static void reset() { cur = null; OTHERS.clear(); }
}
