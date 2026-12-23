package com.bino.binoschristmas.tree;

import com.bino.binoschristmas.BinosChristmas;
import com.bino.binoschristmas.ChristmasRegistry;
import com.bino.binoschristmas.hat.SantaHatItem;
import net.minecraft.core.BlockPos;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.sounds.SoundSource;
import net.minecraft.util.RandomSource;
import net.minecraft.world.InteractionResult;
import net.minecraft.world.item.Items;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.LeavesBlock;
import net.minecraft.world.level.block.state.BlockState;
import net.neoforged.bus.api.EventPriority;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.fml.common.EventBusSubscriber;
import net.neoforged.neoforge.event.entity.player.PlayerInteractEvent;

// Arvore de Natal: farinha de osso num broto de pinheiro usando a toca de Natal.
// Um pinheiro com parte das folhas decoradas (pisca-pisca e bolas, emitem luz) e uma estrela que brilha na ponta.
@EventBusSubscriber(modid = BinosChristmas.MOD_ID)
public final class ChristmasTree {
    private ChristmasTree() {}

    @SubscribeEvent(priority = EventPriority.HIGH)
    public static void onBoneMeal(PlayerInteractEvent.RightClickBlock e) {
        if (!e.getItemStack().is(Items.BONE_MEAL) || !SantaHatItem.wearing(e.getEntity())) return;
        if (!e.getLevel().getBlockState(e.getPos()).is(Blocks.SPRUCE_SAPLING)) return;
        e.setCanceled(true);
        e.setCancellationResult(InteractionResult.sidedSuccess(e.getLevel().isClientSide));
        if (!(e.getLevel() instanceof ServerLevel sl)) return;
        if (!e.getEntity().getAbilities().instabuild) e.getItemStack().shrink(1);
        sl.levelEvent(1505, e.getPos(), 15);   // particulas e som da farinha de osso
        if (sl.random.nextFloat() < 0.45f && grow(sl, e.getPos(), sl.random)) {
            sl.playSound(null, e.getPos(), SoundEvents.AMETHYST_BLOCK_RESONATE, SoundSource.BLOCKS, 1f, 1.2f);
            sl.playSound(null, e.getPos(), ChristmasRegistry.SLEIGH_BELLS.get(), SoundSource.BLOCKS, 1f, 1f);
            if (e.getEntity() instanceof net.minecraft.server.level.ServerPlayer sp) com.bino.binoschristmas.missions.Missions.award(sp, com.bino.binoschristmas.missions.Missions.TREE);   // missao
        }
    }

    // monta a arvore (false se nao couber)
    public static boolean grow(ServerLevel level, BlockPos base, RandomSource r) {
        int h = 8 + r.nextInt(3);
        for (int y = 1; y <= h + 2; y++) if (!level.getBlockState(base.above(y)).canBeReplaced()) return false;
        BlockState log = Blocks.SPRUCE_LOG.defaultBlockState();
        BlockState leaf = Blocks.SPRUCE_LEAVES.defaultBlockState().setValue(LeavesBlock.PERSISTENT, true);
        BlockState deco = ChristmasRegistry.CHRISTMAS_LEAVES.get().defaultBlockState().setValue(LeavesBlock.PERSISTENT, true);
        for (int y = 0; y < h; y++) level.setBlock(base.above(y), log, 3);
        for (int y = 2; y <= h + 1; y++) {
            double t = (y - 2) / (double) (h - 1);              // 0 embaixo .. 1 em cima
            double rad = (1 - t) * 3.4 + 0.5;
            if (y % 2 == 1 && y < h) rad -= 0.7;                   // camadas (como um pinheiro)
            int ir = (int) Math.ceil(rad);
            for (int dx = -ir; dx <= ir; dx++)
                for (int dz = -ir; dz <= ir; dz++) {
                    if (dx * dx + dz * dz > rad * rad + 0.3) continue;
                    if (dx == 0 && dz == 0 && y < h) continue;     // tronco
                    BlockPos p = base.offset(dx, y, dz);
                    if (!level.getBlockState(p).canBeReplaced()) continue;
                    level.setBlock(p, r.nextFloat() < 0.4f ? deco : leaf, 3);
                }
        }
        level.setBlock(base.above(h + 2), ChristmasRegistry.CHRISTMAS_STAR.get().defaultBlockState(), 3);
        return true;
    }
}
