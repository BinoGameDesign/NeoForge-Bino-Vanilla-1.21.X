package com.bino.binosmining;

import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

//? if fabric {
/*import net.fabricmc.api.ModInitializer;
*///?}

//? if forge {
/*import net.minecraftforge.fml.common.Mod;
import net.minecraftforge.fml.javafmlmod.FMLJavaModLoadingContext;
*///?}

//? if neoforge {
import net.neoforged.bus.api.IEventBus;
import net.neoforged.fml.common.Mod;
//?}

// Bino's Mining - entrada do mod nos 3 loaders (multiloader, fase 0: so o rubi, para testar o build em todas as versoes).
// O codigo esta escrito do jeito do 1.21.1-neoforge (a versao de trabalho); as partes de outros loaders ficam
// comentadas e o Stonecutter liga/desliga sozinho em cada build.
//? if fabric {
/*public final class BinosMining implements ModInitializer {
*///?}
//? if forge || neoforge {
@Mod(BinosMining.MOD_ID)
public final class BinosMining {
//?}
    public static final String MOD_ID = "binosmining";
    public static final Logger LOGGER = LoggerFactory.getLogger(MOD_ID);

    //? if fabric {
    /*@Override
    public void onInitialize() {
        MiningContent.registerFabric();
        LOGGER.info("Bino's Mining (Fabric) iniciando");
    }
    *///?}

    //? if forge {
    /*@SuppressWarnings({"deprecation", "removal"})
    public BinosMining() {
        MiningContent.registerForge(FMLJavaModLoadingContext.get().getModEventBus());
        LOGGER.info("Bino's Mining (Forge) iniciando");
    }
    *///?}

    //? if neoforge {
    public BinosMining(IEventBus modBus) {
        MiningContent.registerNeoForge(modBus);
        LOGGER.info("Bino's Mining (NeoForge) iniciando");
    }
    //?}
}
