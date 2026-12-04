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

@EventBusSubscriber(modid = BinosChristmas.MOD_ID, bus = EventBusSubscriber.Bus.MOD)
public final class ChristmasNetwork {
    private ChristmasNetwork() {}

    @SubscribeEvent
    public static void register(RegisterPayloadHandlersEvent event) {
        PayloadRegistrar r = event.registrar("1");
        r.playToServer(CaneThrow.TYPE, CaneThrow.CODEC, (m, ctx) -> ctx.enqueueWork(() -> GingerServer.onThrow((ServerPlayer) ctx.player(), m)));
        r.playToServer(com.bino.binoschristmas.cane.ChristmasPayloads.CableClick.TYPE, com.bino.binoschristmas.cane.ChristmasPayloads.CableClick.CODEC,
                (m, ctx) -> ctx.enqueueWork(() -> com.bino.binoschristmas.lights.LightsServer.onCable((ServerPlayer) ctx.player(), m.knot(), m.link(), m.paint())));
        r.playToServer(com.bino.binoschristmas.cane.ChristmasPayloads.WrapPresent.TYPE, com.bino.binoschristmas.cane.ChristmasPayloads.WrapPresent.CODEC,
                (m, ctx) -> ctx.enqueueWork(() -> com.bino.binoschristmas.present.PresentServer.apply((ServerPlayer) ctx.player(),
                        m.offhand() ? net.minecraft.world.InteractionHand.OFF_HAND : net.minecraft.world.InteractionHand.MAIN_HAND, m.wrap())));
        r.playToServer(Zipline.TYPE, Zipline.CODEC, (m, ctx) -> ctx.enqueueWork(() -> ZiplineServer.onState((ServerPlayer) ctx.player(), m.on())));
        r.playToClient(GingerSync.TYPE, GingerSync.CODEC, (m, ctx) -> ctx.enqueueWork(() -> com.bino.binoschristmas.client.ClientBridge.gingerSync(m)));
        r.playToClient(com.bino.binoschristmas.cane.ChristmasPayloads.RudolphSeen.TYPE, com.bino.binoschristmas.cane.ChristmasPayloads.RudolphSeen.CODEC,
                (m, ctx) -> ctx.enqueueWork(() -> com.bino.binoschristmas.client.ClientBridge.rudolphSeen(m.id())));
        r.playToClient(com.bino.binoschristmas.cane.ChristmasPayloads.TrustSync.TYPE, com.bino.binoschristmas.cane.ChristmasPayloads.TrustSync.CODEC,
                (m, ctx) -> ctx.enqueueWork(() -> com.bino.binoschristmas.client.ClientBridge.trust(m.id(), m.trust())));
        r.playToClient(ZiplineSeen.TYPE, ZiplineSeen.CODEC, (m, ctx) -> ctx.enqueueWork(() -> com.bino.binoschristmas.client.ClientBridge.ziplineSeen(m)));
    }
}
