package com.bino.binosnatural.ocean;

// Valores lidos pelas threads que montam os chunks (por isso volatile). O cliente atualiza a cada quadro.
public final class OceanState {
    private OceanState() {}

    /** esconder a face de cima da agua do jogo no mar aberto (o mar novo esta sendo desenhado) */
    public static volatile boolean hideVanillaTop;
    public static volatile int seaLevel = 63;
}
