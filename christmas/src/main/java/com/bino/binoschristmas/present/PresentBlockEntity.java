package com.bino.binoschristmas.present;

import com.bino.binoschristmas.ChristmasRegistry;
import net.minecraft.core.BlockPos;
import net.minecraft.core.HolderLookup;
import net.minecraft.core.component.DataComponentMap;
import net.minecraft.core.component.DataComponents;
import net.minecraft.core.particles.DustParticleOptions;
import net.minecraft.core.particles.ItemParticleOption;
import net.minecraft.core.particles.ParticleTypes;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.network.protocol.Packet;
import net.minecraft.network.protocol.game.ClientGamePacketListener;
import net.minecraft.network.protocol.game.ClientboundBlockEntityDataPacket;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.sounds.SoundSource;
import net.minecraft.world.entity.item.ItemEntity;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.item.component.ItemContainerContents;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.entity.BlockEntity;
import net.minecraft.world.level.block.state.BlockState;
import org.joml.Vector3f;

import java.util.List;

// Presente colocado no mundo: guarda 1 item, o embrulho, para onde esta virado (yaw 0-3) e se esta em pe (vertical).
public class PresentBlockEntity extends BlockEntity {
    public static final int OPEN_TICKS = 22;   // duracao da animacao de abrir

    ItemStack contents = ItemStack.EMPTY;
    Wrap wrap = Wrap.DEFAULT;
    int yaw;
    boolean vertical;
    // abrindo: servidor conta os ticks; cliente guarda quando comecou (para a animacao)
    int openTicks = -1;
    public long openStart = -1;
    // (13/12) para onde fica quem abriu (graus, 0 = +Z/sul, 90 = -X/oeste, como o yaw do jogo): a tampa cai para o
    // lado oposto e o item salta na direcao do jogador
    public int openToward = 0;

    public PresentBlockEntity(BlockPos pos, BlockState state) { super(ChristmasRegistry.PRESENT_BE.get(), pos, state); }

    public ItemStack contents() { return contents; }
    public Wrap wrap() { return wrap; }
    public int yaw() { return yaw; }
    public boolean vertical() { return vertical; }
    public boolean opening() { return openStart >= 0 || openTicks >= 0; }
    public PresentSize size() { return PresentSize.of(contents); }

    void changed() {
        setChanged();
        if (level != null && !level.isClientSide) level.sendBlockUpdated(worldPosition, getBlockState(), getBlockState(), 3);
    }

    void startOpening(net.minecraft.world.entity.player.Player player) {
        if (contents.isEmpty() || openTicks >= 0 || level == null) return;
        openTicks = 0;
        double dx = player.getX() - (worldPosition.getX() + 0.5), dz = player.getZ() - (worldPosition.getZ() + 0.5);
        openToward = Math.floorMod(Math.round((float) Math.toDegrees(Math.atan2(-dx, dz))), 360);
        level.blockEvent(worldPosition, getBlockState().getBlock(), 1, openToward);   // avisa os clientes: comeca a animacao
        level.playSound(null, worldPosition, SoundEvents.BOOK_PAGE_TURN, SoundSource.BLOCKS, 1f, 0.8f);
        level.playSound(null, worldPosition, SoundEvents.BUNDLE_DROP_CONTENTS, SoundSource.BLOCKS, 0.8f, 1.2f);
    }

    @Override
    public boolean triggerEvent(int id, int param) {
        if (id == 1) { if (level != null) openStart = level.getGameTime(); openToward = param; return true; }
        return super.triggerEvent(id, param);
    }

