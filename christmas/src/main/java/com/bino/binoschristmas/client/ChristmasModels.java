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

// Modelos 3D do Blockbench:
//   itens com icone 2D no inventario e 3D na mao: bengala doce, pisca-pisca. O 3D e o .bbmodel lido direto
//     (bbmodel/<nome>_3d.bbmodel, desenhado pelo BBItemRenderer); models/item/<nome>_3d.json so tem "parent: builtin/entity"
//     e a posicao (display). Copiar/atualizar: python3 tools/blockbench/christmas/sync_bbmodels.py
//   lampada do pisca-pisca: models/block/light_bulb.json (json do Bino, sem cubos girados)
//   no do pisca-pisca: bbmodel/lights_knot.bbmodel (cubos girados em qualquer angulo)
@EventBusSubscriber(modid = BinosChristmas.MOD_ID, value = Dist.CLIENT)
public final class ChristmasModels {
    private ChristmasModels() {}

    // folha decorada: o icone fica na layer1 (layer0 = blank.png), porque a layer0 recebe o verde de pinheiro do ClientSetup
    static final List<String> HELD = List.of("candy_cane", "christmas_lights", "fireplace", "christmas_leaves", "rudolph_skull");
    public static final ModelResourceLocation BULB = ModelResourceLocation.standalone(BinosChristmas.id("block/light_bulb"));

    static ModelResourceLocation solid(String n) { return ModelResourceLocation.standalone(BinosChristmas.id("item/" + n + "_3d")); }

    @SubscribeEvent
    public static void register(ModelEvent.RegisterAdditional e) {
        for (String n : HELD) e.register(solid(n));
        e.register(BULB);
    }

    // F3+T: le os .bbmodel e as particulas do Snowstorm de novo
    @SubscribeEvent
    public static void reload(net.neoforged.neoforge.client.event.RegisterClientReloadListenersEvent e) {
        e.registerReloadListener((net.minecraft.server.packs.resources.ResourceManagerReloadListener) rm -> {
            com.bino.binoschristmas.client.bb.BBModel.clearCache();
            com.bino.binoschristmas.client.snowstorm.Snowstorm.clearCache();
        });
    }

