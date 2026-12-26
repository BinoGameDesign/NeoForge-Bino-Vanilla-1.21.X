package com.bino.binosdistant.lod;

import net.minecraft.util.Mth;
import net.minecraft.util.StringRepresentable;
import net.minecraft.world.level.levelgen.DensityFunction;
import net.minecraft.world.level.levelgen.DensityFunctions;
import net.minecraft.world.level.levelgen.NoiseSettings;
import net.minecraft.world.level.levelgen.RandomState;

import java.util.HashMap;
import java.util.Map;
import java.util.function.IntBinaryOperator;

// Altura do chao pela conta do proprio gerador, so nos cantos da malha dele (4 em 4 blocos), onde o resultado e' igual ao
// do jogo. getBaseHeight remonta todas as funcoes do gerador a cada ponto; aqui elas sao montadas uma vez.
// Guarda o ultimo ponto calculado: cada thread usa a sua.
final class Heights implements IntBinaryOperator {
    private final DensityFunction density;
    private final int bottom, top, step;

    Heights(RandomState random, NoiseSettings shape) {
        bottom = shape.minY();
        top = shape.minY() + shape.height();
        step = shape.getCellHeight();
        Map<DensityFunction, DensityFunction> done = new HashMap<>();   // a mesma parte usada em dois lugares continua uma so
        density = random.router().finalDensity().mapAll(f -> done.computeIfAbsent(f, Heights::remember));
    }

    private static DensityFunction remember(DensityFunction f) {
        if (!(f instanceof DensityFunctions.MarkerOrMarked m)) return f;
        StringRepresentable type = m.type();
        return switch (type.getSerializedName()) {
            case "flat_cache", "cache_2d" -> new Last(m.wrapped(), true);   // nao depende da altura
            case "cache_once" -> new Last(m.wrapped(), false);
            default -> m.wrapped();
        };
    }

    private static final class Last implements DensityFunction.SimpleFunction {
        private final DensityFunction of;
        private final boolean flat;
        private int x = Integer.MIN_VALUE, y, z;
        private double value;

        Last(DensityFunction of, boolean flat) { this.of = of; this.flat = flat; }

        @Override
        public double compute(FunctionContext c) {
            if (c.blockX() != x || c.blockZ() != z || !flat && c.blockY() != y) {
                value = of.compute(flat ? new SinglePointContext(c.blockX(), 0, c.blockZ()) : c);
                x = c.blockX();
                y = c.blockY();
                z = c.blockZ();
            }
            return value;
        }

        @Override public double minValue() { return of.minValue(); }
        @Override public double maxValue() { return of.maxValue(); }
        @Override public net.minecraft.util.KeyDispatchDataCodec<? extends DensityFunction> codec() { throw new UnsupportedOperationException(); }
    }

    /** primeira altura livre em cima do chao (o fundo do mar conta como chao) */
    @Override
    public int applyAsInt(int x, int z) {
        double above = -1;
        for (int y = top; y >= bottom; y -= step) {
            double d = density.compute(new DensityFunction.SinglePointContext(x, y, z));
            if (d > 0) return y == top ? top : Mth.floor(y + step * d / (d - above)) + 1;
            above = d;
        }
        return bottom;
    }
}
