package com.bino.binoschristmas.cane;

import net.minecraft.ChatFormatting;
import net.minecraft.network.chat.Component;
import net.minecraft.network.chat.TextColor;
import net.minecraft.tags.BlockTags;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.item.SwordItem;
import net.minecraft.world.item.Tier;
import net.minecraft.world.item.TooltipFlag;
import net.minecraft.world.item.crafting.Ingredient;
import net.neoforged.neoforge.common.SimpleTier;

import java.util.List;

// Bengala doce: arma lendaria (tem habilidade). E uma espada para o jogo e para o Bino's Combat (entra nos combos).
// Dano 6,5 (espada de diamante: 7). Habilidade na tecla F (a tecla de trocar de mao): CaneAbility.
public class CandyCaneItem extends SwordItem {
    // durabilidade, velocidade de quebra, dano extra (3 + 2,5 + 1 = 6,5), encantabilidade, conserto com acucar
    public static final Tier TIER = new SimpleTier(BlockTags.INCORRECT_FOR_DIAMOND_TOOL, 1400, 8f, 2.5f, 18, () -> Ingredient.of(Items.SUGAR));
    public static final int LEGENDARY = 0xFFB020;   // cor do nome dos itens lendarios

    public static final int COOLDOWN = 20 * 18;     // 18 s entre uma bola e outra
    public static final double RANGE = 22;          // alcance da mira (blocos)
    public static final double MAX_DROP = 8;        // (07/12) o chao do alvo pode estar no maximo 8 blocos abaixo dos olhos
    public static final double RADIUS = 3.0;        // raio da area
    public static final int DURATION = 20 * 6;      // 6 s como biscoito

    public CandyCaneItem(Tier tier, Properties p) { super(tier, p); }

    @Override
    public Component getName(ItemStack stack) {
        return super.getName(stack).copy().withStyle(s -> s.withColor(TextColor.fromRgb(LEGENDARY)));
    }

    @Override
    public void appendHoverText(ItemStack stack, TooltipContext ctx, List<Component> tip, TooltipFlag flag) {
        tip.add(Component.translatable("tooltip.binoschristmas.legendary").withStyle(s -> s.withColor(TextColor.fromRgb(LEGENDARY)).withBold(true)));
        tip.add(Component.translatable("item.binoschristmas.candy_cane.ability").withStyle(ChatFormatting.WHITE));
        tip.add(Component.translatable("item.binoschristmas.candy_cane.ability_desc").withStyle(ChatFormatting.GRAY));
        tip.add(Component.translatable("item.binoschristmas.candy_cane.zipline").withStyle(ChatFormatting.GRAY));
    }
}
