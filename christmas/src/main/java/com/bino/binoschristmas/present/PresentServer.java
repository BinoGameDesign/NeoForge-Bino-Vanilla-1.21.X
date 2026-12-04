package com.bino.binoschristmas.present;

import com.bino.binoschristmas.BinosChristmas;
import net.minecraft.network.chat.Component;
import net.minecraft.world.InteractionResult;
import net.minecraft.world.SimpleMenuProvider;
import net.minecraft.world.inventory.ContainerLevelAccess;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.block.Blocks;
import net.neoforged.bus.api.EventPriority;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.fml.common.EventBusSubscriber;
import net.neoforged.neoforge.event.entity.player.PlayerInteractEvent;

// Tear + caixa de presente na mao: abre o tear da caixa de presente (PresentLoomMenu) com a caixa ja no lugar.
// Sem caixa na mao, o tear continua o do jogo (bandeiras).
@EventBusSubscriber(modid = BinosChristmas.MOD_ID)
public final class PresentServer {
    private PresentServer() {}

    @SubscribeEvent(priority = EventPriority.HIGH)
    public static void onLoom(PlayerInteractEvent.RightClickBlock e) {
        ItemStack held = e.getItemStack();
        if (!(held.getItem() instanceof PresentItem) || !e.getLevel().getBlockState(e.getPos()).is(Blocks.LOOM)) return;
        e.setCanceled(true);
        e.setCancellationResult(InteractionResult.sidedSuccess(e.getLevel().isClientSide));
        if (e.getLevel().isClientSide) return;
        var level = e.getLevel();
        var pos = e.getPos();
        var player = e.getEntity();
        player.openMenu(new SimpleMenuProvider((id, inv, p) -> {
            PresentLoomMenu m = new PresentLoomMenu(id, inv, ContainerLevelAccess.create(level, pos));
            m.input.setItem(0, held.split(1));   // a caixa da mao ja vai para o tear
            return m;
        }, Component.translatable("container.binoschristmas.present_loom")));
    }
}
