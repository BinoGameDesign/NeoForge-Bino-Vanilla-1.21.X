package com.bino.binoscinema.client.cam;

import net.minecraft.client.Minecraft;
import net.minecraft.client.server.IntegratedServer;

// Camera lenta de verdade ao morrer (30/11): so no mundo de um jogador (nao aberto para LAN), o servidor do proprio
// jogo roda mais devagar por ~1,6 s e volta ao ritmo de antes.
final class SlowMo {
    private SlowMo() {}

    private static long until;
    private static float old = 20f;
    private static boolean on;

    static void start(float seconds, float rate) {
        Minecraft mc = Minecraft.getInstance();
        IntegratedServer srv = mc.getSingleplayerServer();
        if (srv == null || srv.isPublished() || on) return;
        on = true;
        until = System.currentTimeMillis() + (long) (seconds * 1000);
        srv.execute(() -> {
            old = srv.tickRateManager().tickrate();
            srv.tickRateManager().setTickRate(rate);
        });
    }

    /** a cada tick do cliente: acabou o tempo? volta ao normal */
    static void tick() {
        if (!on || System.currentTimeMillis() < until) return;
        stop();
    }

    static void stop() {
        if (!on) return;
        on = false;
        IntegratedServer srv = Minecraft.getInstance().getSingleplayerServer();
        if (srv != null) { float back = old; srv.execute(() -> srv.tickRateManager().setTickRate(back)); }
    }
}
