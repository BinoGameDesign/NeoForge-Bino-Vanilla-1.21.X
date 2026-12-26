package com.bino.binosambient.client;

import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.tags.BlockTags;
import net.minecraft.tags.FluidTags;
import net.minecraft.util.Mth;
import net.minecraft.util.RandomSource;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.LeavesBlock;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.levelgen.Heightmap;
import net.minecraft.world.phys.Vec3;
import net.minecraft.world.phys.shapes.VoxelShape;
import org.jetbrains.annotations.Nullable;

// Perguntas sobre o terreno: altura, galho livre para pousar.
final class Ground {
    private Ground() {}

    record Perch(Vec3 at, BlockPos block) {
        /** o bloco ainda esta ali, com nada em cima? */
        boolean good(Level level) {
            return !level.getBlockState(block).getShape(level, block).isEmpty() && level.getBlockState(block.above()).getCollisionShape(level, block.above()).isEmpty();
        }
    }

    /** level.hasChunk responde sempre sim no cliente; quem sabe e' a lista de chunks */
    static boolean loaded(Level level, double x, double z) { return level.getChunkSource().hasChunk(Mth.floor(x) >> 4, Mth.floor(z) >> 4); }

    /** primeiro bloco livre em cima de tudo, inclusive agua e copas */
    static int top(Level level, double x, double z) { return level.getHeight(Heightmap.Types.MOTION_BLOCKING, Mth.floor(x), Mth.floor(z)); }

    /** igual, mas passando por dentro das copas: o chao da floresta */
    static int floor(Level level, double x, double z) {
        BlockPos.MutableBlockPos p = new BlockPos.MutableBlockPos(Mth.floor(x), top(level, x, z) - 1, Mth.floor(z));
        for (int i = 0; i < 40; i++, p.move(Direction.DOWN)) {
            BlockState s = level.getBlockState(p);
            if (!s.isAir() && !(s.getBlock() instanceof LeavesBlock) && !s.is(BlockTags.LOGS) && (s.blocksMotion() || !s.getFluidState().isEmpty())) break;
        }
        return p.getY() + 1;
    }

    /** altura da superficie se ha agua a ceu aberto aqui; NaN se nao ha. deep = blocos de agua embaixo */
    static double water(Level level, double x, double z, int deep) {
        BlockPos p = BlockPos.containing(x, top(level, x, z) - 1, z);
        if (!level.getFluidState(p).is(FluidTags.WATER) || !level.getBlockState(p.above()).isAir()) return Double.NaN;
        for (int i = 1; i < deep; i++) if (!level.getFluidState(p.below(i)).is(FluidTags.WATER)) return Double.NaN;
        return p.getY() + level.getFluidState(p).getOwnHeight();
    }

    /** o melhor de varios pontos sorteados em volta: beira de copa, cerca e telhado antes do meio da copa e do chao */
    @Nullable
    static Perch perch(Level level, RandomSource r, Species kind, Vec3 near, double radius) {
        Perch best = null;
        double high = 0;
        for (int i = 0; i < 14; i++) {
            double a = r.nextDouble() * Math.PI * 2, d = radius * Math.sqrt(r.nextDouble());
            int x = Mth.floor(near.x + Math.cos(a) * d), z = Mth.floor(near.z + Math.sin(a) * d);
            if (!loaded(level, x, z)) continue;
            BlockPos p = new BlockPos(x, top(level, x, z) - 1, z);
            BlockState s = level.getBlockState(p);
            if (!s.getFluidState().isEmpty()) continue;
            VoxelShape shape = s.getShape(level, p);
            if (shape.isEmpty()) continue;
            double score = score(level, kind, s, p) * (0.6 + r.nextDouble() * 0.8);
            if (score <= high) continue;
            Player who = level.getNearestPlayer(x + 0.5, p.getY() + 1, z + 0.5, kind.alarm + 4, false);
            if (who != null) continue;
            // no meio do bloco nas cercas e galhos finos; em qualquer canto nos cheios
            boolean wide = shape.bounds().getXsize() > 0.9 && shape.bounds().getZsize() > 0.9;
            best = new Perch(new Vec3(x + (wide ? 0.2 + r.nextDouble() * 0.6 : 0.5), p.getY() + shape.max(Direction.Axis.Y), z + (wide ? 0.2 + r.nextDouble() * 0.6 : 0.5)), p);
            high = score;
        }
        return best;
    }

    private static double score(Level level, Species kind, BlockState s, BlockPos p) {
        boolean tree = s.is(BlockTags.LEAVES) || s.is(BlockTags.LOGS);
        boolean rail = s.is(BlockTags.FENCES) || s.is(BlockTags.WALLS) || s.is(BlockTags.FENCE_GATES);
        boolean soil = s.is(BlockTags.DIRT) || s.is(BlockTags.SAND) || s.is(net.minecraft.world.level.block.Blocks.FARMLAND) || s.is(net.minecraft.world.level.block.Blocks.DIRT_PATH);
        if (kind.rest == Species.Rest.SHORE) {
            for (Direction d : Direction.Plane.HORIZONTAL) if (!tree && level.getFluidState(p.relative(d)).is(FluidTags.WATER)) return 3;
            return kind == Species.GULL && (rail || soil && s.is(BlockTags.SAND)) ? 1 : 0;
        }
        if (tree) {
            int edge = 0;   // beira da copa: da para ver o passaro de baixo
            for (Direction d : Direction.Plane.HORIZONTAL) edge = Math.max(edge, p.getY() + 1 - top(level, p.getX() + d.getStepX(), p.getZ() + d.getStepZ()));
            return edge >= 2 ? 3 : 0.8;
        }
        if (rail) return 5;
        if (soil) return kind.rest == Species.Rest.ANY ? 1.6 : 0;
        return s.blocksMotion() && kind.rest == Species.Rest.ANY ? 1 : 0;   // telhados e o resto
    }
}
