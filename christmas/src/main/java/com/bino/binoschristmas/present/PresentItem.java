package com.bino.binoschristmas.present;

import com.bino.binoschristmas.ChristmasRegistry;
import net.minecraft.ChatFormatting;
import net.minecraft.core.component.DataComponents;
import net.minecraft.network.chat.Component;
import net.minecraft.world.item.BlockItem;
import net.minecraft.world.item.DyeColor;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.TooltipFlag;
import net.minecraft.world.item.component.ItemContainerContents;
import net.minecraft.world.level.block.Block;

import java.util.List;

// Presente (item). Vazio = caixa para encher; com conteudo = presente fechado (nao mostra o que tem dentro!).
// O visual da caixa (papel, estampa, fita) muda no tear, como as bandeiras (PresentLoomMenu).
public class PresentItem extends BlockItem {
    public PresentItem(Block b, Properties p) { super(b, p); }

    public static boolean filled(ItemStack s) {
        return !s.getOrDefault(DataComponents.CONTAINER, ItemContainerContents.EMPTY).copyOne().isEmpty();
    }

    @Override
    public Component getName(ItemStack s) {
        return Component.translatable(filled(s) ? "item.binoschristmas.present.wrapped" : "item.binoschristmas.present");
    }

    @Override
    public void appendHoverText(ItemStack s, TooltipContext c, List<Component> tip, TooltipFlag f) {
        Wrap w = s.getOrDefault(ChristmasRegistry.WRAP.get(), Wrap.DEFAULT);
        tip.add(Component.translatable("item.binoschristmas.present.wrap",
                Component.translatable("color.minecraft." + DyeColor.byId(w.paper()).getName()),
                Component.translatable("present.binoschristmas.pattern." + Wrap.PATTERNS[w.clamp().pattern()]),
                Component.translatable("color.minecraft." + DyeColor.byId(w.ribbon()).getName())).withStyle(ChatFormatting.GRAY));
        tip.add(Component.translatable(filled(s) ? "item.binoschristmas.present.tip_full" : "item.binoschristmas.present.tip_empty").withStyle(ChatFormatting.DARK_GRAY));
        tip.add(Component.translatable("item.binoschristmas.present.tip_loom").withStyle(ChatFormatting.DARK_GRAY));
    }
}
