package com.bino.binoschristmas.chimney;

import com.bino.binoschristmas.ChristmasRegistry;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.core.HolderLookup;
import net.minecraft.core.particles.ParticleTypes;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.nbt.ListTag;
import net.minecraft.nbt.Tag;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.sounds.SoundSource;
import net.minecraft.world.entity.item.ItemEntity;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.SnowLayerBlock;
import net.minecraft.world.level.block.entity.BlockEntity;
import net.minecraft.world.level.block.state.BlockState;

import java.util.ArrayList;
import java.util.List;

public class FireplaceBlockEntity extends BlockEntity {
    public static final int TICKS_PER_PLANK = 1800;             // (15/12) 1,5 min de fogo por tabua (antes 30 s)
    public static final int MAX_FUEL = 64 * TICKS_PER_PLANK;    // 96 min guardados no maximo

    private int fuel;
    private final List<ItemStack> queue = new ArrayList<>();    // presentes descendo a chamine
    private final List<Integer> eta = new ArrayList<>();

    public FireplaceBlockEntity(BlockPos pos, BlockState s) { super(ChristmasRegistry.FIREPLACE_BE.get(), pos, s); }

    public int addFuel(int planks) {
        int room = (MAX_FUEL - fuel) / TICKS_PER_PLANK;
        int n = Math.min(planks, room);
        if (n > 0) { fuel += n * TICKS_PER_PLANK; setChanged(); updateLit(); }
        return n;
    }
    public int fuelMinutes() { return (int) Math.ceil(fuel / 1200.0); }

    public void receive(ItemStack present, int ticks) { queue.add(present); eta.add(ticks); setChanged(); }

    public void dropQueued() {
        for (ItemStack s : queue) net.minecraft.world.Containers.dropItemStack(level, worldPosition.getX() + 0.5, worldPosition.getY() + 0.5, worldPosition.getZ() + 0.5, s);
        queue.clear(); eta.clear();
    }

    private void updateLit() {
        if (level == null) return;
        BlockState s = getBlockState();
        boolean lit = fuel > 0;
        if (s.getValue(FireplaceBlock.LIT) != lit) level.setBlock(worldPosition, s.setValue(FireplaceBlock.LIT, lit), 3);
    }

    public static void serverTick(Level level, BlockPos pos, BlockState s, FireplaceBlockEntity be) {
        if (be.fuel > 0) {
            be.fuel--;
            if (be.fuel == 0) { be.updateLit(); level.playSound(null, pos, SoundEvents.FIRE_EXTINGUISH, SoundSource.BLOCKS, 0.4f, 1.2f); }
            if (level.getGameTime() % 20 == 0) be.melt((ServerLevel) level);
            if (level.getGameTime() % 100 == 0) be.setChanged();
        }
        // presentes chegando: saem na frente da lareira, longe do fogo (nao queimam)
        for (int i = be.eta.size() - 1; i >= 0; i--) {
            int t = be.eta.get(i) - 1;
            if (t > 0) { be.eta.set(i, t); continue; }
            ItemStack present = be.queue.remove(i); be.eta.remove(i);
            Direction f = s.getValue(FireplaceBlock.FACING);
            double x = pos.getX() + 0.5 + f.getStepX() * 0.75, z = pos.getZ() + 0.5 + f.getStepZ() * 0.75;
            ItemEntity it = new ItemEntity(level, x, pos.getY() + 0.35, z, present, f.getStepX() * 0.12, 0.18, f.getStepZ() * 0.12);
            it.setDefaultPickUpDelay();
            level.addFreshEntity(it);
            level.playSound(null, pos, SoundEvents.BUNDLE_DROP_CONTENTS, SoundSource.BLOCKS, 0.9f, 1.1f);
            ((ServerLevel) level).sendParticles(ParticleTypes.LARGE_SMOKE, x, pos.getY() + 0.5, z, 8, 0.2, 0.2, 0.2, 0.01);
            be.setChanged();
        }
    }

    // derrete neve e gelo em volta (raio 5): algumas tentativas por segundo
    private void melt(ServerLevel level) {
        var r = level.random;
        for (int i = 0; i < 4; i++) {
            BlockPos p = worldPosition.offset(r.nextInt(11) - 5, r.nextInt(6) - 2, r.nextInt(11) - 5);
            BlockState st = level.getBlockState(p);
            if (st.is(Blocks.SNOW)) {
                int layers = st.getValue(SnowLayerBlock.LAYERS);
                level.setBlockAndUpdate(p, layers > 1 ? st.setValue(SnowLayerBlock.LAYERS, layers - 1) : Blocks.AIR.defaultBlockState());
            } else if (st.is(Blocks.ICE) || st.is(Blocks.FROSTED_ICE)) {
                level.setBlockAndUpdate(p, Blocks.WATER.defaultBlockState());
            } else if (st.is(Blocks.POWDER_SNOW)) {
                level.setBlockAndUpdate(p, Blocks.AIR.defaultBlockState());
            }
        }
    }

    @Override
    protected void saveAdditional(CompoundTag tag, HolderLookup.Provider reg) {
        super.saveAdditional(tag, reg);
        tag.putInt("Fuel", fuel);
        ListTag list = new ListTag();
        for (int i = 0; i < queue.size(); i++) {
            CompoundTag c = new CompoundTag();
            c.put("Item", queue.get(i).save(reg));
            c.putInt("Eta", eta.get(i));
            list.add(c);
        }
        tag.put("Queue", list);
    }

    @Override
    protected void loadAdditional(CompoundTag tag, HolderLookup.Provider reg) {
        super.loadAdditional(tag, reg);
        fuel = tag.getInt("Fuel");
        queue.clear(); eta.clear();
        for (Tag t : tag.getList("Queue", Tag.TAG_COMPOUND)) {
            CompoundTag c = (CompoundTag) t;
            ItemStack s = ItemStack.parse(reg, c.getCompound("Item")).orElse(ItemStack.EMPTY);
            if (!s.isEmpty()) { queue.add(s); eta.add(c.getInt("Eta")); }
        }
    }
}
