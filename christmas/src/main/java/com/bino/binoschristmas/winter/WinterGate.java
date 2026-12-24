package com.bino.binoschristmas.winter;

import net.neoforged.fml.ModList;

// Inverno (neve e nevasca melhores, vento, respiracao, tremedeira, pegadas, gelo no vidro, sinal de frio).
// O mesmo codigo existe no Christmas+ e no Natural+ (copiado por tools/winter/sync_winter.py).
// Com os dois mods instalados, so o do Christmas+ funciona (24/12: e o mais completo); o do Natural+ se desliga.
public final class WinterGate {
    private WinterGate() {}

    public static final String MODID = "binoschristmas";
    static final boolean OWNER = true;   // false na copia do Natural+

    private static Boolean active;

    public static boolean active() {
        if (active == null) active = OWNER || !ModList.get().isLoaded("binoschristmas");
        return active;
    }
}
