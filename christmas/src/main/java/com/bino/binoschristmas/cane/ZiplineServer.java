package com.bino.binoschristmas.cane;

import com.bino.binoschristmas.BinosChristmas;
import com.bino.binoschristmas.cane.ChristmasPayloads.ZiplineSeen;
import com.bino.binoschristmas.mixin.ServerGamePacketListenerAccessor;
import net.minecraft.server.level.ServerPlayer;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.fml.common.EventBusSubscriber;
import net.neoforged.neoforge.event.entity.player.PlayerEvent;
import net.neoforged.neoforge.event.tick.PlayerTickEvent;
import net.neoforged.neoforge.network.PacketDistributor;

import java.util.HashSet;
import java.util.Set;
import java.util.UUID;

// Tirolesa no servidor: quem esta descendo nao toma dano de queda, nao e expulso por "voar" e os outros veem a pose.
// O movimento em si e feito no cliente (ZiplineClient), como o resto do movimento do jogador no Minecraft.
@EventBusSubscriber(modid = BinosChristmas.MOD_ID)
public final class ZiplineServer {
    private ZiplineServer() {}

    private static final Set<UUID> RIDING = new HashSet<>();

    public static void onState(ServerPlayer p, boolean on) {
        if (on && !(p.getMainHandItem().getItem() instanceof CandyCaneItem)) on = false;
        if (!on) p.noPhysics = false;
        if (on ? RIDING.add(p.getUUID()) : RIDING.remove(p.getUUID())) {
            PacketDistributor.sendToPlayersTrackingEntity(p, new ZiplineSeen(p.getId(), on));
            if (on) com.bino.binoschristmas.missions.Missions.award(p, com.bino.binoschristmas.missions.Missions.ZIPLINE);   // missao
        }
        p.fallDistance = 0;
    }

    @SubscribeEvent
    public static void onTick(PlayerTickEvent.Post e) {
        if (!(e.getEntity() instanceof ServerPlayer p) || !RIDING.contains(p.getUUID())) return;
        p.fallDistance = 0;
        p.noPhysics = true;   // o servidor aceita o jogador passando por dentro de cercas e blocos
        ((ServerGamePacketListenerAccessor) p.connection).binoschristmas$setAboveGroundTickCount(0);
        if (!(p.getMainHandItem().getItem() instanceof CandyCaneItem) || !p.isAlive()) onState(p, false);
    }

    @SubscribeEvent
    public static void onStartTracking(PlayerEvent.StartTracking e) {
        if (e.getTarget() instanceof ServerPlayer t && RIDING.contains(t.getUUID()) && e.getEntity() instanceof ServerPlayer sp)
            PacketDistributor.sendToPlayer(sp, new ZiplineSeen(t.getId(), true));
    }

    // descendo por dentro de um bloco nao sufoca
    @SubscribeEvent
    public static void onDamage(net.neoforged.neoforge.event.entity.living.LivingIncomingDamageEvent e) {
        if (e.getEntity() instanceof ServerPlayer p && RIDING.contains(p.getUUID())
                && e.getSource().is(net.minecraft.world.damagesource.DamageTypes.IN_WALL)) e.setCanceled(true);
    }

    @SubscribeEvent
    public static void onLogout(PlayerEvent.PlayerLoggedOutEvent e) { RIDING.remove(e.getEntity().getUUID()); }
}
