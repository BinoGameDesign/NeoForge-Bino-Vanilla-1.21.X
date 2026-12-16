package com.bino.binoschristmas.client;

import com.bino.binoschristmas.BinosChristmas;
import com.bino.binoschristmas.ChristmasRegistry;
import net.minecraft.client.renderer.item.ItemProperties;
import net.minecraft.core.component.DataComponentType;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.item.ItemStack;
import net.neoforged.api.distmarker.Dist;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.fml.common.EventBusSubscriber;
import net.neoforged.fml.event.lifecycle.FMLClientSetupEvent;

// Skins da bengala doce forjada (16/12): a forja e a do Bino's Mining (pedras de forja na bigorna, +10% por nivel);
// o Christmas+ so le o nivel gravado no item (componente binosmining:forge_level), sem depender do Mining.
// +4 gelo, +7 ouro com laco de azevinho, +10 esmeralda e ouro com estrela. Icone: predicado binoschristmas:forge
// (nivel/10) nos overrides de models/item/candy_cane.json. Mao: bbmodel/candy_cane_3d_f{4,7,10}.
@EventBusSubscriber(modid = BinosChristmas.MOD_ID, value = Dist.CLIENT, bus = EventBusSubscriber.Bus.MOD)
public final class CaneSkins {
    private CaneSkins() {}
    private static final ResourceLocation FORGE = ResourceLocation.fromNamespaceAndPath("binosmining", "forge_level");

    public static int forgeLevel(ItemStack stack) {
        DataComponentType<?> t = BuiltInRegistries.DATA_COMPONENT_TYPE.get(FORGE);
        return t != null && stack.get(t) instanceof Integer i ? i : 0;
    }

    /** sufixo do modelo 3D para esse nivel ("" = bengala normal) */
    public static String skin(ItemStack stack) {
        int lv = forgeLevel(stack);
        return lv >= 10 ? "_f10" : lv >= 7 ? "_f7" : lv >= 4 ? "_f4" : "";
    }

    @SubscribeEvent
    public static void setup(FMLClientSetupEvent e) {
        e.enqueueWork(() -> ItemProperties.register(ChristmasRegistry.CANDY_CANE.get(), BinosChristmas.id("forge"),
                (stack, level, entity, seed) -> forgeLevel(stack) / 10f));
    }
}
