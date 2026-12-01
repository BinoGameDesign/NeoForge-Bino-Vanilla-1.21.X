package com.bino.binoscinema.client.cam;

// Hora de mentira para o ceu durante o "tempo passando" ao dormir (so o que se ve: LevelTimeMixin devolve esta hora
// para o desenho do ceu/luz no cliente).
public final class TimeLapse {
    private TimeLapse() {}
    public static volatile boolean active;
    public static volatile long fake;

    static void set(long t) { fake = t; active = true; }
    static void clear() { active = false; }
}
