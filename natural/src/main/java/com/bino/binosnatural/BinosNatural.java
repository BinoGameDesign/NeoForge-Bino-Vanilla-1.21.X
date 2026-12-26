package com.bino.binosnatural;

import com.bino.binosnatural.blend.Blends;
import com.bino.binosnatural.water.BankStyle;
import com.bino.binosnatural.water.Currents;
import com.bino.binosnatural.water.Waterways;
import com.mojang.logging.LogUtils;
import net.neoforged.bus.api.IEventBus;
import net.neoforged.fml.ModContainer;
import net.neoforged.fml.common.Mod;
import net.neoforged.fml.config.ModConfig;
import net.neoforged.neoforge.network.event.RegisterPayloadHandlersEvent;
import net.neoforged.neoforge.registries.DataPackRegistryEvent;
import org.slf4j.Logger;

// Bino's Vanilla+ Natural+ (02/12): natureza viva. Funciona sozinho; precisa estar no servidor e no cliente
// (os riachos nascem no servidor e a correnteza vai para o cliente). O mar saiu daqui para o Ocean+ em 26/12.
//  blend = pincel de transicao entre blocos naturais
//  client/foliage = grama 3D   client/AnimeSky = ceu   water = riachos, lagos e correnteza   winter = inverno   Relief = relevo por bioma
@Mod(BinosNatural.MOD_ID)
public class BinosNatural {
    public static final String MOD_ID = "binosnatural";
    public static final Logger LOGGER = LogUtils.getLogger();

    public BinosNatural(IEventBus modEventBus, ModContainer modContainer) {
        NaturalParticles.PARTICLES.register(modEventBus);
        Waterways.FEATURES.register(modEventBus);
        Currents.ATTACHMENTS.register(modEventBus);
        Blends.register(modEventBus);
        modEventBus.addListener(Relief::addPack);
        modEventBus.addListener((DataPackRegistryEvent.NewRegistry e) -> e.dataPackRegistry(BankStyle.KEY, BankStyle.CODEC));
        modEventBus.addListener((RegisterPayloadHandlersEvent e) -> e.registrar("1").playToClient(Currents.Packet.TYPE, Currents.Packet.CODEC,
                (p, ctx) -> com.bino.binosnatural.client.water.WaterFx.receive(p))
                .playToClient(Blends.Packet.TYPE, Blends.Packet.CODEC, (p, ctx) -> com.bino.binosnatural.client.blend.BlendModel.receive(p)));
        com.bino.binosnatural.winter.Winter.register(modEventBus);   // inverno (copia do Christmas+ por tools/winter/sync_winter.py)
        modContainer.registerConfig(ModConfig.Type.COMMON, NaturalConfig.COMMON_SPEC);
        modContainer.registerConfig(ModConfig.Type.CLIENT, NaturalConfig.CLIENT_SPEC);
    }
}
