package com.bino.binoscinema;

import com.mojang.logging.LogUtils;
import net.neoforged.bus.api.IEventBus;
import net.neoforged.fml.ModContainer;
import net.neoforged.fml.common.Mod;
import net.neoforged.fml.config.ModConfig;
import org.slf4j.Logger;

// Bino's Vanilla+ Cinema+: efeitos de camera de cinema (so no cliente). Funciona sozinho.
//  - profundidade de campo (client/DepthOfField): foco automatico como o olho humano, bokeh, desfoque de perto
@Mod(BinosCinema.MOD_ID)
public class BinosCinema {
    public static final String MOD_ID = "binoscinema";
    public static final Logger LOGGER = LogUtils.getLogger();

    public BinosCinema(IEventBus modEventBus, ModContainer modContainer) {
        modContainer.registerConfig(ModConfig.Type.CLIENT, CinemaConfig.SPEC);
    }
}
