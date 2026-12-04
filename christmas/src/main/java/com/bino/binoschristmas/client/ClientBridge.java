package com.bino.binoschristmas.client;

import com.bino.binoschristmas.cane.ChristmasPayloads.GingerSync;
import com.bino.binoschristmas.cane.ChristmasPayloads.ZiplineSeen;

// Recebe as mensagens do servidor no cliente (fica separado para o servidor dedicado nunca carregar classes de cliente)
public final class ClientBridge {
    private ClientBridge() {}

    public static void gingerSync(GingerSync m) { GingerClient.sync(m.id(), m.ticks()); }

    public static void rudolphSeen(int id) { com.bino.binoschristmas.client.reindeer.RudolphCinematic.start(id); }

    public static void trust(int id, int t) {
        var lvl = net.minecraft.client.Minecraft.getInstance().level;
        if (lvl != null && lvl.getEntity(id) instanceof com.bino.binoschristmas.reindeer.ReindeerEntity r) r.clientTrust = t;
    }

    public static void villagerHat(int id, long until) { com.bino.binoschristmas.hat.VillagerHatClient.set(id, until); }

    public static void ziplineSeen(ZiplineSeen m) { ZiplineClient.seen(m.id(), m.on()); }
}
