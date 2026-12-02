package com.bino.binosvanillaplus.backpack;

import com.bino.binosvanillaplus.block.ModBlocks;
import com.bino.binosvanillaplus.inventory.BackSlot;
import com.bino.binosvanillaplus.inventory.ExtraSlots;
import net.minecraft.core.BlockPos;
import net.minecraft.core.component.DataComponents;
import net.minecraft.network.chat.Component;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.sounds.SoundSource;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.InteractionResult;
import net.minecraft.world.InteractionResultHolder;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.TooltipFlag;
import net.minecraft.world.item.component.ItemContainerContents;
import net.minecraft.world.item.context.BlockPlaceContext;
import net.minecraft.world.item.context.UseOnContext;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.state.BlockState;

import java.util.List;

// Mochila (01/12, mod Adventure; decisoes do Bino):
//  - vai no espaco das COSTAS do inventario novo (uma coisa ou outra: mochila OU elytra) e aparece no personagem;
//  - tecla B abre (27 espacos, tela igual a um bau do jogo); os itens ficam dentro do item (vao para o tumulo juntos);
//  - agachado + botao direito no chao com ela na mao = coloca no chao (bloco); botao direito abre, agachado pega;
//  - botao direito no ar = veste (se as costas estiverem livres);
//  - tinge com corante na bancada (como armadura de couro);
//  - vem com um SACO DE DORMIR preso: agachado + botao direito com a mao vazia no chao (vestindo a mochila) estende
//    o saco e deita. Nao muda o ponto de renascer; ao levantar o saco volta para a mochila (BackpackEvents).
public class BackpackItem extends Item {
    public static final int DEFAULT_COLOR = 0xFF8B5A2B;

    public BackpackItem(Properties p) { super(p); }

    @Override
    public InteractionResultHolder<ItemStack> use(Level level, Player p, InteractionHand hand) {
        ItemStack s = p.getItemInHand(hand);
        ExtraSlots slots = BackSlot.slots(p);
        if (!slots.getStackInSlot(ExtraSlots.BACK).isEmpty()) return InteractionResultHolder.pass(s);
        if (!level.isClientSide) {
            slots.setStackInSlot(ExtraSlots.BACK, s.copy());
            p.setItemInHand(hand, ItemStack.EMPTY);
            level.playSound(null, p.blockPosition(), SoundEvents.ARMOR_EQUIP_LEATHER.value(), SoundSource.PLAYERS, 1f, 1f);
        }
        return InteractionResultHolder.sidedSuccess(ItemStack.EMPTY, level.isClientSide);
    }

    @Override
    public InteractionResult useOn(UseOnContext ctx) {
        Player p = ctx.getPlayer();
        if (p == null || !p.isShiftKeyDown()) return InteractionResult.PASS;
        Level level = ctx.getLevel();
        BlockPlaceContext place = new BlockPlaceContext(ctx);
        if (!place.canPlace()) return InteractionResult.FAIL;
        BlockPos pos = place.getClickedPos();
        BlockState st = ModBlocks.BACKPACK.get().getStateForPlacement(place);
        if (st == null || !st.canSurvive(level, pos)) return InteractionResult.FAIL;
        if (!level.isClientSide) {
            level.setBlock(pos, st, 3);
            if (level.getBlockEntity(pos) instanceof BackpackBlockEntity be) be.setPack(ctx.getItemInHand().copy());
            level.playSound(null, pos, SoundEvents.ARMOR_EQUIP_LEATHER.value(), SoundSource.BLOCKS, 1f, 0.8f);
            ctx.getItemInHand().shrink(1);
        }
        return InteractionResult.sidedSuccess(level.isClientSide);
    }

    @Override
    public void appendHoverText(ItemStack s, TooltipContext ctx, List<Component> tip, TooltipFlag flag) {
        ItemContainerContents c = s.getOrDefault(DataComponents.CONTAINER, ItemContainerContents.EMPTY);
        long used = c.nonEmptyStream().count();
        tip.add(Component.translatable("item.binosvanillaplus.backpack.used", used, BackpackContainer.SIZE).withStyle(net.minecraft.ChatFormatting.GRAY));
        tip.add(Component.translatable("item.binosvanillaplus.backpack.help").withStyle(net.minecraft.ChatFormatting.DARK_GRAY));
    }

    @Override
    public boolean canFitInsideContainerItems() { return false; }   // nem no saco do jogo
}