    public static void serverTick(Level level, BlockPos pos, BlockState st, PresentBlockEntity be) {
        if (be.openTicks < 0) return;
        if (++be.openTicks < OPEN_TICKS - 4) return;
        // fim da animacao: o item salta para fora, confete, e a caixa vira papel picado
        ServerLevel sl = (ServerLevel) level;
        double h = be.size().h / 16.0;
        ItemEntity it = new ItemEntity(level, pos.getX() + 0.5, pos.getY() + h + 0.1, pos.getZ() + 0.5, be.contents.copy());
        double rad = Math.toRadians(be.openToward);
        it.setDeltaMovement(-Math.sin(rad) * 0.14, 0.32, Math.cos(rad) * 0.14);   // salta para o jogador
        it.setDefaultPickUpDelay();
        level.addFreshEntity(it);
        for (int i = 0; i < 40; i++) {
            float r = sl.random.nextFloat(), g = sl.random.nextFloat(), b = sl.random.nextFloat();
            sl.sendParticles(new DustParticleOptions(new Vector3f(r, g, b), 0.9f), pos.getX() + 0.5, pos.getY() + h, pos.getZ() + 0.5, 1, 0.3, 0.2, 0.3, 0.2);
        }
        sl.sendParticles(new ItemParticleOption(ParticleTypes.ITEM, new ItemStack(Items.PAPER)), pos.getX() + 0.5, pos.getY() + h * 0.5, pos.getZ() + 0.5, 20, 0.3, 0.2, 0.3, 0.12);
        sl.sendParticles(ParticleTypes.FIREWORK, pos.getX() + 0.5, pos.getY() + h + 0.2, pos.getZ() + 0.5, 12, 0.2, 0.2, 0.2, 0.08);
        level.playSound(null, pos, SoundEvents.FIREWORK_ROCKET_TWINKLE, SoundSource.BLOCKS, 0.8f, 1.4f);
        level.playSound(null, pos, SoundEvents.PLAYER_LEVELUP, SoundSource.BLOCKS, 0.4f, 1.8f);
        be.contents = ItemStack.EMPTY;
        level.setBlock(pos, Blocks.AIR.defaultBlockState(), 3);
    }

    // ------------------------------------------------------------------ salvar e sincronizar

    @Override
    protected void saveAdditional(CompoundTag tag, HolderLookup.Provider reg) {
        super.saveAdditional(tag, reg);
        if (!contents.isEmpty()) tag.put("Item", contents.save(reg));
        Wrap.CODEC.encodeStart(net.minecraft.nbt.NbtOps.INSTANCE, wrap).result().ifPresent(t -> tag.put("Wrap", t));
        tag.putInt("Yaw", yaw);
        tag.putBoolean("Vertical", vertical);
    }

    @Override
    protected void loadAdditional(CompoundTag tag, HolderLookup.Provider reg) {
        super.loadAdditional(tag, reg);
        contents = tag.contains("Item") ? ItemStack.parseOptional(reg, tag.getCompound("Item")) : ItemStack.EMPTY;
        wrap = tag.contains("Wrap") ? Wrap.CODEC.parse(net.minecraft.nbt.NbtOps.INSTANCE, tag.get("Wrap")).result().orElse(Wrap.DEFAULT) : Wrap.DEFAULT;
        yaw = tag.getInt("Yaw") & 3;
        vertical = tag.getBoolean("Vertical");
    }

    @Override
    public CompoundTag getUpdateTag(HolderLookup.Provider reg) { return saveWithoutMetadata(reg); }

    @Override
    public Packet<ClientGamePacketListener> getUpdatePacket() { return ClientboundBlockEntityDataPacket.create(this); }

    // o item do presente leva junto o conteudo e o embrulho (quebrar e colocar de novo nao perde nada)
    @Override
    protected void applyImplicitComponents(DataComponentInput in) {
        super.applyImplicitComponents(in);
        ItemContainerContents c = in.getOrDefault(DataComponents.CONTAINER, ItemContainerContents.EMPTY);
        contents = c.copyOne();
        wrap = in.getOrDefault(ChristmasRegistry.WRAP.get(), Wrap.DEFAULT);
    }

    @Override
    protected void collectImplicitComponents(DataComponentMap.Builder b) {
        super.collectImplicitComponents(b);
        if (!contents.isEmpty()) b.set(DataComponents.CONTAINER, ItemContainerContents.fromItems(List.of(contents)));
        b.set(ChristmasRegistry.WRAP.get(), wrap);
    }
}
