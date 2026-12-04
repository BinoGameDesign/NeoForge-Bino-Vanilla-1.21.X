package com.bino.binoschristmas.client;

import com.bino.binoschristmas.BinosChristmas;
import net.minecraft.client.Minecraft;
import net.minecraft.client.resources.model.BakedModel;
import net.minecraft.client.resources.model.ModelResourceLocation;
import net.neoforged.api.distmarker.Dist;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.fml.common.EventBusSubscriber;
import net.neoforged.neoforge.client.event.ModelEvent;

import java.util.List;
import java.util.Map;

// Modelos 3D do Blockbench (formato Java Block/Item; gerados por tools/blockbench/christmas/gen_item_models.py):
//   itens com icone 2D no inventario e 3D na mao: bengala doce, pisca-pisca (models/item/<nome>_3d.json)
//   pecas desenhadas pelo LightsKnotRenderer: a lampada (models/block/light_bulb.json) e o no (models/block/lights_knot.json)
@EventBusSubscriber(modid = BinosChristmas.MOD_ID, value = Dist.CLIENT, bus = EventBusSubscriber.Bus.MOD)
public final class ChristmasModels {
    private ChristmasModels() {}

    static final List<String> HELD = List.of("candy_cane", "christmas_lights");
    public static final ModelResourceLocation BULB = ModelResourceLocation.standalone(BinosChristmas.id("block/light_bulb"));
    public static final ModelResourceLocation KNOT = ModelResourceLocation.standalone(BinosChristmas.id("block/lights_knot"));

    static ModelResourceLocation solid(String n) { return ModelResourceLocation.standalone(BinosChristmas.id("item/" + n + "_3d")); }

    @SubscribeEvent
    public static void register(ModelEvent.RegisterAdditional e) {
        for (String n : HELD) e.register(solid(n));
        e.register(BULB);
        e.register(KNOT);
    }

    @SubscribeEvent
    public static void bake(ModelEvent.ModifyBakingResult e) {
        Map<ModelResourceLocation, BakedModel> models = e.getModels();
        for (String n : HELD) {
            ModelResourceLocation key = ModelResourceLocation.inventory(BinosChristmas.id(n));
            BakedModel flat = models.get(key), solid = models.get(solid(n));
            if (flat != null && solid != null) models.put(key, new HeldItemModel(flat, solid));
        }
    }

    // modelo pronto (ou null se faltar: quem chama desenha o cubinho antigo)
    public static BakedModel get(ModelResourceLocation id) {
        BakedModel m = Minecraft.getInstance().getModelManager().getModel(id);
        return m == Minecraft.getInstance().getModelManager().getMissingModel() ? null : m;
    }
}
