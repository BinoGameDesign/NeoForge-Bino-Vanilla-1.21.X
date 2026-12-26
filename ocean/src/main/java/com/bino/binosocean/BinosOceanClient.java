package com.bino.binosocean;

import net.neoforged.api.distmarker.Dist;
import net.neoforged.fml.ModContainer;
import net.neoforged.fml.common.Mod;
import net.neoforged.neoforge.client.gui.ConfigurationScreen;
import net.neoforged.neoforge.client.gui.IConfigScreenFactory;

// so no cliente: tela de opcoes do mod (Mods > Bino's Vanilla+ Ocean+ > Configurar)
@Mod(value = BinosOcean.MOD_ID, dist = Dist.CLIENT)
public class BinosOceanClient {
    public BinosOceanClient(ModContainer container) {
        container.registerExtensionPoint(IConfigScreenFactory.class, ConfigurationScreen::new);
    }
}
