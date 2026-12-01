package com.bino.binoscinema.client.cam;

// Hora de mentira para o ceu durante o "tempo passando" ao dormir (so o que se ve: LevelTimeMixin devolve esta hora
// para o desenho do ceu/luz no cliente).
public final class TimeLapse {
    private TimeLapse() {}
    public static volatile boolean active;
    public static volatile long fake;

    private static long realAt = -1, realStartTick;

    /** (01/12) tambem muda a hora do mundo do cliente (o LevelTimeMixin sozinho pode nao pegar: ai o ceu pulava de uma
     *  vez da noite pro dia). 'real' = a hora de verdade quando comecou; no fim volta para ela + o tempo que passou. */
    static void set(long t, long real) {
        var lvl = net.minecraft.client.Minecraft.getInstance().level;
        if (realAt < 0 && lvl != null) { realAt = real; realStartTick = lvl.getGameTime(); }
        fake = t;
        active = true;
        if (lvl != null) lvl.setDayTime(t);
    }

    static void clear() {
        if (!active) return;
        active = false;
        var lvl = net.minecraft.client.Minecraft.getInstance().level;
        if (lvl != null && realAt >= 0) lvl.setDayTime(realAt + Math.max(0, lvl.getGameTime() - realStartTick));
        realAt = -1;
    }
}
