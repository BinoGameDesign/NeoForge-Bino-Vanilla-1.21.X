package com.bino.binoschristmas;

import com.mojang.logging.LogUtils;
import net.minecraft.resources.ResourceLocation;
import net.neoforged.bus.api.IEventBus;
import net.neoforged.fml.ModContainer;
import net.neoforged.fml.ModList;
import net.neoforged.fml.common.Mod;
import org.slf4j.Logger;

// Christmas+: mod de natal do Bino.
//   lights/  -> pisca-pisca (nos, cabo em catenaria, conexoes, tirolesa)
//   cane/    -> bengala doce (arma lendaria, habilidade da bola de biscoito, efeito biscoito de gengibre)
//   client/  -> desenho do cabo e das lampadas, mira da habilidade, tirolesa, biscoito, teclas
// Funciona sozinho. Com o Bino's Combat instalado, a bengala entra nos combos como espada (ela e uma SwordItem).
@Mod(BinosChristmas.MOD_ID)
public class BinosChristmas {
    public static final String MOD_ID = "binoschristmas";
    public static final Logger LOGGER = LogUtils.getLogger();

    public BinosChristmas(IEventBus modEventBus, ModContainer modContainer) {
        ChristmasRegistry.register(modEventBus);
        com.bino.binoschristmas.golem.GolemData.register(modEventBus);   // dados do Golem de Neve e do gelo das bolas de neve
        com.bino.binoschristmas.winter.Winter.register(modEventBus);   // inverno (desliga sozinho se o Natural+ estiver instalado)
        com.bino.binoschristmas.coat.SnowCoat.register(modEventBus);   // neve grudada no jogador
    }

    public static ResourceLocation id(String path) { return ResourceLocation.fromNamespaceAndPath(MOD_ID, path); }

    // o Combat cuida das teclas H/G/F para todas as armas; sem ele, o Christmas+ cuida so da bengala
    public static boolean combatLoaded() { return ModList.get().isLoaded("binoscombat"); }
}
