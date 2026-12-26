package com.bino.binosambient.client;

import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.blaze3d.vertex.VertexConsumer;
import net.minecraft.client.Minecraft;
import net.minecraft.client.multiplayer.ClientLevel;
import net.minecraft.client.renderer.LevelRenderer;
import net.minecraft.client.renderer.MultiBufferSource;
import net.minecraft.client.renderer.RenderType;
import net.minecraft.client.renderer.texture.TextureAtlas;
import net.minecraft.client.renderer.texture.TextureAtlasSprite;
import net.minecraft.core.BlockPos;
import net.minecraft.tags.BlockTags;
import net.minecraft.util.Mth;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.ambient.AmbientCreature;
import net.minecraft.world.entity.animal.Animal;
import net.minecraft.world.entity.animal.Chicken;
import net.minecraft.world.entity.animal.Cow;
import net.minecraft.world.entity.animal.Parrot;
import net.minecraft.world.entity.animal.Pig;
import net.minecraft.world.entity.animal.Sheep;
import net.minecraft.world.entity.animal.goat.Goat;
import net.minecraft.world.entity.animal.horse.AbstractHorse;
import net.minecraft.world.entity.monster.Slime;
import net.minecraft.world.entity.monster.Spider;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.phys.Vec3;

import java.util.ArrayDeque;
import java.util.HashMap;
import java.util.Iterator;
import java.util.Map;

// Pegadas na areia e na lama: bota, casco, pata ou pe de galinha, um lado de cada vez. A neve fica com o rastro do Christmas+ e do Natural+.
final class Prints {
    private Prints() {}

    private static final int MAX = 700;

    private static final class Print {
        final BlockPos block;
        final String image;
        final float x, y, z, yaw, size;
        final boolean mud;
        final int born, life;

        Print(BlockPos block, String image, double x, double z, float yaw, float size, boolean mud, int born) {
            this.block = block; this.image = image; this.x = (float) (x - block.getX()); this.z = (float) (z - block.getZ()); this.yaw = yaw; this.size = size; this.mud = mud; this.born = born;
            y = 1.006f + (born & 7) * 0.0006f;   // pegadas cruzadas nao brigam
            life = mud ? 2400 : 1200;
        }
    }

    private static final class Step { Vec3 at; boolean left; Step(Vec3 at) { this.at = at; } }

    private static final ArrayDeque<Print> ALL = new ArrayDeque<>();
    private static final Map<Integer, Step> STEPS = new HashMap<>();
    private static int now;

    static void clear() { ALL.clear(); STEPS.clear(); }

    static void tick(ClientLevel level, Vec3 at) {
        now += level.isRaining() ? 3 : 1;   // a chuva apaga mais rapido
        for (LivingEntity e : level.getEntitiesOfClass(LivingEntity.class, new net.minecraft.world.phys.AABB(at, at).inflate(28),
                x -> x.onGround() && !x.isPassenger() && !x.isSpectator() && !(x instanceof Slime) && !(x instanceof AmbientCreature))) {
            Vec3 p = e.position();
            Step s = STEPS.computeIfAbsent(e.getId(), k -> new Step(p));
            double gone = p.subtract(s.at).horizontalDistance(), stride = Mth.clamp(e.getBbHeight() * 0.42, 0.22, 1.1);
            if (gone > 4) s.at = p;
            if (gone < stride || gone > 4) continue;
            Vec3 dir = p.subtract(s.at).multiply(1 / gone, 0, 1 / gone);
            s.at = p;
            s.left = !s.left;
            BlockPos b = BlockPos.containing(p.x, p.y - 0.2, p.z);
            BlockState on = level.getBlockState(b);
            if (!soft(on)) continue;
            double side = e.getBbWidth() * 0.22 * (s.left ? 1 : -1);
            double x = p.x + dir.z * side, z = p.z - dir.x * side;
            b = BlockPos.containing(x, b.getY(), z);
            if (!soft(level.getBlockState(b)) || level.getBlockState(b.above()).blocksMotion() || !level.getFluidState(b.above()).isEmpty()) continue;
            ALL.add(new Print(b, image(e), x, z, (float) Mth.atan2(dir.x, dir.z), Mth.clamp(e.getBbWidth() * 0.26f, 0.09f, 0.32f), mud(level.getBlockState(b)), now));
            if (ALL.size() > MAX) ALL.poll();
        }
        if (level.getGameTime() % 20 != 0) return;
        if (STEPS.size() > 200) STEPS.clear();
        for (Iterator<Print> it = ALL.iterator(); it.hasNext(); ) {
            Print p = it.next();
            if (now - p.born > p.life || !soft(level.getBlockState(p.block)) || level.getBlockState(p.block.above()).blocksMotion()) it.remove();
        }
    }

