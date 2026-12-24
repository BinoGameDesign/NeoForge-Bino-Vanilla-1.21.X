package com.bino.binoschristmas;

import com.bino.binoschristmas.cane.ChristmasPayloads.CaneThrow;
import com.bino.binoschristmas.cane.ChristmasPayloads.GingerSync;
import com.bino.binoschristmas.cane.ChristmasPayloads.Zipline;
import com.bino.binoschristmas.cane.ChristmasPayloads.ZiplineSeen;
import com.bino.binoschristmas.cane.GingerServer;
import com.bino.binoschristmas.cane.ZiplineServer;
import net.minecraft.server.level.ServerPlayer;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.fml.common.EventBusSubscriber;
import net.neoforged.neoforge.network.event.RegisterPayloadHandlersEvent;
import net.neoforged.neoforge.network.registration.PayloadRegistrar;

@EventBusSubscriber(modid = BinosChristmas.MOD_ID)
public final class ChristmasNetwork {
    private ChristmasNetwork() {}

    @SubscribeEvent
    public static void register(RegisterPayloadHandlersEvent event) {
        PayloadRegistrar r = event.registrar("1");
        r.playToServer(com.bino.binoschristmas.krampus.KrampusEvents.Skip.TYPE, com.bino.binoschristmas.krampus.KrampusEvents.Skip.CODEC,
                (m, ctx) -> ctx.enqueueWork(() -> com.bino.binoschristmas.krampus.KrampusEvents.handleSkip((ServerPlayer) ctx.player(), m)));
        r.playToClient(com.bino.binoschristmas.krampus.KrampusEvents.Scene.TYPE, com.bino.binoschristmas.krampus.KrampusEvents.Scene.CODEC,
                (m, ctx) -> ctx.enqueueWork(() -> com.bino.binoschristmas.client.ClientBridge.krampusScene(m.id())));
        r.playToServer(com.bino.binoschristmas.missions.Secrets.HintRequest.TYPE, com.bino.binoschristmas.missions.Secrets.HintRequest.CODEC,
                (m, ctx) -> ctx.enqueueWork(() -> com.bino.binoschristmas.missions.Secrets.onHint((ServerPlayer) ctx.player(), m)));
        r.playToServer(CaneThrow.TYPE, CaneThrow.CODEC, (m, ctx) -> ctx.enqueueWork(() -> GingerServer.onThrow((ServerPlayer) ctx.player(), m)));
        r.playToServer(com.bino.binoschristmas.cane.ChristmasPayloads.CableClick.TYPE, com.bino.binoschristmas.cane.ChristmasPayloads.CableClick.CODEC,
                (m, ctx) -> ctx.enqueueWork(() -> com.bino.binoschristmas.lights.LightsServer.onCable((ServerPlayer) ctx.player(), m.knot(), m.link(), m.paint())));
        r.playToClient(com.bino.binoschristmas.cane.ChristmasPayloads.VillagerHat.TYPE, com.bino.binoschristmas.cane.ChristmasPayloads.VillagerHat.CODEC,
                (m, ctx) -> ctx.enqueueWork(() -> com.bino.binoschristmas.client.ClientBridge.villagerHat(m.id(), m.until())));
        r.playToServer(com.bino.binoschristmas.cane.ChristmasPayloads.SleighSwap.TYPE, com.bino.binoschristmas.cane.ChristmasPayloads.SleighSwap.CODEC,
                (m, ctx) -> ctx.enqueueWork(() -> { if (ctx.player().getVehicle() instanceof com.bino.binoschristmas.sleigh.SleighEntity s) s.swapSeat(ctx.player()); }));
        r.playToServer(Zipline.TYPE, Zipline.CODEC, (m, ctx) -> ctx.enqueueWork(() -> ZiplineServer.onState((ServerPlayer) ctx.player(), m.on())));
        r.playToClient(GingerSync.TYPE, GingerSync.CODEC, (m, ctx) -> ctx.enqueueWork(() -> com.bino.binoschristmas.client.ClientBridge.gingerSync(m)));
        r.playToClient(com.bino.binoschristmas.cane.ChristmasPayloads.RudolphSeen.TYPE, com.bino.binoschristmas.cane.ChristmasPayloads.RudolphSeen.CODEC,
                (m, ctx) -> ctx.enqueueWork(() -> com.bino.binoschristmas.client.ClientBridge.rudolphSeen(m.id())));
        r.playToClient(com.bino.binoschristmas.cane.ChristmasPayloads.TrustSync.TYPE, com.bino.binoschristmas.cane.ChristmasPayloads.TrustSync.CODEC,
                (m, ctx) -> ctx.enqueueWork(() -> com.bino.binoschristmas.client.ClientBridge.trust(m.id(), m.trust())));
        r.playToServer(com.bino.binoschristmas.cane.ChristmasPayloads.CaneAim.TYPE, com.bino.binoschristmas.cane.ChristmasPayloads.CaneAim.CODEC,
                (m, ctx) -> ctx.enqueueWork(() -> net.neoforged.neoforge.network.PacketDistributor.sendToPlayersTrackingEntity(ctx.player(),
                        new com.bino.binoschristmas.cane.ChristmasPayloads.CaneAimSeen(ctx.player().getId(), m.on()))));
        r.playToClient(com.bino.binoschristmas.cane.ChristmasPayloads.CaneAimSeen.TYPE, com.bino.binoschristmas.cane.ChristmasPayloads.CaneAimSeen.CODEC,
                (m, ctx) -> ctx.enqueueWork(() -> com.bino.binoschristmas.client.ClientBridge.caneAimSeen(m.id(), m.on())));
        r.playToServer(com.bino.binoschristmas.chimney.ChimneyBuild.Build.TYPE, com.bino.binoschristmas.chimney.ChimneyBuild.Build.CODEC,
                (m, ctx) -> ctx.enqueueWork(() -> com.bino.binoschristmas.chimney.ChimneyBuild.onBuild((ServerPlayer) ctx.player(), m)));
        r.playToServer(com.bino.binoschristmas.chimney.FireplaceFuel.Add.TYPE, com.bino.binoschristmas.chimney.FireplaceFuel.Add.CODEC,
                (m, ctx) -> ctx.enqueueWork(() -> com.bino.binoschristmas.chimney.FireplaceFuel.onAdd((ServerPlayer) ctx.player(), m)));
        r.playToServer(com.bino.binoschristmas.chimney.ChimneyBuild.Cancel.TYPE, com.bino.binoschristmas.chimney.ChimneyBuild.Cancel.CODEC,
                (m, ctx) -> ctx.enqueueWork(() -> com.bino.binoschristmas.chimney.ChimneyBuild.onCancel((ServerPlayer) ctx.player(), m)));
        r.playToClient(com.bino.binoschristmas.chimney.ChimneyBuild.PieceAnim.TYPE, com.bino.binoschristmas.chimney.ChimneyBuild.PieceAnim.CODEC,
                (m, ctx) -> ctx.enqueueWork(() -> com.bino.binoschristmas.client.chimney.ChimneyBricks.start(m)));
        r.playToClient(com.bino.binoschristmas.golem.Freeze.Sync.TYPE, com.bino.binoschristmas.golem.Freeze.Sync.CODEC,
                (m, ctx) -> ctx.enqueueWork(() -> com.bino.binoschristmas.client.golem.FreezeHud.sync(m)));
        r.playToClient(com.bino.binoschristmas.coat.SnowCoat.Sync.TYPE, com.bino.binoschristmas.coat.SnowCoat.Sync.CODEC,
                (m, ctx) -> ctx.enqueueWork(() -> com.bino.binoschristmas.client.coat.SnowCoatLayer.sync(m.id(), m.stages())));
        r.playToClient(com.bino.binoschristmas.missions.Missions.Scene.TYPE, com.bino.binoschristmas.missions.Missions.Scene.CODEC, (m, ctx) -> ctx.enqueueWork(() -> com.bino.binoschristmas.client.SantaNight.start(m.fire())));
        r.playToClient(ZiplineSeen.TYPE, ZiplineSeen.CODEC, (m, ctx) -> ctx.enqueueWork(() -> com.bino.binoschristmas.client.ClientBridge.ziplineSeen(m)));
    }
}
