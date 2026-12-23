package com.bino.binoschristmas.golem;

// Estado do golem que o cliente precisa ver (sincronizado pelo proprio jogo, via mixin no SnowGolem).
public interface GolemDuck {
    int SLEEPING = 1, SENTINEL = 2, VILLAGE = 4, FED = 8, EVIL = 16;

    byte binos$state();
    void binos$setState(byte s);

    static boolean has(Object g, int flag) { return g instanceof GolemDuck d && (d.binos$state() & flag) != 0; }
    static void set(Object g, int flag, boolean on) {
        if (!(g instanceof GolemDuck d)) return;
        byte s = d.binos$state();
        byte n = (byte) (on ? s | flag : s & ~flag);
        if (n != s) d.binos$setState(n);
    }
}
