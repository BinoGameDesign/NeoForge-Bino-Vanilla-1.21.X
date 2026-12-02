package com.bino.binosvanillaplus.backpack;

import com.bino.binosvanillaplus.block.entity.ModBlockEntities;
import net.minecraft.core.BlockPos;
import net.minecraft.core.HolderLookup;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.network.Connection;
import net.minecraft.network.protocol.Packet;
import net.minecraft.network.protocol.game.ClientGamePacketListener;
import net.minecraft.network.protocol.game.ClientboundBlockEntityDataPacket;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.block.entity.BlockEntity;
import net.minecraft.world.level.block.state.BlockState;

// A mochila colocada no chao guarda o proprio item da mochila (com os itens dentro e a cor).
public class BackpackBlockEntity extends BlockEntity {
    private ItemStack pack = ItemStack.EMPTY;

    public BackpackBlockEntity(BlockPos pos, BlockState state) { super(ModBlockEntities.BACKPACK.get(), pos, state); }

    public ItemStack pack() { return pack; }

    public void setPack(ItemStack s) {
        pack = s.isEmpty() ? ItemStack.EMPTY : s.copyWithCount(1);
        setChanged();
        if (level != null && !level.isClientSide) level.sendBlockUpdated(worldPosition, getBlockState(), getBlockState(), 3);
    }

    // o cliente precisa da mochila para pintar o bloco na cor dela
    @Override
    public CompoundTag getUpdateTag(HolderLookup.Provider reg) { return saveWithoutMetadata(reg); }

    @Override
    public Packet<ClientGamePacketListener> getUpdatePacket() { return ClientboundBlockEntityDataPacket.create(this); }

    @Override
    public void onDataPacket(Connection net, ClientboundBlockEntityDataPacket pkt, HolderLookup.Provider reg) {
        super.onDataPacket(net, pkt, reg);
        if (level != null && level.isClientSide) level.sendBlockUpdated(worldPosition, getBlockState(), getBlockState(), 8);   // repinta
    }

    @Override
    protected void saveAdditional(CompoundTag tag, HolderLookup.Provider reg) {
        super.saveAdditional(tag, reg);
        if (!pack.isEmpty()) tag.put("pack", pack.save(reg));
    }

    @Override
    protected void loadAdditional(CompoundTag tag, HolderLookup.Provider reg) {
        super.loadAdditional(tag, reg);
        pack = tag.contains("pack") ? ItemStack.parseOptional(reg, tag.getCompound("pack")) : ItemStack.EMPTY;
    }
}
