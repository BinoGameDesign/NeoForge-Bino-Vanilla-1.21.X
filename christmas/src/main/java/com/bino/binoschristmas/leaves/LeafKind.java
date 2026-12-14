package com.bino.binoschristmas.leaves;

import net.minecraft.util.StringRepresentable;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.Blocks;
import org.jetbrains.annotations.Nullable;

// (14/12) de que arvore vieram as folhas caidas (so muda a cor). Cerejeira fica de fora: o jogo ja tem as petalas.
public enum LeafKind implements StringRepresentable {
    OAK, SPRUCE, BIRCH, JUNGLE, ACACIA, DARK_OAK, MANGROVE, AZALEA;

    @Override public String getSerializedName() { return name().toLowerCase(java.util.Locale.ROOT); }

    @Nullable
    public static LeafKind of(Block b) {
        if (b == Blocks.OAK_LEAVES) return OAK;
        if (b == Blocks.SPRUCE_LEAVES) return SPRUCE;
        if (b == Blocks.BIRCH_LEAVES) return BIRCH;
        if (b == Blocks.JUNGLE_LEAVES) return JUNGLE;
        if (b == Blocks.ACACIA_LEAVES) return ACACIA;
        if (b == Blocks.DARK_OAK_LEAVES) return DARK_OAK;
        if (b == Blocks.MANGROVE_LEAVES) return MANGROVE;
        if (b == Blocks.AZALEA_LEAVES || b == Blocks.FLOWERING_AZALEA_LEAVES) return AZALEA;
        return null;
    }
}
