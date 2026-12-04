package com.bino.binosnatural.winter;

import net.neoforged.fml.ModList;

// Inverno (neve e nevasca melhores, vento, respiracao, tremedeira, pegadas, gelo no vidro, sinal de frio).
// O mesmo codigo existe no Christmas+ e no Natural+ (copiado por tools/winter/sync_winter.py).
// Com os dois mods instalados, so o do Natural+ funciona (OWNER = true la); o do Christmas+ se desliga.
public final class WinterGate {
    private WinterGate() {}

    public static final String MODID = "binosnatural";
    static final boolean OWNER = true;   // Natural+: o inverno daqui sempre funciona

    private static Boolean active;

    public static boolean active() {
        if (active == null) active = OWNER || !ModList.get().isLoaded("binosnatural");
        return active;
    }
}
