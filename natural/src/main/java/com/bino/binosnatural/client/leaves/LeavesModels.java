package com.bino.binosnatural.client.leaves;

import com.bino.binosnatural.BinosNatural;
import net.minecraft.client.renderer.block.BlockModelShaper;
import net.minecraft.client.resources.model.BakedModel;
import net.minecraft.client.resources.model.ModelResourceLocation;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.state.BlockState;
import net.neoforged.api.distmarker.Dist;
import net.neoforged.bus.api.EventPriority;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.fml.ModList;
import net.neoforged.fml.common.EventBusSubscriber;
import net.neoforged.neoforge.client.event.ModelEvent;

// (14/12) Folhas com cantos arredondados so onde a copa termina. O Christmas+ faz o mesmo: com os dois mods ligados,
// so o dele vale (nao embrulha duas vezes).
@EventBusSubscriber(modid = BinosNatural.MOD_ID, value = Dist.CLIENT, bus = EventBusSubscriber.Bus.MOD)
public final class LeavesModels {
    private LeavesModels() {}

    private static final Block[] LEAVES = {Blocks.OAK_LEAVES, Blocks.SPRUCE_LEAVES, Blocks.BIRCH_LEAVES, Blocks.JUNGLE_LEAVES,
            Blocks.ACACIA_LEAVES, Blocks.DARK_OAK_LEAVES, Blocks.MANGROVE_LEAVES, Blocks.CHERRY_LEAVES,
            Blocks.AZALEA_LEAVES, Blocks.FLOWERING_AZALEA_LEAVES};

    @SubscribeEvent(priority = EventPriority.LOW)
    public static void bake(ModelEvent.ModifyBakingResult e) {
        if (ModList.get().isLoaded("binoschristmas")) return;
        var models = e.getModels();
        for (Block b : LEAVES)
            for (BlockState st : b.getStateDefinition().getPossibleStates()) {
                ModelResourceLocation key = BlockModelShaper.stateToModelLocation(st);
                BakedModel m = models.get(key);
                if (m != null) models.put(key, new RoundedLeavesModel(m));
            }
    }
}
