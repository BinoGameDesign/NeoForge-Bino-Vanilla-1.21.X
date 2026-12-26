package com.bino.binosambient.client;

import net.minecraft.client.multiplayer.ClientLevel;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.core.Holder;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.tags.BiomeTags;
import net.minecraft.tags.BlockTags;
import net.minecraft.util.Mth;
import net.minecraft.util.RandomSource;
import net.minecraft.world.level.biome.Biome;
import net.minecraft.world.level.biome.Biomes;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.phys.Vec3;
import net.minecraft.world.phys.shapes.VoxelShape;
import net.neoforged.neoforge.common.Tags;
import org.jetbrains.annotations.Nullable;

// Borboleta: voa torta de flor em flor, pousa e abre e fecha as asas devagar. Com lamp, e' a mariposa que ronda essa luz a noite.
final class Butterfly extends Critter {
    private static final String[] ALL = {"monarch", "sulphur", "white", "swallowtail", "violet"};

    private final ResourceLocation look;
    private final float scale;
    private final int life;
    @Nullable final BlockPos lamp;
    @Nullable private Vec3 flower;
    private Vec3 goal;
    private int sit, orbit;
    private float beat, beatO, open, openO;

    Butterfly(ClientLevel level, Vec3 at, String kind, @Nullable BlockPos lamp) {
        super(level, at.x, at.y, at.z);
        look = Models.texture("butterfly_" + kind);
        this.lamp = lamp;
        scale = (lamp != null ? 0.26f : kind.equals("morpho") ? 0.46f : 0.36f) * (0.9f + r.nextFloat() * 0.25f);
        life = 900 + r.nextInt(1200);
        goal = at;
        beat = beatO = seed;
    }

    static String kindFor(Holder<Biome> b, RandomSource r) {
        if (b.is(BiomeTags.IS_JUNGLE)) return r.nextInt(3) > 0 ? "morpho" : ALL[1 + r.nextInt(3)];
        if (b.is(Biomes.CHERRY_GROVE)) return r.nextInt(3) > 0 ? "violet" : "white";
        return ALL[r.nextInt(b.is(Biomes.FLOWER_FOREST) || b.is(Biomes.MEADOW) ? 5 : 4)];
    }

    /** aqui tem borboleta? frio, deserto e mar nao */
    static boolean likes(Holder<Biome> b, BlockPos p) {
        return !b.value().coldEnoughToSnow(p) && !b.is(Tags.Biomes.IS_DESERT) && !b.is(BiomeTags.IS_BADLANDS) && !b.is(BiomeTags.IS_OCEAN) && !b.is(BiomeTags.IS_BEACH);
    }

    @Override
    void tick() {
        beatO = beat; openO = open;
        if (age > life) { gone = true; return; }
        if (sit > 0) {
            sit--;
            open += (Mth.sin(age * 0.07f + seed) * 0.62f + 0.75f - open) * 0.3f;
            climb *= 0.8f; bank *= 0.8f;
            if (level.getNearestPlayer(x, y, z, 2.2, false) != null || age % 20 == 0 && level.getBlockState(BlockPos.containing(x, y - 0.1, z)).isAir()) sit = 0;
            if (sit == 0) { flower = null; v = new Vec3(0, 0.12, 0); goal = at().add(r.nextGaussian() * 3, 1.5, r.nextGaussian() * 3); }
            return;
        }
        beat += lamp != null ? 1.5f : 0.95f;
        if (lamp != null) circle(); else wander();
        steer(goal, lamp != null ? 0.11 : 0.085, 0.10);
        // o voo torto: cada batida de asa sobe, e um empurrao para um lado qualquer
        v = v.add(r.nextGaussian() * 0.012, Mth.sin(beat) * 0.016 + r.nextGaussian() * 0.008, r.nextGaussian() * 0.012);
        if (!level.getBlockState(BlockPos.containing(x + v.x * 4, y + v.y * 4, z + v.z * 4)).getCollisionShape(level, BlockPos.containing(x + v.x * 4, y + v.y * 4, z + v.z * 4)).isEmpty())
            v = new Vec3(-v.x * 0.5, 0.06, -v.z * 0.5);
        move();
        face(0.25f, 2);
    }

    private void wander() {
        double left = goal.distanceTo(at());
        if (flower != null && left < 0.16) {
            x = flower.x; y = flower.y; z = flower.z;
            v = Vec3.ZERO;
            sit = 70 + r.nextInt(170);
            return;
        }
        if (left > 0.5 && age % 90 != 0 || flower != null && age % 200 != 0) return;
        flower = null;
        for (int i = 0; i < 16; i++) {
            double fx = x + (r.nextDouble() - 0.5) * 16, fz = z + (r.nextDouble() - 0.5) * 16;
            BlockPos p = BlockPos.containing(fx, Ground.floor(level, fx, fz), fz);
            BlockState s = level.getBlockState(p);
            if (!s.is(BlockTags.FLOWERS)) continue;
            VoxelShape shape = s.getShape(level, p);
            if (shape.isEmpty()) continue;
            Vec3 c = shape.bounds().getCenter();
            flower = goal = new Vec3(p.getX() + c.x, p.getY() + shape.max(Direction.Axis.Y), p.getZ() + c.z);
            return;
        }
        double gx = x + (r.nextDouble() - 0.5) * 9, gz = z + (r.nextDouble() - 0.5) * 9;
        goal = new Vec3(gx, Ground.floor(level, gx, gz) + 0.5 + r.nextDouble() * 1.9, gz);
    }

    private void circle() {
        if (age % 20 == 0 && (level.getBlockState(lamp).getLightEmission(level, lamp) < 8 || !Ambience.night(level))) age = Math.max(age, life - 20);
        if (age % 6 != 0) return;
        orbit += 1 + r.nextInt(2);
        double a = orbit * 0.9 + seed, d = r.nextInt(5) == 0 ? 0.35 : 0.6 + r.nextDouble() * 0.7;
        goal = Vec3.atCenterOf(lamp).add(Math.cos(a) * d, (r.nextDouble() - 0.35) * 0.9, Math.sin(a) * d);
    }

    @Override Models.Model model() { return Models.get("butterfly"); }
    @Override ResourceLocation texture() { return look; }
    /** cresce ao nascer e encolhe ao sumir, para nao piscar */
    @Override float size(float pt) { return scale * Mth.clamp(Math.min(age + pt, life - age - pt) / 20f, 0, 1); }
    @Override double range() { return 36; }

    @Override
    void pose(Models.Model m, float pt) {
        float wing = sit > 0 ? Mth.lerp(pt, openO, open) : 0.35f + Mth.sin(Mth.lerp(pt, beatO, beat)) * 1.0f;
        m.part("wingL").zRot = -wing;
        m.part("wingR").zRot = wing;
        m.part("body").xRot = sit > 0 ? -0.15f : -0.35f;
        m.part("body").y = -0.5f;
    }
}
