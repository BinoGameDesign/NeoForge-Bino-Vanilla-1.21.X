package com.bino.binoschristmas.lights;

import net.minecraft.ChatFormatting;
import net.minecraft.network.chat.Component;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.TooltipFlag;

import java.util.List;

// Pisca-pisca. A colocacao fica em LightsServer (clique direito em cerca, muro, grade ou face de bloco)
public class LightsItem extends Item {
    public LightsItem(Properties p) { super(p); }

    @Override
    public void appendHoverText(ItemStack stack, TooltipContext ctx, List<Component> tip, TooltipFlag flag) {
        tip.add(Component.translatable("item.binoschristmas.christmas_lights.tip1").withStyle(ChatFormatting.GRAY));
        tip.add(Component.translatable("item.binoschristmas.christmas_lights.tip2").withStyle(ChatFormatting.GRAY));
        tip.add(Component.translatable("item.binoschristmas.christmas_lights.tip3").withStyle(ChatFormatting.DARK_GRAY));
    }
}
