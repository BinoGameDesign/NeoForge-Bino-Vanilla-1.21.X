package com.bino.binoschristmas.chimney;

import com.bino.binoschristmas.ChristmasRegistry;
import net.minecraft.core.BlockPos;
import net.minecraft.core.particles.ParticleTypes;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.sounds.SoundSource;
import net.minecraft.world.Container;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.Level;
import org.jetbrains.annotations.Nullable;

// (08/12) Chamine de Natal: lareira (entrada, embaixo) + tubos + topo (saida, no telhado).
//  - so funciona ligada: do topo para baixo, so tubos, e a lareira logo embaixo do ultimo tubo (ate 48 tubos);
//  - presentes entram pelo topo (clique com o presente, presente jogado em cima ou o treno passando) e saem na frente
//    da lareira; o caminho contrario nao existe;
//  - a lareira acesa (tabuas) esquenta, derrete neve e gelo em volta e solta fumaca pelo topo.
public final class Chimney {
    private Chimney() {}
    public static final int MAX_PIPES = 48;

    /** lareira ligada a este topo, ou null se a chamine esta quebrada no meio */
    @Nullable
    public static BlockPos fireplaceBelow(Level level, BlockPos top) {
        BlockPos.MutableBlockPos p = top.mutable();
        for (int i = 0; i <= MAX_PIPES; i++) {
            p.move(0, -1, 0);
            var s = level.getBlockState(p);
            if (s.is(ChristmasRegistry.FIREPLACE.get())) return p.immutable();
            if (!s.is(ChristmasRegistry.CHIMNEY_PIPE.get())) return null;
        }
        return null;
    }

    public static boolean isPresent(ItemStack s) { return !s.isEmpty() && s.is(ChristmasRegistry.PRESENT_ITEM.get()); }

    /** manda um presente pelo topo; devolve false se a chamine nao esta ligada */
    public static boolean send(Level level, BlockPos top, ItemStack present) {
        BlockPos fp = fireplaceBelow(level, top);
        if (fp == null || !(level.getBlockEntity(fp) instanceof FireplaceBlockEntity fire)) return false;
        fire.receive(present.copyWithCount(1), 10 + (top.getY() - fp.getY()) * 3);
        level.playSound(null, top, SoundEvents.BUNDLE_INSERT, SoundSource.BLOCKS, 0.9f, 0.8f);
        if (level instanceof ServerLevel sl)
            sl.sendParticles(ParticleTypes.CLOUD, top.getX() + 0.5, top.getY() + 1.05, top.getZ() + 0.5, 6, 0.2, 0.05, 0.2, 0.01);
        return true;
    }

    /** treno passando por cima: tira o primeiro presente do bau (na ordem) e manda chamine abaixo */
    /** devolve true se entregou um presente */
    public static boolean sleighPass(Level level, BlockPos under, Container chest) {
        int slot = -1;
        for (int i = 0; i < chest.getContainerSize(); i++) if (isPresent(chest.getItem(i))) { slot = i; break; }
        if (slot < 0) return false;
        for (int dy = 0; dy <= 6; dy++) for (int dx = -1; dx <= 1; dx++) for (int dz = -1; dz <= 1; dz++) {
            BlockPos p = under.offset(dx, -dy, dz);
            if (!level.getBlockState(p).is(ChristmasRegistry.CHIMNEY_TOP.get())) continue;
            if (!(level.getBlockEntity(p) instanceof ChimneyTopBlockEntity top) || !top.readyForSleigh(level.getGameTime())) continue;
            ItemStack present = chest.getItem(slot);
            if (send(level, p, present)) {
                chest.removeItem(slot, 1);
                top.sleighDelivered(level.getGameTime());
                level.playSound(null, p, net.minecraft.sounds.SoundEvents.AMETHYST_BLOCK_CHIME, SoundSource.NEUTRAL, 1.4f, 1.2f);   // (24/12) treno sem sinos: brilho magico
                if (level instanceof ServerLevel sl)
                    sl.sendParticles(ParticleTypes.END_ROD, p.getX() + 0.5, p.getY() + 1.4, p.getZ() + 0.5, 10, 0.3, 0.4, 0.3, 0.02);
                return true;
            }
            return false;
        }
        return false;
    }
}
