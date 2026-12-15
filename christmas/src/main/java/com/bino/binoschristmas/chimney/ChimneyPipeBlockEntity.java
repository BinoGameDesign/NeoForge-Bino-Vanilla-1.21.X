package com.bino.binoschristmas.chimney;

import com.bino.binoschristmas.ChristmasRegistry;
import net.minecraft.core.BlockPos;
import net.minecraft.core.HolderLookup;
import net.minecraft.core.registries.Registries;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.nbt.NbtUtils;
import net.minecraft.network.protocol.Packet;
import net.minecraft.network.protocol.game.ClientGamePacketListener;
import net.minecraft.network.protocol.game.ClientboundBlockEntityDataPacket;
import net.minecraft.world.level.block.entity.BlockEntity;
import net.minecraft.world.level.block.state.BlockState;
import net.neoforged.neoforge.client.model.data.ModelData;
import net.neoforged.neoforge.client.model.data.ModelProperty;
import org.jetbrains.annotations.Nullable;

// (15/12) Guarda o bloco que cobre o tubo (telhado em volta da chamine). Vai junto para o cliente, que redesenha.
public class ChimneyPipeBlockEntity extends BlockEntity {
    public static final ModelProperty<BlockState> COVER = new ModelProperty<>();
    @Nullable private BlockState cover;

    public ChimneyPipeBlockEntity(BlockPos pos, BlockState s) { super(ChristmasRegistry.CHIMNEY_PIPE_BE.get(), pos, s); }

    @Nullable public BlockState cover() { return cover; }

    public void setCover(@Nullable BlockState c) {
        cover = c;
        setChanged();
        if (level != null) level.sendBlockUpdated(worldPosition, getBlockState(), getBlockState(), 3);
    }

    @Override
    protected void saveAdditional(CompoundTag tag, HolderLookup.Provider reg) {
        super.saveAdditional(tag, reg);
        if (cover != null) tag.put("cover", NbtUtils.writeBlockState(cover));
    }

    @Override
    protected void loadAdditional(CompoundTag tag, HolderLookup.Provider reg) {
        super.loadAdditional(tag, reg);
        cover = tag.contains("cover") ? NbtUtils.readBlockState(reg.lookupOrThrow(Registries.BLOCK), tag.getCompound("cover")) : null;
        if (level != null && level.isClientSide) {
            requestModelDataUpdate();
            level.sendBlockUpdated(worldPosition, getBlockState(), getBlockState(), 8);
        }
    }

    @Override public CompoundTag getUpdateTag(HolderLookup.Provider reg) { return saveWithoutMetadata(reg); }
    @Nullable @Override public Packet<ClientGamePacketListener> getUpdatePacket() { return ClientboundBlockEntityDataPacket.create(this); }
    @Override public ModelData getModelData() { return cover == null ? ModelData.EMPTY : ModelData.builder().with(COVER, cover).build(); }
}
