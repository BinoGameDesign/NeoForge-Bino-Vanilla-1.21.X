package com.bino.binoscinema;

import net.neoforged.api.distmarker.Dist;
import net.neoforged.fml.ModContainer;
import net.neoforged.fml.common.Mod;
import net.neoforged.neoforge.client.gui.ConfigurationScreen;
import net.neoforged.neoforge.client.gui.IConfigScreenFactory;

// so no cliente: tela de opcoes do mod (Mods > Bino's Vanilla+ Cinema+ > Configurar)
@Mod(value = BinosCinema.MOD_ID, dist = Dist.CLIENT)
public class BinosCinemaClient {
    public BinosCinemaClient(ModContainer container) {
        container.registerExtensionPoint(IConfigScreenFactory.class, ConfigurationScreen::new);
    }
}
