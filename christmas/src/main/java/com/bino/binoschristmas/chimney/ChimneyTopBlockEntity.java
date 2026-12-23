package com.bino.binoschristmas.chimney;

import com.bino.binoschristmas.ChristmasRegistry;
import net.minecraft.core.BlockPos;
import net.minecraft.world.entity.item.ItemEntity;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.entity.BlockEntity;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.phys.AABB;

// Topo da chamine: pega presentes jogados em cima e lembra quando o treno entregou (um presente por passada)
public class ChimneyTopBlockEntity extends BlockEntity {
    private long lastSleigh = -1000;
    public ChimneyTopBlockEntity(BlockPos pos, BlockState s) { super(ChristmasRegistry.CHIMNEY_TOP_BE.get(), pos, s); }

    public boolean readyForSleigh(long now) { return now - lastSleigh > 60; }   // 3 s entre entregas do treno
    public void sleighDelivered(long now) { lastSleigh = now; }

    public static void serverTick(Level level, BlockPos pos, BlockState s, ChimneyTopBlockEntity be) {
        if (level.getGameTime() % 4 != 0) return;
        AABB box = new AABB(pos.getX() + 0.1, pos.getY() + 0.7, pos.getZ() + 0.1, pos.getX() + 0.9, pos.getY() + 1.6, pos.getZ() + 0.9);
        for (ItemEntity it : level.getEntitiesOfClass(ItemEntity.class, box, e -> Chimney.isPresent(e.getItem()))) {
            if (Chimney.send(level, pos, it.getItem())) {
                if (it.getOwner() instanceof net.minecraft.server.level.ServerPlayer sp) com.bino.binoschristmas.missions.Missions.award(sp, com.bino.binoschristmas.missions.Missions.DELIVERY);   // missao
                it.getItem().shrink(1);
                if (it.getItem().isEmpty()) it.discard();
            }
        }
    }
}
