package com.bino.binoschristmas.hat;

import com.bino.binoschristmas.BinosChristmas;
import com.bino.binoschristmas.ChristmasRegistry;
import net.minecraft.ChatFormatting;
import net.minecraft.core.Holder;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.EquipmentSlot;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.ArmorItem;
import net.minecraft.world.item.ArmorMaterial;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.TooltipFlag;
import org.jetbrains.annotations.Nullable;

import java.util.List;

// Toca de Natal (capacete). Vestida:
//   aldeoes desejam feliz Natal e ganham uma toca (VillagerHats), renas se aproximam com mais facilidade e o Rudolph aparece mais
//   (ReindeerEntity), farinha de osso num broto de pinheiro vira arvore de Natal (ChristmasTreeEvents)
// O desenho 3D vem de tools/blockbench/christmas/santa_hat.bbmodel (SantaHatModel).
public class SantaHatItem extends ArmorItem {
    public static final ResourceLocation TEXTURE = BinosChristmas.id("textures/entity/santa_hat.png");

    public SantaHatItem(Holder<ArmorMaterial> mat, Properties p) { super(mat, Type.HELMET, p); }

    public static boolean wearing(@Nullable Entity e) {
        return e instanceof Player p && p.getItemBySlot(EquipmentSlot.HEAD).is(ChristmasRegistry.SANTA_HAT.get());
    }

    @Override
    public ResourceLocation getArmorTexture(ItemStack stack, Entity entity, EquipmentSlot slot, ArmorMaterial.Layer layer, boolean inner) {
        return TEXTURE;
    }

    @Override
    public void appendHoverText(ItemStack stack, TooltipContext c, List<Component> tip, TooltipFlag f) {
        for (int i = 1; i <= 3; i++) tip.add(Component.translatable("item.binoschristmas.santa_hat.tip" + i).withStyle(ChatFormatting.GRAY));
    }
}
