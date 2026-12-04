package com.bino.binoschristmas.sleigh;

import com.bino.binoschristmas.ChristmasRegistry;
import net.minecraft.ChatFormatting;
import net.minecraft.core.Direction;
import net.minecraft.network.chat.Component;
import net.minecraft.world.InteractionResult;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.TooltipFlag;
import net.minecraft.world.item.context.UseOnContext;
import net.minecraft.world.level.Level;
import net.minecraft.world.phys.Vec3;

import java.util.List;

// Treno (item): clique direito no chao coloca o treno virado para onde voce olha
public class SleighItem extends Item {
    public SleighItem(Properties p) { super(p); }

    @Override
    public InteractionResult useOn(UseOnContext ctx) {
        if (ctx.getClickedFace() != Direction.UP) return InteractionResult.FAIL;
        Level level = ctx.getLevel();
        Vec3 at = ctx.getClickLocation();
        SleighEntity s = new SleighEntity(ChristmasRegistry.SLEIGH.get(), level);
        s.setPos(at.x, at.y, at.z);
        s.setYRot(ctx.getPlayer() != null ? ctx.getPlayer().getYRot() : 0);
        if (!level.noCollision(s, s.getBoundingBox())) return InteractionResult.FAIL;
        if (!level.isClientSide) {
            level.addFreshEntity(s);
            if (ctx.getPlayer() == null || !ctx.getPlayer().getAbilities().instabuild) ctx.getItemInHand().shrink(1);
        }
        return InteractionResult.sidedSuccess(level.isClientSide);
    }

    @Override
    public void appendHoverText(ItemStack stack, TooltipContext c, List<Component> tip, TooltipFlag f) {
        for (int i = 1; i <= 4; i++) tip.add(Component.translatable("item.binoschristmas.sleigh.tip" + i).withStyle(ChatFormatting.GRAY));
    }
}
