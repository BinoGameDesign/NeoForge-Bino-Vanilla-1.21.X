package com.bino.binosnatural.water;

import net.minecraft.util.StringRepresentable;
import net.minecraft.world.level.levelgen.DensityFunction;
import net.minecraft.world.level.levelgen.DensityFunctions;
import net.minecraft.world.level.levelgen.NoiseSettings;
import net.minecraft.world.level.levelgen.RandomState;

import java.util.HashMap;
import java.util.Map;

// Altura do chao pela conta do proprio gerador, so nos cantos da malha dele (4 em 4 blocos), umas 12 vezes mais rapida
// que getBaseHeight. A mesma ideia do Heights do Distant+ (os mods nao dependem um do outro), mas com a fracao do bloco:
// assim terreno plano tambem tem para onde descer. Guarda o ultimo ponto calculado: cada thread usa a sua.
final class Heights {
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

    /** altura do chao (o fundo do mar conta como chao); a parte inteira e' o bloco solido de cima */
    double at(int x, int z) {
        double above = -1;
        for (int y = top; y >= bottom; y -= step) {
            double d = density.compute(new DensityFunction.SinglePointContext(x, y, z));
            if (d > 0) return y == top ? top : y + step * d / (d - above);
            above = d;
        }
        return bottom;
    }
}
