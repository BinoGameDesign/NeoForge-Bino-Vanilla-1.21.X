package com.bino.binosmining;

import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.item.CreativeModeTabs;
import net.minecraft.world.item.Item;

//? if fabric {
/*import net.fabricmc.fabric.api.itemgroup.v1.ItemGroupEvents;
import net.minecraft.core.Registry;
import net.minecraft.core.registries.BuiltInRegistries;
*///?}

//? if forge {
/*import net.minecraftforge.event.BuildCreativeModeTabContentsEvent;
import net.minecraftforge.eventbus.api.IEventBus;
import net.minecraftforge.registries.DeferredRegister;
import net.minecraftforge.registries.ForgeRegistries;
import net.minecraftforge.registries.RegistryObject;
*///?}

//? if neoforge {
import net.neoforged.bus.api.IEventBus;
import net.neoforged.neoforge.event.BuildCreativeModeTabContentsEvent;
import net.neoforged.neoforge.registries.DeferredItem;
import net.neoforged.neoforge.registries.DeferredRegister;
//?}

import java.util.function.Supplier;

// Registros do Mining nos 3 loaders. Fase 0: so o rubi. (Na fase 1 entram todos os itens, blocos etc. do Mining.)
public final class MiningContent {
    private MiningContent() {}

    public static Supplier<Item> RUBI;

    //? if fabric {
    /*public static void registerFabric() {
        Item rubi = Registry.register(BuiltInRegistries.ITEM, id("rubi"), new Item(new Item.Properties()));
        RUBI = () -> rubi;
        ItemGroupEvents.modifyEntriesEvent(CreativeModeTabs.INGREDIENTS).register(entries -> entries.accept(rubi));
    }
    *///?}

    //? if forge {
    /*private static final DeferredRegister<Item> ITEMS = DeferredRegister.create(ForgeRegistries.ITEMS, BinosMining.MOD_ID);
    private static final RegistryObject<Item> RUBI_OBJ = ITEMS.register("rubi", () -> new Item(new Item.Properties()));

    public static void registerForge(IEventBus modBus) {
        RUBI = RUBI_OBJ;
        ITEMS.register(modBus);
        modBus.addListener(MiningContent::addToTabs);
    }

    private static void addToTabs(BuildCreativeModeTabContentsEvent e) {
        if (e.getTabKey() == CreativeModeTabs.INGREDIENTS) e.accept(RUBI_OBJ.get());
    }
    *///?}

    //? if neoforge {
    private static final DeferredRegister.Items ITEMS = DeferredRegister.createItems(BinosMining.MOD_ID);
    private static final DeferredItem<Item> RUBI_OBJ = ITEMS.register("rubi", () -> new Item(new Item.Properties()));

    public static void registerNeoForge(IEventBus modBus) {
        RUBI = RUBI_OBJ;
        ITEMS.register(modBus);
        modBus.addListener(MiningContent::addToTabs);
    }

    private static void addToTabs(BuildCreativeModeTabContentsEvent e) {
        if (e.getTabKey() == CreativeModeTabs.INGREDIENTS) e.accept(RUBI_OBJ.get());
    }
    //?}

    @SuppressWarnings({"deprecation", "removal"})
    public static ResourceLocation id(String path) {
        //? if <= 1.20.1 {
        /*return new ResourceLocation(BinosMining.MOD_ID, path);
        *///?} else {
        return ResourceLocation.fromNamespaceAndPath(BinosMining.MOD_ID, path);
        //?}
    }
}
