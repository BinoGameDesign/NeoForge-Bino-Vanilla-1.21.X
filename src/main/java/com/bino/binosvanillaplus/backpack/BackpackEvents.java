package com.bino.binosvanillaplus.backpack;

import com.bino.binosvanillaplus.BinosVanillaMod;
import com.bino.binosvanillaplus.block.ModBlocks;
import com.bino.binosvanillaplus.inventory.BackSlot;
import com.bino.binosvanillaplus.inventory.ExtraSlots;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.network.chat.Component;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.sounds.SoundSource;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.InteractionResult;
import net.minecraft.world.SimpleMenuProvider;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.block.BedBlock;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.block.state.properties.BedPart;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.fml.common.EventBusSubscriber;
import net.neoforged.neoforge.event.entity.player.PlayerSetSpawnEvent;
import net.neoforged.neoforge.event.entity.player.PlayerInteractEvent;
import net.neoforged.neoforge.event.entity.player.PlayerWakeUpEvent;

// Mochila no servidor (01/12): abrir pela tecla (vestida nas costas) e o saco de dormir.
@EventBusSubscriber(modid = BinosVanillaMod.MOD_ID)
public final class BackpackEvents {
    private BackpackEvents() {}

    /** tecla B: abre a mochila das costas */
    public static void open(ServerPlayer p) {
        if (p.isSpectator() || p.containerMenu != p.inventoryMenu) return;
        ExtraSlots slots = BackSlot.slots(p);
        ItemStack worn = slots.getStackInSlot(ExtraSlots.BACK);
        if (!(worn.getItem() instanceof BackpackItem)) {
            p.displayClientMessage(Component.translatable("item.binosvanillaplus.backpack.none"), true);
            return;
        }
        BackpackContainer c = new BackpackContainer(() -> slots.getStackInSlot(ExtraSlots.BACK),
                pl -> slots.getStackInSlot(ExtraSlots.BACK) == worn && pl.isAlive(),
                () -> BackSlot.broadcast(p));   // os outros veem as ferramentas penduradas mudarem
        p.openMenu(new SimpleMenuProvider((id, inv, pl) -> new BackpackMenu(id, inv, c), worn.getHoverName()));
        p.level().playSound(null, p.blockPosition(), SoundEvents.BUNDLE_DROP_CONTENTS, SoundSource.PLAYERS, 0.6f, 1.2f);
    }

    // ---------------------------------------------------------------- saco de dormir
    // vestindo a mochila: agachado + botao direito com a mao vazia em cima de um bloco = estende o saco e deita
    @SubscribeEvent
    public static void onRightClick(PlayerInteractEvent.RightClickBlock e) {
        Player p = e.getEntity();
        if (e.getHand() != InteractionHand.MAIN_HAND || !p.isShiftKeyDown() || !p.getMainHandItem().isEmpty()) return;
        if (e.getFace() != Direction.UP) return;
        if (!(BackSlot.back(p).getItem() instanceof BackpackItem)) return;
        e.setCanceled(true);
        e.setCancellationResult(InteractionResult.SUCCESS);
        if (!(p instanceof ServerPlayer sp) || !(p.level() instanceof ServerLevel level)) return;
        Direction dir = p.getDirection();
        BlockPos foot = e.getPos().above(), head = foot.relative(dir);
        if (!fits(level, foot) || !fits(level, head)) {
            p.displayClientMessage(Component.translatable("block.binosvanillaplus.sleeping_bag.no_room"), true);
            return;
        }
        if (!BedBlock.canSetSpawn(level)) {
            p.displayClientMessage(Component.translatable("block.binosvanillaplus.sleeping_bag.cant"), true);
            return;
        }
        BlockState base = ModBlocks.SLEEPING_BAG.get().defaultBlockState().setValue(BedBlock.FACING, dir);
        level.setBlock(foot, base.setValue(BedBlock.PART, BedPart.FOOT), 3);
        level.setBlock(head, base.setValue(BedBlock.PART, BedPart.HEAD), 3);
        level.playSound(null, foot, SoundEvents.WOOL_PLACE, SoundSource.BLOCKS, 1f, 0.8f);
        sp.startSleepInBed(head).ifLeft(problem -> {
            if (problem.getMessage() != null) p.displayClientMessage(problem.getMessage(), true);
            remove(level, head);   // nao deu para dormir: enrola de volta
        });
    }

    private static boolean fits(ServerLevel level, BlockPos pos) {
        return level.getBlockState(pos).canBeReplaced() && level.getFluidState(pos).isEmpty()
                && level.getBlockState(pos.below()).isFaceSturdy(level, pos.below(), Direction.UP);
    }

    /** tira o saco (as duas metades), sem dropar nada */
    static void remove(ServerLevel level, BlockPos head) {
        BlockState st = level.getBlockState(head);
        if (!(st.getBlock() instanceof SleepingBagBlock)) return;
        BlockPos other = head.relative(BedBlock.getConnectedDirection(st));
        level.setBlock(head, Blocks.AIR.defaultBlockState(), 3 | 32);
        if (level.getBlockState(other).getBlock() instanceof SleepingBagBlock) level.setBlock(other, Blocks.AIR.defaultBlockState(), 3 | 32);
    }

    // o saco nao muda o ponto de renascer
    @SubscribeEvent
    public static void onSetSpawn(PlayerSetSpawnEvent e) {
        BlockPos pos = e.getNewSpawn();
        if (pos != null && e.getEntity().level().getBlockState(pos).getBlock() instanceof SleepingBagBlock) e.setCanceled(true);
    }

    // levantou: o saco volta para a mochila (um instante depois, quando o jogo ja colocou a pessoa de pe)
    @SubscribeEvent
    public static void onWake(PlayerWakeUpEvent e) {
        if (!(e.getEntity().level() instanceof ServerLevel level)) return;
        e.getEntity().getSleepingPos().ifPresent(pos -> {
            if (level.getBlockState(pos).getBlock() instanceof SleepingBagBlock)
                level.getServer().execute(() -> remove(level, pos));
        });
    }
}
