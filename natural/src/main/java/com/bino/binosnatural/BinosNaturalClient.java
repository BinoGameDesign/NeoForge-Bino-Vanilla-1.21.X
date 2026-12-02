package com.bino.binosnatural;

import net.neoforged.api.distmarker.Dist;
import net.neoforged.fml.ModContainer;
import net.neoforged.fml.common.Mod;
import net.neoforged.neoforge.client.gui.ConfigurationScreen;
import net.neoforged.neoforge.client.gui.IConfigScreenFactory;

// so no cliente: tela de opcoes do mod (Mods > Bino's Vanilla+ Natural+ > Configurar)
@Mod(value = BinosNatural.MOD_ID, dist = Dist.CLIENT)
public class BinosNaturalClient {
    public BinosNaturalClient(ModContainer container) {
        container.registerExtensionPoint(IConfigScreenFactory.class, ConfigurationScreen::new);
    }
}
