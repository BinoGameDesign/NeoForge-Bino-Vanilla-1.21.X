package com.bino.binosnatural.client.foliage;

import java.util.ArrayList;
import java.util.List;
import net.minecraft.client.renderer.RenderType;
import net.minecraft.client.renderer.block.model.BakedQuad;
import net.minecraft.client.resources.model.BakedModel;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.util.RandomSource;
import net.minecraft.world.level.BlockAndTintGetter;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.CropBlock;
import net.minecraft.world.level.block.DeadBushBlock;
import net.minecraft.world.level.block.DoublePlantBlock;
import net.minecraft.world.level.block.FlowerBlock;
import net.minecraft.world.level.block.MangrovePropaguleBlock;
import net.minecraft.world.level.block.SaplingBlock;
import net.minecraft.world.level.block.SmallDripleafBlock;
import net.minecraft.world.level.block.SweetBerryBushBlock;
import net.minecraft.world.level.block.TallGrassBlock;
import net.minecraft.world.level.block.TallSeagrassBlock;
import net.minecraft.world.level.block.state.BlockState;
import net.neoforged.neoforge.client.model.BakedModelWrapper;
import net.neoforged.neoforge.client.model.data.ModelData;
import net.neoforged.neoforge.client.model.data.ModelProperty;
import org.jetbrains.annotations.Nullable;

// Planta do jogo que balanca e deita (24/12). Perto da camera quem desenha a planta e' a folhagem (Foliage), entao o
// modelo fica vazio no terreno so ali; no resto do mundo e' o modelo de sempre (de textura, do gelo do Christmas+...).
final class SwayModel extends BakedModelWrapper<BakedModel> {
    private static final ModelProperty<Boolean> TAKEN = new ModelProperty<>();

    SwayModel(BakedModel base) { super(base); }

    /** plantas de talo que ficam no chao (as da agua, as deitadas, as penduradas e os cogumelos nao) */
    static boolean sways(Block b) {
        return (b instanceof TallGrassBlock || b instanceof FlowerBlock || b instanceof DoublePlantBlock || b instanceof CropBlock
                || b instanceof SaplingBlock || b instanceof DeadBushBlock || b instanceof SweetBerryBushBlock)
                && !(b instanceof MangrovePropaguleBlock) && !(b instanceof TallSeagrassBlock) && !(b instanceof SmallDripleafBlock);
    }

    @Override
    public ModelData getModelData(BlockAndTintGetter level, BlockPos pos, BlockState state, ModelData data) {
        ModelData d = super.getModelData(level, pos, state, data);
        return Foliage.taken(pos) ? d.derive().with(TAKEN, true).build() : d;
    }

    @Override
    public List<BakedQuad> getQuads(@Nullable BlockState state, @Nullable Direction side, RandomSource rand, ModelData data, @Nullable RenderType rt) {
        return data.has(TAKEN) ? List.of() : super.getQuads(state, side, rand, data, rt);
    }

    /** as faces de verdade, para a folhagem desenhar */
    List<BakedQuad> plant(BlockAndTintGetter level, BlockPos pos, BlockState state, RandomSource rand) {
        ModelData d = originalModel.getModelData(level, pos, state, ModelData.EMPTY);
        long seed = state.getSeed(pos);
        List<BakedQuad> out = new ArrayList<>();
        for (Direction side : Direction.values()) {
            rand.setSeed(seed);
            out.addAll(originalModel.getQuads(state, side, rand, d, null));
        }
        rand.setSeed(seed);
        out.addAll(originalModel.getQuads(state, null, rand, d, null));
        return out;
    }
}
