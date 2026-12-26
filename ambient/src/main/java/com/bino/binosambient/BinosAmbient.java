package com.bino.binosambient;

import net.neoforged.api.distmarker.Dist;
import net.neoforged.fml.ModContainer;
import net.neoforged.fml.common.Mod;
import net.neoforged.fml.config.ModConfig;
import net.neoforged.neoforge.client.gui.ConfigurationScreen;
import net.neoforged.neoforge.client.gui.IConfigScreenFactory;

// Bino's Vanilla+ Ambient+ (26/12): vida em volta do jogador. So no cliente, funciona sozinho.
// Nada aqui e' entidade do jogo: os bichos sao objetos nossos, que so existem perto da camera (client/Ambience).
//  Ambience = quem nasce, quem some e o desenho    Flock e Bird = bandos      Species = tabela dos passaros
//  Butterfly, Dragonfly, Fish, Tumbleweed = os outros bichos                  Motes = particulas soltas
//  Prints = pegadas    Soundscape = grilos e chamados distantes               Models = modelos (critters.json, de tools/ambient)
@Mod(value = BinosAmbient.MOD_ID, dist = Dist.CLIENT)
public class BinosAmbient {
    public static final String MOD_ID = "binosambient";

    public BinosAmbient(ModContainer container) {
        container.registerConfig(ModConfig.Type.CLIENT, AmbientConfig.SPEC);
        container.registerExtensionPoint(IConfigScreenFactory.class, ConfigurationScreen::new);
    }
}
