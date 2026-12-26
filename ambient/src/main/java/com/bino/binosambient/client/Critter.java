package com.bino.binosambient.client;

import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.math.Axis;
import net.minecraft.client.multiplayer.ClientLevel;
import net.minecraft.client.renderer.LevelRenderer;
import net.minecraft.client.renderer.MultiBufferSource;
import net.minecraft.client.renderer.RenderType;
import net.minecraft.client.renderer.culling.Frustum;
import net.minecraft.client.renderer.texture.OverlayTexture;
import net.minecraft.core.BlockPos;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.util.Mth;
import net.minecraft.util.RandomSource;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.Vec3;

// Um bicho: posicao, movimento e desenho. So existe no cliente e nao e' entidade do jogo.
abstract class Critter {
    final ClientLevel level;
    final RandomSource r;
    final float seed;
    double x, y, z, xo, yo, zo;
    Vec3 v = Vec3.ZERO;
    /** yaw como no jogo (0 = sul); climb positivo = nariz para cima; bank positivo = asa direita para cima. Em graus */
    float yaw, yawO, climb, climbO, bank, bankO;
    int age;
    boolean gone;

    Critter(ClientLevel level, double x, double y, double z) {
        this.level = level;
        r = level.random;
        seed = r.nextFloat() * 100;
        put(x, y, z);
        yaw = yawO = r.nextFloat() * 360;
    }

    final void put(double x, double y, double z) { this.x = xo = x; this.y = yo = y; this.z = zo = z; }

    final Vec3 at() { return new Vec3(x, y, z); }

    final void step() {
        xo = x; yo = y; zo = z;
        yawO = yaw; climbO = climb; bankO = bank;
        age++;
        tick();
    }

    abstract void tick();

    abstract Models.Model model();

    abstract ResourceLocation texture();

    /** poe as pecas no lugar; pt = parte do tick */
    abstract void pose(Models.Model m, float pt);

    /** tamanho: 1 = 16 pixels do modelo por bloco */
    abstract float size(float pt);

    /** altura do centro do corpo, em volta do qual ele se inclina */
    float middle() { return 0; }

    /** ate onde vale a pena desenhar */
    double range() { return 40; }

    /** o que passa por cima do corpo e tambem precisa aparecer (o fio da aranha) */
    double above() { return 0; }

    boolean thin() { return false; }

    final void move() { x += v.x; y += v.y; z += v.z; }

    /** vira aos poucos para onde esta indo e se inclina na curva */
    final void face(float rate, float lean) {
        double flat = v.horizontalDistance();
        if (flat < 1e-4) return;
        float d = Mth.wrapDegrees((float) (Mth.atan2(-v.x, v.z) * Mth.RAD_TO_DEG) - yaw) * rate;
        yaw += d;
        bank += (Mth.clamp(-d * lean, -55, 55) - bank) * 0.2f;
        climb += ((float) (Mth.atan2(v.y, flat) * Mth.RAD_TO_DEG) - climb) * 0.25f;
    }

    /** empurra a velocidade na direcao do ponto */
    final void steer(Vec3 to, double speed, double agility) {
        Vec3 d = to.subtract(x, y, z);
        double len = d.length();
        if (len > 1e-3) v = v.lerp(d.scale(speed / len), agility);
    }

    void turn(PoseStack ps, float pt) {
        ps.mulPose(Axis.YP.rotationDegrees(180 - Mth.rotLerp(pt, yawO, yaw)));
        ps.mulPose(Axis.XP.rotationDegrees(Mth.rotLerp(pt, climbO, climb)));
        ps.mulPose(Axis.ZP.rotationDegrees(Mth.lerp(pt, bankO, bank)));
    }

    /** o bloco de onde vem a luz do bicho */
    BlockPos lit() { return BlockPos.containing(x, y + 0.3, z); }

    final void draw(PoseStack ps, MultiBufferSource buffers, Vec3 cam, Frustum view, float pt) {
        double px = Mth.lerp(pt, xo, x), py = Mth.lerp(pt, yo, y), pz = Mth.lerp(pt, zo, z);
        if (cam.distanceToSqr(px, py, pz) > range() * range()) return;
        float s = size(pt);
        double wide = s * 1.6;   // a maior asa aberta tem 24 pixels
        if (s < 0.01f || !view.isVisible(new AABB(px - wide, py - wide, pz - wide, px + wide, py + wide + above(), pz + wide))) return;
        Models.Model m = model();
        m.reset();
        pose(m, pt);
        ps.pushPose();
        ps.translate(px - cam.x, py - cam.y + middle(), pz - cam.z);
        turn(ps, pt);
        ps.translate(0, -middle(), 0);
        ps.scale(-s, -s, s);
        ResourceLocation t = texture();
        m.root().render(ps, buffers.getBuffer(thin() ? RenderType.entityCutoutNoCull(t) : RenderType.entityCutout(t)),
                LevelRenderer.getLightColor(level, lit()), OverlayTexture.NO_OVERLAY);
        ps.popPose();
    }
}
