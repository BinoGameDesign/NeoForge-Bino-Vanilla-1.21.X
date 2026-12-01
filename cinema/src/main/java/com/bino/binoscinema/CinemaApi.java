package com.bino.binoscinema;

import com.bino.binoscinema.client.cam.CinemaApiImpl;

// Para os outros mods do Bino (sem depender do Cinema+: chamam por reflexao se ele estiver instalado).
public final class CinemaApi {
    private CinemaApi() {}

    /**
     * Teleporte com a camera do GTA: a camera sobe ate o ceu e so entao 'teleport' roda; no destino ela desce.
     * Devolve false (e roda 'teleport' na hora) se a camera de teleporte estiver desligada.
     */
    public static boolean riseThen(Runnable teleport) { return CinemaApiImpl.riseThen(teleport); }
}