    private static boolean mud(BlockState s) { return s.is(Blocks.MUD) || s.is(Blocks.MUDDY_MANGROVE_ROOTS); }
    private static boolean soft(BlockState s) { return s.is(BlockTags.SAND) || mud(s) || s.is(Blocks.SOUL_SAND); }

    private static String image(LivingEntity e) {
        if (e instanceof Chicken || e instanceof Parrot) return "block/print_bird";
        if (e instanceof Cow || e instanceof Sheep || e instanceof Pig || e instanceof Goat || e instanceof AbstractHorse) return "block/print_hoof";
        return e instanceof Animal || e instanceof Spider || e.getBbHeight() < 1.2f ? "block/print_paw" : "block/print_boot";
    }

    /** desenhado como bloco translucido: com shaderpack recebe a mesma luz da areia em volta */
    static void draw(PoseStack ps, MultiBufferSource.BufferSource buffers, Vec3 cam, ClientLevel level) {
        if (ALL.isEmpty()) return;
        RenderType type = RenderType.translucent();
        VertexConsumer vc = buffers.getBuffer(type);
        Map<String, TextureAtlasSprite> images = new HashMap<>();
        for (Print p : ALL) {
            if (p.block.distToCenterSqr(cam) > 40 * 40) continue;
            float left = 1 - (now - p.born) / (float) p.life;
            if (left <= 0) continue;
            int a = (int) ((p.mud ? 170 : 105) * Math.min(1, left * 1.6f)), light = LevelRenderer.getLightColor(level, p.block.above());
            int c = p.mud ? 0x1B1618 : level.getBlockState(p.block).is(Blocks.RED_SAND) ? 0x6A2E10 : 0x7E6236;
            TextureAtlasSprite im = images.computeIfAbsent(p.image, k -> Minecraft.getInstance().getTextureAtlas(TextureAtlas.LOCATION_BLOCKS).apply(Models.id(k)));
            PoseStack.Pose pose = ps.last();
            float cx = (float) (p.block.getX() - cam.x) + p.x, cy = (float) (p.block.getY() - cam.y) + p.y, cz = (float) (p.block.getZ() - cam.z) + p.z;
            float fx = Mth.sin(p.yaw) * p.size, fz = Mth.cos(p.yaw) * p.size;   // para a frente (cima da imagem); a direita e' (-fz, fx)
            vert(vc, pose, cx + fx + fz, cy, cz + fz - fx, im.getU0(), im.getV0(), c, a, light);
            vert(vc, pose, cx - fx + fz, cy, cz - fz - fx, im.getU0(), im.getV1(), c, a, light);
            vert(vc, pose, cx - fx - fz, cy, cz - fz + fx, im.getU1(), im.getV1(), c, a, light);
            vert(vc, pose, cx + fx - fz, cy, cz + fz + fx, im.getU1(), im.getV0(), c, a, light);
        }
        buffers.endBatch(type);
    }

    private static void vert(VertexConsumer vc, PoseStack.Pose pose, float x, float y, float z, float u, float v, int c, int a, int light) {
        vc.addVertex(pose, x, y, z).setColor(c >> 16 & 255, c >> 8 & 255, c & 255, a).setUv(u, v).setLight(light).setNormal(pose, 0, 1, 0);
    }
}
