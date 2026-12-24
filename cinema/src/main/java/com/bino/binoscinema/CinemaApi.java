package com.bino.binoscinema;

import com.bino.binoscinema.client.cam.CinemaApiImpl;

import java.util.function.BooleanSupplier;

// Para os outros mods do Bino (sem depender do Cinema+: chamam por reflexao se ele estiver instalado).
public final class CinemaApi {
    private CinemaApi() {}

    /** outro mod esta com uma cena de camera agora (o Christmas+ preenche): as cenas do Cinema+ nao comecam e a que estiver rodando para */
    public static BooleanSupplier sceneElsewhereFn = () -> false;

    /**
     * Teleporte com a camera do GTA: a camera sobe ate o ceu e so entao 'teleport' roda; no destino ela desce.
     * Devolve false (e roda 'teleport' na hora) se a camera de teleporte estiver desligada.
     */
    public static boolean riseThen(Runnable teleport) { return CinemaApiImpl.riseThen(teleport); }
}
