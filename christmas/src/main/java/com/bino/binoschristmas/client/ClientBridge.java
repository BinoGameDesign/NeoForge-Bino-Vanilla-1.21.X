package com.bino.binoschristmas.client;

import com.bino.binoschristmas.cane.ChristmasPayloads.GingerSync;
import com.bino.binoschristmas.cane.ChristmasPayloads.ZiplineSeen;

// Recebe as mensagens do servidor no cliente (fica separado para o servidor dedicado nunca carregar classes de cliente)
public final class ClientBridge {
    private ClientBridge() {}

    public static void gingerSync(GingerSync m) { GingerClient.sync(m.id(), m.ticks()); }

    public static void krampusScene(int id) { com.bino.binoschristmas.client.krampus.KrampusCinematic.start(id); }

    public static void rudolphSeen(int id) { com.bino.binoschristmas.client.reindeer.RudolphCinematic.start(id); }

    public static void trust(int id, int t) {
        var lvl = net.minecraft.client.Minecraft.getInstance().level;
        if (lvl != null && lvl.getEntity(id) instanceof com.bino.binoschristmas.reindeer.ReindeerEntity r) r.clientTrust = t;
    }

    public static void villagerHat(int id, long until) { com.bino.binoschristmas.hat.VillagerHatClient.set(id, until); }

    public static void ziplineSeen(ZiplineSeen m) { ZiplineClient.seen(m.id(), m.on()); }

    // (04/12) particulas do Snowstorm da bola doce: rastro no voo e explosao ao cair
    public static void candyTrail(net.minecraft.world.entity.Entity ball) {
        var em = com.bino.binoschristmas.client.snowstorm.Snowstorm.spawn("candy_trail", ball.position());
        if (em != null) em.follow(() -> ball.isAlive() ? ball.position().add(0, 0.2, 0) : null);
        net.minecraft.client.Minecraft.getInstance().getSoundManager().play(new CaneSounds.Flight(ball));   // (07/12) som do percurso
    }

    public static void caneAimSeen(int id, boolean on) { CaneClient.aimSeen(id, on); }

    public static void candyBurst(double x, double y, double z) {
        com.bino.binoschristmas.client.snowstorm.Snowstorm.spawn("candy_burst", new net.minecraft.world.phys.Vec3(x, y + 0.3, z));
        com.bino.binoschristmas.client.snowstorm.Snowstorm.spawnLater("candy_title", new net.minecraft.world.phys.Vec3(x, y, z), 14);   // "Sweet!" 5 blocos acima, 0,7 s depois
    }
}
