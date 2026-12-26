package com.bino.binosdistant.lod;

// Um trecho solido (ou de agua) de uma coluna, num long: topo(12) base(12) cor(24) material(12) luz(4).
// Uma coluna e' um long[] de cima para baixo. O topo e' a altura da face de cima; a base, a da face de baixo.
public final class Span {
    private Span() {}

    static final long[] NONE = {};
    private static final int LIFT = 2048;   // o jogo vai de -2032 a 2031

    public static long of(int top, int bottom, int rgb, int material, int light) {
        return (long) (top + LIFT & 0xFFF) << 52 | (long) (bottom + LIFT & 0xFFF) << 40 | (long) (rgb & 0xFFFFFF) << 16 | (long) (material & 0xFFF) << 4 | light & 15;
    }

    public static int top(long s) { return (int) (s >>> 52) - LIFT; }
    public static int bottom(long s) { return (int) (s >>> 40 & 0xFFF) - LIFT; }
    public static int rgb(long s) { return (int) (s >>> 16) & 0xFFFFFF; }
    public static int material(long s) { return (int) (s >>> 4) & 0xFFF; }
    public static int light(long s) { return (int) s & 15; }
    public static boolean water(long s) { return material(s) == Materials.WATER; }

    static long withBottom(long s, int bottom) { return s & ~(0xFFFL << 40) | (long) (bottom + LIFT & 0xFFF) << 40; }
    static long withTop(long s, int top) { return s & ~(0xFFFL << 52) | (long) (top + LIFT & 0xFFF) << 52; }
    static long withRgb(long s, int rgb) { return s & ~(0xFFFFFFL << 16) | (long) (rgb & 0xFFFFFF) << 16; }
    static long withMaterial(long s, int m) { return s & ~(0xFFFL << 4) | (long) (m & 0xFFF) << 4; }
}
