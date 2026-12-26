package com.bino.binosocean;

import com.mojang.logging.LogUtils;
import net.neoforged.bus.api.IEventBus;
import net.neoforged.fml.ModContainer;
import net.neoforged.fml.common.Mod;
import net.neoforged.fml.config.ModConfig;
import org.slf4j.Logger;

// Bino's Vanilla+ Ocean+: o mar, tirado do Natural+ em 26/12. Funciona sozinho; precisa estar no servidor e no cliente
// (as ondas mexem nos barcos e nos itens, e os dois lados calculam a mesma onda).
//  ocean/Waves = a "formula do mar"; client/OceanRenderer = o desenho; ocean/OceanPhysics = quem boia.
@Mod(BinosOcean.MOD_ID)
public class BinosOcean {
    public static final String MOD_ID = "binosocean";
    public static final Logger LOGGER = LogUtils.getLogger();

    public BinosOcean(IEventBus modEventBus, ModContainer modContainer) {
        OceanParticles.PARTICLES.register(modEventBus);
        modContainer.registerConfig(ModConfig.Type.COMMON, OceanConfig.COMMON_SPEC);
        modContainer.registerConfig(ModConfig.Type.CLIENT, OceanConfig.CLIENT_SPEC);
    }
}
