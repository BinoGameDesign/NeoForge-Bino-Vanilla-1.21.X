package com.bino.binosnatural;

import com.mojang.logging.LogUtils;
import net.neoforged.bus.api.IEventBus;
import net.neoforged.fml.ModContainer;
import net.neoforged.fml.common.Mod;
import net.neoforged.fml.config.ModConfig;
import org.slf4j.Logger;

// Bino's Vanilla+ Natural+ (02/12): natureza viva. Funciona sozinho; precisa estar no servidor e no cliente
// (as ondas mexem nos barcos e em quem boia, e os dois lados calculam a mesma onda).
//  Etapa 1: o mar (ocean/Waves = a "formula do mar"; client/OceanRenderer = o desenho; ocean/OceanPhysics = quem boia).
//  Proximas etapas (ver claude/natural-mod.md): costa e areia molhada, rastros, embaixo d'agua, sons, rios novos.
@Mod(BinosNatural.MOD_ID)
public class BinosNatural {
    public static final String MOD_ID = "binosnatural";
    public static final Logger LOGGER = LogUtils.getLogger();

    public BinosNatural(IEventBus modEventBus, ModContainer modContainer) {
        NaturalParticles.PARTICLES.register(modEventBus);
        com.bino.binosnatural.winter.Winter.register(modEventBus);   // inverno (copia do Christmas+ por tools/winter/sync_winter.py)
        modContainer.registerConfig(ModConfig.Type.COMMON, NaturalConfig.COMMON_SPEC);
        modContainer.registerConfig(ModConfig.Type.CLIENT, NaturalConfig.CLIENT_SPEC);
    }
}
