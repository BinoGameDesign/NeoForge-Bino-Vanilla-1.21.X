package com.bino.binoschristmas.present;

import com.bino.binoschristmas.ChristmasRegistry;
import net.minecraft.tags.ItemTags;
import net.minecraft.world.item.ArmorItem;
import net.minecraft.world.item.BlockItem;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.ProjectileWeaponItem;
import net.minecraft.world.item.SwordItem;
import net.minecraft.world.item.TieredItem;
import net.minecraft.world.item.TridentItem;

// Tamanho da caixa conforme o que tem dentro (em pixels: largura x altura x profundidade, deitada)
public enum PresentSize {
    TINY(5, 5, 5),        // vela, botao, semente, pepita, corante...
    SMALL(8, 7, 8),       // item comum
    BLOCK(12, 11, 12),    // blocos
    LONG(15, 5, 7),       // espadas, ferramentas, arcos, tridente, bengala
    FLAT(13, 6, 13),      // armaduras
    HUGE(32, 24, 32);     // o treno (2 x 1,5 x 2 blocos)

    public final int w, h, d;
    PresentSize(int w, int h, int d) { this.w = w; this.h = h; this.d = d; }

    public static PresentSize of(ItemStack s) {
        if (s.isEmpty()) return SMALL;
        if (s.is(ChristmasRegistry.SLEIGH_ITEM.get())) return HUGE;
        if (s.is(ItemTags.CANDLES) || s.is(ItemTags.BUTTONS) || s.is(ItemTags.SMALL_FLOWERS)
                || s.is(net.neoforged.neoforge.common.Tags.Items.NUGGETS) || s.is(net.neoforged.neoforge.common.Tags.Items.DYES)
                || s.is(net.neoforged.neoforge.common.Tags.Items.SEEDS)) return TINY;
        if (s.getItem() instanceof SwordItem || s.getItem() instanceof TieredItem || s.getItem() instanceof ProjectileWeaponItem
                || s.getItem() instanceof TridentItem) return LONG;
        if (s.getItem() instanceof ArmorItem) return FLAT;
        if (s.getItem() instanceof BlockItem) return BLOCK;
        return SMALL;
    }
}
