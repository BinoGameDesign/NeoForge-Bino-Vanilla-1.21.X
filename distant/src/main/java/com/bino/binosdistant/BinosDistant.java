package com.bino.binosdistant;

import com.mojang.logging.LogUtils;
import net.neoforged.api.distmarker.Dist;
import net.neoforged.fml.ModContainer;
import net.neoforged.fml.common.Mod;
import net.neoforged.fml.config.ModConfig;
import net.neoforged.neoforge.client.gui.ConfigurationScreen;
import net.neoforged.neoforge.client.gui.IConfigScreenFactory;
import org.slf4j.Logger;

// Bino's Vanilla+ Distant+ (26/12): ver longe como o olho humano. So no cliente, funciona sozinho.
//  lod/    = os dados: colunas de blocos em 7 niveis de detalhe, guardadas no disco, e a estimativa do que ninguem visitou
//  client/ = LodWorld (quem trabalha em segundo plano), LodRenderer (o que desenhar) e Haze (a nevoa da visao humana)
@Mod(value = BinosDistant.MOD_ID, dist = Dist.CLIENT)
public class BinosDistant {
    public static final String MOD_ID = "binosdistant";
    public static final Logger LOGGER = LogUtils.getLogger();

    public BinosDistant(ModContainer container) {
        container.registerConfig(ModConfig.Type.CLIENT, DistantConfig.SPEC);
        container.registerExtensionPoint(IConfigScreenFactory.class, ConfigurationScreen::new);
    }
}