    @SubscribeEvent
    public static void bake(ModelEvent.ModifyBakingResult e) {
        Map<ModelResourceLocation, BakedModel> models = e.getModels();
        for (String n : HELD) {
            ModelResourceLocation key = ModelResourceLocation.inventory(BinosChristmas.id(n));
            BakedModel flat = models.get(key), solid = models.get(solid(n));
            if (flat != null && solid != null) models.put(key, new HeldItemModel(flat, solid));
        }
        // (14/12) folhas do jogo: cantos arredondados so onde a copa termina
        java.util.List<net.minecraft.world.level.block.Block> leaves = new java.util.ArrayList<>(java.util.List.of(LEAVES));
        leaves.add(com.bino.binoschristmas.ChristmasRegistry.CHRISTMAS_LEAVES.get());   // folha decorada (14/12)
        for (net.minecraft.world.level.block.Block b : leaves)
            for (net.minecraft.world.level.block.state.BlockState st : b.getStateDefinition().getPossibleStates()) {
                ModelResourceLocation key = net.minecraft.client.renderer.block.BlockModelShaper.stateToModelLocation(st);
                BakedModel m = models.get(key);
                if (m != null && !(m instanceof com.bino.binoschristmas.client.leaves.RoundedLeavesModel))
                    models.put(key, new com.bino.binoschristmas.client.leaves.RoundedLeavesModel(m));
            }
        // (15/12) tubo da chamine coberto por um bloco (telhado em volta)
        for (net.minecraft.world.level.block.state.BlockState st : com.bino.binoschristmas.ChristmasRegistry.CHIMNEY_PIPE.get().getStateDefinition().getPossibleStates()) {
            ModelResourceLocation key = net.minecraft.client.renderer.block.BlockModelShaper.stateToModelLocation(st);
            BakedModel m = models.get(key);
            if (m != null) models.put(key, new com.bino.binoschristmas.client.chimney.PipeCoverModel(m));
        }
        // (16/12) folhas caidas por cima da neve: neve do jogo + folhas levantadas
        for (net.minecraft.world.level.block.state.BlockState st : com.bino.binoschristmas.ChristmasRegistry.FALLEN_LEAVES.get().getStateDefinition().getPossibleStates()) {
            int n = st.getValue(com.bino.binoschristmas.leaves.FallenLeavesBlock.SNOW);
            if (n == 0) continue;
            ModelResourceLocation key = net.minecraft.client.renderer.block.BlockModelShaper.stateToModelLocation(st);
            net.minecraft.world.level.block.state.BlockState snowSt = net.minecraft.world.level.block.Blocks.SNOW.defaultBlockState()
                    .setValue(net.minecraft.world.level.block.SnowLayerBlock.LAYERS, n);
            BakedModel fallen = models.get(key), snowModel = models.get(net.minecraft.client.renderer.block.BlockModelShaper.stateToModelLocation(snowSt));
            if (fallen != null && snowModel != null) models.put(key, new com.bino.binoschristmas.client.leaves.LeavesOnSnowModel(fallen, snowModel, snowSt, n));
        }
        // (16/12) neve na lateral de todo bloco cheio com neve em cima (como a grama com neve)
        com.bino.binoschristmas.client.frost.SnowSideModel.reset();
        for (net.minecraft.world.level.block.Block b : net.minecraft.core.registries.BuiltInRegistries.BLOCK) {
            if (b == net.minecraft.world.level.block.Blocks.SNOW_BLOCK || b == net.minecraft.world.level.block.Blocks.POWDER_SNOW || b == com.bino.binoschristmas.ChristmasRegistry.DRIFT_SNOW.get()) continue;
            for (net.minecraft.world.level.block.state.BlockState st : b.getStateDefinition().getPossibleStates()) {
                if (st.hasProperty(net.minecraft.world.level.block.state.properties.BlockStateProperties.SNOWY)) continue;   // grama, podzol, micelio: ja tem
                if (!st.isSolidRender(net.minecraft.world.level.EmptyBlockGetter.INSTANCE, net.minecraft.core.BlockPos.ZERO)) continue;
                if (!st.isCollisionShapeFullBlock(net.minecraft.world.level.EmptyBlockGetter.INSTANCE, net.minecraft.core.BlockPos.ZERO)) continue;
                ModelResourceLocation key = net.minecraft.client.renderer.block.BlockModelShaper.stateToModelLocation(st);
                BakedModel m = models.get(key);
                if (m == null || m instanceof com.bino.binoschristmas.client.frost.SnowSideModel || m.getClass() != net.minecraft.client.resources.model.SimpleBakedModel.class
                        && !(m instanceof net.minecraft.client.resources.model.MultiPartBakedModel) && !(m instanceof net.minecraft.client.resources.model.WeightedBakedModel)) continue;
                models.put(key, new com.bino.binoschristmas.client.frost.SnowSideModel(m));
            }
        }
        com.bino.binoschristmas.client.frost.SnowEdgeModel.clearDrifts();
        // (14/12) neve conectada: borda de neve por cima do chao vizinho
        for (net.minecraft.world.level.block.Block b : new net.minecraft.world.level.block.Block[]{net.minecraft.world.level.block.Blocks.SNOW, net.minecraft.world.level.block.Blocks.SNOW_BLOCK, com.bino.binoschristmas.ChristmasRegistry.DRIFT_SNOW.get()})
            for (net.minecraft.world.level.block.state.BlockState st : b.getStateDefinition().getPossibleStates()) {
                ModelResourceLocation key = net.minecraft.client.renderer.block.BlockModelShaper.stateToModelLocation(st);
                BakedModel m = models.get(key);
                if (m != null && !(m instanceof com.bino.binoschristmas.client.frost.SnowEdgeModel))
                    models.put(key, new com.bino.binoschristmas.client.frost.SnowEdgeModel(m, b != net.minecraft.world.level.block.Blocks.SNOW));
            }
        // (14/12) gelo na nevasca: folhas e plantas (tudo que e folha ou "arbusto" do jogo: flores, mudas, grama, plantacoes...)
        for (net.minecraft.world.level.block.Block b : net.minecraft.core.registries.BuiltInRegistries.BLOCK) {
            if (!(b instanceof net.minecraft.world.level.block.LeavesBlock) && !(b instanceof net.minecraft.world.level.block.BushBlock)) continue;
            for (net.minecraft.world.level.block.state.BlockState st : b.getStateDefinition().getPossibleStates()) {
                ModelResourceLocation key = net.minecraft.client.renderer.block.BlockModelShaper.stateToModelLocation(st);
                BakedModel m = models.get(key);
                if (m != null && !(m instanceof com.bino.binoschristmas.client.frost.FrostModel))
                    models.put(key, new com.bino.binoschristmas.client.frost.FrostModel(m));
            }
        }
    }

    private static final net.minecraft.world.level.block.Block[] LEAVES = {
            net.minecraft.world.level.block.Blocks.OAK_LEAVES, net.minecraft.world.level.block.Blocks.SPRUCE_LEAVES,
            net.minecraft.world.level.block.Blocks.BIRCH_LEAVES, net.minecraft.world.level.block.Blocks.JUNGLE_LEAVES,
            net.minecraft.world.level.block.Blocks.ACACIA_LEAVES, net.minecraft.world.level.block.Blocks.DARK_OAK_LEAVES,
            net.minecraft.world.level.block.Blocks.MANGROVE_LEAVES, net.minecraft.world.level.block.Blocks.CHERRY_LEAVES,
            net.minecraft.world.level.block.Blocks.AZALEA_LEAVES, net.minecraft.world.level.block.Blocks.FLOWERING_AZALEA_LEAVES};

    // modelo pronto (ou null se faltar: quem chama desenha o cubinho antigo)
    public static BakedModel get(ModelResourceLocation id) {
        BakedModel m = Minecraft.getInstance().getModelManager().getModel(id);
        return m == Minecraft.getInstance().getModelManager().getMissingModel() ? null : m;
    }
}
