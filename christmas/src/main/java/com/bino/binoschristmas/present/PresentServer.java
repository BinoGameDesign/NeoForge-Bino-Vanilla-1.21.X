package com.bino.binoschristmas.present;

import com.bino.binoschristmas.BinosChristmas;
import com.bino.binoschristmas.ChristmasRegistry;
import net.minecraft.core.BlockPos;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.sounds.SoundSource;
import net.minecraft.world.InteractionResult;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.block.Blocks;
import net.neoforged.bus.api.EventPriority;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.fml.common.EventBusSubscriber;
import net.neoforged.neoforge.event.entity.player.PlayerInteractEvent;

// Tear + presente na mao: abre a tela de embrulho (no cliente) em vez da tela do tear. O servidor so aplica o embrulho.
@EventBusSubscriber(modid = BinosChristmas.MOD_ID)
public final class PresentServer {
    private PresentServer() {}

    public static java.util.function.Consumer<net.minecraft.world.InteractionHand> openScreen = h -> {};   // ligado pelo cliente

    @SubscribeEvent(priority = EventPriority.HIGH)
    public static void onLoom(PlayerInteractEvent.RightClickBlock e) {
        if (!(e.getItemStack().getItem() instanceof PresentItem) || !e.getLevel().getBlockState(e.getPos()).is(Blocks.LOOM)) return;
        e.setCanceled(true);
        e.setCancellationResult(InteractionResult.sidedSuccess(e.getLevel().isClientSide));
        if (e.getLevel().isClientSide) openScreen.accept(e.getHand());
    }

    public static void apply(ServerPlayer p, net.minecraft.world.InteractionHand hand, Wrap w) {
        ItemStack s = p.getItemInHand(hand);
        if (!(s.getItem() instanceof PresentItem) || !nearLoom(p)) return;
        s.set(ChristmasRegistry.WRAP.get(), w.clamp());
        p.level().playSound(null, p.blockPosition(), SoundEvents.UI_LOOM_TAKE_RESULT, SoundSource.PLAYERS, 1f, 1f);
    }

    private static boolean nearLoom(ServerPlayer p) {
        BlockPos c = p.blockPosition();
        for (BlockPos q : BlockPos.betweenClosed(c.offset(-5, -3, -5), c.offset(5, 3, 5)))
            if (p.level().getBlockState(q).is(Blocks.LOOM)) return true;
        return false;
    }
}
