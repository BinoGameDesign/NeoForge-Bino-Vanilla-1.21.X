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
    // medidas do modelo do Bino (bbmodel/present_<nome>.bbmodel); lid = altura onde a tampa comeca
    TINY(6, 6, 6, 3),         // vela, botao, semente, pepita, corante...
    SMALL(10, 9, 10, 5),      // item comum (o presente que o Bino modelou)
    BLOCK(14, 13, 14, 7),     // blocos
    LONG(16, 6, 8, 3),        // espadas, ferramentas, arcos, tridente, bengala
    FLAT(14, 6, 14, 3),       // armaduras
    HUGE(32, 24, 32, 13);     // o treno (2 x 1,5 x 2 blocos)

    public final int w, h, d, lid;
    PresentSize(int w, int h, int d, int lid) { this.w = w; this.h = h; this.d = d; this.lid = lid; }

    public String model() { return "present_" + name().toLowerCase(java.util.Locale.ROOT); }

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
